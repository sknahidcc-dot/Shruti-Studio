package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.appcheck.isFirebaseReady
import com.example.data.audio.AudioChunk
import com.example.data.audio.AudioChunker
import com.example.data.audio.WavEncoder
import com.example.domain.model.AiTranscribeMode
import com.example.domain.model.AudioTrackInfo
import com.example.domain.model.SrtCue
import com.example.domain.model.StoryStyle
import com.example.domain.model.VoicePersona
import com.example.domain.srt.SrtEngine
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
import org.json.JSONObject

private const val TAG = "StudioAiRepository"
private const val PRIMARY_CHUNK_TIMEOUT_MS = 55_000L
private const val FALLBACK_CHUNK_TIMEOUT_MS = 65_000L
private const val TTS_TIMEOUT_MS = 90_000L
private const val POLISH_BATCH_SIZE = 25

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

class StudioAiRepository {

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

    private fun srtGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = srtResponseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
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

    private fun textGenerationConfig(level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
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
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    /**
     * Transcribes audio of ANY length (2m, 10m, 15m+) into synchronized Bengali SRT cues
     * by automatically slicing into compact 40s 16kHz mono WAV chunks and emitting live partial cues.
     */
    suspend fun generateBengaliSrtFromAudio(
        context: Context,
        track: AudioTrackInfo,
        mode: AiTranscribeMode,
        onProgress: (String) -> Unit,
        onPartialCues: (List<SrtCue>) -> Unit,
    ): List<SrtCue> = withContext(Dispatchers.IO) {
        ensureFirebaseReady()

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
            val label = if (chunks.size > 1) {
                "খণ্ড ${chunk.index + 1}/${chunks.size}"
            } else {
                "অডিও"
            }
            onProgress("$label বিশ্লেষণ করে বাংলা SRT তৈরি হচ্ছে...")

            val chunkCues = transcribeChunkWithAutoSplit(
                chunk = chunk,
                mode = mode,
                allowSplit = true,
                onProgress = { detail ->
                    onProgress("$label: $detail")
                },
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
                    Log.w(TAG, "Chunk ${chunk.index + 1} timed out; auto-splitting in half and retrying")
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
                "Transcribe the spoken audio faithfully into natural Bengali script (বাংলা). Keep exact meaning, proper punctuation (।, ? , !), and conversational phrasing."
            AiTranscribeMode.TRANSLATE_TO_BENGALI ->
                "Listen to the spoken audio in any language and translate it accurately into smooth, natural Bengali subtitles (বাংলা) matching the speaker's timing."
            AiTranscribeMode.STORYTELLING_SUBTITLES ->
                "Transcribe or translate the audio into expressive, poetic Bengali storytelling subtitles (বাংলা). Keep each line short (max 1-2 natural reading lines, roughly 5-12 words) with dramatic pause-aligned timestamps."
        }

        val prompt = content {
            inlineData(chunk.bytes, chunk.mimeType)
            text(
                buildString {
                    appendLine("You are an expert Bengali subtitle synchronization engineer.")
                    appendLine(modeInstruction)
                    appendLine("This audio clip is ${String.format("%.1f", durationSec)} seconds (${chunk.durationMs} ms) long.")
                    appendLine("Rules:")
                    appendLine("1. Output strictly valid JSON matching the schema.")
                    appendLine("2. Timestamps MUST start from 0 ms relative to THIS clip beginning and never exceed ${chunk.durationMs} ms.")
                    appendLine("3. Every cue must have non-overlapping, strictly increasing integer startMs and endMs (endMs > startMs + 300).")
                    appendLine("4. Write all subtitle text strictly in Bengali Unicode script (বাংলা).")
                    appendLine("5. Keep each subtitle cue readable (roughly 2 to 6 seconds each).")
                    appendLine("6. If the clip contains only silence or music with no speech, return an empty cues array [].")
                }
            )
        }

        val jsonText = runWithFallback(
            primary = primarySrtModel,
            fallback = fallbackSrtModel,
        ) { model ->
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

        if (jsonText.isBlank()) {
            return emptyList()
        }

        return parseChunkCues(jsonText, chunk.startOffsetMs, chunk.durationMs)
    }

    /**
     * Polishes Bengali spelling, punctuation, and readability in batches so long SRTs never time out.
     */
    suspend fun polishBengaliSrt(
        cues: List<SrtCue>,
        audioDurationMs: Long,
        onProgress: (String) -> Unit,
    ): List<SrtCue> {
        ensureFirebaseReady()
        if (cues.isEmpty()) return emptyList()

        val batches = cues.chunked(POLISH_BATCH_SIZE)
        val merged = mutableListOf<SrtCue>()

        batches.forEachIndexed { idx, batch ->
            currentCoroutineContext().ensureActive()
            onProgress(
                if (batches.size > 1) {
                    "বানান ও সিঙ্ক পরিমার্জন (${idx + 1}/${batches.size})..."
                } else {
                    "বাংলা বানান ও টাইমিং পরিমার্জন করা হচ্ছে..."
                }
            )

            val inputJson = SrtEngine.toJson(batch)
            val prompt = """
                You are a Bengali subtitle proofreader and timing specialist.
                Polish the Bengali spelling, grammar, punctuation (use proper দাড়ি '।'), and line readability of these subtitle cues.
                Preserve the exact absolute startMs and endMs timestamps closely (only fix obvious overlaps or negative durations).
                Total audio duration ms: $audioDurationMs.
                Input cues JSON:
                $inputJson
            """.trimIndent()

            val jsonText = runWithFallback(
                primary = primarySrtModel,
                fallback = fallbackSrtModel,
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isNotBlank()) {
                merged.addAll(parseChunkCues(jsonText, offsetMs = 0L, chunkDurationMs = audioDurationMs))
            } else {
                merged.addAll(batch)
            }
        }

        return normalizeMergedCues(merged, audioDurationMs)
    }

    /**
     * Enhances plain Bengali/English text into a warm, expressive storytelling narration script.
     */
    suspend fun enhanceStoryScript(
        rawScript: String,
        style: StoryStyle,
        onChunk: (String) -> Unit,
    ): String {
        ensureFirebaseReady()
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

        val result = runWithFallback(
            primary = primaryTextModel,
            fallback = fallbackTextModel,
        ) { model ->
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

        if (result.isBlank()) {
            throw IllegalStateException("গল্পের স্ক্রিপ্ট তৈরি করা যায়নি।")
        }
        return result
    }

    /**
     * Synthesizes natural storytelling voice audio bytes (WAV) using Gemini TTS via Firebase AI Logic.
     */
    @OptIn(PublicPreviewAPI::class)
    suspend fun generateStoryVoiceWav(
        scriptText: String,
        voice: VoicePersona,
        style: StoryStyle,
    ): ByteArray {
        ensureFirebaseReady()
        val ttsConfig = generationConfig {
            responseModalities = listOf(ResponseModality.AUDIO)
            speechConfig = SpeechConfig(voice = Voice(voice.id))
        }

        val ttsModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = ttsConfig,
        )

        val directedPrompt = """
            ${style.directorNote}
            Read the following script aloud naturally in Bengali (or the language of the script), without reading these instructions:

            $scriptText
        """.trimIndent()

        return withTimeout(TTS_TIMEOUT_MS) {
            val response = ttsModel.generateContent(directedPrompt)
            val audioPart = response.candidates
                .asSequence()
                .flatMap { it.content.parts.asSequence() }
                .filterIsInstance<InlineDataPart>()
                .firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) || it.inlineData.isNotEmpty() }

            if (audioPart == null || audioPart.inlineData.isEmpty()) {
                throw IllegalStateException("ভয়েস অডিও জেনারেট হয়নি। ছোট স্ক্রিপ্ট দিয়ে আবার চেষ্টা করুন।")
            }

            WavEncoder.ensureWavFormat(audioPart.inlineData, audioPart.mimeType)
        }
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

            if (relStart < prevRelEnd) {
                relStart = prevRelEnd
            }
            if (relEnd <= relStart + 200L) {
                relEnd = relStart + 1500L
            }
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
        return rawCues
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

    private fun ensureFirebaseReady() {
        if (!isFirebaseReady()) {
            throw IllegalStateException(
                "এই APK-তে Firebase কনফিগারেশন (app/google-services.json) নেই। GitHub Secrets-এ GOOGLE_SERVICES_JSON যুক্ত করে APK পুনরায় বিল্ড করুন অথবা AI Studio থেকে সরাসরি চালান।"
            )
        }
    }
}
