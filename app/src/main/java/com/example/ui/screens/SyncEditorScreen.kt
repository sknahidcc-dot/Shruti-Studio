package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.AiTranscribeMode
import com.example.domain.model.IssueSeverity
import com.example.domain.model.SrtCue
import com.example.domain.model.SubtitleExportFormat
import com.example.domain.model.SyncReport
import com.example.domain.srt.SrtEngine
import com.example.ui.StudioUiState
import com.example.ui.components.AiStatusBanner
import com.example.ui.components.AudioTransportBar
import com.example.ui.components.InteractiveWaveformTimeline
import com.example.ui.components.LiveCaptionStage
import com.example.ui.components.SyncHealthBadge
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.EmeraldSync
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.OnTeal
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncEditorScreen(
    uiState: StudioUiState,
    activeTextModelLabel: String,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    activeCueIndex: Int,
    syncReport: SyncReport,
    onImportAudio: () -> Unit,
    onImportVideo: () -> Unit,
    onImportSrt: () -> Unit,
    onExportSrt: () -> Unit,
    onShareSrt: () -> Unit,
    onOpenExportFormatSheet: () -> Unit,
    onDismissExportFormatSheet: () -> Unit,
    onExportFormat: (SubtitleExportFormat) -> Unit,
    onShareFormat: (SubtitleExportFormat) -> Unit,
    onApplyReelsFormat: () -> Unit,
    onApplyYouTubeFormat: () -> Unit,
    onGenerateCreatorPack: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onShiftOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onOpenAiTranscribeSheet: () -> Unit,
    onDismissAiTranscribeSheet: () -> Unit,
    onSelectTranscribeMode: (AiTranscribeMode) -> Unit,
    onRunAiTranscribe: () -> Unit,
    onPolishSrt: () -> Unit,
    onDismissAiBanner: () -> Unit,
    onShowSyncReport: (Boolean) -> Unit,
    onAddCue: () -> Unit,
    onJumpToCue: (SrtCue) -> Unit,
    onEditCue: (SrtCue) -> Unit,
    onLoopCue: (SrtCue) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenAudioTrim: () -> Unit = {},
    onExportAudioMp3: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val effectiveDuration = if (durationMs > 0L) durationMs else uiState.audioTrack?.durationMs ?: 0L
    val activeCue = uiState.cues.getOrNull(activeCueIndex)

    // Auto-scroll smoothly to active subtitle during playback
    LaunchedEffect(activeCueIndex, isPlaying, uiState.autoScrollEnabled) {
        if (uiState.autoScrollEnabled && isPlaying && activeCueIndex >= 0) {
            listState.animateScrollToItem(activeCueIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        // Studio Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Shruti Studio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = uiState.audioTrack?.displayName ?: "মডেল: $activeTextModelLabel",
                    style = if (uiState.audioTrack != null) MaterialTheme.typography.bodySmall else TimecodeTextStyle.copy(fontSize = 10.sp),
                    color = WaveformTeal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onUndo,
                enabled = uiState.canUndo,
                modifier = Modifier.testTag("undo_button"),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "আনডু",
                    tint = if (uiState.canUndo) MaterialTheme.colorScheme.onBackground else StudioBorder,
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = uiState.canRedo,
                modifier = Modifier.testTag("redo_button"),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "রিডু",
                    tint = if (uiState.canRedo) MaterialTheme.colorScheme.onBackground else StudioBorder,
                )
            }
            IconButton(
                onClick = onShareSrt,
                enabled = uiState.cues.isNotEmpty(),
                modifier = Modifier.testTag("share_srt_button"),
            ) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "SRT শেয়ার করুন",
                    tint = if (uiState.cues.isNotEmpty()) SignalAmber else StudioBorder,
                )
            }
            IconButton(
                onClick = onExportSrt,
                enabled = uiState.cues.isNotEmpty(),
                modifier = Modifier.testTag("export_srt_button"),
            ) {
                Icon(
                    Icons.Rounded.FileDownload,
                    contentDescription = "SRT সেভ করুন",
                    tint = if (uiState.cues.isNotEmpty()) WaveformTeal else StudioBorder,
                )
            }
        }

        // Scrollable workspace
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // AI Status Banner
            AiStatusBanner(
                state = uiState.syncAiState,
                onDismiss = onDismissAiBanner,
            )

            // Quick Import & AI Action Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioPillAction(
                    label = if (uiState.audioTrack == null) "অডিও আনুন" else "অডিও বদলান",
                    icon = Icons.Rounded.AudioFile,
                    containerColor = if (uiState.audioTrack == null) SignalAmber else StudioSurfaceElevated,
                    contentColor = if (uiState.audioTrack == null) OnAmber else MaterialTheme.colorScheme.onBackground,
                    onClick = onImportAudio,
                    tag = "import_audio_button",
                )
                StudioPillAction(
                    label = "ভিডিও → MP3/SRT",
                    icon = Icons.Rounded.VideoFile,
                    containerColor = StudioSurfaceElevated,
                    contentColor = SignalAmber,
                    onClick = onImportVideo,
                    tag = "import_video_button",
                )
                if (uiState.audioTrack != null) {
                    StudioPillAction(
                        label = "অডিও কাটুন",
                        icon = Icons.Rounded.ContentCut,
                        containerColor = SignalAmberDim,
                        contentColor = SignalAmber,
                        onClick = onOpenAudioTrim,
                        tag = "open_audio_trim_button",
                    )
                    StudioPillAction(
                        label = if (uiState.isExportingAudioMp3) "MP3 তৈরি..." else "MP3 সেভ",
                        icon = Icons.Rounded.FileDownload,
                        containerColor = StudioSurfaceElevated,
                        contentColor = WaveformTeal,
                        onClick = { if (!uiState.isExportingAudioMp3) onExportAudioMp3() },
                        tag = "export_audio_mp3_button",
                    )
                }
                StudioPillAction(
                    label = "SRT আনুন",
                    icon = Icons.Rounded.UploadFile,
                    containerColor = StudioSurfaceElevated,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    onClick = onImportSrt,
                    tag = "import_srt_button",
                )
                StudioPillAction(
                    label = "AI বাংলা SRT",
                    icon = Icons.Rounded.AutoAwesome,
                    containerColor = WaveformTeal,
                    contentColor = OnTeal,
                    onClick = onOpenAiTranscribeSheet,
                    tag = "ai_generate_srt_button",
                )
                if (uiState.cues.isNotEmpty()) {
                    StudioPillAction(
                        label = "বানান ও সিঙ্ক ফিক্স",
                        icon = Icons.Rounded.Spellcheck,
                        containerColor = StudioSurfaceElevated,
                        contentColor = SignalAmber,
                        onClick = onPolishSrt,
                        tag = "polish_srt_button",
                    )
                    StudioPillAction(
                        label = "Reels / এক্সপোর্ট",
                        icon = Icons.Rounded.Subtitles,
                        containerColor = StudioSurfaceElevated,
                        contentColor = WaveformTeal,
                        onClick = onOpenExportFormatSheet,
                        tag = "open_export_format_button",
                    )
                    StudioPillAction(
                        label = "AI কন্টেন্ট প্যাক",
                        icon = Icons.Rounded.AutoAwesome,
                        containerColor = SignalAmberDim,
                        contentColor = SignalAmber,
                        onClick = onGenerateCreatorPack,
                        tag = "creator_pack_button",
                    )
                }
            }

            // Show atmospheric Hero onboarding card if nothing loaded yet
            if (uiState.audioTrack == null && uiState.cues.isEmpty()) {
                Spacer(Modifier.height(4.dp))
                StudioHeroCard(
                    onImportAudio = onImportAudio,
                    onImportSrt = onImportSrt,
                )
            } else {
                // Real Waveform + Cue Timeline
                InteractiveWaveformTimeline(
                    peaks = uiState.waveformPeaks,
                    cues = uiState.cues,
                    positionMs = positionMs,
                    durationMs = effectiveDuration,
                    isLoading = uiState.isExtractingWaveform,
                    onSeek = onSeek,
                )

                // Live Subtitle Preview Stage
                LiveCaptionStage(
                    activeCue = activeCue,
                    hasAudio = uiState.audioTrack != null,
                    hasCues = uiState.cues.isNotEmpty(),
                )

                // Transport controls
                AudioTransportBar(
                    isPlaying = isPlaying,
                    enabled = uiState.audioTrack != null,
                    speed = playbackSpeed,
                    onTogglePlay = onTogglePlay,
                    onRewind = { onSeekBy(-5000L) },
                    onForward = { onSeekBy(5000L) },
                    onCycleSpeed = onCycleSpeed,
                )

                // Sync Shifter + Diagnostics Bar
                if (uiState.cues.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SyncHealthBadge(
                            report = syncReport,
                            onClick = { onShowSyncReport(true) },
                        )
                        val hasOversizedCue = uiState.cues.any { cue ->
                            cue.text.replace("\n", "").length > 48 || (cue.endMs - cue.startMs) > 6_000L
                        }
                        Surface(
                            onClick = onApplyReelsFormat,
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasOversizedCue) SignalAmberDim else StudioSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (hasOversizedCue) SignalAmber.copy(alpha = 0.7f) else StudioBorder,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_reels_split_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCut,
                                    contentDescription = "বড় সাবটাইটেল ছোট লাইনে ভাগ করুন",
                                    tint = if (hasOversizedCue) SignalAmber else WaveformTeal,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = if (hasOversizedCue) "ছোট লাইন করুন" else "রিলস ১–২ লাইন",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (hasOversizedCue) SignalAmber else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                )
                            }
                        }
                        OffsetButton("-500ms") { onShiftOffset(-500L) }
                        OffsetButton("-100ms") { onShiftOffset(-100L) }
                        OffsetButton("+100ms") { onShiftOffset(100L) }
                        OffsetButton("+500ms") { onShiftOffset(500L) }
                        if (uiState.totalOffsetMs != 0L) {
                            Surface(
                                onClick = onResetOffset,
                                shape = RoundedCornerShape(10.dp),
                                color = SignalAmberDim,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "রিসেট (${if (uiState.totalOffsetMs > 0) "+" else ""}${uiState.totalOffsetMs}ms)",
                                        style = TimecodeTextStyle,
                                        color = SignalAmber,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subtitle List Header
        if (uiState.audioTrack != null || uiState.cues.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = WaveformTeal,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "সাবটাইটেল লাইন (${uiState.cues.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = uiState.autoScrollEnabled,
                        onClick = onToggleAutoScroll,
                        label = { Text("অটো স্ক্রল", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = {
                            Icon(Icons.Rounded.SwapVert, null, Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WaveformTealDim,
                            selectedLabelColor = WaveformTeal,
                            selectedLeadingIconColor = WaveformTeal,
                        ),
                    )
                    IconButton(
                        onClick = onAddCue,
                        modifier = Modifier.testTag("add_cue_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "নতুন সাবটাইটেল যোগ করুন",
                            tint = SignalAmber,
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (uiState.cues.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = StudioSurface,
                            border = BorderStroke(1.dp, StudioBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = WaveformTeal,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = "অডিও প্রস্তুত! এবার বাংলা SRT তৈরি করুন",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "Gemini AI আপনার অডিও শুনে সঠিক টাইমকোডসহ বাংলা সাবটাইটেল তৈরি করে দেবে, অথবা আপনি নিজের .srt ফাইল ইমপোর্ট করতে পারেন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onOpenAiTranscribeSheet,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = WaveformTeal,
                                            contentColor = OnTeal,
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("AI বাংলা SRT তৈরি")
                                    }
                                    OutlinedButton(
                                        onClick = onImportSrt,
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Text("SRT আনুন")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = uiState.cues,
                        key = { _, cue -> cue.id },
                    ) { idx, cue ->
                        val isActive = idx == activeCueIndex
                        val isLooping = uiState.loopingCueId == cue.id
                        SrtCueCard(
                            cue = cue,
                            isActive = isActive,
                            isLooping = isLooping,
                            onTap = { onJumpToCue(cue) },
                            onEdit = { onEditCue(cue) },
                            onLoop = { onLoopCue(cue) },
                        )
                    }
                }
            }
        }
    }

    // AI Bengali SRT Mode Selector Sheet
    if (uiState.showAiTranscribeSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissAiTranscribeSheet,
            containerColor = StudioSurface,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = WaveformTeal, modifier = Modifier.size(24.dp))
                    Text(
                        text = "AI বাংলা SRT জেনারেটর",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Text(
                    text = "সক্রিয় মডেল: $activeTextModelLabel • বড় অডিও স্বয়ংক্রিয়ভাবে ৪০ সেকেন্ডের ছোট খণ্ডে ভাগ করে নিখুঁত বাংলা SRT তৈরি হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                AiTranscribeMode.entries.forEach { mode ->
                    val selected = uiState.selectedTranscribeMode == mode
                    Surface(
                        onClick = { onSelectTranscribeMode(mode) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) WaveformTealDim else StudioSurfaceElevated,
                        border = BorderStroke(1.5.dp, if (selected) WaveformTeal else StudioBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.labelBn,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) WaveformTeal else MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = mode.descriptionBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = WaveformTeal)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (uiState.audioTrack == null) {
                            onDismissAiTranscribeSheet()
                            onImportAudio()
                        } else {
                            onRunAiTranscribe()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("confirm_ai_srt_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalAmber,
                        contentColor = OnAmber,
                    ),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (uiState.audioTrack == null) "প্রথমে অডিও সিলেক্ট করুন" else "বাংলা SRT তৈরি শুরু করুন",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }

    // Sync Diagnostics Dialog
    if (uiState.showSyncReportDialog) {
        AlertDialog(
            onDismissRequest = { onShowSyncReport(false) },
            containerColor = StudioSurfaceElevated,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Tune, null, tint = SignalAmber)
                    Text("সিঙ্ক স্বাস্থ্য রিপোর্ট (${syncReport.healthScore}%)")
                }
            },
            text = {
                if (syncReport.issues.isEmpty()) {
                    Text(
                        "অসাধারণ! কোনো ওভারল্যাপ, টাইমকোড ত্রুটি বা অতিরিক্ত পড়ার গতি পাওয়া যায়নি। আপনার অডিও ও SRT নিখুঁতভাবে সিঙ্ক আছে।",
                        color = EmeraldSync,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        syncReport.issues.take(10).forEach { issue ->
                            Text(
                                text = "• ${issue.messageBn}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (issue.severity == IssueSeverity.ERROR) CoralPulse else SignalAmber,
                            )
                        }
                        if (syncReport.issues.size > 10) {
                            Text(
                                text = "এবং আরও ${syncReport.issues.size - 10}টি সতর্কতা...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShowSyncReport(false) }) {
                    Text("ঠিক আছে", color = SignalAmber)
                }
            },
        )
    }

    // Reels/Shorts, YouTube & Multi-Format Export Sheet
    if (uiState.showExportFormatSheet) {
        ModalBottomSheet(
            onDismissRequest = onDismissExportFormatSheet,
            containerColor = StudioSurfaceElevated,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "ফরম্যাট ও মাল্টি-এক্সপোর্ট",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "ভিডিও প্ল্যাটফর্ম অনুযায়ী সাবটাইটেল লাইন সাজান:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onApplyReelsFormat,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("apply_reels_format_button"),
                    ) {
                        Text("Reels / Shorts (১–২ লাইন)", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onApplyYouTubeFormat,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("apply_youtube_format_button"),
                    ) {
                        Text("YouTube (২ লাইন)", color = WaveformTeal, style = MaterialTheme.typography.labelLarge)
                    }
                }

                Text(
                    text = "ফাইল হিসেবে ডাউনলোড বা শেয়ার করুন:",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                SubtitleExportFormat.entries.forEach { format ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = format.labelBn,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { onShareFormat(format) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "${format.labelBn} শেয়ার", tint = SignalAmber)
                            }
                            IconButton(onClick = {
                                onDismissExportFormatSheet()
                                onExportFormat(format)
                            }) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = "${format.labelBn} ডাউনলোড", tint = WaveformTeal)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeroCard(
    onImportAudio: () -> Unit,
    onImportSrt: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_studio_hero_1797854411026),
                contentDescription = "শ্রুতি স্টুডিও অডিও ওয়েভফর্ম ব্যাকগ্রাউন্ড",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(22.dp)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC0E1116),
                                Color(0xB30E1116),
                                Color(0xEE0E1116),
                            )
                        )
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SignalAmberDim,
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = "AI AUDIO & SRT SYNC",
                        style = TimecodeTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = SignalAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = "অডিওর সাথে বাংলা সাবটাইটেল মিলিয়ে নিন নিখুঁতভাবে",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "যেকোনো অডিও ও SRT ফাইল এনে প্লে করে সিঙ্ক টেস্ট করুন, এডিট করুন—অথবা সরাসরি AI দিয়ে বাংলা SRT তৈরি করুন।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onImportAudio,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalAmber,
                            contentColor = OnAmber,
                        ),
                    ) {
                        Icon(Icons.Rounded.AudioFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("অডিও সিলেক্ট")
                    }
                    OutlinedButton(
                        onClick = onImportSrt,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WaveformTeal),
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SRT আনুন")
                    }
                }
            }
        }
    }
}

