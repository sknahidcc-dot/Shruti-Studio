package com.example.data.ai

import android.util.Log
import com.example.appcheck.isFirebaseReady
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
import java.io.File

private const val TAG = "StudioAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TTS_TIMEOUT_MS = 55_000L
private const val MAX_INLINE_AUDIO_BYTES = 18L * 1024L * 1024L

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
                            description = "Subtitle start timestamp in integer milliseconds from beginning of audio"
                        ),
                        "endMs" to Schema.integer(
                            description = "Subtitle end timestamp in integer milliseconds, strictly greater than startMs"
                        ),
                        "text" to Schema.string(
                            description = "Natural Bengali subtitle text in proper Bengali script (বাংলা)"
                        ),
                    )
                ),
                description = "Ordered list of synchronized subtitle cues covering the entire audio"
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
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Generates accurate, timestamped Bengali SRT subtitle cues directly from an audio file.
     */
    suspend fun generateBengaliSrtFromAudio(
        track: AudioTrackInfo,
        mode: AiTranscribeMode,
        onProgress: (String) -> Unit,
    ): List<SrtCue> = withContext(Dispatchers.IO) {
        ensureFirebaseReady()
        val file = File(track.localPath)
        if (!file.exists()) {
            throw IllegalStateException("অডিও ফাইলটি খুঁজে পাওয়া যায়নি। আবার ইমপোর্ট করুন।")
        }
        val sizeBytes = file.length()
        if (sizeBytes > MAX_INLINE_AUDIO_BYTES) {
            val mb = String.format("%.1f", sizeBytes / (1024.0 * 1024.0))
            throw IllegalStateException(
                "ফাইলের সাইজ ${mb}MB, যা AI ইনলাইন সীমা (18MB) এর বেশি। দয়া করে MP3/M4A ফরম্যাটে ছোট ক্লিপ ব্যবহার করুন।"
            )
        }

        val audioBytes = file.readBytes()
        val mime = normalizeAudioMime(track.mimeType, file.extension)
        val durationSec = if (track.durationMs > 0L) track.durationMs / 1000.0 else 0.0

        val modeInstruction = when (mode) {
            AiTranscribeMode.BENGALI_TRANSCRIBE ->
                "Transcribe the spoken audio faithfully into natural Bengali script (বাংলা). Keep exact meaning, proper punctuation (।, ? , !), and conversational phrasing."
            AiTranscribeMode.TRANSLATE_TO_BENGALI ->
                "Listen to the spoken audio in any language and translate it accurately into smooth, natural Bengali subtitles (বাংলা) matching the speaker's timing."
            AiTranscribeMode.STORYTELLING_SUBTITLES ->
                "Transcribe or translate the audio into expressive, poetic Bengali storytelling subtitles (বাংলা). Keep each line short (max 1-2 natural reading lines, roughly 5-12 words) with dramatic pause-aligned timestamps."
        }

        val prompt = content {
            inlineData(audioBytes, mime)
            text(
                buildString {
                    appendLine("You are an expert Bengali subtitle synchronization engineer.")
                    appendLine(modeInstruction)
                    if (durationSec > 0.0) {
                        appendLine("The total audio duration is approximately ${String.format("%.1f", durationSec)} seconds (${track.durationMs} ms). Never produce endMs exceeding ${track.durationMs} ms.")
                    }
                    appendLine("Rules:")
                    appendLine("1. Output strictly valid JSON matching the schema.")
                    appendLine("2. Every cue must have non-overlapping, strictly increasing integer startMs and endMs (endMs > startMs + 300).")
                    appendLine("3. Align timestamps precisely with when each spoken phrase starts and ends in the audio.")
                    appendLine("4. Write all subtitle text strictly in Bengali Unicode script (বাংলা).")
                    appendLine("5. Keep each subtitle cue readable (2 to 6 seconds each) unless speech is very fast or short.")
                }
            )
        }

        onProgress("অডিও বিশ্লেষণ করে বাংলা SRT তৈরি হচ্ছে...")

        val jsonText = runWithFallback(
            primary = primarySrtModel,
            fallback = fallbackSrtModel,
        ) { model ->
            val buffer = StringBuilder()
            var chunkCount = 0
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    chunkCount++
                    if (chunkCount % 3 == 0) {
                        onProgress("টাইমকোড ও বাংলা লাইন সাজানো হচ্ছে... (${buffer.length} অক্ষর)")
                    }
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI থেকে কোনো সাবটাইটেল পাওয়া যায়নি। আবার চেষ্টা করুন।")
        }

        parseCuesFromJson(jsonText, track.durationMs)
    }

    /**
     * Polishes Bengali spelling, punctuation, and readability while preserving cue timestamps.
     */
    suspend fun polishBengaliSrt(
        cues: List<SrtCue>,
        audioDurationMs: Long,
        onProgress: (String) -> Unit,
    ): List<SrtCue> {
        ensureFirebaseReady()
        if (cues.isEmpty()) return emptyList()
        val inputJson = SrtEngine.toJson(cues)

        val prompt = """
            You are a Bengali subtitle proofreader and timing specialist.
            Polish the Bengali spelling, grammar, punctuation (use proper দাড়ি '।'), and line readability of these subtitle cues.
            Keep the exact same meaning and keep timestamps closely aligned (fix only obvious overlaps or negative durations).
            Total audio duration ms: $audioDurationMs.
            Input cues JSON:
            $inputJson
        """.trimIndent()

        onProgress("বাংলা বানান ও টাইমিং পরিমার্জন করা হচ্ছে...")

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

        if (jsonText.isBlank()) {
            throw IllegalStateException("পরিমার্জিত SRT পাওয়া যায়নি।")
        }
        return parseCuesFromJson(jsonText, audioDurationMs)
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

    private fun parseCuesFromJson(jsonText: String, maxDurationMs: Long): List<SrtCue> {
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("cues")
        val rawCues = mutableListOf<SrtCue>()
        var prevEnd = 0L

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val text = obj.optString("text", "").trim()
            if (text.isEmpty()) continue

            var startMs = obj.optLong("startMs", prevEnd).coerceAtLeast(0L)
            var endMs = obj.optLong("endMs", startMs + 2000L).coerceAtLeast(startMs + 300L)

            if (startMs < prevEnd) {
                startMs = prevEnd
            }
            if (endMs <= startMs + 200L) {
                endMs = startMs + 1500L
            }
            if (maxDurationMs > 0L) {
                startMs = startMs.coerceAtMost((maxDurationMs - 300L).coerceAtLeast(0L))
                endMs = endMs.coerceIn(startMs + 250L, maxDurationMs)
            }
            prevEnd = endMs

            rawCues.add(
                SrtCue(
                    id = SrtEngine.nextId(),
                    index = rawCues.size + 1,
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                )
            )
        }

        if (rawCues.isEmpty()) {
            throw IllegalStateException("অডিওতে কোনো স্পষ্ট কথা শনাক্ত করা যায়নি।")
        }
        return SrtEngine.renumber(rawCues)
    }

    private fun ensureFirebaseReady() {
        if (!isFirebaseReady()) {
            throw IllegalStateException(
                "এই APK-তে Firebase কনফিগারেশন (app/google-services.json) নেই। GitHub Secrets-এ GOOGLE_SERVICES_JSON যুক্ত করে APK পুনরায় বিল্ড করুন অথবা AI Studio থেকে সরাসরি চালান।"
            )
        }
    }

    private fun normalizeAudioMime(mime: String, extension: String): String {
        val lower = mime.lowercase()
        return when {
            lower.contains("wav") || extension.equals("wav", true) -> "audio/wav"
            lower.contains("mpeg") || lower.contains("mp3") || extension.equals("mp3", true) -> "audio/mp3"
            lower.contains("m4a") || lower.contains("mp4") || extension.equals("m4a", true) -> "audio/mp4"
            lower.contains("aac") || extension.equals("aac", true) -> "audio/aac"
            lower.contains("ogg") || extension.equals("ogg", true) -> "audio/ogg"
            lower.contains("flac") || extension.equals("flac", true) -> "audio/flac"
            lower.startsWith("audio/") -> lower
            else -> "audio/mp3"
        }
    }
}
