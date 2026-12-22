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

    private const val EDGE_FADE_MS = 14

    /**
     * Extracts clean raw PCM16 mono payload and sample rate from either a WAV container or raw audio/L16 bytes.
     * Strictly respects the WAV `data` chunk length so trailing metadata chunks (LIST/INFO/JUNK/id3)
     * are NEVER appended as audible static bursts at the end of a voice segment.
     */
    fun extractPcm16(rawBytes: ByteArray, mimeType: String?): Pair<ByteArray, Int> {
        val isWav = rawBytes.size >= 44 &&
            String(rawBytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(rawBytes, 8, 4, Charsets.US_ASCII) == "WAVE"
        if (isWav) {
            val fmt = findWavChunk(rawBytes, "fmt ")
            val sampleRate = if (fmt != null && fmt.second >= 8) {
                readIntLE(rawBytes, fmt.first + 4).takeIf { it in 8000..96000 } ?: DEFAULT_SAMPLE_RATE
            } else {
                readIntLE(rawBytes, 24).takeIf { it in 8000..96000 } ?: DEFAULT_SAMPLE_RATE
            }
            val channels = if (fmt != null && fmt.second >= 4) {
                readShortLE(rawBytes, fmt.first + 2).coerceIn(1, 8)
            } else 1
            val bitsPerSample = if (fmt != null && fmt.second >= 16) {
                readShortLE(rawBytes, fmt.first + 14)
            } else 16

            val dataChunk = findWavChunk(rawBytes, "data")
            val dataOffset = dataChunk?.first ?: 44
            val declaredSize = dataChunk?.second ?: (rawBytes.size - dataOffset)
            val safeEnd = (dataOffset + declaredSize.coerceAtLeast(0)).coerceAtMost(rawBytes.size)
            val alignedEnd = dataOffset + (((safeEnd - dataOffset).coerceAtLeast(0)) / 2) * 2
            val rawPcm = if (alignedEnd > dataOffset) {
                rawBytes.copyOfRange(dataOffset, alignedEnd)
            } else {
                ByteArray(0)
            }

            if (channels > 1 && bitsPerSample == 16) {
                return downmixPcm16ToMono(rawPcm, channels) to sampleRate
            }
            return rawPcm to sampleRate
        }

        val lowerMime = mimeType.orEmpty().lowercase()
        if (lowerMime.contains("mpeg") || lowerMime.contains("mp3") || lowerMime.contains("ogg") || lowerMime.contains("opus")) {
            throw IllegalStateException("ভয়েস মডেল থেকে অপরিচিত অডিও ফরম্যাট এসেছে ($mimeType)। আবার চেষ্টা করুন।")
        }

        val parsedRate = Regex("""rate=(\d+)""", RegexOption.IGNORE_CASE)
            .find(lowerMime)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: DEFAULT_SAMPLE_RATE
        val alignedLen = (rawBytes.size / 2) * 2
        val cleanBytes = if (alignedLen == rawBytes.size) rawBytes else rawBytes.copyOfRange(0, alignedLen)
        return cleanBytes to parsedRate
    }

    /**
     * Merges synthesized PCM segments with natural breathing pauses, smooth edge fades (eliminating
     * end-of-part clicks/static), and exact audio-synced SRT cues.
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
            val normalizedPcm = if (segment.sampleRate != sampleRate && segment.sampleRate in 8000..96000) {
                resamplePcm16Mono(segment.pcmBytes, segment.sampleRate, sampleRate)
            } else {
                val alignedLen = (segment.pcmBytes.size / 2) * 2
                segment.pcmBytes.copyOfRange(0, alignedLen)
            }

            // Apply gentle 14ms fade-in/fade-out at boundaries so transitions never pop or crackle
            applyEdgeFadeMs(normalizedPcm, sampleRate, EDGE_FADE_MS)

            val segDurationMs = ((normalizedPcm.size / bytesPerMs).toLong()).coerceAtLeast(300L)
            combinedPcm.write(normalizedPcm, 0, normalizedPcm.size)

            // Decouple audio chunk size from subtitle size: split narration into crisp 1–2 line Reels/Shorts captions
            // proportioned strictly within this chunk's EXACT PCM duration.
            val subLines = SrtEngine.splitTextIntoShortCaptions(
                text = segment.text,
                maxWords = 6,
                maxChars = 40,
                wrapAtChars = 22,
            ).ifEmpty { listOf(segment.text.trim()) }

            val totalChars = subLines.sumOf { max(1, it.replace("\n", "").length) }.toDouble()
            var segCursorMs = cursorMs
            val segEndMs = cursorMs + segDurationMs

            subLines.forEachIndexed { subIdx, lineText ->
                val weight = max(1, lineText.replace("\n", "").length)
                val share = (weight / totalChars) * segDurationMs
                val startMs = segCursorMs
                val remaining = subLines.size - 1 - subIdx
                val maxAllowedEnd = (segEndMs - remaining * 250L).coerceAtLeast(startMs + 250L)
                val endMs = if (subIdx == subLines.lastIndex) {
                    segEndMs
                } else {
                    (segCursorMs + share.toLong()).coerceIn(startMs + 250L, maxAllowedEnd)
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

    private fun applyEdgeFadeMs(pcm: ByteArray, sampleRate: Int, fadeMs: Int) {
        val totalSamples = pcm.size / 2
        if (totalSamples < 4) return
        val fadeSamples = ((sampleRate * fadeMs) / 1000).coerceIn(1, totalSamples / 2)

        for (i in 0 until fadeSamples) {
            val gain = i.toDouble() / fadeSamples.toDouble()
            // Fade-in start
            val inIdx = i * 2
            val inSample = ((pcm[inIdx].toInt() and 0xFF) or (pcm[inIdx + 1].toInt() shl 8)).toShort().toInt()
            val fadedIn = (inSample * gain).toInt().coerceIn(-32768, 32767)
            pcm[inIdx] = (fadedIn and 0xFF).toByte()
            pcm[inIdx + 1] = ((fadedIn shr 8) and 0xFF).toByte()

            // Fade-out end
            val outIdx = (totalSamples - 1 - i) * 2
            val outSample = ((pcm[outIdx].toInt() and 0xFF) or (pcm[outIdx + 1].toInt() shl 8)).toShort().toInt()
            val fadedOut = (outSample * gain).toInt().coerceIn(-32768, 32767)
            pcm[outIdx] = (fadedOut and 0xFF).toByte()
            pcm[outIdx + 1] = ((fadedOut shr 8) and 0xFF).toByte()
        }
    }

    private fun downmixPcm16ToMono(src: ByteArray, channels: Int): ByteArray {
        val frameBytes = channels * 2
        val frames = src.size / frameBytes
        val out = ByteArray(frames * 2)
        for (f in 0 until frames) {
            var sum = 0
            val base = f * frameBytes
            for (c in 0 until channels) {
                val idx = base + c * 2
                sum += ((src[idx].toInt() and 0xFF) or (src[idx + 1].toInt() shl 8)).toShort().toInt()
            }
            val mono = (sum / channels).coerceIn(-32768, 32767)
            out[f * 2] = (mono and 0xFF).toByte()
            out[f * 2 + 1] = ((mono shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun resamplePcm16Mono(src: ByteArray, srcRate: Int, dstRate: Int): ByteArray {
        val srcSamples = src.size / 2
        if (srcSamples <= 1 || srcRate == dstRate) return src
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val dstSamples = (srcSamples / ratio).toInt().coerceAtLeast(1)
        val out = ByteArray(dstSamples * 2)
        for (i in 0 until dstSamples) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, srcSamples - 1)
            val i1 = (i0 + 1).coerceAtMost(srcSamples - 1)
            val frac = pos - i0
            val s0 = ((src[i0 * 2].toInt() and 0xFF) or (src[i0 * 2 + 1].toInt() shl 8)).toShort().toDouble()
            val s1 = ((src[i1 * 2].toInt() and 0xFF) or (src[i1 * 2 + 1].toInt() shl 8)).toShort().toDouble()
            val interpolated = (s0 + (s1 - s0) * frac).toInt().coerceIn(-32768, 32767)
            out[i * 2] = (interpolated and 0xFF).toByte()
            out[i * 2 + 1] = ((interpolated shr 8) and 0xFF).toByte()
        }
        return out
    }

    /**
     * Returns Pair(payloadOffset, chunkSizeBytes) for a named RIFF/WAVE subchunk.
     * Respects RIFF word-alignment padding (odd chunk sizes have 1 pad byte).
     */
    private fun findWavChunk(bytes: ByteArray, targetId: String): Pair<Int, Int>? {
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = readIntLE(bytes, pos + 4)
            if (size < 0) return null
            if (id == targetId) return (pos + 8) to size
            pos += 8 + size + (size and 1)
        }
        return null
    }

    private fun readIntLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun readShortLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
}
