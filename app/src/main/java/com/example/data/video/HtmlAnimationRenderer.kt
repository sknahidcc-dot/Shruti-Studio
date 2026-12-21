package com.example.data.video

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.model.SrtCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/**
 * 100% FREE on-device renderer that turns self-contained HTML/CSS/SVG 2D animations
 * into a real H.264/AAC MP4 video synced with the user's audio track and Bengali SRT subtitles.
 *
 * Uses an offscreen WebView stepped deterministically via `window.seekToTime(timeMs, totalMs)`
 * (and also scrubs CSS animations via negative `animationDelay` when supported).
 */
object HtmlAnimationRenderer {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun renderHtmlAnimationToMp4(
        context: Context,
        htmlContent: String,
        audioPath: String,
        audioDurationMs: Long,
        cues: List<SrtCue>,
        aspect: VideoAspect,
        subtitleStyle: VideoSubtitleStyle,
        outputFile: File,
        fps: Int = 8,
        onProgress: (progress: Float, statusBn: String) -> Unit,
    ): File {
        val width = aspect.width
        val height = aspect.height

        onProgress(0.03f, "HTML/CSS/SVG 2D ইঞ্জিন লোড হচ্ছে...")

        val webView = withContext(Dispatchers.Main) {
            createConfiguredWebView(context, width, height)
        }

        try {
            loadHtmlAndWait(webView, htmlContent)
            // Small settle so fonts/gradients/SVG filters finish painting
            delay(250L)

            return LocalVideoRenderer.renderCustomFramesToMp4(
                context = context,
                audioPath = audioPath,
                audioDurationMs = audioDurationMs,
                cues = cues,
                aspect = aspect,
                subtitleStyle = subtitleStyle,
                fps = fps,
                outputFile = outputFile,
                drawSceneFrame = { canvas, currentMs, totalMs, _, _ ->
                    seekAndDrawFrame(webView, canvas, currentMs, totalMs)
                },
                onProgress = onProgress,
            )
        } finally {
            withContext(Dispatchers.Main) {
                try {
                    webView.stopLoading()
                    webView.destroy()
                } catch (_: Exception) {}
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(context: Context, width: Int, height: Int): WebView {
        return WebView(context).apply {
            setBackgroundColor(Color.parseColor("#0E1116"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.useWideViewPort = false
            settings.loadWithOverviewMode = false
            settings.defaultTextEncodingName = "utf-8"
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            webChromeClient = WebChromeClient()

            val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            measure(widthSpec, heightSpec)
            layout(0, 0, width, height)
        }
    }

    private suspend fun loadHtmlAndWait(webView: WebView, htmlContent: String) {
        withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine { cont ->
                val done = java.util.concurrent.atomic.AtomicBoolean(false)
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (done.compareAndSet(false, true) && cont.isActive) {
                            cont.resume(Unit)
                        }
                    }
                }
                webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
            }
        }
    }

    private suspend fun seekAndDrawFrame(
        webView: WebView,
        canvas: Canvas,
        currentMs: Long,
        totalMs: Long,
    ) {
        // Step both custom JS timeline (seekToTime) and any CSS animations deterministically
        val js = """
            (function() {
              try {
                if (typeof window.seekToTime === 'function') {
                  window.seekToTime($currentMs, $totalMs);
                }
                var anims = document.getAnimations ? document.getAnimations({ subtree: true }) : [];
                for (var i = 0; i < anims.length; i++) {
                  try { anims[i].pause(); anims[i].currentTime = $currentMs; } catch (e) {}
                }
              } catch (e) {}
              return 1;
            })();
        """.trimIndent()

        withTimeoutOrNull(450L) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    webView.evaluateJavascript(js) {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }
        // Let the software WebView flush the updated DOM/SVG frame before drawing
        delay(18L)
        withContext(Dispatchers.Main) {
            webView.draw(canvas)
        }
    }
}