@Composable
private fun SrtCueCard(
    cue: SrtCue,
    isActive: Boolean,
    isLooping: Boolean,
    onTap: () -> Unit,
    onEdit: () -> Unit,
    onLoop: () -> Unit,
) {
    val bgColor by animateColorAsState(
        targetValue = if (isActive) StudioSurfaceHigh else StudioSurface,
        label = "cue_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isLooping -> SignalAmber
            isActive -> WaveformTeal
            else -> StudioBorder.copy(alpha = 0.75f)
        },
        label = "cue_border",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .testTag("cue_card_${cue.index}"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(if (isActive || isLooping) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isActive) WaveformTeal else StudioSurfaceElevated,
                    ) {
                        Text(
                            text = "#${cue.index}",
                            style = TimecodeTextStyle.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                            color = if (isActive) OnTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = "${SrtEngine.formatTimestamp(cue.startMs)} → ${SrtEngine.formatTimestamp(cue.endMs)}",
                        style = TimecodeTextStyle.copy(fontSize = 11.sp),
                        color = if (isActive) SignalAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = cue.text.ifBlank { "(খালি লাইন)" },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            IconButton(onClick = onLoop) {
                Icon(
                    imageVector = Icons.Rounded.Loop,
                    contentDescription = "এই লাইন লুপ করুন",
                    tint = if (isLooping) SignalAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "সাবটাইটেল এডিট করুন",
                    tint = if (isActive) WaveformTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun StudioPillAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    tag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.5f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun OffsetButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = StudioSurfaceElevated,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = TimecodeTextStyle,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
