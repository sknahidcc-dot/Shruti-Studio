package com.example.domain.model

data class SrtCue(
    val id: Long,
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

enum class IssueSeverity {
    WARNING,
    ERROR,
}

data class SyncIssue(
    val cueIndex: Int,
    val severity: IssueSeverity,
    val messageBn: String,
)

data class SyncReport(
    val healthScore: Int,
    val issues: List<SyncIssue>,
    val totalCues: Int,
    val coveredDurationMs: Long,
    val audioDurationMs: Long,
)

data class AudioTrackInfo(
    val localPath: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
)

enum class AiTranscribeMode(
    val id: String,
    val labelBn: String,
    val descriptionBn: String,
) {
    BENGALI_TRANSCRIBE(
        id = "bn_transcribe",
        labelBn = "বাংলা ট্রান্সক্রিপশন",
        descriptionBn = "অডিওর বাংলা কথা হুবহু টাইমকোডসহ SRT করবে",
    ),
    TRANSLATE_TO_BENGALI(
        id = "translate_bn",
        labelBn = "বাংলায় অনুবাদ",
        descriptionBn = "যেকোনো ভাষার অডিও শুনে প্রাকৃতিক বাংলা সাবটাইটেল তৈরি করবে",
    ),
    STORYTELLING_SUBTITLES(
        id = "story_bn",
        labelBn = "গল্পের মতো বিভাজন",
        descriptionBn = "পড়ার সুবিধার্থে ছোট ও ছন্দময় লাইনে বাংলা SRT সাজাবে",
    ),
}

data class VoicePersona(
    val id: String,
    val nameBn: String,
    val toneBn: String,
    val descriptionBn: String,
)

object VoiceCatalog {
    val personas = listOf(
        VoicePersona("Kore", "কোর (Kore)", "উষ্ণ ও শান্ত", "গল্প ও অডিওবুকের জন্য দারুণ স্বাভাবিক কণ্ঠ"),
        VoicePersona("Charon", "ক্যারন (Charon)", "গভীর ও গম্ভীর", "রহস্য, ইতিহাস ও ডকুমেন্টারি ধারাভাষ্যে উপযুক্ত"),
        VoicePersona("Aoede", "আওইডি (Aoede)", "মধুর ও প্রাণবন্ত", "আবেগপূর্ণ গল্প ও কবিতা আবৃত্তির জন্য আদর্শ"),
        VoicePersona("Fenrir", "ফেনরির (Fenrir)", "শক্তিশালী ও নাটকীয়", "থ্রিলার, অ্যাডভেঞ্চার ও রোমাঞ্চকর বর্ণনায় দারুণ"),
        VoicePersona("Puck", "পাক (Puck)", "উজ্জ্বল ও বন্ধুত্বপূর্ণ", "পডকাস্ট, ব্যাখ্যা ও মজার গল্প বলার জন্য মানানসই"),
        VoicePersona("Leda", "লিডা (Leda)", "নরম ও স্নেহশীল", "শান্ত রাতের গল্প ও অনুপ্রেরণামূলক কথার জন্য সেরা"),
    )
}

enum class StoryStyle(
    val id: String,
    val labelBn: String,
    val directorNote: String,
) {
    WARM_STORY(
        id = "warm_story",
        labelBn = "গল্প বলা",
        directorNote = "Speak like an expressive, warm Bengali audiobook storyteller. Use natural breathing pauses between sentences, gentle warmth, crisp Bengali pronunciation, and an engaging human rhythm.",
    ),
    EMOTIONAL(
        id = "emotional",
        labelBn = "আবেগপূর্ণ ও মর্মস্পর্শী",
        directorNote = "Speak with deep heartfelt emotion, empathy, and poignant Bengali storytelling warmth. Let emotional lines breathe naturally with soft sighs, tender pacing, and subtle rises and falls in tone.",
    ),
    DRAMATIC(
        id = "dramatic",
        labelBn = "রহস্য ও নাটকীয়",
        directorNote = "Speak with dramatic suspense and cinematic storytelling tension. Slow down slightly before pivotal revelations, add atmospheric pauses, keeping Bengali diction clear and gripping.",
    ),
    ROMANTIC(
        id = "romantic",
        labelBn = "রোমান্টিক ও কোমল",
        directorNote = "Speak with gentle tenderness, soft intimacy, and warm poetic grace like narrating a heartfelt Bengali love story late at night.",
    ),
    INSPIRING(
        id = "inspiring",
        labelBn = "অনুপ্রেরণামূলক",
        directorNote = "Speak with uplifting warmth, sincere confidence, and rising motivational energy that moves the listener deeply.",
    ),
    DOCUMENTARY(
        id = "documentary",
        labelBn = "শান্ত ধারাভাষ্য",
        directorNote = "Speak in a calm, composed, authoritative documentary narrator voice with steady measured pacing and clean pauses.",
    ),
    POETIC(
        id = "poetic",
        labelBn = "কাব্যিক আবৃত্তি",
        directorNote = "Recite softly and poetically with melodic cadence, emotional delicacy, and lingering pauses between lines.",
    ),
    JOYFUL(
        id = "joyful",
        labelBn = "প্রাণবন্ত ও আনন্দময়",
        directorNote = "Speak brightly with a natural smile in your voice, lively energy, and warm friendly Bengali storytelling charm.",
    ),
}

enum class EmotionIntensity(
    val id: String,
    val labelBn: String,
    val pacingNote: String,
) {
    SOFT(
        id = "soft",
        labelBn = "শান্ত ও ধীর",
        pacingNote = "Keep delivery slow, soft, gentle, and soothing with slightly longer thoughtful pauses.",
    ),
    NATURAL(
        id = "natural",
        labelBn = "স্বাভাবিক আবেগ",
        pacingNote = "Use balanced, realistic human storytelling pacing and natural emotional expression.",
    ),
    HIGH(
        id = "high",
        labelBn = "গভীর আবেগ",
        pacingNote = "Amplify emotional expressiveness, vocal warmth, dramatic phrasing, and vivid storytelling dynamics without shouting or distorting.",
    ),
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Loading(val messageBn: String) : AiTaskState
    data class Streaming(val statusBn: String, val previewText: String = "") : AiTaskState
    data class Success(val messageBn: String) : AiTaskState
    data class Error(val messageBn: String) : AiTaskState
}

data class SavedProject(
    val id: Long,
    val title: String,
    val audioPath: String?,
    val audioName: String?,
    val audioMimeType: String?,
    val audioDurationMs: Long,
    val cueCount: Int,
    val cuesJson: String,
    val updatedAtMs: Long,
)

data class GeneratedVoiceClip(
    val id: Long,
    val title: String,
    val scriptText: String,
    val voiceId: String,
    val voiceLabelBn: String,
    val styleLabelBn: String,
    val filePath: String,
    val durationMs: Long,
    val createdAtMs: Long,
    val srtJson: String = "",
)

enum class VoiceMode(val labelBn: String) {
    SOLO("একক কণ্ঠ (Solo)"),
    DRAMA("ডায়ালগ / নাটক (Multi)"),
}

data class DialogueLine(
    val speaker: String,
    val text: String,
)

enum class SubtitleExportFormat(
    val extension: String,
    val mimeType: String,
    val labelBn: String,
) {
    SRT("srt", "application/x-subrip", "SRT (.srt)"),
    VTT("vtt", "text/vtt", "WebVTT (.vtt)"),
    LRC("lrc", "text/plain", "LRC (.lrc)"),
    TXT("txt", "text/plain", "Plain Text (.txt)"),
}

data class CreatorContentPack(
    val hooks: List<String>,
    val titles: List<String>,
    val description: String,
    val hashtags: List<String>,
    val chapters: List<String>,
    val thumbnailIdeas: List<String>,
) {
    fun toFormattedText(): String = buildString {
        if (hooks.isNotEmpty()) {
            appendLine("🎬 ভিডিও হুক (প্রথম ৩ সেকেন্ড):")
            hooks.forEachIndexed { i, h -> appendLine("${i + 1}. $h") }
            appendLine()
        }
        if (titles.isNotEmpty()) {
            appendLine("🔥 আকর্ষণীয় টাইটেল:")
            titles.forEachIndexed { i, t -> appendLine("${i + 1}. $t") }
            appendLine()
        }
        if (description.isNotBlank()) {
            appendLine("📝 SEO ডেসক্রিপশন:")
            appendLine(description.trim())
            appendLine()
        }
        if (chapters.isNotEmpty()) {
            appendLine("⏱️ YouTube Chapters:")
            chapters.forEach { appendLine(it) }
            appendLine()
        }
        if (thumbnailIdeas.isNotEmpty()) {
            appendLine("🖼️ থাম্বনেইল আইডিয়া:")
            thumbnailIdeas.forEachIndexed { i, idea -> appendLine("${i + 1}. $idea") }
            appendLine()
        }
        if (hashtags.isNotEmpty()) {
            appendLine("🏷️ হ্যাশট্যাগ:")
            appendLine(hashtags.joinToString(" ") { if (it.startsWith("#")) it else "#$it" })
        }
    }.trim()
}

data class ChatAttachment(
    val id: Long,
    val displayName: String,
    val mimeType: String,
    val isTextFile: Boolean,
    val textContent: String = "",
    val binaryBytes: ByteArray = ByteArray(0),
)

data class StudioChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val attachmentLabels: List<String> = emptyList(),
    val modelUsed: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
)

enum class AppDestination(val route: String) {
    SYNC_EDITOR("sync_editor"),
    VOICE_STUDIO("voice_studio"),
    VIDEO_MAKER("video_maker"),
    PROJECTS("projects"),
    SETTINGS("settings"),
}
