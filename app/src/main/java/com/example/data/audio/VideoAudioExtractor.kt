package com.example.data.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import com.example.domain.model.AudioTrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

private const val TAG = "VideoAudioExtractor"

object VideoAudioExtractor {

    /**
     * Copies the audio track from any MP4/MOV/MKV/3GP video URI into a clean standalone .m4a audio file
     * without re-encoding. Falls back to returning the original bytes only if it is already an audio file.
     */
    suspend fun extractAudioFromVideoUri(
        context: Context,
        videoUri: Uri,
        displayName: String,
    ): AudioTrackInfo = withContext(Dispatchers.IO) {
        val baseTitle = displayName.substringBeforeLast('.').ifBlank { "video_audio" }
        val tempVideo = File(context.cacheDir, "temp_vid_${UUID.randomUUID().toString().take(8)}.mp4")
        val outM4a = File(FileStorageHelper.audioDir(context), "vid_audio_${UUID.randomUUID().toString().take(8)}.m4a")

        try {
            context.contentResolver.openInputStream(videoUri)?.use { input ->
                tempVideo.outputStream().use { output -> input.copyTo(output) }
            } ?: error("ভিডিও ফাইলটি পড়া যায়নি।")

            val extractor = MediaExtractor()
            var muxer: MediaMuxer? = null
            try {
                extractor.setDataSource(tempVideo.absolutePath)
                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = format
                        break
                    }
                }
                if (audioTrackIndex == -1 || audioFormat == null) {
                    error("এই ভিডিওটিতে কোনো অডিও ট্র্যাক পাওয়া যায়নি।")
                }

                extractor.selectTrack(audioTrackIndex)
                val maxInputSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
                } else {
                    256 * 1024
                }

                val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
                val muxableInMp4 = mime == MediaFormat.MIMETYPE_AUDIO_AAC ||
                    mime == "audio/mp4a-latm"

                if (muxableInMp4) {
                    muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val dstTrack = muxer.addTrack(audioFormat)
                    muxer.start()

                    val buffer = ByteBuffer.allocate(maxInputSize)
                    val bufferInfo = MediaCodec.BufferInfo()
                    while (true) {
                        bufferInfo.offset = 0
                        bufferInfo.size = extractor.readSampleData(buffer, 0)
                        if (bufferInfo.size < 0) break
                        bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                        val sampleFlags = extractor.sampleFlags
                        bufferInfo.flags = if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                        extractor.advance()
                    }
                    muxer.stop()
                    muxer.release()
                    muxer = null

                    val durationMs = FileStorageHelper.readDurationMs(outM4a.absolutePath)
                    AudioTrackInfo(
                        localPath = outM4a.absolutePath,
                        displayName = "${baseTitle}.m4a",
                        mimeType = "audio/mp4",
                        sizeBytes = outM4a.length(),
                        durationMs = durationMs,
                    )
                } else {
                    // For non-AAC audio inside video (e.g., MP3/Opus/Vorbs), keep container copy cleanly and let WaveformExtractor/AudioChunker decode via MediaExtractor.
                    val fallbackFile = File(FileStorageHelper.audioDir(context), "vid_audio_${UUID.randomUUID().toString().take(8)}.mp4")
                    tempVideo.copyTo(fallbackFile, overwrite = true)
                    val durationMs = FileStorageHelper.readDurationMs(fallbackFile.absolutePath)
                    AudioTrackInfo(
                        localPath = fallbackFile.absolutePath,
                        displayName = displayName,
                        mimeType = "video/mp4",
                        sizeBytes = fallbackFile.length(),
                        durationMs = durationMs,
                    )
                }
            } finally {
                try {
                    muxer?.release()
                } catch (_: Exception) {
                }
                extractor.release()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Video audio extraction failed", e)
            outM4a.delete()
            throw e
        } finally {
            tempVideo.delete()
        }
    }
}
