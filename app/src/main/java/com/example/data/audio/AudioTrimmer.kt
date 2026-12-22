package com.example.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.example.domain.model.AudioTrackInfo
import com.example.domain.srt.SrtEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.util.UUID

private const val TAG = "AudioTrimmer"
private const val TARGET_TRIM_SAMPLE_RATE = 24_000

object AudioTrimmer {

    /**
     * Trims or cuts out [startMs]..[endMs] from any audio/video file and outputs a real 128kbps MP3 file.
     * Streams decoded PCM16 mono directly to a temp WAV file on disk to stay lightweight on low-RAM phones.
     */
    suspend fun trimToMp3(
        context: Context,
        sourcePath: String,
        displayTitle: String,
        startMs: Long,
        endMs: Long,
        mode: SrtEngine.AudioTrimMode,
        onStatus: (String) -> Unit = {},
    ): AudioTrackInfo = withContext(Dispatchers.IO) {
        val sourceFile = File(sourcePath)
        require(sourceFile.exists()) { "সোর্স অডিও ফাইলটি খুঁজে পাওয়া যায়নি।" }
        require(endMs > startMs) { "শেষ সময় অবশ্যই শুরুর সময়ের চেয়ে বড় হতে হবে।" }

        val totalMs = FileStorageHelper.readDurationMs(sourcePath).coerceAtLeast(endMs)
        val keepRanges: List<Pair<Long, Long>> = when (mode) {
            SrtEngine.AudioTrimMode.KEEP_SELECTION -> listOf(startMs.coerceAtLeast(0L) to endMs.coerceAtMost(totalMs))
            SrtEngine.AudioTrimMode.CUT_SELECTION -> buildList {
                if (startMs > 120L) add(0L to startMs)
                if (totalMs - endMs > 120L) add(endMs to totalMs)
            }
        }.filter { it.second - it.first > 100L }

        if (keepRanges.isEmpty()) {
            error("এই রেঞ্জে রাখার মতো কোনো অডিও অংশ নেই।")
        }

        val safeBase = displayTitle
            .substringBeforeLast('.')
            .replace(Regex("""[^\p{L}\p{N}_-]+"""), "_")
            .trim('_')
            .take(28)
            .ifBlank { "shruti_audio" }
        val suffix = UUID.randomUUID().toString().take(6)
        val tempWav = File(context.cacheDir, "trim_${safeBase}_$suffix.wav")
        val targetMp3 = File(FileStorageHelper.audioDir(context), "${safeBase}_trim_$suffix.mp3")

        try {
            onStatus("অডিও ডিকোড ও কাটা হচ্ছে...")
            val wroteBytes = decodeRangesToWavFile(
                sourceFile = sourceFile,
                rangesMs = keepRanges,
                outWav = tempWav,
                targetSampleRate = TARGET_TRIM_SAMPLE_RATE,
            )
            if (wroteBytes <= 44L) {
                error("এই অডিও ফরম্যাটটি কাটা যায়নি। MP3 বা WAV ফাইলে চেষ্টা করুন।")
            }

            onStatus("উচ্চমানের MP3 তৈরি হচ্ছে...")
            val encoded = Mp3Converter.encodeWavToMp3(tempWav, targetMp3, bitrateKbps = 128)
            if (!encoded) {
                error("MP3 এনকোডিং ব্যর্থ হয়েছে। আবার চেষ্টা করুন।")
            }

            val finalDurationMs = FileStorageHelper.readDurationMs(targetMp3.absolutePath)
            AudioTrackInfo(
                localPath = targetMp3.absolutePath,
                displayName = "${safeBase}_trimmed.mp3",
                mimeType = "audio/mpeg",
                sizeBytes = targetMp3.length(),
                durationMs = finalDurationMs,
            )
        } catch (e: Exception) {
            targetMp3.delete()
            throw e
        } finally {
            tempWav.delete()
        }
    }

    /**
     * Converts any audio or video track (e.g., extracted .m4a or .mp4 from Video → Audio)
     * into a standalone playable 128kbps .mp3 file.
     */
    suspend fun convertFileToMp3(
        context: Context,
        sourcePath: String,
        displayTitle: String,
        onStatus: (String) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val sourceFile = File(sourcePath)
        require(sourceFile.exists()) { "অডিও ফাইলটি খুঁজে পাওয়া যায়নি।" }

        val safeBase = displayTitle
            .substringBeforeLast('.')
            .replace(Regex("""[^\p{L}\p{N}_-]+"""), "_")
            .trim('_')
            .take(28)
            .ifBlank { "shruti_audio" }
        val suffix = UUID.randomUUID().toString().take(6)

        if (sourceFile.extension.equals("mp3", ignoreCase = true)) {
            return@withContext sourceFile
        }

        val tempWav = File(context.cacheDir, "conv_${safeBase}_$suffix.wav")
        val targetMp3 = File(FileStorageHelper.audioDir(context), "${safeBase}_$suffix.mp3")
        try {
            val totalMs = FileStorageHelper.readDurationMs(sourcePath).coerceAtLeast(1_000L)
            onStatus("অডিও MP3-তে রূপান্তর হচ্ছে...")
            val wroteBytes = decodeRangesToWavFile(
                sourceFile = sourceFile,
                rangesMs = listOf(0L to totalMs),
                outWav = tempWav,
                targetSampleRate = TARGET_TRIM_SAMPLE_RATE,
            )
            if (wroteBytes <= 44L) {
                error("ফাইলটি MP3-তে রূপান্তর করা যায়নি।")
            }
            val encoded = Mp3Converter.encodeWavToMp3(tempWav, targetMp3, bitrateKbps = 128)
            if (!encoded) {
                error("MP3 এনকোডিং ব্যর্থ হয়েছে।")
            }
            targetMp3
        } catch (e: Exception) {
            targetMp3.delete()
            throw e
        } finally {
            tempWav.delete()
        }
    }

