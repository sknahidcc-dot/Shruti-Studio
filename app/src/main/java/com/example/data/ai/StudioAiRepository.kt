package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.appcheck.isFirebaseReady
import com.example.data.audio.AudioChunk
import com.example.data.audio.AudioChunker
import com.example.data.audio.MergedVoiceResult
import com.example.data.audio.Mp3Converter
import com.example.data.audio.PcmVoiceSegment
import com.example.data.audio.StoryScriptSegmenter
import com.example.data.local.CharacterProfile
import com.example.data.local.StudioPreferences
import com.example.data.local.VideoSkillPreset
import com.example.domain.audio.AudioDramaParser
import com.example.domain.model.AiTranscribeMode
import com.example.domain.model.AudioTrackInfo
import com.example.domain.model.ChatAttachment
import com.example.domain.model.CreatorContentPack
import com.example.domain.model.EmotionIntensity
import com.example.domain.model.SrtCue
import com.example.domain.model.StoryStyle
import com.example.domain.model.StudioChatMessage
import com.example.domain.model.VoiceCatalog
import com.example.domain.model.VoicePersona
import com.example.domain.srt.SrtEngine
import com.example.data.video.VideoAspect
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "StudioAiRepository"
private const val PRIMARY_CHUNK_TIMEOUT_MS = 55_000L
private const val FALLBACK_CHUNK_TIMEOUT_MS = 65_000L
private const val TTS_TIMEOUT_MS = 90_000L
private const val POLISH_BATCH_SIZE = 25

