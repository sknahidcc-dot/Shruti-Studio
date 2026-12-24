package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.AiProvider
import com.example.data.ai.ApiKeyStatus
import com.example.domain.model.AppDestination
import com.example.domain.model.SubtitleExportFormat
import com.example.ui.screens.AudioTrimSheet
import com.example.ui.screens.CreatorPackSheet
import com.example.ui.screens.CueEditBottomSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioChatSheet
import com.example.ui.screens.SyncEditorScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioNavBar
import com.example.ui.theme.TextSecondary

private data class NavTabItem(
    val destination: AppDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val StudioNavTabs = listOf(
    NavTabItem(
        destination = AppDestination.SYNC_EDITOR,
        label = "সিঙ্ক",
        selectedIcon = Icons.Rounded.Subtitles,
        unselectedIcon = Icons.Outlined.Subtitles,
        testTag = "nav_sync_editor",
    ),
    NavTabItem(
        destination = AppDestination.VOICE_STUDIO,
        label = "ভয়েস",
        selectedIcon = Icons.Rounded.RecordVoiceOver,
        unselectedIcon = Icons.Outlined.RecordVoiceOver,
        testTag = "nav_voice_studio",
    ),
    NavTabItem(
        destination = AppDestination.SETTINGS,
        label = "সেটিংস",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
    ),
)

private val SPEED_STEPS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun ShrotiStudioApp(
    viewModel: StudioViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isPlaying by viewModel.syncPlayer.isPlaying.collectAsStateWithLifecycle()
    val positionMs by viewModel.syncPlayer.positionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.syncPlayer.durationMs.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.syncPlayer.playbackSpeed.collectAsStateWithLifecycle()
    val activeCueIndex by viewModel.activeCueIndex.collectAsStateWithLifecycle()
    val syncReport by viewModel.syncReport.collectAsStateWithLifecycle()

    val isVoicePlaying by viewModel.voicePreviewPlayer.isPlaying.collectAsStateWithLifecycle()
    val voicePosMs by viewModel.voicePreviewPlayer.positionMs.collectAsStateWithLifecycle()
    val voiceDurMs by viewModel.voicePreviewPlayer.durationMs.collectAsStateWithLifecycle()

    val voiceClips by viewModel.voiceClips.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val activeApiKeyId by viewModel.activeApiKeyId.collectAsStateWithLifecycle()
    val autoFailover by viewModel.autoFailover.collectAsStateWithLifecycle()
    val studioDefaults by viewModel.studioDefaults.collectAsStateWithLifecycle()
    val videoSkills by viewModel.videoSkills.collectAsStateWithLifecycle()
    val characterProfiles by viewModel.characterProfiles.collectAsStateWithLifecycle()
    val backgroundLayers by viewModel.backgroundLayers.collectAsStateWithLifecycle()
    val activeBgLayerId by viewModel.activeBgLayerId.collectAsStateWithLifecycle()
    val cloudSettings by viewModel.cloudSettings.collectAsStateWithLifecycle()
    val hasGitHubToken by viewModel.hasGitHubToken.collectAsStateWithLifecycle()

    val configuredProviders = remember(apiKeys) {
        apiKeys.filter { it.isEnabled && it.status != ApiKeyStatus.INVALID }
            .map { it.provider }
            .distinct()
    }
    val selectedTextProvider = AiProvider.fromId(studioDefaults.defaultTextProvider)
    val geminiKeys = remember(apiKeys) {
        apiKeys.filter { it.provider == AiProvider.GEMINI && it.isEnabled && it.status != ApiKeyStatus.INVALID }
    }
    val hasEnabledGeminiKey = geminiKeys.isNotEmpty()
    val resolvedTextModel = AiProvider.migrateLegacyModelId(selectedTextProvider, studioDefaults.defaultTextModel)
    val activeTextModelLabel = if (selectedTextProvider in configuredProviders) {
        "${selectedTextProvider.shortLabel} • $resolvedTextModel"
    } else if (configuredProviders.isNotEmpty()) {
        "${configuredProviders.first().shortLabel} • ${configuredProviders.first().defaultModelId}"
    } else {
        "gemini-4-hydrogen (Firebase)"
    }
    val activeTtsModelLabel = if (hasEnabledGeminiKey) studioDefaults.defaultTtsModel else "API Key যোগ করুন (Gemini 3.8 TTS)"
    val activeAccountLabel = if (hasEnabledGeminiKey) {
        geminiKeys.firstOrNull { it.id == activeApiKeyId }?.label
            ?: geminiKeys.first().label
    } else {
        "Gemini কী নেই"
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingVoiceExportPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back handler returns secondary tabs to Sync Editor cleanly
    BackHandler(enabled = uiState.currentTab != AppDestination.SYNC_EDITOR) {
        viewModel.selectTab(AppDestination.SYNC_EDITOR)
    }

    // Zero-permission SAF pickers & exporters (Play Policy compliant)
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importAudio(uri)
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importVideoForSrt(uri)
    }

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importSrt(uri)
    }

    var pendingClipForSrt by remember { mutableStateOf<com.example.domain.model.GeneratedVoiceClip?>(null) }
    var pendingExportFormat by remember { mutableStateOf(SubtitleExportFormat.SRT) }

    val srtExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri ->
        if (uri != null) viewModel.exportSrtToUri(uri)
    }

    val vttExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/vtt"),
    ) { uri ->
        if (uri != null) viewModel.exportSubtitleFormat(SubtitleExportFormat.VTT, uri)
    }

    val textFormatExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) viewModel.exportSubtitleFormat(pendingExportFormat, uri)
    }

    val clipSrtExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri ->
        val clip = pendingClipForSrt
        if (uri != null && clip != null) {
            viewModel.exportClipSrtToUri(clip, uri)
        }
        pendingClipForSrt = null
    }

    val mp3Exporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mpeg"),
    ) { uri ->
        val path = pendingVoiceExportPath
        if (uri != null && path != null) {
            viewModel.exportVoiceClipToUri(path, uri)
        }
        pendingVoiceExportPath = null
    }

    // Zero-permission pickers for AI Creator Chat demo attachments
    val chatImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.attachChatImage(uri)
    }

    val chatFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.attachChatFile(uri)
    }

    val wavExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav"),
    ) { uri ->
        val path = pendingVoiceExportPath
        if (uri != null && path != null) {
            viewModel.exportVoiceClipToUri(path, uri)
        }
        pendingVoiceExportPath = null
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioNavBar,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        StudioNavTabs.forEach { tab ->
                            val selected = uiState.currentTab == tab.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.bodySmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SignalAmber,
                                    selectedTextColor = SignalAmber,
                                    indicatorColor = SignalAmberDim,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = StudioNavBar,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        StudioNavTabs.forEach { tab ->
                            val selected = uiState.currentTab == tab.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SignalAmber,
                                    selectedTextColor = SignalAmber,
                                    indicatorColor = SignalAmberDim,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)

                    when (uiState.currentTab) {
                        AppDestination.SYNC_EDITOR -> {
                            SyncEditorScreen(
                                uiState = uiState,
                                activeTextModelLabel = activeTextModelLabel,
                                isPlaying = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                activeCueIndex = activeCueIndex,
                                syncReport = syncReport,
                                onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                onImportVideo = { videoPicker.launch(arrayOf("video/*")) },
                                onImportSrt = { srtPicker.launch(arrayOf("*/*")) },
                                onExportSrt = {
                                    val name = uiState.srtFileName.ifBlank { "bangla_subtitles.srt" }
                                    srtExporter.launch(if (name.endsWith(".srt", true)) name else "$name.srt")
                                },
                                onShareSrt = viewModel::shareCurrentSrt,
                                onOpenExportFormatSheet = { viewModel.setShowExportFormatSheet(true) },
                                onDismissExportFormatSheet = { viewModel.setShowExportFormatSheet(false) },
                                onExportFormat = { format ->
                                    val base = uiState.srtFileName.substringBeforeLast('.').ifBlank { "bangla_subtitles" }
                                    pendingExportFormat = format
                                    when (format) {
                                        SubtitleExportFormat.SRT -> srtExporter.launch("$base.srt")
                                        SubtitleExportFormat.VTT -> vttExporter.launch("$base.vtt")
                                        SubtitleExportFormat.LRC -> textFormatExporter.launch("$base.lrc")
                                        SubtitleExportFormat.TXT -> textFormatExporter.launch("$base.txt")
                                    }
                                },
                                onShareFormat = viewModel::shareSubtitleFormat,
                                onApplyReelsFormat = viewModel::applyReelsCaptionFormat,
                                onApplyYouTubeFormat = viewModel::applyYouTubeCaptionFormat,
                                onGenerateCreatorPack = { viewModel.generateCreatorPack(fromVoiceStudio = false) },
                                onTogglePlay = viewModel.syncPlayer::togglePlayPause,
                                onSeek = viewModel.syncPlayer::seekTo,
                                onSeekBy = viewModel.syncPlayer::seekBy,
                                onCycleSpeed = {
                                    val currentIdx = SPEED_STEPS.indexOfFirst { it >= playbackSpeed - 0.01f }
                                        .takeIf { it >= 0 } ?: 2
                                    viewModel.syncPlayer.setSpeed(SPEED_STEPS[(currentIdx + 1) % SPEED_STEPS.size])
                                },
                                onShiftOffset = viewModel::shiftAllCues,
                                onResetOffset = viewModel::resetOffset,
                                onToggleAutoScroll = viewModel::toggleAutoScroll,
                                onOpenAiTranscribeSheet = { viewModel.setShowAiTranscribeSheet(true) },
                                onDismissAiTranscribeSheet = { viewModel.setShowAiTranscribeSheet(false) },
                                onSelectTranscribeMode = viewModel::setTranscribeMode,
                                onRunAiTranscribe = viewModel::generateBengaliSrtWithAi,
                                onPolishSrt = viewModel::polishExistingSrtWithAi,
                                onDismissAiBanner = viewModel::dismissSyncAiBanner,
                                onShowSyncReport = viewModel::setShowSyncReportDialog,
                                onAddCue = viewModel::addCueAtCurrentPosition,
                                onJumpToCue = viewModel::jumpToCue,
                                onEditCue = viewModel::openCueEditor,
                                onLoopCue = viewModel::toggleLoopCue,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onOpenAudioTrim = viewModel::openAudioTrimSheet,
                                onExportAudioMp3 = {
                                    viewModel.prepareCurrentAudioMp3AndExport { path, suggestedName ->
                                        pendingVoiceExportPath = path
                                        mp3Exporter.launch(suggestedName)
                                    }
                                },
                                modifier = contentModifier,
                            )
                        }

                        AppDestination.VOICE_STUDIO -> {
                            VoiceStudioScreen(
                                uiState = uiState,
                                activeTtsModelLabel = activeTtsModelLabel,
                                activeAccountLabel = activeAccountLabel,
                                isClipPlaying = isVoicePlaying,
                                clipPositionMs = voicePosMs,
                                clipDurationMs = voiceDurMs,
                                onTitleChange = viewModel::updateStoryTitle,
                                onScriptChange = viewModel::updateStoryScript,
                                onImportFromSrt = viewModel::importScriptFromCurrentSrt,
                                onEnhanceScript = viewModel::enhanceScriptWithAi,
                                onSelectVoice = viewModel::selectVoicePersona,
                                onSelectVoiceMode = viewModel::selectVoiceMode,
                                onAssignSpeakerVoice = viewModel::assignSpeakerVoice,
                                onSelectStyle = viewModel::selectStoryStyle,
                                onSelectIntensity = viewModel::selectEmotionIntensity,
                                onGenerateVoice = viewModel::generateStoryVoice,
                                onGenerateCreatorPack = { viewModel.generateCreatorPack(fromVoiceStudio = true) },
                                onOpenChat = { viewModel.setShowStudioChat(true) },
                                onPlayClip = viewModel::playVoiceClip,
                                onExportClipMp3 = { clip ->
                                    pendingVoiceExportPath = clip.filePath
                                    if (clip.filePath.endsWith(".mp3", ignoreCase = true)) {
                                        mp3Exporter.launch("${clip.title}.mp3")
                                    } else {
                                        wavExporter.launch("${clip.title}.wav")
                                    }
                                },
                                onExportClipSrt = { clip ->
                                    pendingClipForSrt = clip
                                    clipSrtExporter.launch("${clip.title}.srt")
                                },
                                onShareClip = viewModel::shareVoiceClip,
                                onOpenClipInEditor = { clip -> viewModel.openVoiceClipInSyncEditor(clip, true) },
                                onDismissVoiceBanner = viewModel::dismissVoiceAiBanner,
                                onDismissEnhanceBanner = viewModel::dismissScriptEnhanceBanner,
                                modifier = contentModifier,
                            )
                        }

                        AppDestination.VIDEO_MAKER,
                        AppDestination.PROJECTS -> {
                            LaunchedEffect(Unit) {
                                viewModel.selectTab(AppDestination.SYNC_EDITOR)
                            }
                        }

                        AppDestination.SETTINGS -> {
                            SettingsScreen(
                                apiKeys = apiKeys,
                                activeKeyId = activeApiKeyId,
                                autoFailover = autoFailover,
                                testingKeyId = uiState.testingApiKeyId,
                                studioDefaults = studioDefaults,
                                skills = videoSkills,
                                characters = characterProfiles,
                                backgroundLayers = backgroundLayers,
                                activeBgLayerId = activeBgLayerId,
                                cloudSettings = cloudSettings,
                                hasGitHubToken = hasGitHubToken,
                                cloudStatusText = uiState.cloudStatusText,
                                cloudJobs = uiState.cloudJobs,
                                isCheckingCloudStatus = uiState.isCheckingCloudStatus,
                                isDispatchingCloudJob = uiState.isDispatchingCloudJob,
                                isCancellingCloudJob = uiState.isCancellingCloudJob,
                                onSaveCloudSettings = viewModel::updateCloudSettings,
                                onSaveGitHubToken = viewModel::saveGitHubToken,
                                onUploadBundleAndRender = viewModel::uploadBundleAndTriggerGitHubRender,
                                onCancelCloudJob = viewModel::cancelActiveCloudJob,
                                onAutoSetupRepo = viewModel::autoSetupGitHubRenderRepo,
                                onRefreshCloudJobs = viewModel::refreshCloudJobs,
                                onSelectBgLayer = viewModel::setActiveBackgroundLayer,
                                onAddBgLayer = viewModel::addBackgroundLayer,
                                onDeleteBgLayer = viewModel::deleteBackgroundLayer,
                                onAddKey = viewModel::addApiKey,
                                onSelectActiveKey = viewModel::selectActiveApiKey,
                                onToggleKeyEnabled = viewModel::toggleApiKeyEnabled,
                                onTestKey = viewModel::testApiKey,
                                onDeleteKey = viewModel::removeApiKey,
                                onToggleAutoFailover = viewModel::toggleAutoFailover,
                                onResetQuotaFlags = viewModel::resetQuotaFlags,
                                onUpdateDefaultTextProvider = viewModel::selectTextProvider,
                                onUpdateDefaultTextModel = viewModel::updateDefaultTextModel,
                                onUpdateDefaultTtsModel = viewModel::updateDefaultTtsModel,
                                onUpdateDefaultVoice = viewModel::updateDefaultVoice,
                                onUpdateDefaultLanguage = viewModel::updateDefaultLanguage,
                                onSelectActiveSkill = viewModel::setActiveSkill,
                                onAddSkill = viewModel::addVideoSkill,
                                onDeleteSkill = viewModel::deleteVideoSkill,
                                onSelectActiveCharacter = viewModel::setActiveCharacter,
                                onAddCharacter = viewModel::addCharacterProfile,
                                onDeleteCharacter = viewModel::deleteCharacterProfile,
                                modifier = contentModifier,
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Cue Edit Modal Sheet with Auto-Cascade Timestamp Shift
    uiState.editingCue?.let { cue ->
        val sortedCues = remember(uiState.cues) { uiState.cues.sortedBy { it.startMs } }
        val cuePos = sortedCues.indexOfFirst { it.id == cue.id }
        val followingCount = if (cuePos >= 0) (sortedCues.lastIndex - cuePos).coerceAtLeast(0) else 0
        val nextCueStartMs = if (cuePos >= 0 && cuePos < sortedCues.lastIndex) sortedCues[cuePos + 1].startMs else null
        CueEditBottomSheet(
            cue = cue,
            followingCount = followingCount,
            nextCueStartMs = nextCueStartMs,
            currentPlaybackMs = positionMs,
            onDismiss = viewModel::dismissCueEditor,
            onSave = viewModel::saveEditedCue,
            onSplit = viewModel::splitCue,
            onMergeNext = viewModel::mergeCueWithNext,
            onDelete = viewModel::deleteCue,
        )
    }

    // Audio Trim / Crop → MP3 Sheet
    if (uiState.showAudioTrimSheet && uiState.audioTrack != null) {
        val track = uiState.audioTrack!!
        val trimDuration = if (durationMs > 0L) durationMs else track.durationMs
        AudioTrimSheet(
            audioTitle = track.displayName,
            durationMs = trimDuration,
            waveformPeaks = uiState.waveformPeaks,
            hasSrtCues = uiState.cues.isNotEmpty(),
            isPlayingPreview = isPlaying,
            isProcessing = uiState.isTrimmingAudio,
            statusText = uiState.trimStatusText,
            onPreviewRange = viewModel::previewTrimRange,
            onStopPreview = viewModel::stopTrimPreview,
            onApplyTrim = { startMs, endMs, mode, updateSrt ->
                viewModel.trimCurrentAudio(startMs, endMs, mode, updateSrt)
            },
            onSaveMp3Direct = { startMs, endMs, mode ->
                viewModel.trimCurrentAudio(startMs, endMs, mode, updateSrt = false) { path, suggestedName ->
                    pendingVoiceExportPath = path
                    mp3Exporter.launch(suggestedName)
                }
            },
            onDismiss = viewModel::dismissAudioTrimSheet,
        )
    }

    // AI Creator Content Pack Sheet
    uiState.creatorPack?.let { pack ->
        CreatorPackSheet(
            pack = pack,
            onCopyText = viewModel::copyToClipboard,
            onSharePack = viewModel::shareCreatorPack,
            onDismiss = viewModel::dismissCreatorPack,
        )
    }

    // Free AI Creator Chat Sheet
    if (uiState.showStudioChatSheet) {
        StudioChatSheet(
            messages = uiState.chatMessages,
            isSending = uiState.isChatSending,
            statusText = uiState.chatStatusText,
            activeModelLabel = activeTextModelLabel,
            selectedProvider = selectedTextProvider,
            configuredProviders = configuredProviders,
            skills = videoSkills,
            activeSkillId = studioDefaults.activeSkillId,
            characters = characterProfiles,
            activeCharacterId = studioDefaults.activeCharacterId,
            pendingAttachments = uiState.pendingChatAttachments,
            onSelectProvider = viewModel::selectTextProvider,
            onSelectSkill = viewModel::setActiveSkill,
            onSelectCharacter = viewModel::setActiveCharacter,
            onPickImageAttachment = {
                chatImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPickFileAttachment = {
                chatFilePicker.launch(arrayOf("text/*", "application/pdf", "application/json", "audio/*", "image/*", "*/*"))
            },
            onRemoveAttachment = viewModel::removeChatAttachment,
            onSendMessage = viewModel::sendChatMessage,
            onSendToVoiceStudio = viewModel::sendChatTextToVoiceStudio,
            onCopyText = { text -> viewModel.copyToClipboard("স্ক্রিপ্ট", text) },
            onClearChat = viewModel::clearChatHistory,
            onDismiss = { viewModel.setShowStudioChat(false) },
        )
    }
}