    private fun decodeRangesToWavFile(
        sourceFile: File,
        rangesMs: List<Pair<Long, Long>>,
        outWav: File,
        targetSampleRate: Int,
    ): Long {
        outWav.parentFile?.mkdirs()
        var totalPcmBytes = 0L
        outWav.outputStream().buffered(64 * 1024).use { out ->
            // Write 44-byte placeholder header; patched once PCM byte count is known
            out.write(ByteArray(44))

            for ((startMs, endMs) in rangesMs) {
                val written = streamDecodedRangeToOutput(
                    sourceFile = sourceFile,
                    startUs = startMs.coerceAtLeast(0L) * 1000L,
                    endUs = endMs.coerceAtLeast(startMs + 50L) * 1000L,
                    targetSampleRate = targetSampleRate,
                    writePcm = { buffer, len ->
                        out.write(buffer, 0, len)
                        totalPcmBytes += len
                    },
                )
                if (!written) {
                    Log.w(TAG, "Decode range returned empty ($startMs..$endMs) for ${sourceFile.name}")
                }
            }
            out.flush()
        }

        if (totalPcmBytes > 0L) {
            patchWavHeader(outWav, totalPcmBytes.toInt(), targetSampleRate)
        }
        return totalPcmBytes + 44L
    }

    private fun streamDecodedRangeToOutput(
        sourceFile: File,
        startUs: Long,
        endUs: Long,
        targetSampleRate: Int,
        writePcm: (ByteArray, Int) -> Unit,
    ): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var wroteAny = false
        return try {
            extractor.setDataSource(sourceFile.absolutePath)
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
            if (trackIndex == -1 || format == null) return false

            extractor.selectTrack(trackIndex)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44_100
            var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val scratch = ByteArray(16 * 1024)
            var scratchPos = 0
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
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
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
                            val safeChannels = channels.coerceAtLeast(1)
                            val frameCount = shortBuf.remaining() / safeChannels
                            val step = sampleRate.toDouble() / targetSampleRate.toDouble()

                            while (resamplePhase < frameCount) {
                                val frameIdx = resamplePhase.toInt()
                                var sum = 0
                                val base = frameIdx * safeChannels
                                for (c in 0 until safeChannels) {
                                    sum += shortBuf.get(base + c).toInt()
                                }
                                val mono = (sum / safeChannels).coerceIn(-32768, 32767)
                                if (scratchPos + 2 > scratch.size) {
                                    writePcm(scratch, scratchPos)
                                    wroteAny = true
                                    scratchPos = 0
                                }
                                scratch[scratchPos++] = (mono and 0xFF).toByte()
                                scratch[scratchPos++] = ((mono shr 8) and 0xFF).toByte()
                                resamplePhase += step
                            }
                            resamplePhase -= frameCount
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || ptsUs > endUs) {
                            outputDone = true
                        }
                    }
                }
            }

            if (scratchPos > 0) {
                writePcm(scratch, scratchPos)
                wroteAny = true
            }
            wroteAny
        } catch (e: Exception) {
            Log.e(TAG, "Audio trim decode failed ($startUs..$endUs)", e)
            false
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    private fun patchWavHeader(wavFile: File, pcmDataSize: Int, sampleRate: Int) {
        val byteRate = sampleRate * 2 // mono 16-bit
        val header = ByteArray(44)
        fun writeAscii(offset: Int, text: String) {
            text.forEachIndexed { idx, ch -> header[offset + idx] = ch.code.toByte() }
        }
        fun writeIntLE(offset: Int, v: Int) {
            header[offset] = (v and 0xFF).toByte()
            header[offset + 1] = ((v shr 8) and 0xFF).toByte()
            header[offset + 2] = ((v shr 16) and 0xFF).toByte()
            header[offset + 3] = ((v shr 24) and 0xFF).toByte()
        }
        fun writeShortLE(offset: Int, v: Int) {
            header[offset] = (v and 0xFF).toByte()
            header[offset + 1] = ((v shr 8) and 0xFF).toByte()
        }

        writeAscii(0, "RIFF")
        writeIntLE(4, 36 + pcmDataSize)
        writeAscii(8, "WAVE")
        writeAscii(12, "fmt ")
        writeIntLE(16, 16)
        writeShortLE(20, 1) // PCM
        writeShortLE(22, 1) // mono
        writeIntLE(24, sampleRate)
        writeIntLE(28, byteRate)
        writeShortLE(32, 2) // block align
        writeShortLE(34, 16) // bits per sample
        writeAscii(36, "data")
        writeIntLE(40, pcmDataSize)

        RandomAccessFile(wavFile, "rw").use { raf ->
            raf.seek(0L)
            raf.write(header)
        }
    }
}
