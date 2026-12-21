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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.RecordVoiceOver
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
import com.example.domain.model.AppDestination
import com.example.ui.screens.CueEditBottomSheet
import com.example.ui.screens.ProjectsScreen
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
        label = "সিঙ্ক এডিটর",
        selectedIcon = Icons.Rounded.Subtitles,
        unselectedIcon = Icons.Outlined.Subtitles,
        testTag = "nav_sync_editor",
    ),
    NavTabItem(
        destination = AppDestination.VOICE_STUDIO,
        label = "ভয়েস স্টুডিও",
        selectedIcon = Icons.Rounded.RecordVoiceOver,
        unselectedIcon = Icons.Outlined.RecordVoiceOver,
        testTag = "nav_voice_studio",
    ),
    NavTabItem(
        destination = AppDestination.PROJECTS,
        label = "প্রজেক্ট",
        selectedIcon = Icons.Rounded.Folder,
        unselectedIcon = Icons.Outlined.Folder,
        testTag = "nav_projects",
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

    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val voiceClips by viewModel.voiceClips.collectAsStateWithLifecycle()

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

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importSrt(uri)
    }

    val srtExporter = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip"),
    ) { uri ->
        if (uri != null) viewModel.exportSrtToUri(uri)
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
                                isPlaying = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                activeCueIndex = activeCueIndex,
                                syncReport = syncReport,
                                onImportAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                onImportSrt = { srtPicker.launch(arrayOf("*/*")) },
                                onExportSrt = {
                                    val name = uiState.srtFileName.ifBlank { "bangla_subtitles.srt" }
                                    srtExporter.launch(if (name.endsWith(".srt", true)) name else "$name.srt")
                                },
                                onShareSrt = viewModel::shareCurrentSrt,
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
                                modifier = contentModifier,
                            )
                        }

                        AppDestination.VOICE_STUDIO -> {
                            VoiceStudioScreen(
                                uiState = uiState,
                                isClipPlaying = isVoicePlaying,
                                clipPositionMs = voicePosMs,
                                clipDurationMs = voiceDurMs,
                                onTitleChange = viewModel::updateStoryTitle,
                                onScriptChange = viewModel::updateStoryScript,
                                onImportFromSrt = viewModel::importScriptFromCurrentSrt,
                                onEnhanceScript = viewModel::enhanceScriptWithAi,
                                onSelectVoice = viewModel::selectVoicePersona,
                                onSelectStyle = viewModel::selectStoryStyle,
                                onGenerateVoice = viewModel::generateStoryVoice,
                                onPlayClip = viewModel::playVoiceClip,
                                onExportClip = { clip ->
                                    pendingVoiceExportPath = clip.filePath
                                    wavExporter.launch("${clip.title}.wav")
                                },
                                onShareClip = viewModel::shareVoiceClip,
                                onOpenClipInEditor = { clip -> viewModel.openVoiceClipInSyncEditor(clip, true) },
                                onDismissVoiceBanner = viewModel::dismissVoiceAiBanner,
                                onDismissEnhanceBanner = viewModel::dismissScriptEnhanceBanner,
                                modifier = contentModifier,
                            )
                        }

                        AppDestination.PROJECTS -> {
                            ProjectsScreen(
                                projects = savedProjects,
                                voiceClips = voiceClips,
                                activeClipPath = uiState.activeClipPlaybackPath,
                                isClipPlaying = isVoicePlaying,
                                onNewProject = viewModel::startNewProject,
                                onOpenProject = viewModel::openSavedProject,
                                onDeleteProject = viewModel::deleteSavedProject,
                                onPlayVoiceClip = viewModel::playVoiceClip,
                                onExportVoiceClip = { clip ->
                                    pendingVoiceExportPath = clip.filePath
                                    wavExporter.launch("${clip.title}.wav")
                                },
                                onOpenVoiceClipInEditor = { clip -> viewModel.openVoiceClipInSyncEditor(clip, true) },
                                onDeleteVoiceClip = viewModel::deleteVoiceClip,
                                modifier = contentModifier,
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Cue Edit Modal Sheet
    uiState.editingCue?.let { cue ->
        CueEditBottomSheet(
            cue = cue,
            currentPlaybackMs = positionMs,
            onDismiss = viewModel::dismissCueEditor,
            onSave = viewModel::saveEditedCue,
            onSplit = viewModel::splitCue,
            onMergeNext = viewModel::mergeCueWithNext,
            onDelete = viewModel::deleteCue,
        )
    }
}
