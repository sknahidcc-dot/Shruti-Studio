package com.example.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

private const val TAG = "AudioChunker"
private const val TARGET_SAMPLE_RATE = 16_000
private const val DEFAULT_CHUNK_MS = 40_000L
private const val DIRECT_SEND_MAX_DURATION_MS = 45_000L
private const val DIRECT_SEND_MAX_BYTES = 3_500_000L

data class AudioChunk(
    val index: Int,
    val totalChunks: Int,
    val startOffsetMs: Long,
    val durationMs: Long,
    val bytes: ByteArray,
    val mimeType: String,
)

object AudioChunker {

    /**
     * Splits an audio file of any length into compact, speech-optimized WAV chunks (~1.28 MB per 40s)
     * so even 10-15+ minute audio files transcribe reliably without timeouts or payload limits.
     */
    suspend fun sliceIntoChunks(
        context: Context,
        filePath: String,
        originalMime: String,
        totalDurationMs: Long,
        chunkDurationMs: Long = DEFAULT_CHUNK_MS,
    ): List<AudioChunk> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) {
            throw IllegalStateException("অডিও ফাইলটি খুঁজে পাওয়া যায়নি। আবার ইমপোর্ট করুন।")
        }

        val resolvedDurationMs = if (totalDurationMs > 0L) {
            totalDurationMs
        } else {
            FileStorageHelper.readDurationMs(filePath)
        }

        // Fast path for short, lightweight files
        if (resolvedDurationMs in 1..DIRECT_SEND_MAX_DURATION_MS && file.length() <= DIRECT_SEND_MAX_BYTES) {
            return@withContext listOf(
                AudioChunk(
                    index = 0,
                    totalChunks = 1,
                    startOffsetMs = 0L,
                    durationMs = resolvedDurationMs,
                    bytes = file.readBytes(),
                    mimeType = normalizeMime(originalMime, file.extension),
                )
            )
        }

        // Build chunk time windows
        val safeTotalMs = if (resolvedDurationMs > 0L) resolvedDurationMs else chunkDurationMs
        val ranges = mutableListOf<Pair<Long, Long>>()
        var cursor = 0L
        while (cursor < safeTotalMs) {
            val end = min(safeTotalMs, cursor + chunkDurationMs)
            if (end - cursor >= 400L || ranges.isEmpty()) {
                ranges.add(cursor to end)
            } else {
                // Merge tiny trailing sliver into previous chunk
                val prev = ranges.removeAt(ranges.lastIndex)
                ranges.add(prev.first to end)
            }
            cursor = end
        }

        // Try fast direct PCM WAV slicing first for .wav files
        if (file.extension.equals("wav", ignoreCase = true)) {
            val wavChunks = trySliceWavTo16kMono(file, ranges)
            if (wavChunks.isNotEmpty()) return@withContext wavChunks
        }

        // General path: decode any audio format (MP3/M4A/AAC/OGG/FLAC) into 16kHz mono WAV chunks
        val decodedChunks = decodeRangesTo16kMonoWav(file, ranges)
        if (decodedChunks.isNotEmpty()) return@withContext decodedChunks

        // Fallback: if codec couldn't decode container and file fits inline limit, send as single chunk
        if (file.length() <= 18L * 1024L * 1024L) {
            Log.w(TAG, "Chunk decoding fell back to direct single upload for ${file.name}")
            return@withContext listOf(
                AudioChunk(
                    index = 0,
                    totalChunks = 1,
                    startOffsetMs = 0L,
                    durationMs = safeTotalMs,
                    bytes = file.readBytes(),
                    mimeType = normalizeMime(originalMime, file.extension),
                )
            )
        }

        throw IllegalStateException("এই বড় অডিও ফরম্যাটটি ভাগ করা যায়নি। দয়া করে MP3 বা WAV ফরম্যাটে চেষ্টা করুন।")
    }

    /**
     * Subdivides a single WAV/16k chunk in half for automatic retry if a dense segment timed out.
     */
    fun splitChunkInHalf(chunk: AudioChunk): Pair<AudioChunk, AudioChunk>? {
        if (!chunk.mimeType.contains("wav", ignoreCase = true)) return null
        if (chunk.durationMs < 10_000L) return null
        val bytes = chunk.bytes
        if (bytes.size <= 44) return null
        val dataOffset = findWavDataOffset(bytes) ?: 44
        val pcmLen = bytes.size - dataOffset
        // Align midpoint to 2-byte PCM16 sample boundary
        val halfPcmLen = (pcmLen / 4) * 2
        if (halfPcmLen <= 1600) return null

        val sampleRate = readWavSampleRate(bytes) ?: TARGET_SAMPLE_RATE
        val channels = readWavChannels(bytes) ?: 1
        val bitsPerSample = readWavBitsPerSample(bytes) ?: 16
        val bytesPerFrame = max(2, channels * (bitsPerSample / 8))
        val alignedHalf = (halfPcmLen / bytesPerFrame) * bytesPerFrame

        val firstPcm = bytes.copyOfRange(dataOffset, dataOffset + alignedHalf)
        val secondPcm = bytes.copyOfRange(dataOffset + alignedHalf, bytes.size)
        val firstDurMs = (chunk.durationMs * alignedHalf) / pcmLen.coerceAtLeast(1)
        val secondDurMs = (chunk.durationMs - firstDurMs).coerceAtLeast(1L)

        val firstWav = wrapWav(firstPcm, sampleRate, channels, bitsPerSample)
        val secondWav = wrapWav(secondPcm, sampleRate, channels, bitsPerSample)

        return AudioChunk(
            index = chunk.index,
            totalChunks = chunk.totalChunks,
            startOffsetMs = chunk.startOffsetMs,
            durationMs = firstDurMs,
            bytes = firstWav,
            mimeType = "audio/wav",
        ) to AudioChunk(
            index = chunk.index,
            totalChunks = chunk.totalChunks,
            startOffsetMs = chunk.startOffsetMs + firstDurMs,
            durationMs = secondDurMs,
            bytes = secondWav,
            mimeType = "audio/wav",
        )
    }

    private fun trySliceWavTo16kMono(file: File, ranges: List<Pair<Long, Long>>): List<AudioChunk> {
        return try {
            val bytes = file.readBytes()
            if (bytes.size <= 44 || String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") {
                return emptyList()
            }
            val dataOffset = findWavDataOffset(bytes) ?: return emptyList()
            val sampleRate = readWavSampleRate(bytes) ?: return emptyList()
            val channels = readWavChannels(bytes) ?: 1
            val bitsPerSample = readWavBitsPerSample(bytes) ?: 16
            if (bitsPerSample != 16) return emptyList()

            val totalPcmBytes = bytes.size - dataOffset
            val bytesPerSampleFrame = channels * 2
            val totalFrames = totalPcmBytes / bytesPerSampleFrame
            if (totalFrames <= 0) return emptyList()

            ranges.mapIndexed { idx, (startMs, endMs) ->
                val startFrame = ((startMs / 1000.0) * sampleRate).toInt().coerceIn(0, totalFrames - 1)
                val endFrame = ((endMs / 1000.0) * sampleRate).toInt().coerceIn(startFrame + 1, totalFrames)
                val mono16k = resamplePcm16FromByteArray(
                    src = bytes,
                    dataOffset = dataOffset,
                    startFrame = startFrame,
                    endFrame = endFrame,
                    srcRate = sampleRate,
                    channels = channels,
                )
                AudioChunk(
                    index = idx,
                    totalChunks = ranges.size,
                    startOffsetMs = startMs,
                    durationMs = (endMs - startMs).coerceAtLeast(1L),
                    bytes = WavEncoder.wrapPcm16MonoToWav(mono16k, TARGET_SAMPLE_RATE),
                    mimeType = "audio/wav",
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct WAV slicing failed, falling back to MediaCodec", e)
            emptyList()
        }
    }

    private fun decodeRangesTo16kMonoWav(
        file: File,
        ranges: List<Pair<Long, Long>>,
    ): List<AudioChunk> {
        val results = mutableListOf<AudioChunk>()
        for ((idx, range) in ranges.withIndex()) {
            val (startMs, endMs) = range
            val pcmBytes = decodeSingleWindowTo16kMonoPcm(file, startMs * 1000L, endMs * 1000L)
            if (pcmBytes.isEmpty()) {
                Log.w(TAG, "Decoded empty PCM for chunk $idx ($startMs..$endMs)")
                return emptyList()
            }
            results.add(
                AudioChunk(
                    index = idx,
                    totalChunks = ranges.size,
                    startOffsetMs = startMs,
                    durationMs = (endMs - startMs).coerceAtLeast(1L),
                    bytes = WavEncoder.wrapPcm16MonoToWav(pcmBytes, TARGET_SAMPLE_RATE),
                    mimeType = "audio/wav",
                )
            )
        }
        return results
    }

    private fun decodeSingleWindowTo16kMonoPcm(
        file: File,
        startUs: Long,
        endUs: Long,
    ): ByteArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val tf = extractor.getTrackFormat(i)
                if (tf.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    trackIndex = i
                    format = tf
                    break
                }
            }
            if (trackIndex == -1 || format == null) return ByteArray(0)

            extractor.selectTrack(trackIndex)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44_100
            }
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val outStream = ByteArrayOutputStream(TARGET_SAMPLE_RATE * 2 * 45)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var resamplePhase = 0.0

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx) ?: continue
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTimeUs = extractor.sampleTime
                        if (sampleSize < 0 || sampleTimeUs > endUs + 500_000L) {
                            codec.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTimeUs, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        val ptsUs = bufferInfo.presentationTimeUs
                        if (outBuf != null && bufferInfo.size > 0 && ptsUs in startUs..endUs) {
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            val safeChannels = channels.coerceAtLeast(1)
                            val frameCount = totalShorts / safeChannels
                            val step = sampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()

                            while (resamplePhase < frameCount) {
                                val frameIdx = resamplePhase.toInt()
                                var sum = 0
                                val base = frameIdx * safeChannels
                                for (c in 0 until safeChannels) {
                                    sum += shortBuf.get(base + c).toInt()
                                }
                                val monoSample = (sum / safeChannels).coerceIn(-32768, 32767)
                                outStream.write(monoSample and 0xFF)
                                outStream.write((monoSample shr 8) and 0xFF)
                                resamplePhase += step
                            }
                            resamplePhase -= frameCount
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || ptsUs > endUs) {
                            outputDone = true
                        }
                    }
                }
            }
            outStream.toByteArray()
        } catch (e: Exception) {
            Log.e(TAG, "MediaCodec chunk decode failed ($startUs..$endUs)", e)
            ByteArray(0)
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun resamplePcm16FromByteArray(
        src: ByteArray,
        dataOffset: Int,
        startFrame: Int,
        endFrame: Int,
        srcRate: Int,
        channels: Int,
    ): ByteArray {
        val safeChannels = channels.coerceAtLeast(1)
        val frameCount = (endFrame - startFrame).coerceAtLeast(0)
        val step = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val estBytes = ((frameCount / step) * 2).toInt().coerceAtLeast(2)
        val out = ByteArrayOutputStream(estBytes)
        var phase = 0.0

        while (phase < frameCount) {
            val frame = startFrame + phase.toInt()
            var sum = 0
            val baseOffset = dataOffset + frame * safeChannels * 2
            for (c in 0 until safeChannels) {
                val idx = baseOffset + c * 2
                if (idx + 1 < src.size) {
                    val lo = src[idx].toInt() and 0xFF
                    val hi = src[idx + 1].toInt()
                    sum += (hi shl 8) or lo
                }
            }
            val mono = (sum / safeChannels).coerceIn(-32768, 32767)
            out.write(mono and 0xFF)
            out.write((mono shr 8) and 0xFF)
            phase += step
        }
        return out.toByteArray()
    }

    private fun wrapWav(pcmBytes: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val out = ByteArrayOutputStream(44 + pcmBytes.size)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, 36 + pcmBytes.size)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, 16)
        writeShortLE(out, 1)
        writeShortLE(out, channels)
        writeIntLE(out, sampleRate)
        writeIntLE(out, byteRate)
        writeShortLE(out, blockAlign)
        writeShortLE(out, bitsPerSample)
        out.write("data".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, pcmBytes.size)
        out.write(pcmBytes)
        return out.toByteArray()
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

    private fun readWavChannels(bytes: ByteArray): Int? =
        if (bytes.size >= 24) readShortLE(bytes, 22) else null

    private fun readWavSampleRate(bytes: ByteArray): Int? =
        if (bytes.size >= 28) readIntLE(bytes, 24) else null

    private fun readWavBitsPerSample(bytes: ByteArray): Int? =
        if (bytes.size >= 36) readShortLE(bytes, 34) else null

    private fun readIntLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun readShortLE(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun writeIntLE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
        out.write((value shr 16) and 0xFF)
        out.write((value shr 24) and 0xFF)
    }

    private fun writeShortLE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value shr 8) and 0xFF)
    }

    private fun normalizeMime(mime: String, ext: String): String {
        val lower = mime.lowercase()
        return when {
            lower.contains("wav") || ext.equals("wav", true) -> "audio/wav"
            lower.contains("mpeg") || lower.contains("mp3") || ext.equals("mp3", true) -> "audio/mp3"
            lower.contains("m4a") || lower.contains("mp4") || ext.equals("m4a", true) -> "audio/mp4"
            lower.contains("aac") || ext.equals("aac", true) -> "audio/aac"
            lower.contains("ogg") || ext.equals("ogg", true) -> "audio/ogg"
            lower.contains("flac") || ext.equals("flac", true) -> "audio/flac"
            lower.startsWith("audio/") -> lower
            else -> "audio/mp3"
        }
    }
}
