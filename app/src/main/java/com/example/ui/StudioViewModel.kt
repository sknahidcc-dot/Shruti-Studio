package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.data.ai.AiProvider
import com.example.data.ai.ApiKeyEntry
import com.example.data.ai.ApiKeyManager
import com.example.data.ai.ApiKeyStatus
import com.example.data.ai.DirectGeminiRestClient
import com.example.data.ai.MultiProviderAiClient
import com.example.data.ai.StudioAiRepository
import com.example.data.audio.AudioPlayerController
import com.example.data.audio.AudioTrimmer
import com.example.data.audio.FileStorageHelper
import com.example.data.audio.VideoAudioExtractor
import com.example.data.audio.WaveformExtractor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import com.example.data.cloud.BackgroundLayerPreset
import com.example.data.cloud.CloudJobStatus
import com.example.data.cloud.CloudRenderClient
import com.example.data.cloud.CloudRepoBootstrap
import com.example.data.cloud.CloudRenderEngine
import com.example.data.cloud.CloudRenderSettings
import com.example.data.cloud.CloudResolutionOption
import com.example.data.cloud.CloudSceneItem
import com.example.data.cloud.CloudTemplateGenerator
import com.example.data.cloud.RenderFpsOption
import com.example.data.local.CharacterProfile
import com.example.data.local.LocalStudioRepository
import com.example.data.local.ManagedOutputFile
import com.example.data.local.ProjectBackupManager
import com.example.data.local.StudioBackupPayload
import com.example.data.local.StudioDatabase
import com.example.data.local.StudioDefaults
import com.example.data.local.StudioFileManager
import com.example.data.local.StudioPreferences
import com.example.data.local.VideoSkillPreset
import com.example.data.video.HtmlAnimationRenderer
import com.example.data.video.LocalVideoRenderer
import com.example.data.video.StudioBgPreset
import com.example.data.video.VideoAspect
import com.example.data.video.VideoRenderConfig
import com.example.data.video.VideoSubtitleStyle
import com.example.domain.audio.AudioDramaParser
import com.example.domain.model.AiTaskState
import com.example.domain.model.AiTranscribeMode
import com.example.domain.model.AppDestination
import com.example.domain.model.AudioTrackInfo
import com.example.domain.model.ChatAttachment
import com.example.domain.model.CreatorContentPack
import com.example.domain.model.EmotionIntensity
import com.example.domain.model.GeneratedVoiceClip
import com.example.domain.model.SavedProject
import com.example.domain.model.SrtCue
import com.example.domain.model.StoryStyle
import com.example.domain.model.StudioChatMessage
import com.example.domain.model.SubtitleExportFormat
import com.example.domain.model.SyncReport
import com.example.domain.model.VoiceCatalog
import com.example.domain.model.VoiceMode
import com.example.domain.model.VoicePersona
import com.example.domain.srt.SrtEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "StudioViewModel"

data class StudioUiState(
    val currentTab: AppDestination = AppDestination.SYNC_EDITOR,
    val projectId: Long = 0L,
    val projectTitle: String = "নতুন প্রজেক্ট",
    val audioTrack: AudioTrackInfo? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val isExtractingWaveform: Boolean = false,
    val cues: List<SrtCue> = emptyList(),
    val srtFileName: String = "bangla_subtitles.srt",
    val totalOffsetMs: Long = 0L,
    val autoScrollEnabled: Boolean = true,
    val loopingCueId: Long? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val syncAiState: AiTaskState = AiTaskState.Idle,
    val selectedTranscribeMode: AiTranscribeMode = AiTranscribeMode.BENGALI_TRANSCRIBE,
    val editingCue: SrtCue? = null,
    val showSyncReportDialog: Boolean = false,
    val showAiTranscribeSheet: Boolean = false,
    val showAudioTrimSheet: Boolean = false,
    val isTrimmingAudio: Boolean = false,
    val trimStatusText: String = "",
    val isExportingAudioMp3: Boolean = false,
    // Voice Studio state
    val storyTitle: String = "",
    val storyScript: String = "",
    val selectedVoice: VoicePersona = VoiceCatalog.personas.first(),
    val selectedStyle: StoryStyle = StoryStyle.EMOTIONAL,
    val selectedIntensity: EmotionIntensity = EmotionIntensity.NATURAL,
    val voiceMode: VoiceMode = VoiceMode.SOLO,
    val detectedSpeakers: List<String> = emptyList(),
    val speakerVoiceMap: Map<String, VoicePersona> = emptyMap(),
    val voiceAiState: AiTaskState = AiTaskState.Idle,
    val scriptEnhanceState: AiTaskState = AiTaskState.Idle,
    val latestGeneratedClip: GeneratedVoiceClip? = null,
    val activeClipPlaybackPath: String? = null,
    val activeClipPeaks: List<Float> = emptyList(),
    // Creator Content Pack & Export
    val creatorPack: CreatorContentPack? = null,
    val creatorPackState: AiTaskState = AiTaskState.Idle,
    val showExportFormatSheet: Boolean = false,
    // API key testing
    val testingApiKeyId: String? = null,
    // Cloud-First 60 FPS Studio state (ZERO heavy local CPU/RAM rendering by default!)
    val videoRenderMode: VideoRenderMode = VideoRenderMode.CLOUD_60FPS,
    val cloudEngine: CloudRenderEngine = CloudRenderEngine.HTML_PLAYWRIGHT,
    val cloudFps: RenderFpsOption = RenderFpsOption.FPS_60,
    val cloudResolution: CloudResolutionOption = CloudResolutionOption.RES_1080P,
    val cloudGeneratedCode: String = "",
    val cloudCodeModelUsed: String = "",
    val isGeneratingCloudCode: Boolean = false,
    val cloudStatusText: String = "",
    val cloudJobs: List<CloudJobStatus> = emptyList(),
    val isCheckingCloudStatus: Boolean = false,
    val isDispatchingCloudJob: Boolean = false,
    val isCancellingCloudJob: Boolean = false,
    val cloudScenes: List<CloudSceneItem> = emptyList(),
    val isGeneratingScenes: Boolean = false,
    val showLightWebPreview: Boolean = false,
    val managedFiles: List<ManagedOutputFile> = emptyList(),
    val videoImageUris: List<Uri> = emptyList(),
    val videoBgPreset: StudioBgPreset = StudioBgPreset.OBSIDIAN_GOLD,
    val videoAspect: VideoAspect = VideoAspect.REELS_9_16,
    val videoSubtitleStyle: VideoSubtitleStyle = VideoSubtitleStyle.BOXED,
    val videoShowWaveform: Boolean = true,
    val videoEnableKenBurns: Boolean = true,
    val animationPrompt: String = "",
    val animationHtml: String = "",
    val animationModelUsed: String = "",
    val isGeneratingAnimation: Boolean = false,
    val animationStatusText: String = "",
    val showAnimationCodeEditor: Boolean = false,
    val isRenderingVideo: Boolean = false,
    val videoRenderProgress: Float = 0f,
    val videoRenderStatus: String = "",
    val renderedVideoPath: String? = null,
    // Free AI Creator Chat state
    val showStudioChatSheet: Boolean = false,
    val chatMessages: List<StudioChatMessage> = emptyList(),
    val pendingChatAttachments: List<ChatAttachment> = emptyList(),
    val isChatSending: Boolean = false,
    val chatStatusText: String = "",
    val lastUsedModel: String = "",
)

enum class VideoRenderMode(val labelBn: String) {
    CLOUD_60FPS("ক্লাউড 60 FPS (ফোনে ০ চাপ)"),
    ANIMATION_2D("ঐচ্ছিক HTML/SVG"),
    GALLERY_IMAGES("ঐচ্ছিক গ্যালারি ছবি"),
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val context get() = getApplication<Application>()
    val apiKeyManager = ApiKeyManager(application)
    val studioPreferences = StudioPreferences(application)
    private val aiRepository = StudioAiRepository(apiKeyManager, studioPreferences)
    private val localRepo = LocalStudioRepository(StudioDatabase.getInstance(application).studioDao())

    val syncPlayer = AudioPlayerController(viewModelScope)
    val voicePreviewPlayer = AudioPlayerController(viewModelScope)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val undoStack = ArrayDeque<List<SrtCue>>()
    private val redoStack = ArrayDeque<List<SrtCue>>()
    private var activeSyncAiJob: Job? = null
    private var activeVoiceAiJob: Job? = null
    private var activeVideoRenderJob: Job? = null

    val savedProjects: StateFlow<List<SavedProject>> = localRepo.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceClips: StateFlow<List<GeneratedVoiceClip>> = localRepo.observeVoiceClips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val apiKeys: StateFlow<List<ApiKeyEntry>> = apiKeyManager.entries
    val activeApiKeyId: StateFlow<String?> = apiKeyManager.activeKeyId
    val autoFailover: StateFlow<Boolean> = apiKeyManager.autoFailover
    val studioDefaults: StateFlow<StudioDefaults> = studioPreferences.defaults
    val videoSkills: StateFlow<List<VideoSkillPreset>> = studioPreferences.skills
    val characterProfiles: StateFlow<List<CharacterProfile>> = studioPreferences.characters
    val backgroundLayers: StateFlow<List<BackgroundLayerPreset>> = studioPreferences.backgroundLayers
    val activeBgLayerId: StateFlow<String?> = studioPreferences.activeBgLayerId
    val cloudSettings: StateFlow<CloudRenderSettings> = studioPreferences.cloudSettings

    private val _hasGitHubToken = MutableStateFlow(apiKeyManager.hasGitHubToken())
    val hasGitHubToken: StateFlow<Boolean> = _hasGitHubToken.asStateFlow()

    init {
        val defVoiceId = studioPreferences.defaults.value.defaultVoiceId
        val matchedPersona = VoiceCatalog.personas.firstOrNull { it.id == defVoiceId }
        val savedCloud = studioPreferences.cloudSettings.value
        _uiState.update {
            it.copy(
                selectedVoice = matchedPersona ?: it.selectedVoice,
                cloudEngine = CloudRenderEngine.fromId(savedCloud.defaultCloudEngine),
                cloudFps = if (savedCloud.defaultFps == 30) RenderFpsOption.FPS_30 else RenderFpsOption.FPS_60,
                cloudResolution = if (savedCloud.defaultResolution == CloudResolutionOption.RES_720P.id) {
                    CloudResolutionOption.RES_720P
                } else {
                    CloudResolutionOption.RES_1080P
                },
            )
        }
        refreshManagedFiles()
    }

    val activeCueIndex: StateFlow<Int> = combine(
        _uiState,
        syncPlayer.positionMs,
    ) { state, posMs ->
        SrtEngine.findActiveCueIndex(state.cues, posMs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), -1)

    val syncReport: StateFlow<SyncReport> = combine(
        _uiState,
        syncPlayer.durationMs,
    ) { state, dur ->
        val effectiveDur = if (dur > 0L) dur else state.audioTrack?.durationMs ?: 0L
        SrtEngine.analyzeSync(state.cues, effectiveDur)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SyncReport(100, emptyList(), 0, 0L, 0L),
    )

    fun selectTab(tab: AppDestination) {
        val safeTab = when (tab) {
            AppDestination.SYNC_EDITOR,
            AppDestination.VOICE_STUDIO,
            AppDestination.SETTINGS -> tab
            AppDestination.VIDEO_MAKER,
            AppDestination.PROJECTS -> AppDestination.SYNC_EDITOR
        }
        if (safeTab != AppDestination.SYNC_EDITOR && syncPlayer.isPlaying.value) {
            syncPlayer.pause()
        }
        if (safeTab != AppDestination.VOICE_STUDIO && voicePreviewPlayer.isPlaying.value) {
            voicePreviewPlayer.pause()
        }
        _uiState.update { it.copy(currentTab = safeTab) }
        if (
            safeTab == AppDestination.SETTINGS &&
            studioPreferences.cloudSettings.value.isGitHubConfigured &&
            !_uiState.value.isCheckingCloudStatus &&
            !_uiState.value.isDispatchingCloudJob
        ) {
            refreshCloudJobs()
        }
    }

    fun importAudio(uri: Uri) {
        viewModelScope.launch {
            try {
                voicePreviewPlayer.pause()
                val track = FileStorageHelper.importAudioUri(context, uri)
                val loadedDuration = syncPlayer.loadFile(track.localPath)
                val resolvedTrack = track.copy(
                    durationMs = if (loadedDuration > 0L) loadedDuration else track.durationMs
                )
                val suggestedTitle = track.displayName.substringBeforeLast('.').ifBlank { "নতুন প্রজেক্ট" }
                _uiState.update {
                    it.copy(
                        audioTrack = resolvedTrack,
                        projectTitle = if (it.cues.isEmpty() || it.projectId == 0L) suggestedTitle else it.projectTitle,
                        srtFileName = "${suggestedTitle}.srt",
                        waveformPeaks = emptyList(),
                        isExtractingWaveform = true,
                        loopingCueId = null,
                        syncAiState = AiTaskState.Idle,
                    )
                }
                emitMessage("অডিও লোড হয়েছে: ${track.displayName}")
                val peaks = WaveformExtractor.extractPeaks(resolvedTrack.localPath, bucketCount = 128)
                _uiState.update {
                    it.copy(waveformPeaks = peaks, isExtractingWaveform = false)
                }
                persistCurrentProject()
            } catch (e: Exception) {
                Log.e(TAG, "Audio import failed", e)
                _uiState.update { it.copy(isExtractingWaveform = false) }
                emitMessage("অডিও লোড করা যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}")
            }
        }
    }

