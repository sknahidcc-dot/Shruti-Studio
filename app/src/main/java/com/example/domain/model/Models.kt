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
        directorNote = "Read like an expressive, warm Bengali audiobook storyteller. Use natural breathing pauses between sentences, gentle emotional warmth, clear Bengali pronunciation, and a captivating rhythm.",
    ),
    DRAMATIC(
        id = "dramatic",
        labelBn = "নাটকীয় ও রহস্য",
        directorNote = "Read with dramatic suspense and cinematic storytelling intensity. Slow down slightly at key moments, add subtle tension and thoughtful pauses, keeping Bengali diction crisp and natural.",
    ),
    DOCUMENTARY(
        id = "documentary",
        labelBn = "শান্ত ধারাভাষ্য",
        directorNote = "Read in a calm, authoritative, and crystal-clear documentary narrator tone with steady pacing and respectful pauses.",
    ),
    POETIC(
        id = "poetic",
        labelBn = "কাব্যিক ও কোমল",
        directorNote = "Read softly and poetically with emotional delicacy, melodic cadence, and gentle pauses that let every image linger.",
    ),
    NEWS(
        id = "news",
        labelBn = "স্পষ্ট সংবাদ পাঠ",
        directorNote = "Read in a crisp, confident, balanced broadcast presenter tone with clear articulation and brisk natural cadence.",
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
)

enum class AppDestination(val route: String) {
    SYNC_EDITOR("sync_editor"),
    VOICE_STUDIO("voice_studio"),
    PROJECTS("projects"),
}
