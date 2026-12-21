package com.example.data.audio

import android.util.Log
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import de.sciss.jump3r.Main as LameMain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

private const val TAG = "Mp3Converter"
private const val DEFAULT_SAMPLE_RATE = 24_000
private const val PARAGRAPH_PAUSE_MS = 300L

data class PcmVoiceSegment(
    val text: String,
    val pcmBytes: ByteArray,
    val sampleRate: Int,
)

data class MergedVoiceResult(
    val combinedWavBytes: ByteArray,
    val totalDurationMs: Long,
    val syncedCues: List<SrtCue>,
)

object StoryScriptSegmenter {

    /**
     * Splits a storytelling script into expressive, natural chunks on paragraph and sentence boundaries.
     * Prevents TTS timeouts while keeping each chunk cohesive for emotional delivery.
     */
    fun splitIntoChunks(script: String, maxCharsPerChunk: Int = 360): List<String> {
        val normalized = script
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val sentences = normalized
            .split(Regex("""(?<=[।!?.…])\s+|\n+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (sentences.isEmpty()) return listOf(normalized)

        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (sentence in sentences) {
            if (sentence.length > maxCharsPerChunk) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current.clear()
                }
                // Split ultra-long single sentence by commas or word boundaries
                chunks.addAll(splitLongSentence(sentence, maxCharsPerChunk))
                continue
            }

            val separatorLen = if (current.isEmpty()) 0 else 1
            if (current.length + separatorLen + sentence.length > maxCharsPerChunk && current.isNotEmpty()) {
                chunks.add(current.toString().trim())
                current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(sentence)
        }

        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks
    }

    private fun splitLongSentence(sentence: String, maxChars: Int): List<String> {
        val words = sentence.split(Regex("""\s+"""))
        val out = mutableListOf<String>()
        val buf = StringBuilder()
        for (word in words) {
            if (buf.length + word.length + 1 > maxChars && buf.isNotEmpty()) {
                out.add(buf.toString().trim())
                buf.clear()
            }
            if (buf.isNotEmpty()) buf.append(' ')
            buf.append(word)
        }
        if (buf.isNotEmpty()) out.add(buf.toString().trim())
        return out
    }
}

object Mp3Converter {

    /**
     * Extracts raw PCM16 mono payload and sample rate from either a WAV buffer or raw audio/L16 bytes.
     */
    fun extractPcm16(rawBytes: ByteArray, mimeType: String?): Pair<ByteArray, Int> {
        val isWav = rawBytes.size >= 44 && String(rawBytes, 0, 4, Charsets.US_ASCII) == "RIFF"
        if (isWav) {
            val sampleRate = readIntLE(rawBytes, 24).takeIf { it in 8000..96000 } ?: DEFAULT_SAMPLE_RATE
            val dataOffset = findWavDataOffset(rawBytes) ?: 44
            return rawBytes.copyOfRange(dataOffset, rawBytes.size) to sampleRate
        }
        val parsedRate = Regex("""rate=(\d+)""", RegexOption.IGNORE_CASE)
            .find(mimeType.orEmpty())
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: DEFAULT_SAMPLE_RATE
        return rawBytes to parsedRate
    }

    /**
     * Merges synthesized PCM segments with natural breathing pauses and produces exact audio-synced SRT cues.
     */
    fun mergeSegmentsWithExactSrt(
        segments: List<PcmVoiceSegment>,
        pauseBetweenMs: Long = PARAGRAPH_PAUSE_MS,
    ): MergedVoiceResult {
        if (segments.isEmpty()) {
            return MergedVoiceResult(ByteArray(0), 0L, emptyList())
        }
        val sampleRate = segments.first().sampleRate
        val bytesPerMs = (sampleRate * 2.0) / 1000.0
        val pauseBytesCount = (((pauseBetweenMs * bytesPerMs).toInt()) / 2) * 2
        val silenceBytes = ByteArray(max(0, pauseBytesCount))

        val combinedPcm = ByteArrayOutputStream()
        val syncedCues = mutableListOf<SrtCue>()
        var cursorMs = 0L

        segments.forEachIndexed { idx, segment ->
            // Ensure aligned even 16-bit byte length
            val alignedLen = (segment.pcmBytes.size / 2) * 2
            val segDurationMs = ((alignedLen / bytesPerMs).toLong()).coerceAtLeast(300L)

            combinedPcm.write(segment.pcmBytes, 0, alignedLen)

            // Split multi-sentence chunk into readable subtitle lines proportioned strictly within its EXACT duration
            val subLines = segment.text
                .split(Regex("""(?<=[।!?.…])\s+|\n+"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(segment.text.trim()) }

            val totalChars = subLines.sumOf { max(1, it.length) }.toDouble()
            var segCursorMs = cursorMs

            subLines.forEachIndexed { subIdx, lineText ->
                val share = (max(1, lineText.length) / totalChars) * segDurationMs
                val startMs = segCursorMs
                val endMs = if (subIdx == subLines.lastIndex) {
                    cursorMs + segDurationMs
                } else {
                    (segCursorMs + share.toLong()).coerceIn(startMs + 300L, cursorMs + segDurationMs)
                }
                segCursorMs = endMs
                syncedCues.add(
                    SrtCue(
                        id = SrtEngine.nextId(),
                        index = syncedCues.size + 1,
                        startMs = startMs,
                        endMs = endMs,
                        text = lineText,
                    )
                )
            }

            cursorMs += segDurationMs
            if (idx < segments.lastIndex && silenceBytes.isNotEmpty()) {
                combinedPcm.write(silenceBytes)
                cursorMs += pauseBetweenMs
            }
        }

        val finalWav = WavEncoder.wrapPcm16MonoToWav(combinedPcm.toByteArray(), sampleRate)
        return MergedVoiceResult(
            combinedWavBytes = finalWav,
            totalDurationMs = cursorMs,
            syncedCues = SrtEngine.renumber(syncedCues),
        )
    }

    /**
     * Encodes a standard PCM WAV file into a real, playable 128kbps mono MP3 using pure-Java LAME (jump3r).
     * Works across all Android ABIs and 16KB page-size devices without native .so binaries.
     */
    suspend fun encodeWavToMp3(
        wavFile: File,
        mp3File: File,
        bitrateKbps: Int = 128,
    ): Boolean = withContext(Dispatchers.Default) {
        try {
            val args = arrayOf(
                "-b", bitrateKbps.toString(),
                "-m", "m",
                "-q", "2",
                "--silent",
                wavFile.absolutePath,
                mp3File.absolutePath,
            )
            val exitCode = LameMain().run(args)
            val ok = exitCode == 0 && mp3File.exists() && mp3File.length() > 128L
            if (!ok) {
                Log.e(TAG, "MP3 conversion failed (code=$exitCode, size=${mp3File.length()}) for ${wavFile.name}")
            }
            ok
        } catch (t: Throwable) {
            Log.e(TAG, "jump3r MP3 encoding failed", t)
            false
        }
    }

    private fun findWavDataOffset(bytes: ByteArray): Int? {
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = readIntLE(bytes, pos + 4)
            if (id == "data") return pos + 8
            if (size < 0) return null
            pos += 8 + size
        }
        return null
    }

    private fun readIntLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
}
