package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TAG = "LocalVideoRenderer"

enum class VideoAspect(
    val labelBn: String,
    val width: Int,
    val height: Int,
    val cloudWidth: Int = 1080,
    val cloudHeight: Int = 1920,
    val ratioKey: String = "9:16",
) {
    REELS_9_16("9:16 Reels/Shorts", 540, 960, 1080, 1920, "9:16"),
    YOUTUBE_16_9("16:9 YouTube", 960, 540, 1920, 1080, "16:9"),
    SQUARE_1_1("1:1 Square", 720, 720, 1080, 1080, "1:1"),
}

enum class VideoSubtitleStyle(val labelBn: String) {
    BOXED("বক্সড স্টুডিও"),
    BOLD_OUTLINE("বোল্ড শর্টস"),
    NONE("সাবটাইটেল ছাড়া"),
}

enum class StudioBgPreset(
    val labelBn: String,
    val topColor: Int,
    val bottomColor: Int,
    val accentColor: Int,
) {
    OBSIDIAN_GOLD("অন্ধকার ও সোনালি", 0xFF101622.toInt(), 0xFF1E1910.toInt(), 0xFFF5A623.toInt()),
    RAIN_TEAL("বৃষ্টি ও নীলচে", 0xFF0A1922.toInt(), 0xFF0E292E.toInt(), 0xFF2DD4BF.toInt()),
    MIDNIGHT_CRIMSON("রহস্যময় রাত", 0xFF170D19.toInt(), 0xFF2D101B.toInt(), 0xFFFB7185.toInt()),
    TWILIGHT_INDIGO("কাব্যিক সন্ধ্যা", 0xFF12122B.toInt(), 0xFF1E183C.toInt(), 0xFF93C5FD.toInt()),
    FOREST_MIST("শান্ত প্রকৃতি", 0xFF0C1A15.toInt(), 0xFF142B22.toInt(), 0xFF34D399.toInt()),
}

data class VideoRenderConfig(
    val title: String,
    val audioPath: String,
    val audioDurationMs: Long,
    val cues: List<SrtCue>,
    val imageUris: List<Uri>,
    val bgPreset: StudioBgPreset,
    val aspect: VideoAspect,
    val subtitleStyle: VideoSubtitleStyle,
    val showWaveform: Boolean = true,
    val enableKenBurns: Boolean = true,
    val fps: Int = 10,
)

/**
 * 100% FREE on-device MP4 video renderer using standard Android MediaCodec + MediaMuxer + Canvas.
 * Supports burned-in Bengali Unicode subtitles (full StaticLayout conjunct shaping),
 * smooth Ken Burns motion on user images (or cinematic studio gradients),
 * animated audio waveform accent, and real AAC-encoded audio from MP3/WAV/M4A.
 */
object LocalVideoRenderer {

    suspend fun renderToMp4(
        context: Context,
        config: VideoRenderConfig,
        outputFile: File,
        onProgress: (progress: Float, statusBn: String) -> Unit,
    ): File = withContext(Dispatchers.Default) {
        val width = config.aspect.width
        val height = config.aspect.height
        val fps = config.fps.coerceIn(8, 24)
        val durationMs = config.audioDurationMs.coerceAtLeast(1500L)
        val totalFrames = ((durationMs / 1000.0) * fps).toInt().coerceAtLeast(1)

        onProgress(0.02f, "ছবি ও ব্যাকগ্রাউন্ড প্রস্তুত হচ্ছে...")
        val sceneBitmaps = loadSceneBitmaps(context, config.imageUris, width, height, config.bgPreset)
        val sortedCues = SrtEngine.renumber(config.cues.sortedBy { it.startMs })

        // Reuse frame buffers to keep memory tight even on long 5-10 min videos
        val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frameBitmap)
        val argbBuffer = IntArray(width * height)
        val yuvBuffer = ByteArray(width * height * 3 / 2)