    fun importVideoForSrt(uri: Uri) {
        viewModelScope.launch {
            try {
                voicePreviewPlayer.pause()
                val name = FileStorageHelper.queryDisplayName(context, uri) ?: "video.mp4"
                _uiState.update {
                    it.copy(
                        isExtractingWaveform = true,
                        syncAiState = AiTaskState.Loading("ভিডিও থেকে অডিও আলাদা করা হচ্ছে..."),
                    )
                }
                val track = VideoAudioExtractor.extractAudioFromVideoUri(context, uri, name)
                val loadedDuration = syncPlayer.loadFile(track.localPath)
                val resolvedTrack = track.copy(
                    durationMs = if (loadedDuration > 0L) loadedDuration else track.durationMs
                )
                val suggestedTitle = name.substringBeforeLast('.').ifBlank { "ভিডিও প্রজেক্ট" }
                _uiState.update {
                    it.copy(
                        audioTrack = resolvedTrack,
                        projectTitle = suggestedTitle,
                        srtFileName = "${suggestedTitle}.srt",
                        waveformPeaks = emptyList(),
                        loopingCueId = null,
                        syncAiState = AiTaskState.Success("ভিডিও থেকে অডিও প্রস্তুত! এখন 'AI বাংলা SRT', 'অডিও কাটুন' বা 'MP3 সেভ' ব্যবহার করুন।"),
                    )
                }
                val peaks = WaveformExtractor.extractPeaks(resolvedTrack.localPath, bucketCount = 128)
                _uiState.update { it.copy(waveformPeaks = peaks, isExtractingWaveform = false) }
                persistCurrentProject()
                emitMessage("ভিডিও থেকে অডিও আলাদা হয়েছে! MP3 সেভ করতে পারবেন।")
            } catch (e: Exception) {
                Log.e(TAG, "Video extraction failed", e)
                _uiState.update {
                    it.copy(
                        isExtractingWaveform = false,
                        syncAiState = AiTaskState.Error(e.localizedMessage ?: "ভিডিও থেকে অডিও বের করা যায়নি।"),
                    )
                }
            }
        }
    }

    fun importSrt(uri: Uri) {
        viewModelScope.launch {
            try {
                val (fileName, rawText) = FileStorageHelper.readTextFromUri(context, uri)
                val parsed = SrtEngine.parse(rawText)
                if (parsed.isEmpty()) {
                    emitMessage("ফাইলটিতে সঠিক SRT টাইমকোড পাওয়া যায়নি।")
                    return@launch
                }
                pushUndoSnapshot()
                _uiState.update {
                    it.copy(
                        cues = parsed,
                        srtFileName = fileName,
                        totalOffsetMs = 0L,
                        loopingCueId = null,
                    )
                }
                emitMessage("${parsed.size}টি সাবটাইটেল লাইন লোড হয়েছে")
                persistCurrentProject()
            } catch (e: Exception) {
                Log.e(TAG, "SRT import failed", e)
                emitMessage("SRT পড়া যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}")
            }
        }
    }