// Default Direct REST models (configurable in Settings -> Defaults)
private const val DEFAULT_REST_TEXT_MODEL = "gemini-3.5-flash-lite"
private const val DEFAULT_REST_TTS_MODEL = "gemini-3.8-flash-tts"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class StudioAiRepository(
    private val apiKeyManager: ApiKeyManager,
    private val studioPreferences: StudioPreferences,
) {
    fun currentTextProvider(): AiProvider =
        AiProvider.fromId(studioPreferences.defaults.value.defaultTextProvider)

    fun currentTextModelId(): String {
        val provider = currentTextProvider()
        val raw = studioPreferences.defaults.value.defaultTextModel.ifBlank { provider.defaultModelId }
        return AiProvider.migrateLegacyModelId(provider, raw)
    }

    fun currentTtsModelId(): String =
        studioPreferences.defaults.value.defaultTtsModel.ifBlank { DEFAULT_REST_TTS_MODEL }

    fun currentAnimationProvider(): AiProvider =
        AiProvider.fromId(studioPreferences.defaults.value.defaultAnimationProvider)

    fun currentAnimationModelId(): String {
        val provider = currentAnimationProvider()
        val raw = studioPreferences.defaults.value.defaultAnimationModel.ifBlank { provider.defaultModelId }
        return AiProvider.migrateLegacyModelId(provider, raw)
    }

    fun currentLanguage(): String =
        studioPreferences.defaults.value.defaultLanguage.ifBlank { "বাংলা (Bengali)" }

    private fun candidateModelsFor(provider: AiProvider, preferredModel: String): List<String> {
        val migrated = AiProvider.migrateLegacyModelId(provider, preferredModel)
        return buildList {
            add(migrated)
            provider.models.forEach { option ->
                if (option.id != migrated) add(option.id)
            }
        }
    }

    /**
     * Runs a text/code prompt on the chosen provider across all its enabled API keys.
     * If auto-failover is enabled and that provider runs out of quota or has no key,
     * automatically switches to the next configured provider (preferring free tiers: Gemini -> Groq -> OpenRouter).
     * Returns Pair(responseText, effectiveProviderAndModelLabel).
     */
    private suspend fun runTextAcrossProviders(
        preferredProvider: AiProvider,
        preferredModel: String,
        promptText: String,
        systemPrompt: String = "",
        maxTokens: Int = 8192,
        onStatus: (String) -> Unit,
    ): Pair<String, String> {
        val candidateProviders = if (apiKeyManager.autoFailover.value) {
            AiProvider.defaultFailoverOrder(preferredProvider)
        } else {
            listOf(preferredProvider)
        }

        var lastError: Exception? = null
        var attemptedAnyKey = false

        for (provider in candidateProviders) {
            val keys = apiKeyManager.getOrderedFailoverKeys(provider)
            if (keys.isEmpty()) continue
            attemptedAnyKey = true
            val modelCandidates = if (provider == preferredProvider && preferredModel.isNotBlank()) {
                candidateModelsFor(provider, preferredModel)
            } else {
                candidateModelsFor(provider, provider.defaultModelId)
            }

            var keyIndex = 0
            keyLoop@ while (keyIndex < keys.size) {
                val entry = keys[keyIndex]
                var advanceToNextProvider = false

                for (modelId in modelCandidates) {
                    currentCoroutineContext().ensureActive()
                    try {
                        onStatus("${provider.shortLabel} ($modelId) চলছে — ${entry.label}...")
                        val result = MultiProviderAiClient.generateText(
                            provider = provider,
                            apiKey = entry.apiKey,
                            modelName = modelId,
                            promptText = promptText,
                            systemPrompt = systemPrompt,
                            maxTokens = maxTokens,
                        )
                        apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.VERIFIED, promoteToActive = (provider == AiProvider.GEMINI))
                        return result to "${provider.shortLabel} • $modelId"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: GeminiHttpException) {
                        lastError = e
                        when {
                            e.isModelNotFound -> {
                                onStatus("${provider.shortLabel}-এর $modelId পাওয়া যায়নি—বিকল্প মডেলে চেষ্টা হচ্ছে...")
                                continue
                            }
                            e.isQuotaOrRateLimit -> {
                                apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.QUOTA_EXCEEDED)
                                onStatus("${entry.label} (${provider.shortLabel}) কোটা শেষ—অন্য Key/মডেলে সুইচ হচ্ছে...")
                                break
                            }
                            e.isInvalidKey -> {
                                apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.INVALID)
                                onStatus("${entry.label} (${provider.shortLabel}) Key কাজ করছে না—অন্যটিতে চেষ্টা হচ্ছে...")
                                break
                            }
                            e.isRetryableOnNextKey -> {
                                onStatus("${provider.shortLabel} ব্যস্ত—পরেরটিতে চেষ্টা হচ্ছে...")
                                break
                            }
                            else -> {
                                if (keyIndex == keys.lastIndex) advanceToNextProvider = true
                                break
                            }
                        }
                    } catch (e: Exception) {
                        lastError = e
                        onStatus("${provider.shortLabel}-এ ত্রুটি—অন্য প্রোভাইডারে চেষ্টা হচ্ছে...")
                        advanceToNextProvider = true
                        break
                    }
                }
                if (advanceToNextProvider) break@keyLoop
                keyIndex++
            }
        }

        if (!attemptedAnyKey && isFirebaseReady()) {
            val firebaseReply = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(
                    if (systemPrompt.isNotBlank()) "$systemPrompt\n\n$promptText" else promptText
                ).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString().trim()
            }
            return firebaseReply to "gemini-4-hydrogen (Firebase)"
        }

        throw lastError ?: IllegalStateException(
            "কোনো API Key যোগ করা নেই। সেটিংস থেকে আপনার ফ্রি Gemini / Groq / OpenRouter (অথবা Claude) API Key যোগ করুন।"
        )
    }

    /**
     * Generates a self-contained, smooth HTML/CSS/SVG 2D vector animation synced with audio duration
     * and optional Bengali SRT subtitle timeline. Returns Pair(cleanHtml, effectiveModelLabel).
     */
    suspend fun generate2dAnimationHtml(
        scenePrompt: String,
        aspect: VideoAspect,
        durationMs: Long,
        cues: List<SrtCue>,
        activeSkill: VideoSkillPreset? = null,
        providerOverride: AiProvider? = null,
        modelOverride: String? = null,
        onStatus: (String) -> Unit,
    ): Pair<String, String> {
        val provider = providerOverride ?: currentAnimationProvider()
        val model = modelOverride?.takeIf { it.isNotBlank() } ?: currentAnimationModelId()
        val durationSec = (durationMs.coerceAtLeast(3000L) / 1000.0)
        val srtTimeline = if (cues.isNotEmpty()) {
            cues.take(40).joinToString("\n") {
                "${it.startMs}ms–${it.endMs}ms: ${it.text.replace('\n', ' ')}"
            }
        } else "No SRT cues provided; animate continuously based on scene mood."

        val systemPrompt = """
            You are an elite 2D vector motion graphics designer and SVG/CSS/JS animator.
            Output ONLY ONE complete, self-contained HTML5 document (no explanation before or after).
            Strict technical requirements:
            1. Canvas aspect ratio: ${aspect.width}x${aspect.height} (${aspect.labelBn}).
            2. html, body must have margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#0E1116.
            3. Use rich, cinematic 2D vector artwork with inline <svg viewBox="0 0 ${aspect.width} ${aspect.height}" width="100%" height="100%"> (gradients, layered scenery, atmospheric lighting, silhouettes/characters, particles, sky, clouds, rain/stars, camera parallax, etc.).
            4. Do NOT load any external URLs, images, CDNs, or fonts. Everything must be inline SVG + CSS + vanilla JS.
            5. IMPORTANT: Do NOT render subtitle text inside the SVG—the app burns crisp Bengali subtitles automatically at the bottom 16% of the frame. Keep the lower 16% visually calm/uncluttered.
            6. CRITICAL: Define a global deterministic JavaScript function:
               window.seekToTime = function(timeMs, totalMs) { ... }
               that updates ALL animated SVG element transforms, opacities, colors, scene transitions, particle positions, and camera motion strictly as a function of timeMs (0 to ${durationMs}ms). Also run a lightweight requestAnimationFrame loop so live preview animates smoothly right away.
            7. Aim for gorgeous, expressive Kurzgesagt / Lottie / flat-editorial vector animation quality with distinct visual scenes timed to the story timeline.
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("Create a stunning ${String.format("%.1f", durationSec)}-second (${durationMs} ms) 2D HTML/CSS/SVG animation.")
            appendLine("User scene direction / story prompt:")
            appendLine(scenePrompt.ifBlank { "একটি আবেগপূর্ণ ও সিনেমেটিক বাংলা গল্পের ২ডি ভেক্টর অ্যানিমেশন দৃশ্য তৈরি করো।" })
            if (activeSkill != null) {
                appendLine("\nActive creator skill style (${activeSkill.name}):")
                appendLine(activeSkill.instructions)
            }
            appendLine("\nAudio/SRT timeline for scene changes:")
            appendLine(srtTimeline)
            appendLine("\nReturn ONLY the complete <!DOCTYPE html>...</html> code.")
        }

        val (raw, label) = runTextAcrossProviders(
            preferredProvider = provider,
            preferredModel = model,
            promptText = userPrompt,
            systemPrompt = systemPrompt,
            maxTokens = 8192,
            onStatus = onStatus,
        )
        val html = MultiProviderAiClient.extractHtmlDocument(raw)
        if (!html.contains("<svg", ignoreCase = true) && !html.contains("<canvas", ignoreCase = true) && !html.contains("<html", ignoreCase = true)) {
            throw IllegalStateException("AI সঠিক HTML/CSS/SVG কোড তৈরি করতে পারেনি। আবার চেষ্টা করুন বা অন্য মডেল বেছে নিন।")
        }
        return html to label
    }

    /**
     * Generates 60 FPS cloud rendering code for the chosen engine (Playwright HTML/SVG/GSAP,
     * Remotion, Motion Canvas, Manim, MoviePy/OpenCV/PyAV, or FFmpeg) directly in the AI's cloud
     * with ZERO heavy load on the user's phone.
     */
    suspend fun generateCloudEngineCode(
        engine: com.example.data.cloud.CloudRenderEngine,
        scenePrompt: String,
        aspect: VideoAspect,
        fps: Int,
        resolution: com.example.data.cloud.CloudResolutionOption,
        durationMs: Long,
        cues: List<SrtCue>,
        activeSkill: VideoSkillPreset? = null,
        activeCharacter: CharacterProfile? = null,
        backgroundLayer: com.example.data.cloud.BackgroundLayerPreset? = null,
        providerOverride: AiProvider? = null,
        modelOverride: String? = null,
        onStatus: (String) -> Unit,
    ): Pair<String, String> {
        val provider = providerOverride ?: currentAnimationProvider()
        val model = modelOverride?.takeIf { it.isNotBlank() } ?: currentAnimationModelId()
        val target = com.example.data.cloud.CloudRenderTarget.resolve(
            aspect = aspect,
            resolution = resolution,
            fpsOption = if (fps == 30) com.example.data.cloud.RenderFpsOption.FPS_30 else com.example.data.cloud.RenderFpsOption.FPS_60,
        )
        val durationSec = durationMs.coerceAtLeast(3000L) / 1000.0
        val srtTimeline = if (cues.isNotEmpty()) {
            cues.take(40).joinToString("\n") {
                "${it.startMs}ms–${it.endMs}ms: ${it.text.replace('\n', ' ')}"
            }
        } else "No SRT cues; animate continuously."

        val engineSpec = when (engine) {
            com.example.data.cloud.CloudRenderEngine.HTML_PLAYWRIGHT ->
                "Output ONE complete self-contained HTML5 document using inline Canvas/SVG/CSS/JS (optional GSAP/Lottie style easing) at ${target.width}x${target.height} designed for ${target.fps} FPS Playwright Chromium screenshot capture. Define window.seekToTime(timeMs, totalMs) deterministically. Keep bottom 16% calm for Bengali subtitles."
            com.example.data.cloud.CloudRenderEngine.REMOTION ->
                "Output ONE complete Remotion React/TypeScript component (export const ShrutiScene: React.FC) configured for ${target.width}x${target.height} at ${target.fps} FPS using interpolate/spring and Noto Sans Bengali font."
            com.example.data.cloud.CloudRenderEngine.MOTION_CANVAS ->
                "Output ONE complete Motion Canvas / Revideo TypeScript scene (export default makeScene2D) for ${target.width}x${target.height} at ${target.fps} FPS."
            com.example.data.cloud.CloudRenderEngine.MANIM ->
                "Output ONE complete Python Manim scene class (class ShrutiScene(Scene)) tailored for ${target.width}x${target.height} at ${target.fps} FPS with Noto Sans Bengali font."
            com.example.data.cloud.CloudRenderEngine.MOVIEPY_OPENCV ->
                "Output ONE complete Python script (MoviePy / OpenCV / Cairo / Skia / PyAV compatible) rendering a ${target.width}x${target.height} ${target.fps} FPS MP4 animation."
            com.example.data.cloud.CloudRenderEngine.FFMPEG_PIPELINE ->
                "Output ONE complete bash FFmpeg script rendering ${target.width}x${target.height} at ${target.fps} FPS H.264/AAC MP4 with Noto Sans Bengali SRT burn-in."
        }

        val systemPrompt = """
            You are a senior 2D cloud animation engineer. Output ONLY the clean source code without conversational commentary.
            $engineSpec
            Target duration: ${String.format("%.1f", durationSec)}s (${durationMs} ms).
            Background palette: ${backgroundLayer?.let { "${it.name} (${it.hexPrimary}, ${it.hexSecondary}, accent ${it.hexAccent}) — ${it.description}" } ?: "#000000 primary, #A855F7 purple & #FF8A2B orange accents"}.
            Character consistency sheet: ${activeCharacter?.let { "${it.name}: ${it.description}" } ?: "Not specified"}.
        """.trimIndent()

        val userPrompt = buildString {
            appendLine("Scene / story prompt:")
            appendLine(scenePrompt.ifBlank { "একটি সিনেমেটিক বাংলা গল্পের ৬০ FPS ২ডি অ্যানিমেশন তৈরি করো।" })
            if (activeSkill != null) {
                appendLine("\nSkill preset (${activeSkill.name}): ${activeSkill.instructions}")
            }
            appendLine("\nSRT Timeline:")
            appendLine(srtTimeline)
        }

        val (raw, label) = runTextAcrossProviders(
            preferredProvider = provider,
            preferredModel = model,
            promptText = userPrompt,
            systemPrompt = systemPrompt,
            maxTokens = 8192,
            onStatus = onStatus,
        )
        val cleaned = if (engine == com.example.data.cloud.CloudRenderEngine.HTML_PLAYWRIGHT) {
            MultiProviderAiClient.extractHtmlDocument(raw)
        } else {
            val fenced = Regex("""```[a-zA-Z0-9_-]*\s*([\s\S]*?)```""").find(raw)?.groupValues?.getOrNull(1)?.trim()
            fenced ?: raw.trim()
        }
        return cleaned to label
    }

    /**
     * Generates a scene-by-scene visual breakdown JSON array in the AI's cloud.
     */
    suspend fun generateSceneBreakdown(
        scriptOrPrompt: String,
        cues: List<SrtCue>,
        durationMs: Long,
        activeCharacter: CharacterProfile? = null,
        backgroundLayer: com.example.data.cloud.BackgroundLayerPreset? = null,
        onStatus: (String) -> Unit,
    ): Pair<List<com.example.data.cloud.CloudSceneItem>, String> {
        val totalMs = durationMs.coerceAtLeast(10_000L)
        val sourceText = scriptOrPrompt.trim().ifBlank {
            cues.joinToString("\n") { "${it.startMs}–${it.endMs}ms: ${it.text}" }
        }
        val systemPrompt = """
            Break the story into 4 to 8 crisp 2D animation scenes covering 0 to ${totalMs} ms.
            Return ONLY valid JSON array with objects having keys:
            "index" (int starting at 1), "startMs" (long), "endMs" (long), "narration" (short Bengali summary), "visualPrompt" (rich English 2D vector animation visual prompt).
            Maintain character consistency: ${activeCharacter?.let { "${it.name} — ${it.description}" } ?: "consistent main character"}.
            Background palette: ${backgroundLayer?.let { "${it.name} (${it.hexPrimary}, ${it.hexSecondary}, ${it.hexAccent})" } ?: "#000000, #A855F7, #FF8A2B"}.
        """.trimIndent()

        val (raw, label) = runTextAcrossProviders(
            preferredProvider = currentAnimationProvider(),
            preferredModel = currentAnimationModelId(),
            promptText = sourceText.take(4000),
            systemPrompt = systemPrompt,
            maxTokens = 2048,
            onStatus = onStatus,
        )
        val jsonText = raw.substringAfter('[').substringBeforeLast(']', missingDelimiterValue = "")
        val parsed = mutableListOf<com.example.data.cloud.CloudSceneItem>()
        if (jsonText.isNotBlank()) {
            try {
                val arr = JSONArray("[$jsonText]")
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    parsed.add(
                        com.example.data.cloud.CloudSceneItem(
                            index = obj.optInt("index", i + 1),
                            startMs = obj.optLong("startMs", (totalMs * i) / arr.length().coerceAtLeast(1)),
                            endMs = obj.optLong("endMs", (totalMs * (i + 1)) / arr.length().coerceAtLeast(1)),
                            narration = obj.optString("narration", ""),
                            visualPrompt = obj.optString("visualPrompt", ""),
                        )
                    )
                }
            } catch (_: Exception) {}
        }
        return parsed to label
    }

    // --- Firebase AI Logic schemas (fallback gateway when no user API key is configured) ---
    private val srtResponseSchema = Schema.obj(
        properties = mapOf(
            "cues" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(
                            description = "Subtitle start timestamp in integer milliseconds relative to THIS audio clip beginning (0 ms)"
                        ),
                        "endMs" to Schema.integer(
                            description = "Subtitle end timestamp in integer milliseconds relative to THIS audio clip beginning, strictly greater than startMs"
                        ),
                        "text" to Schema.string(
                            description = "Natural Bengali subtitle text in proper Bengali script (বাংলা)"
                        ),
                    )
                ),
                description = "Ordered list of synchronized subtitle cues covering the entire audio clip"
            )
        )
    )

    private val contentPackSchema = Schema.obj(
        properties = mapOf(
            "hooks" to Schema.array(items = Schema.string(description = "Opening 3-second Bengali hook")),
            "titles" to Schema.array(items = Schema.string(description = "High-CTR YouTube/Reels Bengali title")),
            "description" to Schema.string(description = "SEO-friendly Bengali description"),
            "hashtags" to Schema.array(items = Schema.string(description = "Hashtag without spaces")),
            "chapters" to Schema.array(items = Schema.string(description = "Timestamped YouTube chapter e.g. 00:00 ভূমিকা")),
            "thumbnailIdeas" to Schema.array(items = Schema.string(description = "Visual thumbnail concept in Bengali")),
        )
    )

    // --- REST JSON schemas ---
    private val restSrtSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject().put(
                    "cues",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("startMs", JSONObject().put("type", "INTEGER"))
                                        .put("endMs", JSONObject().put("type", "INTEGER"))
                                        .put("text", JSONObject().put("type", "STRING"))
                                )
                                .put("required", JSONArray().put("startMs").put("endMs").put("text"))
                        )
                )
            )
            .put("required", JSONArray().put("cues"))
    }

    private val restContentPackSchema: JSONObject by lazy {
        JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("hooks", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("titles", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("description", JSONObject().put("type", "STRING"))
                    .put("hashtags", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("chapters", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
                    .put("thumbnailIdeas", JSONObject().put("type", "ARRAY").put("items", JSONObject().put("type", "STRING")))
            )
            .put("required", JSONArray().put("hooks").put("titles").put("description").put("hashtags").put("chapters").put("thumbnailIdeas"))
    }

    private fun srtGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = srtResponseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun textGenerationConfig(level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primarySrtModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = srtGenerationConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackSrtModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = srtGenerationConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textGenerationConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textGenerationConfig(ThinkingLevel.MINIMAL),
        )
    }

    private val contentPackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = contentPackSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
        )
    }

    private val fallbackContentPackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = contentPackSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
        )
    }

    /**
     * Executes an AI operation across ALL enabled user Gemini API keys with automatic quota failover.
     * Falls back to built-in Firebase AI Logic if no user API keys are configured.
     */
    private suspend fun <T> runWithKeyPoolOrFirebase(
        onStatus: (String) -> Unit,
        restCall: suspend (apiKey: String) -> T,
        firebaseCall: suspend () -> T,
    ): T {
        val keys = apiKeyManager.getOrderedFailoverKeys()
        if (keys.isEmpty()) {
            ensureFirebaseReady()
            return firebaseCall()
        }

        var lastError: Exception? = null
        for ((idx, entry) in keys.withIndex()) {
            currentCoroutineContext().ensureActive()
            try {
                val result = restCall(entry.apiKey)
                apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.VERIFIED, promoteToActive = true)
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiHttpException) {
                lastError = e
                when {
                    e.isQuotaOrRateLimit -> {
                        apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.QUOTA_EXCEEDED)
                        if (idx < keys.lastIndex) {
                            onStatus("${entry.label}-এর কোটা শেষ—স্বয়ংক্রিয়ভাবে ${keys[idx + 1].label}-এ সুইচ হচ্ছে...")
                            continue
                        }
                    }
                    e.isInvalidKey -> {
                        apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.INVALID)
                        if (idx < keys.lastIndex) {
                            onStatus("${entry.label}-এর key কাজ করছে না—${keys[idx + 1].label}-এ চেষ্টা হচ্ছে...")
                            continue
                        }
                    }
                    e.isRetryableOnNextKey && idx < keys.lastIndex -> {
                        onStatus("${entry.label} ব্যস্ত—${keys[idx + 1].label}-এ সুইচ হচ্ছে...")
                        continue
                    }
                }
                throw e
            } catch (e: Exception) {
                lastError = e
                if (idx < keys.lastIndex) {
                    onStatus("${entry.label}-এ সমস্যা হয়েছে—${keys[idx + 1].label}-এ চেষ্টা হচ্ছে...")
                    continue
                }
                throw e
            }
        }

        throw lastError ?: IllegalStateException("সবগুলো API Key-এর কোটা শেষ হয়ে গেছে। সেটিংস থেকে নতুন Key যোগ করুন।")
    }

    private suspend fun <T> runGeminiWithModelFallback(
        preferredModel: String,
        onStatus: (String) -> Unit,
        call: suspend (modelName: String) -> T,
    ): T {
        val candidates = candidateModelsFor(AiProvider.GEMINI, preferredModel)
        var lastError: Exception? = null
        for ((idx, modelName) in candidates.withIndex()) {
            try {
                return call(modelName)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiHttpException) {
                lastError = e
                if (e.isModelNotFound && idx < candidates.lastIndex) {
                    onStatus("$modelName পাওয়া যায়নি—${candidates[idx + 1]}-এ চেষ্টা হচ্ছে...")
                    continue
                }
                throw e
            }
        }
        throw lastError ?: IllegalStateException("কোনো সক্রিয় Gemini মডেল পাওয়া যায়নি।")
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_CHUNK_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_CHUNK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun generateBengaliSrtFromAudio(
        context: Context,
        track: AudioTrackInfo,
        mode: AiTranscribeMode,
        onProgress: (String) -> Unit,
        onPartialCues: (List<SrtCue>) -> Unit,
    ): List<SrtCue> = withContext(Dispatchers.IO) {
        if (!apiKeyManager.hasEnabledUserKeys()) {
            ensureFirebaseReady()
        }

        onProgress("অডিওটি ছোট খণ্ডে প্রস্তুত করা হচ্ছে...")
        val chunks = AudioChunker.sliceIntoChunks(
            context = context,
            filePath = track.localPath,
            originalMime = track.mimeType,
            totalDurationMs = track.durationMs,
        )

        val accumulatedCues = mutableListOf<SrtCue>()
        for (chunk in chunks) {
            currentCoroutineContext().ensureActive()
            val label = if (chunks.size > 1) "খণ্ড ${chunk.index + 1}/${chunks.size}" else "অডিও"
            onProgress("$label বিশ্লেষণ করে বাংলা SRT তৈরি হচ্ছে...")

            val chunkCues = transcribeChunkWithAutoSplit(
                chunk = chunk,
                mode = mode,
                allowSplit = true,
                onProgress = { detail -> onProgress("$label: $detail") },
            )
            accumulatedCues.addAll(chunkCues)
            val ordered = normalizeMergedCues(accumulatedCues, track.durationMs)
            accumulatedCues.clear()
            accumulatedCues.addAll(ordered)
            onPartialCues(accumulatedCues.toList())
        }

        if (accumulatedCues.isEmpty()) {
            throw IllegalStateException("অডিওতে কোনো স্পষ্ট কথা শনাক্ত করা যায়নি।")
        }
        accumulatedCues.toList()
    }

    private suspend fun transcribeChunkWithAutoSplit(
        chunk: AudioChunk,
        mode: AiTranscribeMode,
        allowSplit: Boolean,
        onProgress: (String) -> Unit,
    ): List<SrtCue> {
        return try {
            transcribeSingleChunk(chunk, mode, onProgress)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (allowSplit) {
                val halves = AudioChunker.splitChunkInHalf(chunk)
                if (halves != null) {
                    onProgress("বড় অংশটি দুই ভাগে ভাগ করে দ্রুত তৈরি করা হচ্ছে...")
                    val first = transcribeChunkWithAutoSplit(halves.first, mode, allowSplit = false, onProgress)
                    val second = transcribeChunkWithAutoSplit(halves.second, mode, allowSplit = false, onProgress)
                    return first + second
                }
            }
            throw e
        } catch (e: CancellationException) {
            throw e
        }
    }

    private suspend fun transcribeSingleChunk(
        chunk: AudioChunk,
        mode: AiTranscribeMode,
        onProgress: (String) -> Unit,
    ): List<SrtCue> {
        val durationSec = chunk.durationMs / 1000.0
        val modeInstruction = when (mode) {
            AiTranscribeMode.BENGALI_TRANSCRIBE ->
                "Transcribe the spoken audio faithfully into natural Bengali script (বাংলা). Keep exact meaning, proper punctuation (।, ? , !), and break strictly into SHORT, punchy 1-2 line subtitles (3-7 words, max ~40 characters per cue)."
            AiTranscribeMode.TRANSLATE_TO_BENGALI ->
                "Listen to the spoken audio in any language and translate it accurately into smooth, natural Bengali subtitles (বাংলা) matching the speaker's timing. Keep EVERY cue short (1-2 lines, 3-7 words, max ~40 characters)."
            AiTranscribeMode.STORYTELLING_SUBTITLES ->
                "Transcribe or translate the audio into expressive Bengali storytelling subtitles (বাংলা). Keep each cue very crisp (1-2 short reading lines, 3-6 words, max ~38 characters) aligned to natural pauses."
        }

        val promptText = buildString {
            appendLine("You are an expert Bengali Reels/Shorts & YouTube subtitle synchronization engineer.")
            appendLine(modeInstruction)
            appendLine("This audio clip is ${String.format("%.1f", durationSec)} seconds (${chunk.durationMs} ms) long.")
            appendLine("Strict Rules:")
            appendLine("1. Output strictly valid JSON matching the schema.")
            appendLine("2. Timestamps MUST start from 0 ms relative to THIS clip beginning and never exceed ${chunk.durationMs} ms.")
            appendLine("3. Every cue must have non-overlapping, strictly increasing integer startMs and endMs (endMs > startMs + 300).")
            appendLine("4. Write all subtitle text strictly in Bengali Unicode script (বাংলা).")
            appendLine("5. NEVER combine multiple sentences or long paragraphs into one cue. Each cue MUST be short: 1.2 to 4.0 seconds long, 3 to 7 words max (under ~40 characters total, max 2 short lines).")
            appendLine("6. If the clip contains only silence or music with no speech, return an empty cues array [].")
        }

        val activeTextModel = AiProvider.migrateLegacyModelId(AiProvider.GEMINI, currentTextModelId())
        val jsonText = runWithKeyPoolOrFirebase(
            onStatus = onProgress,
            restCall = { apiKey ->
                runGeminiWithModelFallback(activeTextModel, onProgress) { model ->
                    DirectGeminiRestClient.generateJsonWithAudio(
                        apiKey = apiKey,
                        modelName = model,
                        audioBytes = chunk.bytes,
                        audioMimeType = chunk.mimeType,
                        promptText = promptText,
                        responseSchema = restSrtSchema,
                    )
                }
            },
            firebaseCall = {
                val prompt = content {
                    inlineData(chunk.bytes, chunk.mimeType)
                    text(promptText)
                }
                runWithFallback(primarySrtModel, fallbackSrtModel) { model ->
                    val buffer = StringBuilder()
                    var chunkCount = 0
                    model.generateContentStream(prompt).collect { responseChunk ->
                        val delta = responseChunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            chunkCount++
                            if (chunkCount % 3 == 0) {
                                onProgress("লাইন সাজানো হচ্ছে... (${buffer.length} অক্ষর)")
                            }
                        }
                    }
                    buffer.toString()
                }
            },
        )

        if (jsonText.isBlank()) return emptyList()
        return parseChunkCues(jsonText, chunk.startOffsetMs, chunk.durationMs)
    }

    suspend fun polishBengaliSrt(
        cues: List<SrtCue>,
        audioDurationMs: Long,
        onProgress: (String) -> Unit,
    ): List<SrtCue> {
        if (cues.isEmpty()) return emptyList()
        val batches = cues.chunked(POLISH_BATCH_SIZE)
        val merged = mutableListOf<SrtCue>()

        batches.forEachIndexed { idx, batch ->
            currentCoroutineContext().ensureActive()
            onProgress(
                if (batches.size > 1) "বানান ও সিঙ্ক পরিমার্জন (${idx + 1}/${batches.size})..."
                else "বাংলা বানান ও টাইমিং পরিমার্জন করা হচ্ছে..."
            )
            val inputJson = SrtEngine.toJson(batch)
            val prompt = """
                You are a Bengali subtitle proofreader and timing specialist.
                Polish the Bengali spelling, grammar, punctuation (use proper দাড়ি '।'), and line readability of these subtitle cues.
                Keep each cue short (1-2 lines, ideally 3-7 words); NEVER merge short cues into long paragraphs.
                Preserve the exact absolute startMs and endMs timestamps closely (only fix obvious overlaps or negative durations).
                Total audio duration ms: $audioDurationMs.
                Input cues JSON:
                $inputJson
            """.trimIndent()

            val jsonText = runWithKeyPoolOrFirebase(
                onStatus = onProgress,
                restCall = { apiKey ->
                    runGeminiWithModelFallback(currentTextModelId(), onProgress) { model ->
                        DirectGeminiRestClient.generateJsonText(
                            apiKey = apiKey,
                            modelName = model,
                            promptText = prompt,
                            responseSchema = restSrtSchema,
                        )
                    }
                },
                firebaseCall = {
                    runWithFallback(primarySrtModel, fallbackSrtModel) { model ->
                        val buffer = StringBuilder()
                        model.generateContentStream(prompt).collect { buffer.append(it.text.orEmpty()) }
                        buffer.toString()
                    }
                },
            )

            if (jsonText.isNotBlank()) {
                merged.addAll(parseChunkCues(jsonText, offsetMs = 0L, chunkDurationMs = audioDurationMs))
            } else {
                merged.addAll(batch)
            }
        }
        return normalizeMergedCues(merged, audioDurationMs)
    }

    suspend fun enhanceStoryScript(
        rawScript: String,
        style: StoryStyle,
        onChunk: (String) -> Unit,
    ): String {
        val prompt = """
            Rewrite the following text into a natural, captivating Bengali storytelling narration script (শুধু বাংলায় বর্ণনা).
            Target mood: ${style.labelBn} — ${style.directorNote}
            Rules:
            - Preserve the original meaning, facts, and characters faithfully.
            - Add natural pacing, clear Bengali punctuation (। , … ? !), and smooth transitions so it sounds wonderful when spoken aloud.
            - Output ONLY the final narration script text without any headings, notes, or markdown.

            Text:
            $rawScript
        """.trimIndent()

        val result = runWithKeyPoolOrFirebase(
            onStatus = { onChunk(it) },
            restCall = { apiKey ->
                runGeminiWithModelFallback(currentTextModelId(), onChunk) { model ->
                    DirectGeminiRestClient.generatePlainText(
                        apiKey = apiKey,
                        modelName = model,
                        promptText = prompt,
                    ).trim()
                }
            },
            firebaseCall = {
                runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            onChunk(buffer.toString())
                        }
                    }
                    buffer.toString().trim()
                }
            },
        )

        if (result.isBlank()) {
            throw IllegalStateException("গল্পের স্ক্রিপ্ট তৈরি করা যায়নি।")
        }
        return result
    }

    /**
     * Synthesizes a single-voice emotional storytelling MP3 + exact synced SRT.
     */
    suspend fun generateEmotionalStoryWithSyncSrt(
        scriptText: String,
        voice: VoicePersona,
        style: StoryStyle,
        intensity: EmotionIntensity,
        onProgress: (String) -> Unit,
    ): MergedVoiceResult {
        val chunks = StoryScriptSegmenter.splitIntoChunks(scriptText, maxCharsPerChunk = 900)
        if (chunks.isEmpty()) {
            throw IllegalStateException("ভয়েস তৈরির জন্য আগে গল্প বা টেক্সট লিখুন।")
        }
        val pcmSegments = mutableListOf<PcmVoiceSegment>()

        chunks.forEachIndexed { idx, chunkText ->
            currentCoroutineContext().ensureActive()
            val label = if (chunks.size > 1) {
                "অংশ ${idx + 1}/${chunks.size}: ${voice.nameBn} কণ্ঠে ভয়েস তৈরি হচ্ছে..."
            } else {
                "${voice.nameBn} কণ্ঠে ইমোশনাল ভয়েস তৈরি হচ্ছে..."
            }
            onProgress(label)

            val styleDirection = buildTtsStyleMetadata(style, intensity)
            val (pcmBytes, sampleRate) = synthesizeChunkAudio(
                voiceId = voice.id,
                transcriptText = chunkText.trim(),
                styleDirection = styleDirection,
                onStatus = onProgress,
            )
            pcmSegments.add(PcmVoiceSegment(text = chunkText, pcmBytes = pcmBytes, sampleRate = sampleRate))
        }

        onProgress("MP3 অডিও এবং সিঙ্ক করা SRT তৈরি হচ্ছে...")
        return Mp3Converter.mergeSegmentsWithExactSrt(pcmSegments, pauseBetweenMs = 300L)
    }

    /**
     * Multi-character Audio Drama mode: synthesizes each character's dialogue line in their assigned
     * voice persona and stitches everything into ONE MP3 + exact speaker-tagged synced SRT!
     */
    suspend fun generateAudioDramaWithSyncSrt(
        scriptText: String,
        speakerVoices: Map<String, VoicePersona>,
        fallbackVoice: VoicePersona,
        style: StoryStyle,
        intensity: EmotionIntensity,
        onProgress: (String) -> Unit,
    ): MergedVoiceResult {
        val lines = AudioDramaParser.parseScript(scriptText)
        if (lines.isEmpty()) {
            throw IllegalStateException("ডায়ালগ স্ক্রিপ্ট লিখুন (যেমন: রফিক: কে ওখানে?)")
        }

        val pcmSegments = mutableListOf<PcmVoiceSegment>()
        lines.forEachIndexed { idx, line ->
            currentCoroutineContext().ensureActive()
            val persona = speakerVoices[line.speaker] ?: fallbackVoice
            onProgress("সংলাপ ${idx + 1}/${lines.size} (${line.speaker} • ${persona.nameBn}) তৈরি হচ্ছে...")

            val styleDirection = buildTtsStyleMetadata(style, intensity)
            val (pcmBytes, sampleRate) = synthesizeChunkAudio(
                voiceId = persona.id,
                transcriptText = line.text.trim(),
                styleDirection = styleDirection,
                onStatus = onProgress,
            )
            pcmSegments.add(
                PcmVoiceSegment(
                    text = "${line.speaker}: ${line.text}",
                    pcmBytes = pcmBytes,
                    sampleRate = sampleRate,
                )
            )
        }

        onProgress("নাটকীয় MP3 এবং সিঙ্ক করা SRT জুড়ে দেওয়া হচ্ছে...")
        return Mp3Converter.mergeSegmentsWithExactSrt(pcmSegments, pauseBetweenMs = 260L)
    }

    private fun buildTtsStyleMetadata(style: StoryStyle, intensity: EmotionIntensity): String {
        val styleCue = when (style) {
            StoryStyle.WARM_STORY -> "warm, expressive Bengali storytelling"
            StoryStyle.EMOTIONAL -> "deeply emotional, heartfelt, tender"
            StoryStyle.DRAMATIC -> "dramatic, suspenseful, cinematic"
            StoryStyle.ROMANTIC -> "soft, tender, intimate, gentle"
            StoryStyle.INSPIRING -> "uplifting, confident, warm"
            StoryStyle.DOCUMENTARY -> "calm, composed, steady narration"
            StoryStyle.POETIC -> "soft, melodic, poetic recitation"
            StoryStyle.JOYFUL -> "bright, warm, smiling, lively"
        }
        val pacingCue = when (intensity) {
            EmotionIntensity.SOFT -> "slow, gentle pacing"
            EmotionIntensity.NATURAL -> "natural balanced pacing"
            EmotionIntensity.HIGH -> "highly expressive, rich emotional dynamics"
        }
        return "$styleCue, $pacingCue"
    }

    @OptIn(PublicPreviewAPI::class)
    private suspend fun synthesizeChunkAudio(
        voiceId: String,
        transcriptText: String,
        styleDirection: String,
        onStatus: (String) -> Unit,
    ): Pair<ByteArray, Int> {
        return runWithKeyPoolOrFirebase(
            onStatus = onStatus,
            restCall = { apiKey ->
                // Strictly use the selected Gemini 3.8 TTS model — NO fallback to older 2.5 TTS!
                // If quota runs out on this account, runWithKeyPoolOrFirebase switches to the next user API key.
                val ttsModel = currentTtsModelId()
                onStatus("ভয়েস মডেল: $ttsModel")
                val finalAudio = DirectGeminiRestClient.generateSpeechAudio(
                    apiKey = apiKey,
                    modelName = ttsModel,
                    voiceName = voiceId,
                    promptText = transcriptText,
                    styleDirection = styleDirection,
                    useVoiceField = true,
                )
                Mp3Converter.extractPcm16(finalAudio.audioBytes, finalAudio.mimeType)
            },
            firebaseCall = {
                val ttsConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(voice = Voice(voiceId))
                }
                val ttsModel = Firebase.ai.generativeModel(
                    modelName = "gemini-3.1-flash-tts-preview",
                    generationConfig = ttsConfig,
                )
                val audioPart = withTimeout(TTS_TIMEOUT_MS) {
                    val response = ttsModel.generateContent(transcriptText)
                    response.candidates
                        .asSequence()
                        .flatMap { it.content.parts.asSequence() }
                        .filterIsInstance<InlineDataPart>()
                        .firstOrNull {
                            it.mimeType.startsWith("audio/", ignoreCase = true) || it.inlineData.isNotEmpty()
                        }
                }
                if (audioPart == null || audioPart.inlineData.isEmpty()) {
                    throw IllegalStateException("ভয়েস অডিও জেনারেট হয়নি। আবার চেষ্টা করুন।")
                }
                Mp3Converter.extractPcm16(audioPart.inlineData, audioPart.mimeType)
            },
        )
    }

    /**
     * Generates a complete YouTube / Reels SEO Content Pack (hooks, titles, description,
     * hashtags, timestamped chapters, and thumbnail ideas) strictly in Bengali.
     */
    suspend fun generateCreatorContentPack(
        titleHint: String,
        cues: List<SrtCue>,
        fallbackScript: String,
        onProgress: (String) -> Unit,
    ): CreatorContentPack {
        val transcript = if (cues.isNotEmpty()) {
            cues.take(120).joinToString("\n") { "[${SrtEngine.formatClockShort(it.startMs)}] ${it.text.replace('\n', ' ')}" }
        } else {
            fallbackScript.take(4500)
        }
        if (transcript.isBlank()) {
            throw IllegalStateException("কন্টেন্ট প্যাক তৈরির জন্য আগে SRT বা গল্পের স্ক্রিপ্ট দিন।")
        }
        onProgress("YouTube/Reels হুক, টাইটেল, SEO ও চ্যাপ্টার তৈরি হচ্ছে...")

        val prompt = """
            You are a top Bengali YouTube & Reels/Shorts growth strategist.
            Based on the title hint and timestamped Bengali script below, generate a complete, high-retention Bengali creator content pack.
            Rules:
            - Output strictly valid JSON matching the schema.
            - All hooks, titles, description, chapters, and thumbnailIdeas MUST be in natural, engaging Bengali (বাংলা).
            - Provide 3 punchy opening hooks (first 3 seconds), 5 clickable titles, 1 SEO description (3-5 lines), 8 relevant hashtags (Bengali/English mix ok), 4-6 YouTube chapters formatted like "00:00 ভূমিকা" using real timestamps from the transcript, and 3 visual thumbnail ideas.
            Title hint: $titleHint
            Transcript:
            $transcript
        """.trimIndent()

        val jsonText = runWithKeyPoolOrFirebase(
            onStatus = onProgress,
            restCall = { apiKey ->
                runGeminiWithModelFallback(currentTextModelId(), onProgress) { model ->
                    DirectGeminiRestClient.generateJsonText(
                        apiKey = apiKey,
                        modelName = model,
                        promptText = prompt,
                        responseSchema = restContentPackSchema,
                    )
                }
            },
            firebaseCall = {
                runWithFallback(contentPackModel, fallbackContentPackModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { buffer.append(it.text.orEmpty()) }
                    buffer.toString()
                }
            },
        )

        val root = JSONObject(jsonText)
        fun readList(key: String): List<String> {
            val arr = root.optJSONArray(key) ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
        }

        val chapters = readList("chapters").ifEmpty { SrtEngine.generateBasicChapters(cues) }
        return CreatorContentPack(
            hooks = readList("hooks"),
            titles = readList("titles"),
            description = root.optString("description", "").trim(),
            hashtags = readList("hashtags"),
            chapters = chapters,
            thumbnailIdeas = readList("thumbnailIdeas"),
        )
    }

    private fun parseChunkCues(
        jsonText: String,
        offsetMs: Long,
        chunkDurationMs: Long,
    ): List<SrtCue> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("cues") ?: return emptyList()
        val rawCues = mutableListOf<SrtCue>()
        var prevRelEnd = 0L

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val text = obj.optString("text", "").trim()
            if (text.isEmpty()) continue

            var relStart = obj.optLong("startMs", prevRelEnd).coerceAtLeast(0L)
            var relEnd = obj.optLong("endMs", relStart + 2000L).coerceAtLeast(relStart + 300L)
            if (relStart < prevRelEnd) relStart = prevRelEnd
            if (relEnd <= relStart + 200L) relEnd = relStart + 1500L
            if (chunkDurationMs > 0L) {
                relStart = relStart.coerceAtMost((chunkDurationMs - 250L).coerceAtLeast(0L))
                relEnd = relEnd.coerceIn(relStart + 250L, chunkDurationMs)
            }
            prevRelEnd = relEnd

            rawCues.add(
                SrtCue(
                    id = SrtEngine.nextId(),
                    index = rawCues.size + 1,
                    startMs = offsetMs + relStart,
                    endMs = offsetMs + relEnd,
                    text = text,
                )
            )
        }
        // Safety cap: even if the AI ignores prompt instructions and returns a long paragraph,
        // automatically split it into crisp 1-2 line Reels/Shorts captions with proportional sync.
        return SrtEngine.splitToNaturalShortCues(
            cues = rawCues,
            maxWords = 6,
            maxChars = 42,
            maxDurationMs = 4_500L,
            wrapAtChars = 24,
        )
    }

    private fun normalizeMergedCues(cues: List<SrtCue>, maxDurationMs: Long): List<SrtCue> {
        if (cues.isEmpty()) return emptyList()
        val sorted = cues.sortedBy { it.startMs }
        val normalized = mutableListOf<SrtCue>()
        var prevEnd = 0L
        for (cue in sorted) {
            var startMs = cue.startMs.coerceAtLeast(prevEnd)
            var endMs = cue.endMs.coerceAtLeast(startMs + 250L)
            if (maxDurationMs > 0L) {
                startMs = startMs.coerceAtMost((maxDurationMs - 250L).coerceAtLeast(0L))
                endMs = endMs.coerceIn(startMs + 250L, maxDurationMs)
            }
            prevEnd = endMs
            normalized.add(cue.copy(startMs = startMs, endMs = endMs))
        }
        return SrtEngine.renumber(normalized)
    }

    /**
     * Multi-turn Bengali Creator Studio Chat assistant with reusable Skill instructions,
     * Character profile demos, default language, and multimodal file/image attachments.
     * Returns Pair(replyText, actualModelUsed).
     */
    suspend fun chatWithCreatorAssistant(
        history: List<StudioChatMessage>,
        userMessage: String,
        currentSrtContext: String,
        attachments: List<ChatAttachment> = emptyList(),
        activeSkill: VideoSkillPreset? = null,
        activeCharacter: CharacterProfile? = null,
        providerOverride: AiProvider? = null,
        modelOverride: String? = null,
        onStatus: (String) -> Unit,
    ): Pair<String, String> {
        val selectedProvider = providerOverride ?: currentTextProvider()
        val modelUsed = modelOverride?.takeIf { it.isNotBlank() } ?: currentTextModelId()
        val lang = currentLanguage()
        val recentTurns = history.takeLast(8).joinToString("\n") { msg ->
            if (msg.isUser) "User: ${msg.text}" else "Assistant: ${msg.text}"
        }
        val srtNote = if (currentSrtContext.isNotBlank()) {
            "\nCurrent project subtitle/script excerpt:\n${currentSrtContext.take(1600)}\n"
        } else ""

        val textFileBlocks = attachments.filter { it.isTextFile && it.textContent.isNotBlank() }
            .joinToString("\n\n") { file ->
                "[Attached file: ${file.displayName}]\n${file.textContent.take(6000)}"
            }
        val binaryParts = attachments.filter { !it.isTextFile && it.binaryBytes.isNotEmpty() }
            .map { it.mimeType to it.binaryBytes }

        val fullPrompt = buildString {
            appendLine("You are Shruti Studio's expert storytelling & video creation director.")
            appendLine("Default output language: $lang. Reply warmly and concisely in $lang unless the user asks otherwise.")
            appendLine("When writing a story or narration script, output clean spoken text ready to send directly to Gemini 3.8 TTS voiceover (use natural punctuation । , … ? ! and optional tags like <short pause>, <sigh>, <laugh>). For dialogue scripts, format lines as 'চরিত্র: সংলাপ'.")
            if (activeSkill != null) {
                appendLine("\n[ACTIVE VIDEO/STORY SKILL — ${activeSkill.name}]")
                appendLine(activeSkill.instructions)
                appendLine("Follow this skill blueprint strictly for structure, pacing, tone, and formatting.")
            }
            if (activeCharacter != null) {
                appendLine("\n[ACTIVE CHARACTER DEMO — ${activeCharacter.name} (Voice: ${activeCharacter.defaultVoiceId})]")
                appendLine(activeCharacter.description)
                appendLine("Keep this character's personality, speech style, and perspective consistent.")
            }
            if (textFileBlocks.isNotBlank()) {
                appendLine("\n[REFERENCE / DEMO FILES ATTACHED BY USER]")
                appendLine(textFileBlocks)
            }
            if (binaryParts.isNotEmpty()) {
                appendLine("\n[${binaryParts.size} visual/audio demo attachment(s) provided—analyze them carefully as reference for character, mood, or video script.]")
            }
            if (srtNote.isNotBlank()) appendLine(srtNote)
            if (recentTurns.isNotBlank()) {
                appendLine("Recent conversation:")
                appendLine(recentTurns)
            }
            appendLine("User: $userMessage")
            appendLine("Assistant:")
        }

        // Non-Gemini providers (Groq, OpenRouter, Claude) run directly via MultiProviderAiClient
        if (selectedProvider != AiProvider.GEMINI && binaryParts.isEmpty()) {
            val (textReply, effectiveLabel) = runTextAcrossProviders(
                preferredProvider = selectedProvider,
                preferredModel = modelUsed,
                promptText = fullPrompt,
                systemPrompt = "You are Shruti Studio's expert storytelling & 2D animation director. Always reply in $lang.",
                maxTokens = 4096,
                onStatus = onStatus,
            )
            if (textReply.isBlank()) {
                throw IllegalStateException("AI থেকে কোনো উত্তর পাওয়া যায়নি। আবার চেষ্টা করুন।")
            }
            return textReply to effectiveLabel
        }

        val geminiModel = AiProvider.migrateLegacyModelId(
            AiProvider.GEMINI,
            if (selectedProvider == AiProvider.GEMINI) modelUsed else AiProvider.GEMINI.defaultModelId
        )
        val reply = runWithKeyPoolOrFirebase(
            onStatus = onStatus,
            restCall = { apiKey ->
                runGeminiWithModelFallback(geminiModel, onStatus) { model ->
                    onStatus("মডেল চলছে: Gemini • $model")
                    if (binaryParts.isNotEmpty()) {
                        DirectGeminiRestClient.generateMultimodalText(
                            apiKey = apiKey,
                            modelName = model,
                            promptText = fullPrompt,
                            binaryParts = binaryParts,
                        ).trim()
                    } else {
                        DirectGeminiRestClient.generatePlainText(
                            apiKey = apiKey,
                            modelName = model,
                            promptText = fullPrompt,
                        ).trim()
                    }
                }
            },
            firebaseCall = {
                val multimodalPrompt = if (binaryParts.isNotEmpty()) {
                    content {
                        binaryParts.forEach { (mime, bytes) -> inlineData(bytes, mime) }
                        text(fullPrompt)
                    }
                } else {
                    content { text(fullPrompt) }
                }
                runWithFallback(primaryTextModel, fallbackTextModel) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(multimodalPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            onStatus("উত্তর লেখা হচ্ছে...")
                        }
                    }
                    buffer.toString().trim()
                }
            },
        )
        if (reply.isBlank()) {
            throw IllegalStateException("AI থেকে কোনো উত্তর পাওয়া যায়নি। আবার চেষ্টা করুন।")
        }
        val effectiveLabel = if (apiKeyManager.hasEnabledUserKeys(AiProvider.GEMINI)) {
            "Gemini • $geminiModel"
        } else {
            "gemini-4-hydrogen (Firebase)"
        }
        return reply to effectiveLabel
    }

    private fun ensureFirebaseReady() {
        if (!isFirebaseReady()) {
            throw IllegalStateException(
                "কোনো Gemini API Key যোগ করা নেই এবং এই APK-তে Firebase কনফিগারেশনও নেই। নিচের 'সেটিংস' ট্যাব থেকে আপনার ফ্রি Google AI Studio API Key যোগ করুন।"
            )
        }
    }
}