        val (videoCodec, colorFormat) = createAvcEncoder(width, height, fps)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var videoTrackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        // First transcode audio to a temporary AAC ADTS/M4A file so muxing is cleanly interleaved
        onProgress(0.06f, "অডিও ট্র্যাক প্রস্তুত করা হচ্ছে...")
        val tempAudioM4a = File(context.cacheDir, "shruti_mux_audio_${System.currentTimeMillis()}.m4a")
        val hasAudio = prepareAacAudioFile(config.audioPath, tempAudioM4a)

        var audioExtractor: MediaExtractor? = null
        var audioTrackIndex = -1
        var muxAudioTrackIndex = -1

        if (hasAudio && tempAudioM4a.exists() && tempAudioM4a.length() > 256L) {
            audioExtractor = MediaExtractor().apply { setDataSource(tempAudioM4a.absolutePath) }
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioTrackIndex = i
                    break
                }
            }
            if (audioTrackIndex >= 0) {
                audioExtractor.selectTrack(audioTrackIndex)
            } else {
                audioExtractor.release()
                audioExtractor = null
            }
        }

        val isSemiPlanar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
            colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420PackedSemiPlanar

        try {
            val subtitlePaint = createSubtitlePaint(width, height)
            val outlinePaint = createOutlinePaint(width, height)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 10, 14, 22) }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(225, 255, 255, 255)
                textSize = min(width, height) * 0.036f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(4f, 0f, 2f, Color.BLACK)
            }
            val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.bgPreset.accentColor
                strokeCap = Paint.Cap.ROUND
            }
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val drawMatrix = Matrix()

            val frameDurationUs = 1_000_000L / fps
            val sceneCount = sceneBitmaps.size.coerceAtLeast(1)
            val sceneDurationMs = (durationMs.toDouble() / sceneCount).coerceAtLeast(1.0)

            var inputDone = false
            var outputDone = false
            var frameIndex = 0
            var audioEos = audioExtractor == null
            val audioBuf = ByteBuffer.allocate(256 * 1024)
            val audioInfo = MediaCodec.BufferInfo()

            val startRenderTime = System.currentTimeMillis()
            while (!outputDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = videoCodec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        if (frameIndex >= totalFrames) {
                            videoCodec.queueInputBuffer(
                                inIdx, 0, 0, frameIndex * frameDurationUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val currentMs = ((frameIndex * 1000.0) / fps).toLong()
                            val sceneIdx = min(sceneCount - 1, (currentMs / sceneDurationMs).toInt())
                            val sceneProgress = ((currentMs - sceneIdx * sceneDurationMs) / sceneDurationMs)
                                .toFloat()
                                .coerceIn(0f, 1f)
                            val activeCue = findCue(sortedCues, currentMs)

                            drawFrame(
                                canvas = canvas,
                                width = width,
                                height = height,
                                sceneBitmap = sceneBitmaps[sceneIdx],
                                sceneProgress = sceneProgress,
                                currentMs = currentMs,
                                durationMs = durationMs,
                                activeCue = activeCue,
                                config = config,
                                subtitlePaint = subtitlePaint,
                                outlinePaint = outlinePaint,
                                boxPaint = boxPaint,
                                titlePaint = titlePaint,
                                wavePaint = wavePaint,
                                imgPaint = imgPaint,
                                matrix = drawMatrix,
                            )

                            frameBitmap.getPixels(argbBuffer, 0, width, 0, 0, width, height)
                            argbToYuv420(argbBuffer, yuvBuffer, width, height, isSemiPlanar)

                            val inputBuf = videoCodec.getInputBuffer(inIdx)
                            inputBuf?.clear()
                            inputBuf?.put(yuvBuffer, 0, min(yuvBuffer.size, inputBuf.capacity()))
                            videoCodec.queueInputBuffer(
                                inIdx, 0, min(yuvBuffer.size, inputBuf?.capacity() ?: yuvBuffer.size),
                                frameIndex * frameDurationUs, 0
                            )
                            frameIndex++

                            if (frameIndex % max(1, fps / 2) == 0 || frameIndex == totalFrames) {
                                val pct = 0.08f + (frameIndex.toFloat() / totalFrames) * 0.85f
                                val secDone = currentMs / 1000L
                                val secTotal = durationMs / 1000L
                                onProgress(pct, "ভিডিও রেন্ডার হচ্ছে: ${secDone}s / ${secTotal}s (${(pct * 100).toInt()}%)")
                            }
                        }
                    }
                }

                val outIdx = videoCodec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            videoTrackIndex = muxer.addTrack(videoCodec.outputFormat)
                            if (audioExtractor != null && audioTrackIndex >= 0) {
                                muxAudioTrackIndex = muxer.addTrack(audioExtractor.getTrackFormat(audioTrackIndex))
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encoded = videoCodec.getOutputBuffer(outIdx)
                        if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, encoded, bufferInfo)
                            }
                        }
                        val eos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        videoCodec.releaseOutputBuffer(outIdx, false)
                        if (eos) outputDone = true
                    }
                }
            }

            // Write full AAC audio track cleanly after video stream finishes
            if (muxerStarted && audioExtractor != null && muxAudioTrackIndex >= 0) {
                onProgress(0.95f, "অডিও ও ভিডিও একসাথে সিঙ্ক করা হচ্ছে...")
                while (!audioEos) {
                    currentCoroutineContext().ensureActive()
                    audioBuf.clear()
                    val sampleSize = audioExtractor.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) {
                        audioEos = true
                    } else {
                        val sampleTime = audioExtractor.sampleTime
                        if (sampleTime > durationMs * 1000L + 500_000L) {
                            audioEos = true
                        } else {
                            audioInfo.offset = 0
                            audioInfo.size = sampleSize
                            audioInfo.presentationTimeUs = sampleTime.coerceAtLeast(0L)
                            audioInfo.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                                MediaCodec.BUFFER_FLAG_KEY_FRAME
                            } else {
                                0
                            }
                            muxer.writeSampleData(muxAudioTrackIndex, audioBuf, audioInfo)
                            audioExtractor.advance()
                        }
                    }
                }
            }

            val elapsedSec = (System.currentTimeMillis() - startRenderTime) / 1000.0
            Log.d(TAG, "MP4 render complete in ${elapsedSec}s: ${outputFile.length()} bytes")
            onProgress(1f, "MP4 ভিডিও সম্পূর্ণ প্রস্তুত!")
            outputFile
        } finally {
            try { audioExtractor?.release() } catch (_: Exception) {}
            try { videoCodec.stop() } catch (_: Exception) {}
            try { videoCodec.release() } catch (_: Exception) {}
            try {
                if (muxerStarted) muxer.stop()
            } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
            sceneBitmaps.forEach { if (!it.isRecycled) it.recycle() }
            if (!frameBitmap.isRecycled) frameBitmap.recycle()
            tempAudioM4a.delete()
        }
    }

    /**
     * Reusable on-device MP4 encoder for custom frame sources (such as WebView HTML/CSS/SVG 2D animations).
     * Composites burned-in Bengali Unicode subtitles (StaticLayout) and encodes AAC audio + H.264 video.
     */
    suspend fun renderCustomFramesToMp4(
        context: Context,
        audioPath: String,
        audioDurationMs: Long,
        cues: List<SrtCue>,
        aspect: VideoAspect,
        subtitleStyle: VideoSubtitleStyle,
        fps: Int,
        outputFile: File,
        drawSceneFrame: suspend (canvas: Canvas, currentMs: Long, totalMs: Long, width: Int, height: Int) -> Unit,
        onProgress: (progress: Float, statusBn: String) -> Unit,
    ): File = withContext(Dispatchers.Default) {
        val width = aspect.width
        val height = aspect.height
        val safeFps = fps.coerceIn(6, 20)
        val durationMs = audioDurationMs.coerceAtLeast(1500L)
        val totalFrames = ((durationMs / 1000.0) * safeFps).toInt().coerceAtLeast(1)
        val sortedCues = SrtEngine.renumber(cues.sortedBy { it.startMs })

        val frameBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frameBitmap)
        val argbBuffer = IntArray(width * height)
        val yuvBuffer = ByteArray(width * height * 3 / 2)

        val (videoCodec, colorFormat) = createAvcEncoder(width, height, safeFps)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var videoTrackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        onProgress(0.06f, "অডিও ট্র্যাক প্রস্তুত করা হচ্ছে...")
        val tempAudioM4a = File(context.cacheDir, "shruti_2d_mux_${System.currentTimeMillis()}.m4a")
        val hasAudio = prepareAacAudioFile(audioPath, tempAudioM4a)

        var audioExtractor: MediaExtractor? = null
        var audioTrackIndex = -1
        var muxAudioTrackIndex = -1

        if (hasAudio && tempAudioM4a.exists() && tempAudioM4a.length() > 256L) {
            audioExtractor = MediaExtractor().apply { setDataSource(tempAudioM4a.absolutePath) }
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    audioTrackIndex = i
                    break
                }
            }
            if (audioTrackIndex >= 0) {
                audioExtractor.selectTrack(audioTrackIndex)
            } else {
                audioExtractor.release()
                audioExtractor = null
            }
        }

        val isSemiPlanar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
            colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420PackedSemiPlanar

        try {
            val subtitlePaint = createSubtitlePaint(width, height)
            val outlinePaint = createOutlinePaint(width, height)
            val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 10, 14, 22) }
            val progPaint = Paint().apply { color = Color.parseColor("#F5A623") }
            val frameDurationUs = 1_000_000L / safeFps

            var inputDone = false
            var outputDone = false
            var frameIndex = 0
            var audioEos = audioExtractor == null
            val audioBuf = ByteBuffer.allocate(256 * 1024)
            val audioInfo = MediaCodec.BufferInfo()

            while (!outputDone) {
                currentCoroutineContext().ensureActive()

                if (!inputDone) {
                    val inIdx = videoCodec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        if (frameIndex >= totalFrames) {
                            videoCodec.queueInputBuffer(
                                inIdx, 0, 0, frameIndex * frameDurationUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val currentMs = ((frameIndex * 1000.0) / safeFps).toLong()
                            canvas.drawColor(Color.parseColor("#0E1116"))
                            drawSceneFrame(canvas, currentMs, durationMs, width, height)

                            // Subtle bottom progress bar
                            val progressFraction = (currentMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                            canvas.drawRect(0f, height - 6f, width * progressFraction, height.toFloat(), progPaint)

                            // Burned-in Bengali Unicode subtitle
                            val activeCue = findCue(sortedCues, currentMs)
                            val subText = activeCue?.text?.trim().orEmpty()
                            if (subText.isNotEmpty() && subtitleStyle != VideoSubtitleStyle.NONE) {
                                val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(100)
                                val layout = buildStaticLayout(subText, subtitlePaint, maxTextWidth)
                                val textTop = height - layout.height - (height * 0.09f)
                                val textLeft = (width - maxTextWidth) / 2f
                                if (subtitleStyle == VideoSubtitleStyle.BOXED) {
                                    val padH = 22f
                                    val padV = 14f
                                    val maxLineW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 0f
                                    val rect = RectF(
                                        (width - maxLineW) / 2f - padH,
                                        textTop - padV,
                                        (width + maxLineW) / 2f + padH,
                                        textTop + layout.height + padV,
                                    )
                                    canvas.drawRoundRect(rect, 18f, 18f, boxPaint)
                                }
                                canvas.save()
                                canvas.translate(textLeft, textTop)
                                if (subtitleStyle == VideoSubtitleStyle.BOLD_OUTLINE) {
                                    buildStaticLayout(subText, outlinePaint, maxTextWidth).draw(canvas)
                                }
                                layout.draw(canvas)
                                canvas.restore()
                            }

                            frameBitmap.getPixels(argbBuffer, 0, width, 0, 0, width, height)
                            argbToYuv420(argbBuffer, yuvBuffer, width, height, isSemiPlanar)

                            val inputBuf = videoCodec.getInputBuffer(inIdx)
                            inputBuf?.clear()
                            val putLen = min(yuvBuffer.size, inputBuf?.capacity() ?: yuvBuffer.size)
                            inputBuf?.put(yuvBuffer, 0, putLen)
                            videoCodec.queueInputBuffer(inIdx, 0, putLen, frameIndex * frameDurationUs, 0)
                            frameIndex++

                            if (frameIndex % max(1, safeFps / 2) == 0 || frameIndex == totalFrames) {
                                val pct = 0.10f + (frameIndex.toFloat() / totalFrames) * 0.82f
                                onProgress(pct, "2D অ্যানিমেশন রেন্ডার: ${currentMs / 1000}s / ${durationMs / 1000}s (${(pct * 100).toInt()}%)")
                            }
                        }
                    }
                }

                val outIdx = videoCodec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            videoTrackIndex = muxer.addTrack(videoCodec.outputFormat)
                            if (audioExtractor != null && audioTrackIndex >= 0) {
                                muxAudioTrackIndex = muxer.addTrack(audioExtractor.getTrackFormat(audioTrackIndex))
                            }
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encoded = videoCodec.getOutputBuffer(outIdx)
                        if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(videoTrackIndex, encoded, bufferInfo)
                            }
                        }
                        val eos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        videoCodec.releaseOutputBuffer(outIdx, false)
                        if (eos) outputDone = true
                    }
                }
            }

            if (muxerStarted && audioExtractor != null && muxAudioTrackIndex >= 0) {
                onProgress(0.95f, "অডিও ও 2D ভিডিও একসাথে সিঙ্ক হচ্ছে...")
                while (!audioEos) {
                    currentCoroutineContext().ensureActive()
                    audioBuf.clear()
                    val sampleSize = audioExtractor.readSampleData(audioBuf, 0)
                    if (sampleSize < 0) {
                        audioEos = true
                    } else {
                        val sampleTime = audioExtractor.sampleTime
                        if (sampleTime > durationMs * 1000L + 500_000L) {
                            audioEos = true
                        } else {
                            audioInfo.offset = 0
                            audioInfo.size = sampleSize
                            audioInfo.presentationTimeUs = sampleTime.coerceAtLeast(0L)
                            audioInfo.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                                MediaCodec.BUFFER_FLAG_KEY_FRAME
                            } else 0
                            muxer.writeSampleData(muxAudioTrackIndex, audioBuf, audioInfo)
                            audioExtractor.advance()
                        }
                    }
                }
            }

            onProgress(1f, "2D অ্যানিমেশন MP4 প্রস্তুত!")
            outputFile
        } finally {
            try { audioExtractor?.release() } catch (_: Exception) {}
            try { videoCodec.stop() } catch (_: Exception) {}
            try { videoCodec.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
            if (!frameBitmap.isRecycled) frameBitmap.recycle()
            tempAudioM4a.delete()
        }
    }

    private fun drawFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        sceneBitmap: Bitmap,
        sceneProgress: Float,
        currentMs: Long,
        durationMs: Long,
        activeCue: SrtCue?,
        config: VideoRenderConfig,
        subtitlePaint: TextPaint,
        outlinePaint: TextPaint,
        boxPaint: Paint,
        titlePaint: TextPaint,
        wavePaint: Paint,
        imgPaint: Paint,
        matrix: Matrix,
    ) {
        canvas.drawColor(Color.BLACK)

        // Smooth Ken Burns cinematic slow zoom
        val scale = if (config.enableKenBurns) 1.0f + (sceneProgress * 0.08f) else 1.0f
        matrix.reset()
        matrix.setScale(scale, scale, width / 2f, height / 2f)
        canvas.drawBitmap(sceneBitmap, matrix, imgPaint)

        // Soft bottom vignette for crystal-clear Bengali subtitle legibility
        val vignette = LinearGradient(
            0f, height * 0.50f, 0f, height.toFloat(),
            intArrayOf(Color.TRANSPARENT, Color.argb(185, 6, 8, 13)),
            null, Shader.TileMode.CLAMP,
        )
        val vigPaint = Paint().apply { shader = vignette }
        canvas.drawRect(0f, height * 0.50f, width.toFloat(), height.toFloat(), vigPaint)

        // Subtle top story title label
        if (config.title.isNotBlank()) {
            val cleanTitle = config.title.take(36)
            val padX = width * 0.05f
            val padY = height * 0.05f
            canvas.drawText(cleanTitle, padX, padY + titlePaint.textSize, titlePaint)
        }

        // Animated audio pulse bars
        if (config.showWaveform) {
            val barCount = 24
            val barAreaWidth = width * 0.42f
            val startX = (width - barAreaWidth) / 2f
            val step = barAreaWidth / barCount
            val baseY = height * 0.14f
            val phase = currentMs / 160.0
            wavePaint.strokeWidth = max(3f, step * 0.42f)
            for (i in 0 until barCount) {
                val env = sin((i.toDouble() / barCount) * Math.PI)
                val pulse = abs(sin(phase + i * 0.55)) * 0.8 + 0.2
                val halfH = (min(width, height) * 0.025f * env * pulse).toFloat()
                val x = startX + i * step + step / 2f
                canvas.drawLine(x, baseY - halfH, x, baseY + halfH, wavePaint)
            }
        }

        // Subtle bottom progress bar
        val progressFraction = (currentMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val progPaint = Paint().apply { color = config.bgPreset.accentColor }
        canvas.drawRect(0f, height - 6f, width * progressFraction, height.toFloat(), progPaint)

        // Burned-in Bengali Unicode subtitle using StaticLayout (full conjunct shaping!)
        val subText = activeCue?.text?.trim().orEmpty()
        if (subText.isNotEmpty() && config.subtitleStyle != VideoSubtitleStyle.NONE) {
            val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(100)
            val layout = buildStaticLayout(subText, subtitlePaint, maxTextWidth)
            val textTop = height - layout.height - (height * 0.10f)
            val textLeft = (width - maxTextWidth) / 2f

            if (config.subtitleStyle == VideoSubtitleStyle.BOXED) {
                val padH = 22f
                val padV = 14f
                val maxLineW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 0f
                val boxLeft = (width - maxLineW) / 2f - padH
                val boxRight = (width + maxLineW) / 2f + padH
                val rect = RectF(boxLeft, textTop - padV, boxRight, textTop + layout.height + padV)
                canvas.drawRoundRect(rect, 18f, 18f, boxPaint)
            }

            canvas.save()
            canvas.translate(textLeft, textTop)
            if (config.subtitleStyle == VideoSubtitleStyle.BOLD_OUTLINE) {
                val outlineLayout = buildStaticLayout(subText, outlinePaint, maxTextWidth)
                outlineLayout.draw(canvas)
            }
            layout.draw(canvas)
            canvas.restore()
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.12f)
            .setIncludePad(true)
            .build()
    }

    private fun createSubtitlePaint(width: Int, height: Int): TextPaint {
        val baseSize = if (height > width) width * 0.056f else height * 0.062f
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(6f, 0f, 3f, Color.argb(220, 0, 0, 0))
        }
    }

    private fun createOutlinePaint(width: Int, height: Int): TextPaint {
        val baseSize = if (height > width) width * 0.056f else height * 0.062f
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = baseSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            style = Paint.Style.STROKE
            strokeWidth = max(6f, baseSize * 0.16f)
            strokeJoin = Paint.Join.ROUND
        }
    }

    private fun loadSceneBitmaps(
        context: Context,
        uris: List<Uri>,
        width: Int,
        height: Int,
        bgPreset: StudioBgPreset,
    ): List<Bitmap> {
        val loaded = uris.mapNotNull { uri ->
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val raw = BitmapFactory.decodeStream(stream) ?: return@use null
                    val cropped = centerCropScale(raw, width, height)
                    if (cropped !== raw) raw.recycle()
                    cropped
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed decoding scene image $uri", e)
                null
            }
        }
        return if (loaded.isNotEmpty()) loaded else listOf(createGradientBackground(width, height, bgPreset))
    }

    private fun centerCropScale(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val scale = max(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
        val scaledW = (src.width * scale).toInt().coerceAtLeast(targetW)
        val scaledH = (src.height * scale).toInt().coerceAtLeast(targetH)
        val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
        val x = ((scaledW - targetW) / 2).coerceAtLeast(0)
        val y = ((scaledH - targetH) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(scaled, x, y, targetW, targetH)
        if (cropped !== scaled) scaled.recycle()
        return cropped
    }

    private fun createGradientBackground(width: Int, height: Int, preset: StudioBgPreset): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(preset.topColor, preset.bottomColor),
                null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        // Subtle glowing studio spotlight orb
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(
                42,
                Color.red(preset.accentColor),
                Color.green(preset.accentColor),
                Color.blue(preset.accentColor),
            )
        }
        canvas.drawCircle(width * 0.5f, height * 0.36f, min(width, height) * 0.32f, orbPaint)
        return bmp
    }

    private fun findCue(cues: List<SrtCue>, positionMs: Long): SrtCue? {
        return cues.firstOrNull { positionMs in it.startMs..it.endMs }
    }

    private fun createAvcEncoder(width: Int, height: Int, fps: Int): Pair<MediaCodec, Int> {
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val caps = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val preferredFormats = listOf(
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar,
        )
        val chosen = preferredFormats.firstOrNull { caps.colorFormats.contains(it) }
            ?: MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, chosen)
            setInteger(MediaFormat.KEY_BIT_RATE, if (width >= 960) 1_800_000 else 1_600_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        return codec to chosen
    }

    /**
     * Converts any input audio (MP3, WAV, M4A, OGG) into a clean AAC-LC .m4a file for MP4 muxing.
     */
    private fun prepareAacAudioFile(sourcePath: String, outputM4a: File): Boolean {
        val srcFile = File(sourcePath)
        if (!srcFile.exists()) return false
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        return try {
            extractor.setDataSource(srcFile.absolutePath)
            var trackIdx = -1
            var inputFmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    trackIdx = i
                    inputFmt = fmt
                    break
                }
            }
            if (trackIdx == -1 || inputFmt == null) return false
            extractor.selectTrack(trackIdx)
            val mime = inputFmt.getString(MediaFormat.KEY_MIME).orEmpty()

            // Fast path: already AAC
            if (mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime == "audio/mp4a-latm") {
                muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val outTrack = muxer.addTrack(inputFmt)
                muxer.start()
                val buf = ByteBuffer.allocate(256 * 1024)
                val info = MediaCodec.BufferInfo()
                while (true) {
                    val sz = extractor.readSampleData(buf, 0)
                    if (sz < 0) break
                    info.set(0, sz, extractor.sampleTime.coerceAtLeast(0L), if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(outTrack, buf, info)
                    extractor.advance()
                }
                muxer.stop()
                return true
            }

            // General path: decode MP3/WAV/etc. -> PCM -> encode AAC-LC
            val sampleRate = if (inputFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inputFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 24_000
            val channels = if (inputFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inputFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            decoder = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFmt, null, null, 0)
                start()
            }
            val aacFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aacFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var outTrack = -1
            var muxerStarted = false

            var extDone = false
            var decDone = false
            var encDone = false
            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            val pendingPcm = java.io.ByteArrayOutputStream()
            var pcmPtsUs = 0L

            while (!encDone) {
                if (!extDone) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)
                        val sz = buf?.let { extractor.readSampleData(it, 0) } ?: -1
                        if (sz < 0) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            extDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }

                if (!decDone) {
                    val outIdx = decoder.dequeueOutputBuffer(decInfo, 5_000L)
                    if (outIdx >= 0) {
                        val outBuf = decoder.getOutputBuffer(outIdx)
                        if (outBuf != null && decInfo.size > 0) {
                            val chunk = ByteArray(decInfo.size)
                            outBuf.position(decInfo.offset)
                            outBuf.get(chunk)
                            pendingPcm.write(chunk)
                        }
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decDone = true
                        }
                        decoder.releaseOutputBuffer(outIdx, false)
                    }
                }

                val encInIdx = encoder.dequeueInputBuffer(5_000L)
                if (encInIdx >= 0) {
                    val pcmBytes = pendingPcm.toByteArray()
                    val encInBuf = encoder.getInputBuffer(encInIdx)
                    if (pcmBytes.isNotEmpty() && encInBuf != null) {
                        val toSend = min(pcmBytes.size, encInBuf.capacity())
                        encInBuf.clear()
                        encInBuf.put(pcmBytes, 0, toSend)
                        encoder.queueInputBuffer(encInIdx, 0, toSend, pcmPtsUs, 0)
                        val bytesPerSec = sampleRate * channels * 2
                        pcmPtsUs += (toSend * 1_000_000L) / bytesPerSec.coerceAtLeast(1)
                        pendingPcm.reset()
                        if (toSend < pcmBytes.size) {
                            pendingPcm.write(pcmBytes, toSend, pcmBytes.size - toSend)
                        }
                    } else if (decDone && pcmBytes.isEmpty()) {
                        encoder.queueInputBuffer(encInIdx, 0, 0, pcmPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        encoder.queueInputBuffer(encInIdx, 0, 0, pcmPtsUs, 0)
                    }
                }

                val encOutIdx = encoder.dequeueOutputBuffer(encInfo, 5_000L)
                when {
                    encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            outTrack = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    encOutIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(encOutIdx)
                        if (outBuf != null && encInfo.size > 0 && muxerStarted && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            outBuf.position(encInfo.offset)
                            outBuf.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(outTrack, outBuf, encInfo)
                        }
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encDone = true
                        }
                        encoder.releaseOutputBuffer(encOutIdx, false)
                    }
                }
            }
            muxerStarted
        } catch (e: Exception) {
            Log.e(TAG, "Audio AAC transcode failed", e)
            outputM4a.delete()
            false
        } finally {
            try { decoder?.stop(); decoder?.release() } catch (_: Exception) {}
            try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    /**
     * Fast integer ARGB_8888 to YUV420 (NV12 semi-planar or I420 planar) converter.
     */
    private fun argbToYuv420(argb: IntArray, yuv: ByteArray, width: Int, height: Int, semiPlanar: Boolean) {
        val frameSize = width * height
        var yIndex = 0
        var uvIndex = frameSize
        var uIndex = frameSize
        var vIndex = frameSize + frameSize / 4

        var index = 0
        for (j in 0 until height) {
            for (i in 0 until width) {
                val color = argb[index]
                val r = (color shr 16) and 0xFF
                val g = (color shr 8) and 0xFF
                val b = color and 0xFF

                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()

                if (j % 2 == 0 && i % 2 == 0) {
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (semiPlanar) {
                        yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                        yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                    } else {
                        yuv[uIndex++] = u.coerceIn(0, 255).toByte()
                        yuv[vIndex++] = v.coerceIn(0, 255).toByte()
                    }
                }
                index++
            }
        }
    }
}