    fun exportSrtToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val srtText = SrtEngine.format(_uiState.value.cues)
                if (srtText.isBlank()) {
                    emitMessage("সেভ করার মতো কোনো সাবটাইটেল নেই।")
                    return@launch
                }
                FileStorageHelper.writeTextToUri(context, uri, srtText)
                emitMessage("SRT ফাইল সফলভাবে সংরক্ষিত হয়েছে!")
            } catch (e: Exception) {
                Log.e(TAG, "SRT export failed", e)
                emitMessage("সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "অজানা ত্রুটি"}")
            }
        }
    }

    fun shareCurrentSrt() {
        val srtText = SrtEngine.format(_uiState.value.cues)
        if (srtText.isBlank()) {
            emitMessage("শেয়ার করার মতো কোনো সাবটাইটেল নেই।")
            return
        }
        try {
            FileStorageHelper.shareSrtContent(context, _uiState.value.srtFileName, srtText)
        } catch (e: Exception) {
            Log.e(TAG, "Share SRT failed", e)
            emitMessage("শেয়ার করা যায়নি")
        }
    }

    fun exportVoiceClipToUri(filePath: String, uri: Uri) {
        viewModelScope.launch {
            try {
                FileStorageHelper.copyFileToUri(context, filePath, uri)
                val ext = if (filePath.endsWith(".mp3", ignoreCase = true)) ".mp3" else ".wav"
                emitMessage("ভয়েস অডিও ($ext) সংরক্ষিত হয়েছে!")
            } catch (e: Exception) {
                Log.e(TAG, "Export voice failed", e)
                emitMessage("অডিও সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun setShowExportFormatSheet(show: Boolean) {
        _uiState.update { it.copy(showExportFormatSheet = show) }
    }

    fun exportSubtitleFormat(format: SubtitleExportFormat, uri: Uri) {
        viewModelScope.launch {
            try {
                val cues = _uiState.value.cues
                if (cues.isEmpty()) {
                    emitMessage("সেভ করার মতো কোনো সাবটাইটেল নেই।")
                    return@launch
                }
                val content = when (format) {
                    SubtitleExportFormat.SRT -> SrtEngine.format(cues)
                    SubtitleExportFormat.VTT -> SrtEngine.formatVtt(cues)
                    SubtitleExportFormat.LRC -> SrtEngine.formatLrc(cues)
                    SubtitleExportFormat.TXT -> SrtEngine.formatPlainText(cues)
                }
                FileStorageHelper.writeTextToUri(context, uri, content)
                emitMessage("${format.labelBn} ফাইল সফলভাবে সংরক্ষিত হয়েছে!")
            } catch (e: Exception) {
                emitMessage("সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun shareSubtitleFormat(format: SubtitleExportFormat) {
        val cues = _uiState.value.cues
        if (cues.isEmpty()) {
            emitMessage("শেয়ার করার মতো কোনো সাবটাইটেল নেই।")
            return
        }
        val base = _uiState.value.srtFileName.substringBeforeLast('.').ifBlank { "bangla_subtitles" }
        val content = when (format) {
            SubtitleExportFormat.SRT -> SrtEngine.format(cues)
            SubtitleExportFormat.VTT -> SrtEngine.formatVtt(cues)
            SubtitleExportFormat.LRC -> SrtEngine.formatLrc(cues)
            SubtitleExportFormat.TXT -> SrtEngine.formatPlainText(cues)
        }
        try {
            FileStorageHelper.shareTextFile(
                context = context,
                fileName = "$base.${format.extension}",
                text = content,
                mimeType = format.mimeType,
                chooserTitle = "${format.labelBn} শেয়ার করুন",
            )
        } catch (_: Exception) {
            emitMessage("শেয়ার করা যায়নি")
        }
    }

    fun applyReelsCaptionFormat() {
        val current = _uiState.value.cues
        if (current.isEmpty()) return
        pushUndoSnapshot()
        val reelsCues = SrtEngine.splitToNaturalShortCues(
            cues = current,
            maxWords = 6,
            maxChars = 40,
            maxDurationMs = 4_200L,
            wrapAtChars = 22,
        )
        _uiState.update { it.copy(cues = reelsCues, showExportFormatSheet = false) }
        persistCurrentProject()
        emitMessage("রিলস ফরম্যাটে ${reelsCues.size}টি ছোট (১–২ লাইন) সাবটাইটেল তৈরি হয়েছে!")
    }

    fun applyYouTubeCaptionFormat() {
        val current = _uiState.value.cues
        if (current.isEmpty()) return
        pushUndoSnapshot()
        val ytCues = SrtEngine.convertToYouTubeFormat(current, maxCharsPerLine = 40)
        _uiState.update { it.copy(cues = ytCues, showExportFormatSheet = false) }
        persistCurrentProject()
        emitMessage("YouTube ফরম্যাটে ২-লাইনের পরিচ্ছন্ন সাবটাইটেল সাজানো হয়েছে!")
    }

    fun shareVoiceClip(clip: GeneratedVoiceClip) {
        try {
            FileStorageHelper.shareAudioFile(context, clip.filePath, clip.title)
        } catch (e: Exception) {
            emitMessage("অডিও শেয়ার করা যায়নি")
        }
    }

    fun shiftAllCues(offsetMs: Long) {
        if (_uiState.value.cues.isEmpty()) return
        pushUndoSnapshot()
        val shifted = SrtEngine.shiftAll(_uiState.value.cues, offsetMs)
        _uiState.update {
            it.copy(
                cues = shifted,
                totalOffsetMs = it.totalOffsetMs + offsetMs,
            )
        }
        val label = if (offsetMs >= 0) "+${offsetMs}ms" else "${offsetMs}ms"
        emitMessage("সব সাবটাইটেল $label সরানো হয়েছে")
        persistCurrentProject()
    }

    fun resetOffset() {
        val delta = -_uiState.value.totalOffsetMs
        if (delta == 0L || _uiState.value.cues.isEmpty()) return
        pushUndoSnapshot()
        val shifted = SrtEngine.shiftAll(_uiState.value.cues, delta)
        _uiState.update {
            it.copy(cues = shifted, totalOffsetMs = 0L)
        }
        emitMessage("অফসেট রিসেট করা হয়েছে")
        persistCurrentProject()
    }

    fun toggleAutoScroll() {
        _uiState.update { it.copy(autoScrollEnabled = !it.autoScrollEnabled) }
    }

    fun toggleLoopCue(cue: SrtCue) {
        if (_uiState.value.loopingCueId == cue.id) {
            syncPlayer.clearLoopRange()
            _uiState.update { it.copy(loopingCueId = null) }
            emitMessage("লুপ বন্ধ হয়েছে")
        } else {
            syncPlayer.setLoopRange(cue.startMs, cue.endMs)
            syncPlayer.seekTo(cue.startMs)
            if (!syncPlayer.isPlaying.value) {
                syncPlayer.play()
            }
            _uiState.update { it.copy(loopingCueId = cue.id) }
            emitMessage("লাইন #${cue.index} লুপ চালু হয়েছে")
        }
    }

    fun jumpToCue(cue: SrtCue) {
        syncPlayer.seekTo(cue.startMs)
        if (_uiState.value.loopingCueId != null && _uiState.value.loopingCueId != cue.id) {
            syncPlayer.clearLoopRange()
            _uiState.update { it.copy(loopingCueId = null) }
        }
    }

    fun addCueAtCurrentPosition() {
        pushUndoSnapshot()
        val now = syncPlayer.positionMs.value
        val total = syncPlayer.durationMs.value.takeIf { it > 0L } ?: (now + 3000L)
        val end = (now + 2500L).coerceAtMost(total.coerceAtLeast(now + 1000L))
        val newCue = SrtCue(
            id = SrtEngine.nextId(),
            index = _uiState.value.cues.size + 1,
            startMs = now,
            endMs = end,
            text = "নতুন সাবটাইটেল লাইন",
        )
        val updated = SrtEngine.renumber((_uiState.value.cues + newCue).sortedBy { it.startMs })
        _uiState.update { it.copy(cues = updated, editingCue = updated.firstOrNull { c -> c.id == newCue.id }) }
        persistCurrentProject()
    }

    fun openCueEditor(cue: SrtCue) {
        _uiState.update { it.copy(editingCue = cue) }
    }

    fun dismissCueEditor() {
        _uiState.update { it.copy(editingCue = null) }
    }

    fun saveEditedCue(
        updatedCue: SrtCue,
        cascadeFollowing: Boolean = true,
        gapMs: Long = 1000L,
    ) {
        if (updatedCue.endMs <= updatedCue.startMs) {
            emitMessage("শেষ সময় অবশ্যই শুরুর সময়ের চেয়ে বড় হতে হবে")
            return
        }
        pushUndoSnapshot()
        val updatedList = SrtEngine.updateCueWithCascade(
            cues = _uiState.value.cues,
            updatedCue = updatedCue,
            cascadeFollowing = cascadeFollowing,
            minGapMs = gapMs,
        )
        _uiState.update { it.copy(cues = updatedList, editingCue = null) }
        if (cascadeFollowing) {
            emitMessage("টাইমস্ট্যাম্প ও পরের লাইনগুলো অটো আপডেট হয়েছে!")
        }
        persistCurrentProject()
    }

    // --- Audio Trim / Crop & Video → MP3 Export ---

    fun openAudioTrimSheet() {
        val track = _uiState.value.audioTrack
        if (track == null || !File(track.localPath).exists()) {
            emitMessage("আগে একটি অডিও বা ভিডিও ফাইল ইমপোর্ট করুন।")
            return
        }
        syncPlayer.pause()
        syncPlayer.clearLoopRange()
        _uiState.update {
            it.copy(
                showAudioTrimSheet = true,
                loopingCueId = null,
                trimStatusText = "",
            )
        }
    }

    fun dismissAudioTrimSheet() {
        if (_uiState.value.isTrimmingAudio) return
        syncPlayer.clearLoopRange()
        syncPlayer.pause()
        _uiState.update { it.copy(showAudioTrimSheet = false, trimStatusText = "") }
    }

    fun previewTrimRange(startMs: Long, endMs: Long) {
        syncPlayer.setLoopRange(startMs, endMs)
        syncPlayer.seekTo(startMs)
        syncPlayer.play()
    }

    fun stopTrimPreview() {
        syncPlayer.clearLoopRange()
        syncPlayer.pause()
    }

    fun trimCurrentAudio(
        startMs: Long,
        endMs: Long,
        mode: SrtEngine.AudioTrimMode,
        updateSrt: Boolean,
        onExportMp3PathReady: ((String, String) -> Unit)? = null,
    ) {
        val track = _uiState.value.audioTrack ?: return
        syncPlayer.clearLoopRange()
        syncPlayer.pause()
        _uiState.update {
            it.copy(isTrimmingAudio = true, trimStatusText = "অডিও প্রস্তুত করা হচ্ছে...")
        }
        viewModelScope.launch {
            try {
                val trimmedTrack = AudioTrimmer.trimToMp3(
                    context = context,
                    sourcePath = track.localPath,
                    displayTitle = _uiState.value.projectTitle.ifBlank { track.displayName },
                    startMs = startMs,
                    endMs = endMs,
                    mode = mode,
                    onStatus = { status ->
                        _uiState.update { it.copy(trimStatusText = status) }
                    },
                )

                if (onExportMp3PathReady != null) {
                    _uiState.update { it.copy(isTrimmingAudio = false, trimStatusText = "") }
                    onExportMp3PathReady(trimmedTrack.localPath, trimmedTrack.displayName)
                    emitMessage("কাটা MP3 ফাইল তৈরি! সেভ লোকেশন বেছে নিন।")
                } else {
                    val loadedDuration = syncPlayer.loadFile(trimmedTrack.localPath)
                    val resolvedTrack = trimmedTrack.copy(
                        durationMs = if (loadedDuration > 0L) loadedDuration else trimmedTrack.durationMs
                    )
                    val adjustedCues = if (updateSrt && _uiState.value.cues.isNotEmpty()) {
                        pushUndoSnapshot()
                        SrtEngine.adjustCuesForAudioTrim(_uiState.value.cues, startMs, endMs, mode)
                    } else {
                        _uiState.value.cues
                    }
                    _uiState.update {
                        it.copy(
                            audioTrack = resolvedTrack,
                            cues = adjustedCues,
                            totalOffsetMs = 0L,
                            loopingCueId = null,
                            showAudioTrimSheet = false,
                            isTrimmingAudio = false,
                            trimStatusText = "",
                            isExtractingWaveform = true,
                            waveformPeaks = emptyList(),
                        )
                    }
                    val peaks = WaveformExtractor.extractPeaks(resolvedTrack.localPath, bucketCount = 128)
                    _uiState.update { it.copy(waveformPeaks = peaks, isExtractingWaveform = false) }
                    persistCurrentProject()
                    emitMessage("অডিও কেটে MP3 হিসেবে লোড করা হয়েছে!")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Audio trim failed", e)
                _uiState.update { it.copy(isTrimmingAudio = false, trimStatusText = "") }
                emitMessage("অডিও কাটতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun prepareCurrentAudioMp3AndExport(onReady: (String, String) -> Unit) {
        val track = _uiState.value.audioTrack
        if (track == null || !File(track.localPath).exists()) {
            emitMessage("সেভ করার জন্য আগে একটি অডিও বা ভিডিও লোড করুন।")
            return
        }
        val baseTitle = _uiState.value.projectTitle.ifBlank {
            track.displayName.substringBeforeLast('.')
        }.ifBlank { "shruti_audio" }
        val suggestedName = "${baseTitle}.mp3"

        if (track.localPath.endsWith(".mp3", ignoreCase = true)) {
            onReady(track.localPath, suggestedName)
            return
        }

        _uiState.update {
            it.copy(
                isExportingAudioMp3 = true,
                syncAiState = AiTaskState.Loading("অডিওটি সরাসরি MP3-তে রূপান্তর হচ্ছে..."),
            )
        }
        viewModelScope.launch {
            try {
                val mp3File = AudioTrimmer.convertFileToMp3(
                    context = context,
                    sourcePath = track.localPath,
                    displayTitle = baseTitle,
                    onStatus = { status ->
                        _uiState.update { it.copy(syncAiState = AiTaskState.Streaming(status)) }
                    },
                )
                _uiState.update {
                    it.copy(
                        isExportingAudioMp3 = false,
                        syncAiState = AiTaskState.Success("MP3 প্রস্তুত! ফাইল সেভ করুন।"),
                    )
                }
                onReady(mp3File.absolutePath, suggestedName)
            } catch (e: Exception) {
                Log.e(TAG, "Convert to MP3 failed", e)
                _uiState.update {
                    it.copy(
                        isExportingAudioMp3 = false,
                        syncAiState = AiTaskState.Error(e.localizedMessage ?: "MP3 তৈরি করা যায়নি।"),
                    )
                }
            }
        }
    }

    fun splitCue(cue: SrtCue) {
        pushUndoSnapshot()
        val (first, second) = SrtEngine.splitCue(cue)
        val mutable = _uiState.value.cues.toMutableList()
        val idx = mutable.indexOfFirst { it.id == cue.id }
        if (idx >= 0) {
            mutable.removeAt(idx)
            mutable.add(idx, second)
            mutable.add(idx, first)
        }
        _uiState.update { it.copy(cues = SrtEngine.renumber(mutable), editingCue = null) }
        emitMessage("লাইন #${cue.index} দুই ভাগে ভাগ করা হয়েছে")
        persistCurrentProject()
    }

    fun mergeCueWithNext(cue: SrtCue) {
        val current = _uiState.value.cues
        val idx = current.indexOfFirst { it.id == cue.id }
        if (idx < 0 || idx >= current.lastIndex) {
            emitMessage("পরবর্তী কোনো লাইন নেই মার্জ করার জন্য")
            return
        }
        pushUndoSnapshot()
        val merged = SrtEngine.mergeCues(current[idx], current[idx + 1])
        val mutable = current.toMutableList()
        mutable.removeAt(idx + 1)
        mutable[idx] = merged
        _uiState.update { it.copy(cues = SrtEngine.renumber(mutable), editingCue = null) }
        emitMessage("দুটি লাইন একসাথে মার্জ করা হয়েছে")
        persistCurrentProject()
    }

    fun deleteCue(cue: SrtCue) {
        pushUndoSnapshot()
        val updated = SrtEngine.renumber(_uiState.value.cues.filterNot { it.id == cue.id })
        _uiState.update {
            it.copy(
                cues = updated,
                editingCue = null,
                loopingCueId = if (it.loopingCueId == cue.id) {
                    syncPlayer.clearLoopRange()
                    null
                } else {
                    it.loopingCueId
                },
            )
        }
        emitMessage("সাবটাইটেল লাইন মুছে ফেলা হয়েছে")
        persistCurrentProject()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.cues)
        _uiState.update {
            it.copy(
                cues = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        persistCurrentProject()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.cues)
        _uiState.update {
            it.copy(
                cues = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
            )
        }
        persistCurrentProject()
    }

    fun setTranscribeMode(mode: AiTranscribeMode) {
        _uiState.update { it.copy(selectedTranscribeMode = mode) }
    }

    fun setShowAiTranscribeSheet(show: Boolean) {
        _uiState.update { it.copy(showAiTranscribeSheet = show) }
    }

    fun setShowSyncReportDialog(show: Boolean) {
        _uiState.update { it.copy(showSyncReportDialog = show) }
    }

    fun generateBengaliSrtWithAi() {
        val track = _uiState.value.audioTrack
        if (track == null) {
            emitMessage("আগে একটি অডিও ফাইল ইমপোর্ট করুন।")
            return
        }
        activeSyncAiJob?.cancel()
        val mode = _uiState.value.selectedTranscribeMode
        _uiState.update {
            it.copy(
                showAiTranscribeSheet = false,
                syncAiState = AiTaskState.Loading("অডিও খণ্ডে ভাগ করে প্রস্তুত করা হচ্ছে..."),
            )
        }
        pushUndoSnapshot()
        activeSyncAiJob = viewModelScope.launch {
            try {
                val cues = aiRepository.generateBengaliSrtFromAudio(
                    context = context,
                    track = track,
                    mode = mode,
                    onProgress = { status ->
                        _uiState.update { it.copy(syncAiState = AiTaskState.Streaming(status)) }
                    },
                    onPartialCues = { partial ->
                        _uiState.update {
                            it.copy(
                                cues = partial,
                                totalOffsetMs = 0L,
                                loopingCueId = null,
                            )
                        }
                    },
                )
                _uiState.update {
                    it.copy(
                        cues = cues,
                        totalOffsetMs = 0L,
                        loopingCueId = null,
                        lastUsedModel = aiRepository.currentTextModelId(),
                        syncAiState = AiTaskState.Success("${cues.size}টি বাংলা সাবটাইটেল তৈরি হয়েছে!"),
                    )
                }
                emitMessage("AI ${cues.size}টি বাংলা সাবটাইটেল তৈরি করেছে!")
                persistCurrentProject()
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI SRT generation timed out", e)
                val savedCount = _uiState.value.cues.size
                _uiState.update {
                    it.copy(
                        syncAiState = AiTaskState.Error(
                            if (savedCount > 0) {
                                "একটি অংশে সময় শেষ হয়েছে। এখন পর্যন্ত তৈরি ${savedCount}টি লাইন সংরক্ষিত আছে—আবার চেষ্টা করুন।"
                            } else {
                                "নেটওয়ার্ক ধীর বা সময় বেশি লেগেছে। ইন্টারনেট সংযোগ দেখে আবার চেষ্টা করুন।"
                            }
                        )
                    )
                }
                if (savedCount > 0) persistCurrentProject()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI SRT generation failed", e)
                _uiState.update {
                    it.copy(
                        syncAiState = AiTaskState.Error(e.localizedMessage ?: "বাংলা SRT তৈরি করতে সমস্যা হয়েছে।")
                    )
                }
            } finally {
                activeSyncAiJob = null
            }
        }
    }

    fun polishExistingSrtWithAi() {
        val cues = _uiState.value.cues
        if (cues.isEmpty()) {
            emitMessage("পরিমার্জন করার জন্য আগে SRT আনুন বা তৈরি করুন।")
            return
        }
        activeSyncAiJob?.cancel()
        val duration = syncPlayer.durationMs.value.takeIf { it > 0L }
            ?: _uiState.value.audioTrack?.durationMs ?: 0L
        _uiState.update {
            it.copy(syncAiState = AiTaskState.Loading("বাংলা বানান ও সিঙ্ক পরীক্ষা হচ্ছে..."))
        }
        activeSyncAiJob = viewModelScope.launch {
            try {
                val polished = aiRepository.polishBengaliSrt(
                    cues = cues,
                    audioDurationMs = duration,
                    onProgress = { status ->
                        _uiState.update { it.copy(syncAiState = AiTaskState.Streaming(status)) }
                    },
                )
                pushUndoSnapshot()
                _uiState.update {
                    it.copy(
                        cues = polished,
                        lastUsedModel = aiRepository.currentTextModelId(),
                        syncAiState = AiTaskState.Success("বাংলা বানান ও টাইমিং পরিমার্জিত হয়েছে!"),
                    )
                }
                emitMessage("সাবটাইটেল পরিমার্জিত হয়েছে!")
                persistCurrentProject()
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(syncAiState = AiTaskState.Error("পরিমার্জন করতে সময় বেশি লেগেছে। আবার চেষ্টা করুন।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI polish failed", e)
                _uiState.update {
                    it.copy(syncAiState = AiTaskState.Error(e.localizedMessage ?: "পরিমার্জন ব্যর্থ হয়েছে।"))
                }
            } finally {
                activeSyncAiJob = null
            }
        }
    }

    fun dismissSyncAiBanner() {
        activeSyncAiJob?.cancel()
        activeSyncAiJob = null
        _uiState.update { it.copy(syncAiState = AiTaskState.Idle) }
    }

    fun dismissVoiceAiBanner() {
        activeVoiceAiJob?.cancel()
        activeVoiceAiJob = null
        _uiState.update { it.copy(voiceAiState = AiTaskState.Idle) }
    }

    fun dismissScriptEnhanceBanner() {
        _uiState.update { it.copy(scriptEnhanceState = AiTaskState.Idle) }
    }

    // --- Voice Studio Actions ---

    fun updateStoryTitle(title: String) {
        _uiState.update { it.copy(storyTitle = title) }
    }

    fun updateStoryScript(script: String) {
        val speakers = AudioDramaParser.detectSpeakers(script)
        _uiState.update { state ->
            val updatedMap = state.speakerVoiceMap.toMutableMap()
            speakers.forEachIndexed { idx, speaker ->
                if (!updatedMap.containsKey(speaker)) {
                    updatedMap[speaker] = VoiceCatalog.personas[idx % VoiceCatalog.personas.size]
                }
            }
            state.copy(
                storyScript = script,
                detectedSpeakers = speakers,
                speakerVoiceMap = updatedMap,
            )
        }
    }

    fun selectVoiceMode(mode: VoiceMode) {
        val speakers = AudioDramaParser.detectSpeakers(_uiState.value.storyScript)
        _uiState.update { state ->
            val updatedMap = state.speakerVoiceMap.toMutableMap()
            speakers.forEachIndexed { idx, speaker ->
                if (!updatedMap.containsKey(speaker)) {
                    updatedMap[speaker] = VoiceCatalog.personas[idx % VoiceCatalog.personas.size]
                }
            }
            state.copy(
                voiceMode = mode,
                detectedSpeakers = speakers,
                speakerVoiceMap = updatedMap,
            )
        }
    }

    fun assignSpeakerVoice(speaker: String, persona: VoicePersona) {
        _uiState.update { state ->
            state.copy(speakerVoiceMap = state.speakerVoiceMap + (speaker to persona))
        }
    }

    fun selectVoicePersona(persona: VoicePersona) {
        _uiState.update { it.copy(selectedVoice = persona) }
    }

    fun selectStoryStyle(style: StoryStyle) {
        _uiState.update { it.copy(selectedStyle = style) }
    }

    fun selectEmotionIntensity(intensity: EmotionIntensity) {
        _uiState.update { it.copy(selectedIntensity = intensity) }
    }

    fun importScriptFromCurrentSrt() {
        val text = _uiState.value.cues.joinToString("\n") { it.text.trim() }.trim()
        if (text.isEmpty()) {
            emitMessage("সিঙ্ক এডিটরে কোনো সাবটাইটেল নেই।")
            return
        }
        _uiState.update {
            it.copy(
                storyScript = text,
                storyTitle = it.storyTitle.ifBlank { it.projectTitle },
            )
        }
        emitMessage("SRT টেক্সট ভয়েস স্টুডিওতে আনা হয়েছে")
    }

    fun enhanceScriptWithAi() {
        val script = _uiState.value.storyScript.trim()
        if (script.isEmpty()) {
            emitMessage("আগে গল্প বা টেক্সট লিখুন।")
            return
        }
        val style = _uiState.value.selectedStyle
        _uiState.update {
            it.copy(scriptEnhanceState = AiTaskState.Loading("গল্পের ছন্দ ও আবেগ সাজানো হচ্ছে..."))
        }
        viewModelScope.launch {
            try {
                val enhanced = aiRepository.enhanceStoryScript(script, style) { partial ->
                    _uiState.update {
                        it.copy(scriptEnhanceState = AiTaskState.Streaming("স্ক্রিপ্ট লেখা হচ্ছে...", partial))
                    }
                }
                _uiState.update {
                    it.copy(
                        storyScript = enhanced,
                        lastUsedModel = aiRepository.currentTextModelId(),
                        scriptEnhanceState = AiTaskState.Success("স্টোরিটেলিং স্ক্রিপ্ট প্রস্তুত!"),
                    )
                }
                emitMessage("AI স্ক্রিপ্টটিকে আরও প্রাণবন্ত করেছে!")
            } catch (e: TimeoutCancellationException) {
                _uiState.update {
                    it.copy(scriptEnhanceState = AiTaskState.Error("সময় শেষ হয়েছে। আবার চেষ্টা করুন।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Script enhancement failed", e)
                _uiState.update {
                    it.copy(scriptEnhanceState = AiTaskState.Error(e.localizedMessage ?: "স্ক্রিপ্ট উন্নত করা যায়নি।"))
                }
            }
        }
    }

    fun generateStoryVoice() {
        val state = _uiState.value
        val script = state.storyScript.trim()
        if (script.isEmpty()) {
            emitMessage("ভয়েস তৈরির জন্য আগে টেক্সট লিখুন।")
            return
        }
        val title = state.storyTitle.trim().ifBlank {
            script.take(24).replace("\n", " ")
        }

        activeVoiceAiJob?.cancel()
        _uiState.update {
            it.copy(voiceAiState = AiTaskState.Loading("${state.selectedVoice.nameBn} কণ্ঠে ইমোশনাল ভয়েস তৈরি হচ্ছে..."))
        }

        activeVoiceAiJob = viewModelScope.launch {
            try {
                val merged = if (state.voiceMode == VoiceMode.DRAMA) {
                    aiRepository.generateAudioDramaWithSyncSrt(
                        scriptText = script,
                        speakerVoices = state.speakerVoiceMap,
                        fallbackVoice = state.selectedVoice,
                        style = state.selectedStyle,
                        intensity = state.selectedIntensity,
                        onProgress = { status ->
                            _uiState.update { it.copy(voiceAiState = AiTaskState.Streaming(status)) }
                        },
                    )
                } else {
                    aiRepository.generateEmotionalStoryWithSyncSrt(
                        scriptText = script,
                        voice = state.selectedVoice,
                        style = state.selectedStyle,
                        intensity = state.selectedIntensity,
                        onProgress = { status ->
                            _uiState.update { it.copy(voiceAiState = AiTaskState.Streaming(status)) }
                        },
                    )
                }

                val (filePath, actualDurationMs) = FileStorageHelper.saveVoiceAsMp3(
                    context = context,
                    title = title,
                    wavBytes = merged.combinedWavBytes,
                )
                val finalDuration = if (actualDurationMs > 0L) actualDurationMs else merged.totalDurationMs
                val isMp3 = filePath.endsWith(".mp3", ignoreCase = true)
                val srtJson = SrtEngine.toJson(merged.syncedCues)

                val modeTag = if (state.voiceMode == VoiceMode.DRAMA) "অডিও ড্রামা (${state.detectedSpeakers.size} কণ্ঠ)" else state.selectedVoice.nameBn
                val clip = GeneratedVoiceClip(
                    id = 0L,
                    title = title,
                    scriptText = script,
                    voiceId = state.selectedVoice.id,
                    voiceLabelBn = modeTag,
                    styleLabelBn = "${state.selectedStyle.labelBn} • ${state.selectedIntensity.labelBn}",
                    filePath = filePath,
                    durationMs = finalDuration,
                    createdAtMs = System.currentTimeMillis(),
                    srtJson = srtJson,
                )
                val savedId = localRepo.saveVoiceClip(clip)
                val savedClip = clip.copy(id = savedId)

                syncPlayer.pause()
                voicePreviewPlayer.loadFile(filePath)
                val peaks = WaveformExtractor.extractPeaks(filePath, bucketCount = 64)

                val formatLabel = if (isMp3) "MP3" else "WAV"
                _uiState.update {
                    it.copy(
                        latestGeneratedClip = savedClip,
                        activeClipPlaybackPath = filePath,
                        activeClipPeaks = peaks,
                        lastUsedModel = aiRepository.currentTtsModelId(),
                        voiceAiState = AiTaskState.Success(
                            "$formatLabel ভয়েস ও ${merged.syncedCues.size} লাইনের সিঙ্ক করা SRT প্রস্তুত!"
                        ),
                    )
                }
                emitMessage("$formatLabel ও সিঙ্ক করা SRT তৈরি হয়েছে!")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Voice TTS timed out", e)
                _uiState.update {
                    it.copy(voiceAiState = AiTaskState.Error("ভয়েস তৈরি করতে সময় বেশি লেগেছে। ইন্টারনেট সংযোগ দেখে আবার চেষ্টা করুন।"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice TTS generation failed", e)
                _uiState.update {
                    it.copy(voiceAiState = AiTaskState.Error(e.localizedMessage ?: "ভয়েস তৈরি ব্যর্থ হয়েছে।"))
                }
            } finally {
                activeVoiceAiJob = null
            }
        }
    }

    fun exportClipSrtToUri(clip: GeneratedVoiceClip, uri: Uri) {
        viewModelScope.launch {
            try {
                val cues = SrtEngine.fromJson(clip.srtJson).ifEmpty {
                    SrtEngine.createTimedDraftFromScript(clip.scriptText, clip.durationMs)
                }
                val srtText = SrtEngine.format(cues)
                if (srtText.isBlank()) {
                    emitMessage("এই ক্লিপের জন্য কোনো SRT পাওয়া যায়নি।")
                    return@launch
                }
                FileStorageHelper.writeTextToUri(context, uri, srtText)
                emitMessage("সিঙ্ক করা SRT ফাইল সেভ হয়েছে!")
            } catch (e: Exception) {
                Log.e(TAG, "Export clip SRT failed", e)
                emitMessage("SRT সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun shareClipSrt(clip: GeneratedVoiceClip) {
        val cues = SrtEngine.fromJson(clip.srtJson).ifEmpty {
            SrtEngine.createTimedDraftFromScript(clip.scriptText, clip.durationMs)
        }
        val srtText = SrtEngine.format(cues)
        if (srtText.isBlank()) {
            emitMessage("শেয়ার করার মতো SRT নেই।")
            return
        }
        try {
            FileStorageHelper.shareSrtContent(context, "${clip.title}.srt", srtText)
        } catch (_: Exception) {
            emitMessage("SRT শেয়ার করা যায়নি")
        }
    }

    fun playVoiceClip(clip: GeneratedVoiceClip) {
        viewModelScope.launch {
            syncPlayer.pause()
            if (_uiState.value.activeClipPlaybackPath == clip.filePath) {
                voicePreviewPlayer.togglePlayPause()
            } else {
                voicePreviewPlayer.loadFile(clip.filePath)
                val peaks = WaveformExtractor.extractPeaks(clip.filePath, bucketCount = 64)
                _uiState.update {
                    it.copy(
                        latestGeneratedClip = clip,
                        activeClipPlaybackPath = clip.filePath,
                        activeClipPeaks = peaks,
                    )
                }
                voicePreviewPlayer.play()
            }
        }
    }

    fun openVoiceClipInSyncEditor(clip: GeneratedVoiceClip, createDraftSrt: Boolean = true) {
        viewModelScope.launch {
            voicePreviewPlayer.pause()
            val file = File(clip.filePath)
            if (!file.exists()) {
                emitMessage("অডিও ফাইলটি খুঁজে পাওয়া যায়নি")
                return@launch
            }
            val duration = syncPlayer.loadFile(clip.filePath).takeIf { it > 0L } ?: clip.durationMs
            val exactCues = SrtEngine.fromJson(clip.srtJson)
            val draftCues = when {
                exactCues.isNotEmpty() -> exactCues
                createDraftSrt -> SrtEngine.createTimedDraftFromScript(clip.scriptText, duration)
                else -> emptyList()
            }
            val isMp3 = file.extension.equals("mp3", ignoreCase = true)
            val track = AudioTrackInfo(
                localPath = clip.filePath,
                displayName = "${clip.title}.${if (isMp3) "mp3" else "wav"}",
                mimeType = if (isMp3) "audio/mpeg" else "audio/wav",
                sizeBytes = file.length(),
                durationMs = duration,
            )
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    currentTab = AppDestination.SYNC_EDITOR,
                    projectId = 0L,
                    projectTitle = clip.title,
                    audioTrack = track,
                    cues = draftCues,
                    srtFileName = "${clip.title}.srt",
                    totalOffsetMs = 0L,
                    loopingCueId = null,
                    canUndo = false,
                    canRedo = false,
                    isExtractingWaveform = true,
                    waveformPeaks = emptyList(),
                )
            }
            val peaks = WaveformExtractor.extractPeaks(clip.filePath, bucketCount = 128)
            _uiState.update { it.copy(waveformPeaks = peaks, isExtractingWaveform = false) }
            persistCurrentProject()
            emitMessage("ভয়েস অডিও ও খসড়া SRT এডিটরে খোলা হয়েছে!")
        }
    }

    fun deleteVoiceClip(clip: GeneratedVoiceClip) {
        viewModelScope.launch {
            if (_uiState.value.activeClipPlaybackPath == clip.filePath) {
                voicePreviewPlayer.releasePlayer()
                _uiState.update {
                    it.copy(
                        latestGeneratedClip = if (it.latestGeneratedClip?.id == clip.id) null else it.latestGeneratedClip,
                        activeClipPlaybackPath = null,
                        activeClipPeaks = emptyList(),
                    )
                }
            }
            try {
                File(clip.filePath).delete()
            } catch (_: Exception) {
            }
            localRepo.deleteVoiceClip(clip.id)
            emitMessage("ভয়েস ক্লিপ মুছে ফেলা হয়েছে")
        }
    }

    // --- Saved Projects ---

    fun openSavedProject(project: SavedProject) {
        viewModelScope.launch {
            voicePreviewPlayer.pause()
            val cues = SrtEngine.fromJson(project.cuesJson)
            val audioFile = project.audioPath?.let { File(it) }?.takeIf { it.exists() }
            val loadedDuration = audioFile?.let { syncPlayer.loadFile(it.absolutePath) } ?: 0L
            val track = audioFile?.let {
                AudioTrackInfo(
                    localPath = it.absolutePath,
                    displayName = project.audioName ?: it.name,
                    mimeType = project.audioMimeType ?: "audio/mpeg",
                    sizeBytes = it.length(),
                    durationMs = if (loadedDuration > 0L) loadedDuration else project.audioDurationMs,
                )
            }
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    currentTab = AppDestination.SYNC_EDITOR,
                    projectId = project.id,
                    projectTitle = project.title,
                    audioTrack = track,
                    cues = cues,
                    srtFileName = "${project.title}.srt",
                    totalOffsetMs = 0L,
                    loopingCueId = null,
                    canUndo = false,
                    canRedo = false,
                    waveformPeaks = emptyList(),
                    isExtractingWaveform = track != null,
                )
            }
            if (track != null) {
                val peaks = WaveformExtractor.extractPeaks(track.localPath, bucketCount = 128)
                _uiState.update { it.copy(waveformPeaks = peaks, isExtractingWaveform = false) }
            }
            emitMessage("প্রজেক্ট খোলা হয়েছে: ${project.title}")
        }
    }

    fun deleteSavedProject(project: SavedProject) {
        viewModelScope.launch {
            localRepo.deleteProject(project.id)
            if (_uiState.value.projectId == project.id) {
                _uiState.update { it.copy(projectId = 0L) }
            }
            emitMessage("প্রজেক্ট মুছে ফেলা হয়েছে")
        }
    }

    fun startNewProject() {
        syncPlayer.releasePlayer()
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                currentTab = AppDestination.SYNC_EDITOR,
                projectId = 0L,
                projectTitle = "নতুন প্রজেক্ট",
                audioTrack = null,
                waveformPeaks = emptyList(),
                isExtractingWaveform = false,
                cues = emptyList(),
                srtFileName = "bangla_subtitles.srt",
                totalOffsetMs = 0L,
                loopingCueId = null,
                canUndo = false,
                canRedo = false,
                syncAiState = AiTaskState.Idle,
            )
        }
    }

    private fun pushUndoSnapshot() {
        undoStack.addLast(_uiState.value.cues)
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
        }
    }

    private fun persistCurrentProject() {
        val state = _uiState.value
        if (state.audioTrack == null && state.cues.isEmpty()) return
        viewModelScope.launch {
            try {
                val project = SavedProject(
                    id = state.projectId,
                    title = state.projectTitle,
                    audioPath = state.audioTrack?.localPath,
                    audioName = state.audioTrack?.displayName,
                    audioMimeType = state.audioTrack?.mimeType,
                    audioDurationMs = state.audioTrack?.durationMs ?: 0L,
                    cueCount = state.cues.size,
                    cuesJson = SrtEngine.toJson(state.cues),
                    updatedAtMs = System.currentTimeMillis(),
                )
                val newId = localRepo.saveProject(project)
                if (state.projectId == 0L) {
                    _uiState.update { it.copy(projectId = newId) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Auto-save project failed", e)
            }
        }
    }

    // --- Creator Content Pack (YouTube/Reels SEO) ---

    fun generateCreatorPack(fromVoiceStudio: Boolean = false) {
        val state = _uiState.value
        val titleHint = if (fromVoiceStudio) state.storyTitle.ifBlank { state.projectTitle } else state.projectTitle
        val cues = if (fromVoiceStudio && state.latestGeneratedClip != null) {
            SrtEngine.fromJson(state.latestGeneratedClip.srtJson).ifEmpty { state.cues }
        } else {
            state.cues
        }
        val script = if (fromVoiceStudio) state.storyScript else state.cues.joinToString("\n") { it.text }
        if (cues.isEmpty() && script.isBlank()) {
            emitMessage("আগে SRT বা গল্পের স্ক্রিপ্ট দিন।")
            return
        }

        _uiState.update {
            val status = AiTaskState.Loading("YouTube/Reels কন্টেন্ট প্যাক তৈরি হচ্ছে...")
            it.copy(
                creatorPackState = status,
                syncAiState = if (!fromVoiceStudio) status else it.syncAiState,
                voiceAiState = if (fromVoiceStudio) status else it.voiceAiState,
            )
        }
        viewModelScope.launch {
            try {
                val pack = aiRepository.generateCreatorContentPack(
                    titleHint = titleHint,
                    cues = cues,
                    fallbackScript = script,
                    onProgress = { statusText ->
                        val streaming = AiTaskState.Streaming(statusText)
                        _uiState.update {
                            it.copy(
                                creatorPackState = streaming,
                                syncAiState = if (!fromVoiceStudio) streaming else it.syncAiState,
                                voiceAiState = if (fromVoiceStudio) streaming else it.voiceAiState,
                            )
                        }
                    },
                )
                _uiState.update {
                    it.copy(
                        creatorPack = pack,
                        lastUsedModel = aiRepository.currentTextModelId(),
                        creatorPackState = AiTaskState.Success("কন্টেন্ট প্যাক তৈরি হয়েছে!"),
                        syncAiState = if (!fromVoiceStudio) AiTaskState.Idle else it.syncAiState,
                        voiceAiState = if (fromVoiceStudio) AiTaskState.Idle else it.voiceAiState,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Creator pack failed", e)
                val err = AiTaskState.Error(e.localizedMessage ?: "কন্টেন্ট প্যাক তৈরি করা যায়নি।")
                _uiState.update {
                    it.copy(
                        creatorPackState = err,
                        syncAiState = if (!fromVoiceStudio) err else it.syncAiState,
                        voiceAiState = if (fromVoiceStudio) err else it.voiceAiState,
                    )
                }
            }
        }
    }

    fun dismissCreatorPack() {
        _uiState.update { it.copy(creatorPack = null, creatorPackState = AiTaskState.Idle) }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        emitMessage("$label কপি হয়েছে!")
    }

    fun shareCreatorPack() {
        val pack = _uiState.value.creatorPack ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, pack.toFormattedText())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent.createChooser(intent, "কন্টেন্ট প্যাক শেয়ার করুন").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            emitMessage("শেয়ার করা যায়নি")
        }
    }

    // --- Multi-API Key Account Pool Actions ---

    fun addApiKey(label: String, rawKey: String, provider: AiProvider = AiProvider.GEMINI) {
        try {
            val entry = apiKeyManager.addKey(label, rawKey, provider)
            emitMessage("${entry.label} (${provider.shortLabel}) যুক্ত ও সক্রিয় করা হয়েছে!")
        } catch (e: Exception) {
            emitMessage(e.localizedMessage ?: "API Key যোগ করা যায়নি")
        }
    }

    fun removeApiKey(id: String) {
        apiKeyManager.removeKey(id)
        emitMessage("অ্যাকাউন্ট Key মুছে ফেলা হয়েছে")
    }

    fun toggleApiKeyEnabled(id: String, enabled: Boolean) {
        apiKeyManager.setKeyEnabled(id, enabled)
    }

    fun selectActiveApiKey(id: String) {
        apiKeyManager.setActiveKey(id)
        emitMessage("সক্রিয় API অ্যাকাউন্ট পরিবর্তন করা হয়েছে")
    }

    fun toggleAutoFailover(enabled: Boolean) {
        apiKeyManager.setAutoFailover(enabled)
        emitMessage(if (enabled) "অটো অ্যাকাউন্ট সুইচ চালু" else "অটো অ্যাকাউন্ট সুইচ বন্ধ")
    }

    fun resetQuotaFlags() {
        apiKeyManager.resetQuotaFlags()
        emitMessage("সব অ্যাকাউন্টের কোটা স্ট্যাটাস রিসেট হয়েছে")
    }

    fun testApiKey(entry: ApiKeyEntry) {
        _uiState.update { it.copy(testingApiKeyId = entry.id) }
        viewModelScope.launch {
            val result = MultiProviderAiClient.testApiKey(entry.provider, entry.apiKey)
            result.onSuccess { msg ->
                apiKeyManager.markKeyStatus(entry.id, ApiKeyStatus.VERIFIED, promoteToActive = (entry.provider == AiProvider.GEMINI))
                emitMessage("${entry.label}: $msg")
            }.onFailure { err ->
                val status = when {
                    err.message?.contains("429") == true || err.message?.contains("quota", true) == true -> ApiKeyStatus.QUOTA_EXCEEDED
                    err.message?.contains("401") == true || err.message?.contains("API_KEY_INVALID", true) == true -> ApiKeyStatus.INVALID
                    else -> ApiKeyStatus.READY
                }
                apiKeyManager.markKeyStatus(entry.id, status)
                emitMessage("${entry.label} ব্যর্থ: ${err.localizedMessage ?: "ত্রুটি"}")
            }
            _uiState.update { it.copy(testingApiKeyId = null) }
        }
    }

    // --- Free On-Device MP4 Video Maker Actions ---

    fun selectVideoRenderMode(mode: VideoRenderMode) {
        _uiState.update { it.copy(videoRenderMode = mode) }
    }

    fun updateAnimationPrompt(prompt: String) {
        _uiState.update { it.copy(animationPrompt = prompt) }
    }

    fun updateAnimationHtml(html: String) {
        _uiState.update { it.copy(animationHtml = html) }
    }

    fun toggleAnimationCodeEditor() {
        _uiState.update { it.copy(showAnimationCodeEditor = !it.showAnimationCodeEditor) }
    }

    fun selectAnimationProvider(provider: AiProvider) {
        studioPreferences.updateDefaults {
            it.copy(
                defaultAnimationProvider = provider.id,
                defaultAnimationModel = provider.defaultModelId,
            )
        }
        emitMessage("2D অ্যানিমেশন AI: ${provider.shortLabel} (${provider.defaultModelId})")
    }

    fun selectAnimationModel(modelId: String) {
        studioPreferences.updateDefaults { it.copy(defaultAnimationModel = modelId) }
        emitMessage("2D অ্যানিমেশন মডেল: $modelId")
    }

    fun selectTextProvider(provider: AiProvider) {
        studioPreferences.updateDefaults {
            it.copy(
                defaultTextProvider = provider.id,
                defaultTextModel = provider.defaultModelId,
            )
        }
        emitMessage("চ্যাট/গল্প AI: ${provider.shortLabel} (${provider.defaultModelId})")
    }

    fun generate2dAnimation() {
        val state = _uiState.value
        val provider = AiProvider.fromId(studioDefaults.value.defaultAnimationProvider)
        val modelId = studioDefaults.value.defaultAnimationModel.ifBlank { provider.defaultModelId }
        val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 15_000L)
            .coerceAtLeast(3_000L)
        val promptToUse = state.animationPrompt.trim().ifBlank {
            state.cues.take(8).joinToString(" ") { it.text }.ifBlank { state.storyScript.take(500) }
        }

        _uiState.update {
            it.copy(
                isGeneratingAnimation = true,
                animationStatusText = "${provider.shortLabel} ($modelId) দিয়ে 2D HTML/SVG অ্যানিমেশন তৈরি হচ্ছে...",
            )
        }
        viewModelScope.launch {
            try {
                val (html, usedModelLabel) = aiRepository.generate2dAnimationHtml(
                    scenePrompt = promptToUse,
                    aspect = state.videoAspect,
                    durationMs = durationMs,
                    cues = state.cues,
                    activeSkill = studioPreferences.activeSkill(),
                    providerOverride = provider,
                    modelOverride = modelId,
                    onStatus = { status ->
                        _uiState.update { it.copy(animationStatusText = status) }
                    },
                )
                _uiState.update {
                    it.copy(
                        animationHtml = html,
                        animationModelUsed = usedModelLabel,
                        isGeneratingAnimation = false,
                        animationStatusText = "2D অ্যানিমেশন প্রস্তুত! ($usedModelLabel)",
                        lastUsedModel = usedModelLabel,
                    )
                }
                emitMessage("2D অ্যানিমেশন তৈরি হয়েছে! নিচে প্রিভিউ দেখে MP4 বানান।")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "2D animation generation failed", e)
                _uiState.update {
                    it.copy(
                        isGeneratingAnimation = false,
                        animationStatusText = "ত্রুটি: ${e.localizedMessage ?: "অ্যানিমেশন তৈরি করা যায়নি।"}",
                    )
                }
            }
        }
    }

    fun setVideoImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _uiState.update { it.copy(videoImageUris = uris) }
        emitMessage("${uris.size}টি দৃশ্যের ছবি যোগ হয়েছে!")
    }

    fun clearVideoImages() {
        _uiState.update { it.copy(videoImageUris = emptyList()) }
    }

    fun selectVideoBgPreset(preset: StudioBgPreset) {
        _uiState.update { it.copy(videoBgPreset = preset) }
    }

    fun selectVideoAspect(aspect: VideoAspect) {
        _uiState.update { it.copy(videoAspect = aspect) }
    }

    fun selectVideoSubtitleStyle(style: VideoSubtitleStyle) {
        _uiState.update { it.copy(videoSubtitleStyle = style) }
    }

    fun toggleVideoWaveform(enabled: Boolean) {
        _uiState.update { it.copy(videoShowWaveform = enabled) }
    }

    fun toggleVideoKenBurns(enabled: Boolean) {
        _uiState.update { it.copy(videoEnableKenBurns = enabled) }
    }

    fun useLatestVoiceForVideo() {
        val clip = _uiState.value.latestGeneratedClip ?: return
        openVoiceClipInSyncEditor(clip, createDraftSrt = true)
        _uiState.update { it.copy(currentTab = AppDestination.VIDEO_MAKER) }
        emitMessage("সর্বশেষ ভয়েস MP3 ও সিঙ্ক করা SRT ভিডিও মেকারে লোড হয়েছে!")
    }

    fun renderVideoMp4() {
        val state = _uiState.value
        val track = state.audioTrack
        if (track == null || !File(track.localPath).exists()) {
            emitMessage("ভিডিও তৈরির জন্য আগে একটি অডিও বা ভয়েস MP3 সিলেক্ট করুন।")
            return
        }
        val use2dHtml = state.videoRenderMode == VideoRenderMode.ANIMATION_2D
        if (use2dHtml && state.animationHtml.isBlank()) {
            emitMessage("আগে উপরের বাটন চেপে AI দিয়ে 2D HTML/SVG অ্যানিমেশন তৈরি করুন।")
            return
        }
        activeVideoRenderJob?.cancel()
        val safeBase = state.projectTitle
            .replace(Regex("""[^\p{L}\p{N}_-]+"""), "_")
            .trim('_')
            .take(24)
            .ifBlank { "shruti_video" }
        val outFile = File(FileStorageHelper.videosDir(context), "${safeBase}_${System.currentTimeMillis()}.mp4")
        val effectiveDuration = if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else track.durationMs

        _uiState.update {
            it.copy(
                isRenderingVideo = true,
                videoRenderProgress = 0.02f,
                videoRenderStatus = if (use2dHtml) "2D HTML/SVG অ্যানিমেশন রেন্ডার শুরু হচ্ছে..." else "ভিডিও রেন্ডার শুরু হচ্ছে...",
                renderedVideoPath = null,
            )
        }
        activeVideoRenderJob = viewModelScope.launch {
            try {
                if (use2dHtml) {
                    HtmlAnimationRenderer.renderHtmlAnimationToMp4(
                        context = context,
                        htmlContent = state.animationHtml,
                        audioPath = track.localPath,
                        audioDurationMs = effectiveDuration,
                        cues = state.cues,
                        aspect = state.videoAspect,
                        subtitleStyle = state.videoSubtitleStyle,
                        outputFile = outFile,
                        fps = 8,
                    ) { progress, status ->
                        _uiState.update {
                            it.copy(
                                videoRenderProgress = progress,
                                videoRenderStatus = status,
                            )
                        }
                    }
                } else {
                    val config = VideoRenderConfig(
                        title = state.projectTitle,
                        audioPath = track.localPath,
                        audioDurationMs = effectiveDuration,
                        cues = state.cues,
                        imageUris = state.videoImageUris,
                        bgPreset = state.videoBgPreset,
                        aspect = state.videoAspect,
                        subtitleStyle = state.videoSubtitleStyle,
                        showWaveform = state.videoShowWaveform,
                        enableKenBurns = state.videoEnableKenBurns,
                    )
                    LocalVideoRenderer.renderToMp4(context, config, outFile) { progress, status ->
                        _uiState.update {
                            it.copy(
                                videoRenderProgress = progress,
                                videoRenderStatus = status,
                            )
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        isRenderingVideo = false,
                        videoRenderProgress = 1f,
                        videoRenderStatus = "ভিডিও প্রস্তুত!",
                        renderedVideoPath = outFile.absolutePath,
                    )
                }
                emitMessage("MP4 ভিডিও তৈরি সম্পন্ন হয়েছে!")
            } catch (e: CancellationException) {
                outFile.delete()
                _uiState.update {
                    it.copy(
                        isRenderingVideo = false,
                        videoRenderProgress = 0f,
                        videoRenderStatus = "রেন্ডার বাতিল করা হয়েছে।",
                    )
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 render failed", e)
                outFile.delete()
                _uiState.update {
                    it.copy(
                        isRenderingVideo = false,
                        videoRenderProgress = 0f,
                        videoRenderStatus = "ভিডিও রেন্ডার ব্যর্থ: ${e.localizedMessage ?: "অজানা ত্রুটি"}",
                    )
                }
            } finally {
                activeVideoRenderJob = null
            }
        }
    }

    fun cancelVideoRender() {
        activeVideoRenderJob?.cancel()
        activeVideoRenderJob = null
    }

    fun exportVideoToUri(sourcePath: String, uri: Uri) {
        viewModelScope.launch {
            try {
                FileStorageHelper.copyFileToUri(context, sourcePath, uri)
                emitMessage("MP4 ভিডিও সফলভাবে গ্যালারি/ফোল্ডারে সেভ হয়েছে!")
            } catch (e: Exception) {
                emitMessage("ভিডিও সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun shareRenderedVideo(filePath: String) {
        try {
            FileStorageHelper.shareVideoFile(context, filePath, _uiState.value.projectTitle)
        } catch (_: Exception) {
            emitMessage("ভিডিও শেয়ার করা যায়নি")
        }
    }

    // --- Studio Defaults, Reusable Video Skills & Character Profiles ---

    fun updateDefaultTextModel(modelId: String) {
        studioPreferences.updateDefaults { it.copy(defaultTextModel = modelId) }
        emitMessage("ডিফল্ট চ্যাট/SRT মডেল: $modelId")
    }

    fun updateDefaultTtsModel(modelId: String) {
        studioPreferences.updateDefaults { it.copy(defaultTtsModel = modelId) }
        emitMessage("ডিফল্ট ভয়েস মডেল: $modelId")
    }

    fun updateDefaultVoice(voiceId: String) {
        studioPreferences.updateDefaults { it.copy(defaultVoiceId = voiceId) }
        VoiceCatalog.personas.firstOrNull { it.id == voiceId }?.let { persona ->
            _uiState.update { it.copy(selectedVoice = persona) }
            emitMessage("ডিফল্ট কণ্ঠ: ${persona.nameBn}")
        }
    }

    fun updateDefaultLanguage(language: String) {
        studioPreferences.updateDefaults { it.copy(defaultLanguage = language) }
        emitMessage("ডিফল্ট ভাষা: $language")
    }

    fun setActiveSkill(skillId: String?) {
        studioPreferences.updateDefaults { it.copy(activeSkillId = skillId) }
        val skillName = videoSkills.value.firstOrNull { it.id == skillId }?.name
        emitMessage(if (skillName != null) "সক্রিয় স্কিল: $skillName" else "স্কিল বন্ধ করা হয়েছে")
    }

    fun addVideoSkill(name: String, instructions: String) {
        if (name.isBlank() || instructions.isBlank()) {
            emitMessage("স্কিলের নাম ও নির্দেশনা দুটোই লিখুন।")
            return
        }
        val created = studioPreferences.addSkill(name, instructions)
        studioPreferences.updateDefaults { it.copy(activeSkillId = created.id) }
        emitMessage("নতুন স্কিল '${created.name}' সেভ ও চালু হয়েছে!")
    }

    fun deleteVideoSkill(skillId: String) {
        studioPreferences.deleteSkill(skillId)
        emitMessage("স্কিল মুছে ফেলা হয়েছে")
    }

    fun setActiveCharacter(characterId: String?) {
        studioPreferences.updateDefaults { it.copy(activeCharacterId = characterId) }
        val ch = characterProfiles.value.firstOrNull { it.id == characterId }
        if (ch != null) {
            VoiceCatalog.personas.firstOrNull { it.id == ch.defaultVoiceId }?.let { persona ->
                _uiState.update { it.copy(selectedVoice = persona) }
            }
            emitMessage("সক্রিয় ক্যারেক্টার: ${ch.name}")
        } else {
            emitMessage("ক্যারেক্টার প্রোফাইল বন্ধ করা হয়েছে")
        }
    }

    fun addCharacterProfile(name: String, description: String, voiceId: String) {
        if (name.isBlank() || description.isBlank()) {
            emitMessage("ক্যারেক্টারের নাম ও বিবরণ লিখুন।")
            return
        }
        val created = studioPreferences.addCharacter(name, description, voiceId)
        studioPreferences.updateDefaults { it.copy(activeCharacterId = created.id) }
        VoiceCatalog.personas.firstOrNull { it.id == voiceId }?.let { persona ->
            _uiState.update { it.copy(selectedVoice = persona) }
        }
        emitMessage("ক্যারেক্টার '${created.name}' সেভ ও সক্রিয় হয়েছে!")
    }

    fun deleteCharacterProfile(characterId: String) {
        studioPreferences.deleteCharacter(characterId)
        emitMessage("ক্যারেক্টার মুছে ফেলা হয়েছে")
    }

    // --- Free AI Creator Chat Actions (with File/Image Demo Uploads) ---

    fun setShowStudioChat(show: Boolean) {
        _uiState.update { it.copy(showStudioChatSheet = show) }
    }

    fun clearChatHistory() {
        _uiState.update {
            it.copy(
                chatMessages = emptyList(),
                pendingChatAttachments = emptyList(),
                chatStatusText = "",
            )
        }
    }

    fun removeChatAttachment(id: Long) {
        _uiState.update { state ->
            state.copy(pendingChatAttachments = state.pendingChatAttachments.filterNot { it.id == id })
        }
    }

    fun attachChatImage(uri: Uri) {
        viewModelScope.launch {
            try {
                val attachment = withContext(Dispatchers.IO) {
                    val name = queryDisplayName(uri) ?: "character_demo.jpg"
                    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("ছবিটি পড়া যায়নি।")
                    val compressed = compressImageIfNeeded(rawBytes)
                    ChatAttachment(
                        id = System.nanoTime(),
                        displayName = name,
                        mimeType = "image/jpeg",
                        isTextFile = false,
                        binaryBytes = compressed,
                    )
                }
                _uiState.update { state ->
                    state.copy(pendingChatAttachments = (state.pendingChatAttachments + attachment).takeLast(5))
                }
                emitMessage("ছবি যুক্ত হয়েছে: ${attachment.displayName}")
            } catch (e: Exception) {
                emitMessage("ছবি যুক্ত করা যায়নি: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun attachChatFile(uri: Uri) {
        viewModelScope.launch {
            try {
                val attachment = withContext(Dispatchers.IO) {
                    val name = queryDisplayName(uri) ?: "demo_file"
                    val mime = context.contentResolver.getType(uri) ?: guessMimeFromName(name)
                    val lower = name.lowercase()
                    val isText = mime.startsWith("text/") ||
                        lower.endsWith(".txt") || lower.endsWith(".srt") ||
                        lower.endsWith(".md") || lower.endsWith(".json") ||
                        lower.endsWith(".csv") || lower.endsWith(".vtt") ||
                        lower.endsWith(".lrc")
                    if (isText) {
                        val content = context.contentResolver.openInputStream(uri)?.use {
                            it.bufferedReader(Charsets.UTF_8).readText()
                        } ?: throw IllegalStateException("ফাইলটি পড়া যায়নি।")
                        ChatAttachment(
                            id = System.nanoTime(),
                            displayName = name,
                            mimeType = "text/plain",
                            isTextFile = true,
                            textContent = content.take(12_000),
                        )
                    } else {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: throw IllegalStateException("ফাইলটি পড়া যায়নি।")
                        if (bytes.size > 6 * 1024 * 1024) {
                            throw IllegalStateException("ফাইলটি ৬MB-এর বড়—ছোট ডেমো ফাইল ব্যবহার করুন।")
                        }
                        val finalBytes = if (mime.startsWith("image/")) compressImageIfNeeded(bytes) else bytes
                        val finalMime = if (mime.startsWith("image/")) "image/jpeg" else mime
                        ChatAttachment(
                            id = System.nanoTime(),
                            displayName = name,
                            mimeType = finalMime,
                            isTextFile = false,
                            binaryBytes = finalBytes,
                        )
                    }
                }
                _uiState.update { state ->
                    state.copy(pendingChatAttachments = (state.pendingChatAttachments + attachment).takeLast(5))
                }
                emitMessage("ফাইল যুক্ত হয়েছে: ${attachment.displayName}")
            } catch (e: Exception) {
                emitMessage("ফাইল যুক্ত করা যায়নি: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun guessMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            else -> "text/plain"
        }
    }

    private fun compressImageIfNeeded(rawBytes: ByteArray): ByteArray {
        val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return rawBytes
        val maxDim = 1024
        val scale = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
        } else 1f
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else bitmap
        val out = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 82, out)
        if (target !== bitmap) target.recycle()
        bitmap.recycle()
        return out.toByteArray()
    }

    fun sendChatMessage(rawText: String) {
        val attachmentsSnapshot = _uiState.value.pendingChatAttachments
        val text = rawText.trim().ifBlank {
            if (attachmentsSnapshot.isNotEmpty()) {
                "এই সংযুক্ত ডেমো ফাইল/ছবিটি বিশ্লেষণ করে আমার সক্রিয় স্কিল অনুযায়ী গল্প ও ভয়েসওভার স্ক্রিপ্ট তৈরি করো।"
            } else ""
        }
        if (text.isEmpty() || _uiState.value.isChatSending) return
        val userMsg = StudioChatMessage(
            id = System.nanoTime(),
            isUser = true,
            text = text,
            attachmentLabels = attachmentsSnapshot.map { it.displayName },
        )
        val historySnapshot = _uiState.value.chatMessages
        val srtExcerpt = _uiState.value.cues.joinToString("\n") { it.text }.ifBlank { _uiState.value.storyScript }
        val activeSkill = studioPreferences.activeSkill()
        val activeCharacter = studioPreferences.activeCharacter()

        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg,
                pendingChatAttachments = emptyList(),
                isChatSending = true,
                chatStatusText = "মডেল প্রস্তুত হচ্ছে: ${aiRepository.currentTextModelId()}...",
            )
        }
        viewModelScope.launch {
            try {
                val (reply, modelUsed) = aiRepository.chatWithCreatorAssistant(
                    history = historySnapshot,
                    userMessage = text,
                    currentSrtContext = srtExcerpt,
                    attachments = attachmentsSnapshot,
                    activeSkill = activeSkill,
                    activeCharacter = activeCharacter,
                    onStatus = { status ->
                        _uiState.update { it.copy(chatStatusText = status) }
                    },
                )
                val aiMsg = StudioChatMessage(
                    id = System.nanoTime(),
                    isUser = false,
                    text = reply,
                    modelUsed = modelUsed,
                )
                _uiState.update {
                    it.copy(
                        chatMessages = it.chatMessages + aiMsg,
                        isChatSending = false,
                        chatStatusText = "",
                        lastUsedModel = modelUsed,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errMsg = StudioChatMessage(
                    id = System.nanoTime(),
                    isUser = false,
                    text = "ত্রুটি: ${e.localizedMessage ?: "উত্তর আনা যায়নি। সেটিংস থেকে API Key দেখুন।"}",
                )
                _uiState.update {
                    it.copy(
                        chatMessages = it.chatMessages + errMsg,
                        isChatSending = false,
                        chatStatusText = "",
                    )
                }
            }
        }
    }

    fun sendChatTextToVoiceStudio(text: String) {
        val hasDialogue = AudioDramaParser.detectSpeakers(text).size >= 2
        updateStoryScript(text)
        _uiState.update {
            it.copy(
                showStudioChatSheet = false,
                currentTab = AppDestination.VOICE_STUDIO,
                voiceMode = if (hasDialogue) VoiceMode.DRAMA else it.voiceMode,
            )
        }
        emitMessage("স্ক্রিপ্ট ভয়েস স্টুডিওতে পাঠানো হয়েছে—এখন MP3 + SRT তৈরি করুন!")
    }

    // --- Cloud-First 60 FPS Render Pipeline (ZERO phone CPU/RAM load) ---

    fun selectCloudEngine(engine: CloudRenderEngine) {
        _uiState.update { it.copy(cloudEngine = engine) }
        studioPreferences.updateCloudSettings { it.copy(defaultCloudEngine = engine.id) }
    }

    fun selectCloudFps(fps: RenderFpsOption) {
        _uiState.update { it.copy(cloudFps = fps) }
        studioPreferences.updateCloudSettings { it.copy(defaultFps = fps.fps) }
    }

    fun selectCloudResolution(res: CloudResolutionOption) {
        _uiState.update { it.copy(cloudResolution = res) }
        studioPreferences.updateCloudSettings { it.copy(defaultResolution = res.id) }
    }

    fun toggleLightWebPreview() {
        _uiState.update { it.copy(showLightWebPreview = !it.showLightWebPreview) }
    }

    fun updateCloudGeneratedCode(code: String) {
        _uiState.update { it.copy(cloudGeneratedCode = code) }
    }

    fun updateCloudSettings(transform: (CloudRenderSettings) -> CloudRenderSettings) {
        studioPreferences.updateCloudSettings(transform)
        emitMessage("ক্লাউড রেন্ডার সেটিংস সেভ হয়েছে!")
    }

    fun saveGitHubToken(token: String) {
        apiKeyManager.saveGitHubToken(token)
        _hasGitHubToken.value = apiKeyManager.hasGitHubToken()
        emitMessage(if (token.isBlank()) "GitHub Token মুছে ফেলা হয়েছে" else "GitHub Token এনক্রিপ্ট করে সেভ হয়েছে!")
    }

    fun setActiveBackgroundLayer(id: String?) {
        studioPreferences.setActiveBackgroundLayer(id)
        val name = backgroundLayers.value.firstOrNull { it.id == id }?.name
        emitMessage(if (name != null) "ব্যাকগ্রাউন্ড লেয়ার: $name" else "ব্যাকগ্রাউন্ড লেয়ার বন্ধ")
    }

    fun addBackgroundLayer(name: String, primary: String, secondary: String, accent: String, description: String) {
        if (name.isBlank()) {
            emitMessage("লেয়ারের নাম লিখুন।")
            return
        }
        val created = studioPreferences.addBackgroundLayer(name, primary, secondary, accent, description)
        emitMessage("ব্যাকগ্রাউন্ড লেয়ার '${created.name}' সেভ হয়েছে!")
    }

    fun deleteBackgroundLayer(id: String) {
        studioPreferences.deleteBackgroundLayer(id)
        emitMessage("ব্যাকগ্রাউন্ড লেয়ার মুছে ফেলা হয়েছে")
    }

    fun generateCloudCode() {
        val state = _uiState.value
        val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 15_000L)
            .coerceAtLeast(3_000L)
        val promptToUse = state.animationPrompt.trim().ifBlank {
            state.cues.take(8).joinToString(" ") { it.text }.ifBlank { state.storyScript.take(600) }
        }
        val provider = AiProvider.fromId(studioDefaults.value.defaultAnimationProvider)
        val modelId = studioDefaults.value.defaultAnimationModel.ifBlank { provider.defaultModelId }

        _uiState.update {
            it.copy(
                isGeneratingCloudCode = true,
                cloudStatusText = "${provider.shortLabel} ক্লাউডে ${state.cloudEngine.label} (${state.cloudFps.fps} FPS) কোড তৈরি হচ্ছে...",
            )
        }
        viewModelScope.launch {
            try {
                val (code, usedModel) = aiRepository.generateCloudEngineCode(
                    engine = state.cloudEngine,
                    scenePrompt = promptToUse,
                    aspect = state.videoAspect,
                    fps = state.cloudFps.fps,
                    resolution = state.cloudResolution,
                    durationMs = durationMs,
                    cues = state.cues,
                    activeSkill = studioPreferences.activeSkill(),
                    activeCharacter = studioPreferences.activeCharacter(),
                    backgroundLayer = studioPreferences.activeBackgroundLayer(),
                    providerOverride = provider,
                    modelOverride = modelId,
                    onStatus = { status ->
                        _uiState.update { it.copy(cloudStatusText = status) }
                    },
                )
                val savedFile = withContext(Dispatchers.IO) {
                    val safeName = state.projectTitle.replace(Regex("""[^\p{L}\p{N}_-]+"""), "_").take(20).ifBlank { "shruti" }
                    StudioFileManager.saveCloudFile(context, "${safeName}_${state.cloudEngine.id}.${state.cloudEngine.fileExt}", code)
                }
                _uiState.update {
                    it.copy(
                        cloudGeneratedCode = code,
                        cloudCodeModelUsed = usedModel,
                        animationHtml = if (state.cloudEngine == CloudRenderEngine.HTML_PLAYWRIGHT) code else it.animationHtml,
                        isGeneratingCloudCode = false,
                        cloudStatusText = "কোড প্রস্তুত ও সেভ হয়েছে: ${savedFile.name} ($usedModel)",
                        lastUsedModel = usedModel,
                    )
                }
                refreshManagedFiles()
                emitMessage("ক্লাউড ${state.cloudFps.fps} FPS কোড প্রস্তুত! (ফোনে কোনো চাপ পড়েনি)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGeneratingCloudCode = false,
                        cloudStatusText = "ত্রুটি: ${e.localizedMessage ?: "কোড তৈরি করা যায়নি।"}",
                    )
                }
            }
        }
    }

    fun generateCloudSceneBreakdown() {
        val state = _uiState.value
        val source = state.animationPrompt.trim().ifBlank { state.storyScript.trim() }
        if (source.isBlank() && state.cues.isEmpty()) {
            emitMessage("আগে গল্প, প্রম্পট বা SRT দিন।")
            return
        }
        val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 30_000L)
            .coerceAtLeast(10_000L)
        _uiState.update {
            it.copy(
                isGeneratingScenes = true,
                cloudStatusText = "AI ক্লাউডে দৃশ্যভিত্তিক ব্রেকডাউন তৈরি হচ্ছে...",
            )
        }
        viewModelScope.launch {
            try {
                val (scenes, usedModel) = aiRepository.generateSceneBreakdown(
                    scriptOrPrompt = source,
                    cues = state.cues,
                    durationMs = durationMs,
                    activeCharacter = studioPreferences.activeCharacter(),
                    backgroundLayer = studioPreferences.activeBackgroundLayer(),
                    onStatus = { status ->
                        _uiState.update { it.copy(cloudStatusText = status) }
                    },
                )
                _uiState.update {
                    it.copy(
                        cloudScenes = scenes,
                        isGeneratingScenes = false,
                        cloudStatusText = "${scenes.size}টি দৃশ্য তৈরি হয়েছে ($usedModel)",
                        lastUsedModel = usedModel,
                    )
                }
                if (scenes.isNotEmpty()) emitMessage("${scenes.size}টি দৃশ্যের ভিজ্যুয়াল প্ল্যান তৈরি হয়েছে!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isGeneratingScenes = false,
                        cloudStatusText = "দৃশ্য ব্রেকডাউন ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}",
                    )
                }
            }
        }
    }

    private fun buildCurrentCloudPayload(): String {
        val state = _uiState.value
        val effectiveCode = state.cloudGeneratedCode.ifBlank { state.animationHtml }
        val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 15_000L)
            .coerceAtLeast(3_000L)
        return CloudTemplateGenerator.buildPayloadJson(
            projectTitle = state.projectTitle,
            aspect = state.videoAspect,
            fps = state.cloudFps.fps,
            resolution = state.cloudResolution,
            engine = state.cloudEngine,
            durationMs = durationMs,
            scriptText = state.storyScript,
            cues = state.cues,
            animationCode = effectiveCode,
            activeCharacter = studioPreferences.activeCharacter(),
            backgroundLayer = studioPreferences.activeBackgroundLayer(),
        )
    }

    fun dispatchToGitHubActions() {
        val state = _uiState.value
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        val payload = buildCurrentCloudPayload()
        _uiState.update { it.copy(cloudStatusText = "GitHub Actions ক্লাউডে ৬০ FPS জব পাঠানো হচ্ছে...") }
        viewModelScope.launch {
            val res = CloudRenderClient.triggerGitHubActionsWorkflow(
                settings = settings,
                githubToken = token,
                projectTitle = state.projectTitle,
                aspectRatioKey = state.videoAspect.ratioKey,
                fps = state.cloudFps.fps,
                resolutionId = state.cloudResolution.id,
                payloadJson = payload,
            )
            res.onSuccess { msg ->
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
                refreshCloudJobs()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "GitHub Actions পাঠানো যায়নি।"
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
            }
        }
    }

    fun dispatchSceneHtmlToGitHub(htmlContent: String?, fileName: String? = null) {
        if (_uiState.value.isDispatchingCloudJob) return
        val state = _uiState.value
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        val aspect = state.videoAspect
        val payload = if (htmlContent.isNullOrBlank()) {
            ""
        } else {
            val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 10_000L)
                .coerceAtLeast(3_000L)
            CloudTemplateGenerator.buildPayloadJson(
                projectTitle = (fileName?.substringBeforeLast('.') ?: state.projectTitle).ifBlank { "shruti_cloud_video" },
                aspect = aspect,
                fps = 60,
                resolution = CloudResolutionOption.RES_1080P,
                engine = CloudRenderEngine.HTML_PLAYWRIGHT,
                durationMs = durationMs,
                scriptText = "",
                cues = state.cues,
                animationCode = htmlContent,
                activeCharacter = null,
                backgroundLayer = null,
            )
        }
        val label = if (fileName.isNullOrBlank()) "cloud-render/scene.html" else fileName
        _uiState.update {
            it.copy(
                isDispatchingCloudJob = true,
                cloudStatusText = "GitHub Actions-এ '$label' ৬০ FPS রেন্ডার পাঠানো হচ্ছে...",
            )
        }
        viewModelScope.launch {
            try {
                val res = CloudRenderClient.triggerGitHubActionsWorkflow(
                    settings = settings,
                    githubToken = token,
                    projectTitle = (fileName?.substringBeforeLast('.') ?: "shruti_cloud_video").take(60),
                    aspectRatioKey = aspect.ratioKey,
                    fps = 60,
                    resolutionId = CloudResolutionOption.RES_1080P.id,
                    payloadJson = payload,
                )
                res.onSuccess { msg ->
                    _uiState.update { it.copy(cloudStatusText = msg) }
                    emitMessage(msg)
                    refreshCloudJobs()
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "GitHub Actions পাঠানো যায়নি।"
                    _uiState.update { it.copy(cloudStatusText = msg) }
                    emitMessage(msg)
                }
            } finally {
                _uiState.update { it.copy(isDispatchingCloudJob = false) }
            }
        }
    }

    fun uploadCloudAudioToGitHub(audioBytes: ByteArray, fileName: String) {
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        _uiState.update { it.copy(cloudStatusText = "অডিও '$fileName' GitHub রিপোতে আপলোড হচ্ছে...") }
        viewModelScope.launch {
            val res = CloudRenderClient.uploadFileToGitHubRepo(
                settings = settings,
                githubToken = token,
                repoPath = "cloud-render/audio.mp3",
                fileBytes = audioBytes,
                commitMessage = "Upload render audio from Shruti Studio: $fileName",
            )
            res.onSuccess {
                val msg = "অডিও '$fileName' সফলভাবে GitHub-এ (cloud-render/audio.mp3) আপলোড হয়েছে! এখন 'রিপো রেন্ডার' বা 'HTML পাঠান' চাপুন।"
                _uiState.update { state -> state.copy(cloudStatusText = msg) }
                emitMessage("অডিও GitHub-এ আপলোড সম্পন্ন!")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "অডিও আপলোড ব্যর্থ।"
                _uiState.update { state -> state.copy(cloudStatusText = msg) }
                emitMessage(msg)
            }
        }
    }

    fun uploadHtmlAndTriggerGitHubRender(htmlContent: String, fileName: String) {
        val state = _uiState.value
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        val aspect = state.videoAspect
        _uiState.update { it.copy(cloudStatusText = "'$fileName' GitHub-এ আপলোড করে ৬০ FPS রেন্ডার শুরু হচ্ছে...") }
        viewModelScope.launch {
            val uploadRes = CloudRenderClient.uploadFileToGitHubRepo(
                settings = settings,
                githubToken = token,
                repoPath = "cloud-render/scene.html",
                fileBytes = htmlContent.toByteArray(Charsets.UTF_8),
                commitMessage = "Upload scene HTML from Shruti Studio: $fileName",
            )
            if (uploadRes.isFailure) {
                val msg = uploadRes.exceptionOrNull()?.localizedMessage ?: "HTML আপলোড ব্যর্থ।"
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
                return@launch
            }
            val triggerRes = CloudRenderClient.triggerGitHubActionsWorkflow(
                settings = settings,
                githubToken = token,
                projectTitle = fileName.substringBeforeLast('.').ifBlank { "shruti_cloud_video" }.take(60),
                aspectRatioKey = aspect.ratioKey,
                fps = 60,
                resolutionId = CloudResolutionOption.RES_1080P.id,
                payloadJson = "",
            )
            triggerRes.onSuccess { msg ->
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
                refreshCloudJobs()
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "GitHub Actions শুরু করা যায়নি।"
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
            }
        }
    }

    fun uploadBundleAndTriggerGitHubRender(
        audioBytes: ByteArray?,
        audioFileName: String?,
        htmlContent: String,
        htmlFileName: String,
        onDispatched: () -> Unit = {},
    ) {
        val current = _uiState.value
        if (current.isDispatchingCloudJob || current.isCancellingCloudJob) return
        val cachedActive = current.cloudJobs.firstOrNull { it.isActive }
        if (cachedActive != null) {
            val runTag = if (cachedActive.runNumber > 0) " (#${cachedActive.runNumber})" else ""
            val msg = "একটি রেন্ডার ইতিমধ্যেই চলছে$runTag। সেটি শেষ বা ক্যানসেল না হওয়া পর্যন্ত নতুন রেন্ডার শুরু করা যাবে না।"
            _uiState.update { it.copy(cloudStatusText = msg) }
            emitMessage(msg)
            return
        }
        val lowerHtml = htmlContent.lowercase()
        val isLikelyHtml = (lowerHtml.contains("<html") || lowerHtml.contains("<!doctype") || lowerHtml.contains("<body") || lowerHtml.contains("<svg") || lowerHtml.contains("<canvas") || lowerHtml.contains("<script")) &&
            !htmlContent.contains('\u0000') &&
            !htmlContent.startsWith("ID3")
        if (!isLikelyHtml) {
            val msg = "'$htmlFileName' সঠিক HTML ফাইল নয়। দয়া করে Claude থেকে নেওয়া .html ফাইলটি দিন।"
            _uiState.update { it.copy(cloudStatusText = msg) }
            emitMessage(msg)
            return
        }
        val state = _uiState.value
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        val aspect = state.videoAspect
        val totalSteps = if (audioBytes != null && audioBytes.isNotEmpty()) 3 else 2

        _uiState.update {
            it.copy(
                isDispatchingCloudJob = true,
                cloudStatusText = "চলমান রেন্ডার আছে কি না যাচাই করা হচ্ছে...",
            )
        }
        viewModelScope.launch {
            try {
                // Live server-side check so duplicate jobs never start even if status wasn't refreshed yet
                val preCheck = CloudRenderClient.fetchLatestGitHubRuns(settings, token)
                preCheck.onSuccess { runs ->
                    _uiState.update { it.copy(cloudJobs = runs) }
                    val activeRun = runs.firstOrNull { it.isActive }
                    if (activeRun != null) {
                        val runTag = if (activeRun.runNumber > 0) " (#${activeRun.runNumber})" else ""
                        val msg = "একটি রেন্ডার এখনো চলছে$runTag! সেটি শেষ বা ক্যানসেল না হওয়া পর্যন্ত নতুন রেন্ডার শুরু করা যাবে না।"
                        _uiState.update { it.copy(cloudStatusText = msg) }
                        emitMessage(msg)
                        return@launch
                    }
                }

                var step = 1
                if (audioBytes != null && audioBytes.isNotEmpty()) {
                    _uiState.update {
                        it.copy(cloudStatusText = "ধাপ $step/$totalSteps: অডিও '${audioFileName ?: "audio.mp3"}' আপলোড হচ্ছে...")
                    }
                    val audioRes = CloudRenderClient.uploadFileToGitHubRepo(
                        settings = settings,
                        githubToken = token,
                        repoPath = "cloud-render/audio.mp3",
                        fileBytes = audioBytes,
                        commitMessage = "Upload audio from Shruti Studio: ${audioFileName ?: "audio.mp3"}",
                    )
                    if (audioRes.isFailure) {
                        val msg = audioRes.exceptionOrNull()?.localizedMessage ?: "অডিও আপলোড ব্যর্থ।"
                        _uiState.update { it.copy(cloudStatusText = msg) }
                        emitMessage(msg)
                        return@launch
                    }
                    step++
                }

                _uiState.update {
                    it.copy(cloudStatusText = "ধাপ $step/$totalSteps: HTML '$htmlFileName' আপলোড হচ্ছে...")
                }
                val htmlRes = CloudRenderClient.uploadFileToGitHubRepo(
                    settings = settings,
                    githubToken = token,
                    repoPath = "cloud-render/scene.html",
                    fileBytes = htmlContent.toByteArray(Charsets.UTF_8),
                    commitMessage = "Upload scene HTML from Shruti Studio: $htmlFileName",
                )
                if (htmlRes.isFailure) {
                    val msg = htmlRes.exceptionOrNull()?.localizedMessage ?: "HTML আপলোড ব্যর্থ।"
                    _uiState.update { it.copy(cloudStatusText = msg) }
                    emitMessage(msg)
                    return@launch
                }

                step++
                _uiState.update {
                    it.copy(cloudStatusText = "ধাপ $step/$totalSteps: GitHub Actions-এ ৬০ FPS রেন্ডার শুরু হচ্ছে...")
                }
                val triggerRes = CloudRenderClient.triggerGitHubActionsWorkflow(
                    settings = settings,
                    githubToken = token,
                    projectTitle = htmlFileName.substringBeforeLast('.').ifBlank { "shruti_cloud_video" }.take(60),
                    aspectRatioKey = aspect.ratioKey,
                    fps = 60,
                    resolutionId = CloudResolutionOption.RES_1080P.id,
                    payloadJson = "",
                )
                triggerRes.onSuccess {
                    onDispatched()
                    val okMsg = "সফল! অডিও ও HTML আপলোড হয়েছে এবং GitHub-এ ৬০ FPS রেন্ডার শুরু হয়েছে।"
                    _uiState.update { it.copy(cloudStatusText = okMsg) }
                    emitMessage("রেন্ডার শুরু হয়েছে!")
                    // Wait briefly so GitHub registers the queued run before unlocking dispatch
                    delay(1500L)
                    CloudRenderClient.fetchLatestGitHubRuns(settings, token).onSuccess { runs ->
                        _uiState.update { stateAfter ->
                            stateAfter.copy(
                                cloudJobs = runs,
                                cloudStatusText = if (runs.isNotEmpty()) "সর্বশেষ: ${runs.first().statusLabelBn}" else okMsg,
                            )
                        }
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "GitHub Actions শুরু করা যায়নি।"
                    _uiState.update { it.copy(cloudStatusText = msg) }
                    emitMessage(msg)
                }
            } finally {
                _uiState.update { it.copy(isDispatchingCloudJob = false) }
            }
        }
    }

    fun cancelActiveCloudJob(runId: Long) {
        if (_uiState.value.isCancellingCloudJob || _uiState.value.isDispatchingCloudJob) return
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        _uiState.update {
            it.copy(
                isCancellingCloudJob = true,
                cloudStatusText = "চলমান রেন্ডার ক্যানসেল করা হচ্ছে...",
            )
        }
        viewModelScope.launch {
            try {
                val res = CloudRenderClient.cancelGitHubWorkflowRun(settings, token, runId)
                res.onSuccess { msg ->
                    _uiState.update { it.copy(cloudStatusText = msg) }
                    emitMessage(msg)
                    delay(1500L)
                    CloudRenderClient.fetchLatestGitHubRuns(settings, token).onSuccess { runs ->
                        _uiState.update { stateAfter ->
                            stateAfter.copy(
                                cloudJobs = runs,
                                cloudStatusText = if (runs.isNotEmpty()) "সর্বশেষ: ${runs.first().statusLabelBn}" else msg,
                            )
                        }
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "রেন্ডার ক্যানসেল করা যায়নি।"
                    _uiState.update { it.copy(cloudStatusText = msg) }
                    emitMessage(msg)
                }
            } finally {
                _uiState.update { it.copy(isCancellingCloudJob = false) }
            }
        }
    }

    fun autoSetupGitHubRenderRepo() {
        if (_uiState.value.isDispatchingCloudJob) return
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        val workflowFileName = settings.githubWorkflowFile.trim().ifBlank { "render-video.yml" }
        _uiState.update {
            it.copy(
                isDispatchingCloudJob = true,
                cloudStatusText = "রিপোজিটরিতে প্রয়োজনীয় ৩টি ফাইল অটো-সেটআপ হচ্ছে (১/৩)...",
            )
        }
        viewModelScope.launch {
            try {
                val files = listOf(
                    Triple(
                        ".github/workflows/$workflowFileName",
                        CloudRepoBootstrap.renderVideoWorkflowYaml.toByteArray(Charsets.UTF_8),
                        "Add Shruti Studio 60FPS cloud render workflow",
                    ),
                    Triple(
                        "cloud-render/render_playwright.mjs",
                        CloudRepoBootstrap.renderPlaywrightMjs.toByteArray(Charsets.UTF_8),
                        "Add Playwright 60FPS frame-accurate renderer",
                    ),
                    Triple(
                        "cloud-render/scene.html",
                        CloudRepoBootstrap.starterSceneHtml.toByteArray(Charsets.UTF_8),
                        "Add starter Bengali scene.html",
                    ),
                )
                files.forEachIndexed { idx, (path, bytes, msg) ->
                    _uiState.update { it.copy(cloudStatusText = "আপলোড হচ্ছে (${idx + 1}/3): $path") }
                    val res = CloudRenderClient.uploadFileToGitHubRepo(
                        settings = settings,
                        githubToken = token,
                        repoPath = path,
                        fileBytes = bytes,
                        commitMessage = msg,
                    )
                    if (res.isFailure) {
                        val errMsg = res.exceptionOrNull()?.localizedMessage ?: "$path আপলোড ব্যর্থ।"
                        _uiState.update { it.copy(cloudStatusText = errMsg) }
                        emitMessage(errMsg)
                        return@launch
                    }
                }
                val doneMsg = "রিপো সেটআপ সম্পন্ন! এখন অডিও ও HTML বেছে নিয়ে '৩. আপলোড ও রেন্ডার শুরু করুন' চাপুন।"
                _uiState.update { it.copy(cloudStatusText = doneMsg) }
                emitMessage("রিপো অটো-সেটআপ সফল!")
            } finally {
                _uiState.update { it.copy(isDispatchingCloudJob = false) }
            }
        }
    }

    fun dispatchToCustomWebhook() {
        val settings = studioPreferences.cloudSettings.value
        val payload = buildCurrentCloudPayload()
        _uiState.update { it.copy(cloudStatusText = "Cloud Webhook-এ ৬০ FPS পে-লোড পাঠানো হচ্ছে...") }
        viewModelScope.launch {
            val res = CloudRenderClient.triggerCustomWebhook(settings.customWebhookUrl, payload)
            res.onSuccess { msg ->
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Webhook ত্রুটি।"
                _uiState.update { it.copy(cloudStatusText = msg) }
                emitMessage(msg)
            }
        }
    }

    fun refreshCloudJobs() {
        val settings = studioPreferences.cloudSettings.value
        val token = apiKeyManager.getGitHubToken()
        _uiState.update { it.copy(isCheckingCloudStatus = true) }
        viewModelScope.launch {
            val res = CloudRenderClient.fetchLatestGitHubRuns(settings, token)
            res.onSuccess { runs ->
                _uiState.update {
                    it.copy(
                        cloudJobs = runs,
                        isCheckingCloudStatus = false,
                        cloudStatusText = if (runs.isEmpty()) "এখনো কোনো ক্লাউড রেন্ডার রান নেই।" else "সর্বশেষ: ${runs.first().statusLabelBn}",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCheckingCloudStatus = false,
                        cloudStatusText = err.localizedMessage ?: "স্ট্যাটাস আনা যায়নি।",
                    )
                }
            }
        }
    }

    fun saveCloudBundleLocally() {
        val state = _uiState.value
        val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 15_000L)
            .coerceAtLeast(3_000L)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val yaml = CloudTemplateGenerator.generateGitHubWorkflowYaml(
                    engine = state.cloudEngine,
                    aspect = state.videoAspect,
                    fps = state.cloudFps.fps,
                    resolution = state.cloudResolution,
                )
                val script = state.cloudGeneratedCode.ifBlank {
                    CloudTemplateGenerator.generateEngineScript(
                        engine = state.cloudEngine,
                        projectTitle = state.projectTitle,
                        aspect = state.videoAspect,
                        fps = state.cloudFps.fps,
                        resolution = state.cloudResolution,
                        durationMs = durationMs,
                        cues = state.cues,
                        animationCode = state.animationHtml,
                        backgroundLayer = studioPreferences.activeBackgroundLayer(),
                    )
                }
                val payload = buildCurrentCloudPayload()
                StudioFileManager.saveCloudFile(context, "render-video.yml", yaml)
                StudioFileManager.saveCloudFile(context, "scene_${state.cloudEngine.id}.${state.cloudEngine.fileExt}", script)
                StudioFileManager.saveCloudFile(context, "cloud_payload.json", payload)
            }
            refreshManagedFiles()
            emitMessage("GitHub YAML, ৬০ FPS স্ক্রিপ্ট ও Payload JSON ফাইল ম্যানেজারে সেভ হয়েছে!")
        }
    }

    fun copyCloudWorkflowYaml() {
        val state = _uiState.value
        val yaml = CloudTemplateGenerator.generateGitHubWorkflowYaml(
            engine = state.cloudEngine,
            aspect = state.videoAspect,
            fps = state.cloudFps.fps,
            resolution = state.cloudResolution,
        )
        copyToClipboard("GitHub Workflow YAML", yaml)
    }

    fun copyCloudScript() {
        val state = _uiState.value
        val durationMs = (if (syncPlayer.durationMs.value > 0L) syncPlayer.durationMs.value else state.audioTrack?.durationMs ?: 15_000L)
            .coerceAtLeast(3_000L)
        val script = state.cloudGeneratedCode.ifBlank {
            CloudTemplateGenerator.generateEngineScript(
                engine = state.cloudEngine,
                projectTitle = state.projectTitle,
                aspect = state.videoAspect,
                fps = state.cloudFps.fps,
                resolution = state.cloudResolution,
                durationMs = durationMs,
                cues = state.cues,
                animationCode = state.animationHtml,
                backgroundLayer = studioPreferences.activeBackgroundLayer(),
            )
        }
        copyToClipboard("ক্লাউড রেন্ডার কোড", script)
    }

    // --- Offline JSON Export / Import Backup & Restore (No API Keys exported) ---

    fun exportBackupJsonToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val state = _uiState.value
                val payload = StudioBackupPayload(
                    projectTitle = state.projectTitle,
                    storyScript = state.storyScript,
                    cues = state.cues,
                    animationHtml = state.animationHtml,
                    savedProjects = savedProjects.value,
                    skills = videoSkills.value,
                    characters = characterProfiles.value,
                    backgroundLayers = backgroundLayers.value,
                    defaults = studioDefaults.value,
                    cloudSettings = cloudSettings.value,
                )
                val json = ProjectBackupManager.encodeToJson(payload)
                FileStorageHelper.writeTextToUri(context, uri, json)
                withContext(Dispatchers.IO) {
                    StudioFileManager.saveCloudFile(context, "shruti_backup_${System.currentTimeMillis()}.json", json)
                }
                refreshManagedFiles()
                emitMessage("সম্পূর্ণ প্রজেক্ট JSON ব্যাকআপ সেভ হয়েছে! (API কী সুরক্ষিতভাবে বাদ রাখা হয়েছে)")
            } catch (e: Exception) {
                emitMessage("ব্যাকআপ সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun importBackupJsonFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val (_, rawJson) = FileStorageHelper.readTextFromUri(context, uri)
                val payload = ProjectBackupManager.decodeFromJson(rawJson)
                studioPreferences.replaceAllPresetsFromBackup(
                    newSkills = payload.skills,
                    newCharacters = payload.characters,
                    newBgLayers = payload.backgroundLayers,
                )
                payload.defaults?.let { d ->
                    studioPreferences.updateDefaults { d }
                }
                payload.cloudSettings?.let { c ->
                    studioPreferences.updateCloudSettings { c }
                }
                payload.savedProjects.forEach { proj ->
                    localRepo.saveProject(proj)
                }
                _uiState.update {
                    it.copy(
                        projectTitle = payload.projectTitle.ifBlank { it.projectTitle },
                        storyScript = payload.storyScript.ifBlank { it.storyScript },
                        cues = if (payload.cues.isNotEmpty()) payload.cues else it.cues,
                        animationHtml = payload.animationHtml.ifBlank { it.animationHtml },
                    )
                }
                emitMessage("ব্যাকআপ সফলভাবে রিস্টোর হয়েছে! (${payload.savedProjects.size} প্রজেক্ট, ${payload.skills.size} স্কিল)")
            } catch (e: Exception) {
                emitMessage("ব্যাকআপ ইমপোর্ট ব্যর্থ: সঠিক Shruti JSON ফাইল দিন।")
            }
        }
    }

    // --- Output & Download File Manager ---

    fun refreshManagedFiles() {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) { StudioFileManager.listAllOutputFiles(context) }
            _uiState.update { it.copy(managedFiles = files) }
        }
    }

    fun deleteManagedFile(file: ManagedOutputFile) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { File(file.filePath).delete() }
            }
            refreshManagedFiles()
            emitMessage("ফাইল মুছে ফেলা হয়েছে: ${file.fileName}")
        }
    }

    fun exportManagedFileToUri(file: ManagedOutputFile, uri: Uri) {
        viewModelScope.launch {
            try {
                FileStorageHelper.copyFileToUri(context, file.filePath, uri)
                emitMessage("ফাইল সেভ হয়েছে: ${file.fileName}")
            } catch (e: Exception) {
                emitMessage("ফাইল সেভ করতে ব্যর্থ: ${e.localizedMessage ?: "ত্রুটি"}")
            }
        }
    }

    fun shareManagedFile(file: ManagedOutputFile) {
        try {
            val f = File(file.filePath)
            if (!f.exists()) {
                emitMessage("ফাইলটি পাওয়া যায়নি")
                return
            }
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            val mime = when {
                file.fileName.endsWith(".mp4", true) -> "video/mp4"
                file.fileName.endsWith(".mp3", true) -> "audio/mpeg"
                file.fileName.endsWith(".wav", true) -> "audio/wav"
                file.fileName.endsWith(".json", true) -> "application/json"
                else -> "text/plain"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, file.fileName).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            emitMessage("ফাইল শেয়ার করা যায়নি")
        }
    }

    private fun emitMessage(msg: String) {
        viewModelScope.launch { _snackbarEvents.emit(msg) }
    }

    override fun onCleared() {
        syncPlayer.releasePlayer()
        voicePreviewPlayer.releasePlayer()
        super.onCleared()
    }
}
