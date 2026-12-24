package com.example.data.cloud

import com.example.data.video.VideoAspect

enum class RenderFpsOption(val fps: Int, val labelBn: String) {
    FPS_60(60, "60 FPS (ডিফল্ট)"),
    FPS_30(30, "30 FPS"),
}

enum class CloudResolutionOption(
    val id: String,
    val labelBn: String,
    val scaleFrom1080: Float,
) {
    RES_1080P("1080p", "1080p Full HD", 1.0f),
    RES_720P("720p", "720p HD (দ্রুত)", 2f / 3f),
}

enum class CloudRenderEngine(
    val id: String,
    val label: String,
    val badgeBn: String,
    val fileExt: String,
    val descriptionBn: String,
    val bengaliReady: Boolean = true,
) {
    HTML_PLAYWRIGHT(
        id = "playwright_html",
        label = "HTML5/SVG/GSAP + Playwright",
        badgeBn = "সেরা বাংলা",
        fileExt = "html",
        descriptionBn = "Canvas, SVG, CSS, GSAP ও Lottie — ক্লাউড Chromium-এ নিখুঁত বাংলা যুক্তাক্ষর ও ৬০ FPS রেন্ডার।",
        bengaliReady = true,
    ),
    REMOTION(
        id = "remotion",
        label = "Remotion (React/TS)",
        badgeBn = "প্রো ৬০ FPS",
        fileExt = "tsx",
        descriptionBn = "কোড-ভিত্তিক সিনেমেটিক ২ডি ভিডিও, টাইমলাইন কম্পোজিশন ও বাংলা ফন্ট সাপোর্ট।",
        bengaliReady = true,
    ),
    MOTION_CANVAS(
        id = "motion_canvas",
        label = "Motion Canvas / Revideo",
        badgeBn = "ভেক্টর",
        fileExt = "ts",
        descriptionBn = "প্রোগ্রামেটিক মোশন গ্রাফিক্স ও স্মুথ ভেক্টর অ্যানিমেশনের জন্য ক্লাউড টেমপ্লেট।",
        bengaliReady = true,
    ),
    MANIM(
        id = "manim",
        label = "Python Manim",
        badgeBn = "ব্যাখ্যামূলক",
        fileExt = "py",
        descriptionBn = "শিক্ষামূলক, বিজ্ঞান, ডায়াগ্রাম ও ফিজিক্স অ্যানিমেশন ৬০ FPS MP4 ক্লাউডে রেন্ডার।",
        bengaliReady = false,
    ),
    MOVIEPY_OPENCV(
        id = "moviepy_python",
        label = "MoviePy / OpenCV / PyAV",
        badgeBn = "পাইথন",
        fileExt = "py",
        descriptionBn = "Python, MoviePy, OpenCV, Cairo, Skia ও PyAV ভিত্তিক ক্লাউড অটোমেশন পাইপলাইন।",
        bengaliReady = false,
    ),
    FFMPEG_PIPELINE(
        id = "ffmpeg",
        label = "FFmpeg Cloud Script",
        badgeBn = "দ্রুত",
        fileExt = "sh",
        descriptionBn = "অডিও মিক্সিং, SRT সাবটাইটেল ও হাই-বিটরেট H.264 60 FPS ক্লাউড এনকোডিং স্ক্রিপ্ট।",
        bengaliReady = true,
    );

    companion object {
        fun fromId(id: String): CloudRenderEngine =
            entries.firstOrNull { it.id == id } ?: HTML_PLAYWRIGHT
    }
}

data class BackgroundLayerPreset(
    val id: String,
    val name: String,
    val hexPrimary: String,
    val hexSecondary: String,
    val hexAccent: String,
    val description: String = "",
)

data class CloudRenderSettings(
    val githubOwner: String = "",
    val githubRepo: String = "",
    val githubWorkflowFile: String = "render-video.yml",
    val githubBranch: String = "main",
    val customWebhookUrl: String = "",
    val defaultCloudEngine: String = CloudRenderEngine.HTML_PLAYWRIGHT.id,
    val defaultFps: Int = 60,
    val defaultResolution: String = CloudResolutionOption.RES_1080P.id,
) {
    val isGitHubConfigured: Boolean
        get() = githubOwner.isNotBlank() && githubRepo.isNotBlank() && githubWorkflowFile.isNotBlank()

    val isWebhookConfigured: Boolean
        get() = customWebhookUrl.startsWith("https://") || customWebhookUrl.startsWith("http://")
}

data class CloudJobStatus(
    val runId: Long = 0L,
    val runNumber: Int = 0,
    val title: String = "",
    val status: String = "",
    val conclusion: String = "",
    val htmlUrl: String = "",
    val artifactsUrl: String = "",
    val updatedAt: String = "",
) {
    val isActive: Boolean
        get() = status == "queued" || status == "in_progress" || status == "waiting" || status == "requested" || status == "pending"

    val statusLabelBn: String
        get() = when {
            conclusion == "success" -> "সম্পন্ন! (ডাউনলোড প্রস্তুত)"
            conclusion == "failure" -> "ব্যর্থ হয়েছে"
            conclusion == "cancelled" -> "বাতিল করা হয়েছে"
            status == "in_progress" -> "ক্লাউডে ৬০ FPS রেন্ডার হচ্ছে..."
            status == "queued" || status == "waiting" || status == "requested" || status == "pending" -> "কিউতে আছে..."
            status.isNotBlank() -> status
            else -> "কোনো জব চলছে না"
        }
}

data class CloudSceneItem(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val narration: String,
    val visualPrompt: String,
)

data class CloudRenderTarget(
    val width: Int,
    val height: Int,
    val fps: Int,
) {
    companion object {
        fun resolve(aspect: VideoAspect, resolution: CloudResolutionOption, fpsOption: RenderFpsOption): CloudRenderTarget {
            val w = ((aspect.cloudWidth * resolution.scaleFrom1080).toInt() / 2) * 2
            val h = ((aspect.cloudHeight * resolution.scaleFrom1080).toInt() / 2) * 2
            return CloudRenderTarget(width = w, height = h, fps = fpsOption.fps)
        }
    }
}
