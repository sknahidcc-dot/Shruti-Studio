package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.video.StudioBgPreset
import com.example.data.video.VideoAspect
import com.example.data.video.VideoSubtitleStyle
import com.example.domain.srt.SrtEngine
import com.example.ui.StudioUiState
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.EmeraldSync
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim
import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ai.AiProvider
import com.example.ui.VideoRenderMode
import java.io.File

@Composable
fun VideoMakerScreen(
    uiState: StudioUiState,
    selectedAnimProvider: AiProvider,
    selectedAnimModelId: String,
    configuredProviders: List<AiProvider>,
    backgroundLayers: List<com.example.data.cloud.BackgroundLayerPreset>,
    activeBgLayerId: String?,
    cloudSettings: com.example.data.cloud.CloudRenderSettings,
    hasGitHubToken: Boolean,
    onSelectRenderMode: (VideoRenderMode) -> Unit,
    onSelectAnimProvider: (AiProvider) -> Unit,
    onSelectAnimModel: (String) -> Unit,
    onSelectCloudEngine: (com.example.data.cloud.CloudRenderEngine) -> Unit,
    onSelectCloudFps: (com.example.data.cloud.RenderFpsOption) -> Unit,
    onSelectCloudResolution: (com.example.data.cloud.CloudResolutionOption) -> Unit,
    onSelectBgLayer: (String?) -> Unit,
    onGenerateCloudCode: () -> Unit,
    onGenerateCloudScenes: () -> Unit,
    onDispatchGitHub: () -> Unit,
    onDispatchWebhook: () -> Unit,
    onRefreshCloudRuns: () -> Unit,
    onSaveCloudBundle: () -> Unit,
    onCopyCloudYaml: () -> Unit,
    onCopyCloudScript: () -> Unit,
    onToggleLightPreview: () -> Unit,
    onGoToSettings: () -> Unit,
    onAnimationPromptChange: (String) -> Unit,
    onAnimationHtmlChange: (String) -> Unit,
    onToggleAnimationCodeEditor: () -> Unit,
    onGenerate2dAnimation: () -> Unit,
    onPickImages: () -> Unit,
    onClearImages: () -> Unit,
    onSelectBgPreset: (StudioBgPreset) -> Unit,
    onSelectAspect: (VideoAspect) -> Unit,
    onSelectSubtitleStyle: (VideoSubtitleStyle) -> Unit,
    onToggleWaveform: (Boolean) -> Unit,
    onToggleKenBurns: (Boolean) -> Unit,
    onUseLatestVoice: () -> Unit,
    onPickAudio: () -> Unit,
    onRenderMp4: () -> Unit,
    onCancelRender: () -> Unit,
    onDownloadMp4: (String) -> Unit,
    onShareMp4: (String) -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeAudioPath = uiState.audioTrack?.localPath
    val activeAudioName = uiState.audioTrack?.displayName
    val activeDurationMs = uiState.audioTrack?.durationMs ?: 0L
    val hasVoiceClip = uiState.latestGeneratedClip != null
    val renderedExists = uiState.renderedVideoPath?.let { File(it).exists() } == true
    val isCloudMode = uiState.videoRenderMode == VideoRenderMode.CLOUD_60FPS
    val is2dMode = uiState.videoRenderMode == VideoRenderMode.ANIMATION_2D

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header Banner
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF140924), Color(0xFF211104))
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Movie, null, tint = SignalAmber, modifier = Modifier.size(24.dp))
                            Text(
                                text = "60 FPS 2D ভিডিও স্টুডিও",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmeraldSync.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "CLOUD 60 FPS",
                                style = TimecodeTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = EmeraldSync,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Text(
                        text = "দুর্বল ফোনে কোনো চাপ নয়—ডিফল্টভাবে সব কোড, সিন ও ৬০ FPS MP4 রেন্ডার হবে ক্লাউডে (GitHub Actions / Webhook)। চাইলে নিচে ঐচ্ছিক লো-লোড লোকাল মোডও রাখা হয়েছে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onOpenChat,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WaveformTeal),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("video_open_chat_button"),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AI চ্যাটে গল্প ও সিন প্ল্যান করুন")
                    }
                }
            }
        }

        // Source Audio & SRT Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "অডিও ও সাবটাইটেল উৎস",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.AudioFile, null, tint = if (activeAudioPath != null) WaveformTeal else SignalAmber)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeAudioName ?: "কোনো অডিও সিলেক্ট করা হয়নি",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (activeDurationMs > 0L) {
                                    "দৈর্ঘ্য: ${SrtEngine.formatClockShort(activeDurationMs)} • ${uiState.cues.size} লাইন বাংলা SRT"
                                } else {
                                    "ভয়েস স্টুডিওর MP3 অথবা যেকোনো অডিও নিন"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onPickAudio,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Text("অডিও আনুন")
                        }
                        if (hasVoiceClip) {
                            OutlinedButton(
                                onClick = onUseLatestVoice,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalAmber),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Text("সর্বশেষ ভয়েস নিন")
                            }
                        }
                    }
                }
            }
        }

        // Aspect Ratio Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ভিডিওর সাইজ (Aspect Ratio)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VideoAspect.entries.forEach { aspect ->
                        val selected = uiState.videoAspect == aspect
                        Surface(
                            onClick = { onSelectAspect(aspect) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) SignalAmberDim else StudioSurface,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) SignalAmber else StudioBorder),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = aspect.labelBn,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) SignalAmber else MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Video Mode Switcher (Cloud 60 FPS Default vs Optional Local Modes)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ভিডিও তৈরির মোড",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VideoRenderMode.entries.forEach { mode ->
                        val selected = uiState.videoRenderMode == mode
                        val accentBg = if (mode == VideoRenderMode.CLOUD_60FPS) SignalAmberDim else WaveformTealDim
                        val accentFg = if (mode == VideoRenderMode.CLOUD_60FPS) SignalAmber else WaveformTeal
                        Surface(
                            onClick = { onSelectRenderMode(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) accentBg else StudioSurface,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accentFg else StudioBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("video_mode_${mode.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = when (mode) {
                                        VideoRenderMode.CLOUD_60FPS -> Icons.Rounded.AutoAwesome
                                        VideoRenderMode.ANIMATION_2D -> Icons.Rounded.Animation
                                        VideoRenderMode.GALLERY_IMAGES -> Icons.Rounded.AddPhotoAlternate
                                    },
                                    contentDescription = null,
                                    tint = if (selected) accentFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = mode.labelBn,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) accentFg else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cloud-First 60 FPS Studio Panel (DEFAULT: 0% phone CPU/RAM load!)
        if (isCloudMode) {
            item {
                CloudRenderPanel(
                    uiState = uiState,
                    selectedProvider = selectedAnimProvider,
                    selectedModelId = selectedAnimModelId,
                    configuredProviders = configuredProviders,
                    backgroundLayers = backgroundLayers,
                    activeBgLayerId = activeBgLayerId,
                    cloudSettings = cloudSettings,
                    hasGitHubToken = hasGitHubToken,
                    onSelectProvider = onSelectAnimProvider,
                    onSelectModel = onSelectAnimModel,
                    onSelectEngine = onSelectCloudEngine,
                    onSelectFps = onSelectCloudFps,
                    onSelectResolution = onSelectCloudResolution,
                    onSelectBgLayer = onSelectBgLayer,
                    onPromptChange = onAnimationPromptChange,
                    onGenerateCloudCode = onGenerateCloudCode,
                    onGenerateScenes = onGenerateCloudScenes,
                    onDispatchGitHub = onDispatchGitHub,
                    onDispatchWebhook = onDispatchWebhook,
                    onRefreshCloudRuns = onRefreshCloudRuns,
                    onSaveBundleLocally = onSaveCloudBundle,
                    onCopyYaml = onCopyCloudYaml,
                    onCopyScript = onCopyCloudScript,
                    onToggleLightPreview = onToggleLightPreview,
                    onOpenSettingsHint = onGoToSettings,
                )
            }
        } else if (is2dMode) {
            item {
                Animation2dGeneratorCard(
                    uiState = uiState,
                    selectedProvider = selectedAnimProvider,
                    selectedModelId = selectedAnimModelId,
                    configuredProviders = configuredProviders,
                    onSelectProvider = onSelectAnimProvider,
                    onSelectModel = onSelectAnimModel,
                    onPromptChange = onAnimationPromptChange,
                    onHtmlChange = onAnimationHtmlChange,
                    onToggleCodeEditor = onToggleAnimationCodeEditor,
                    onGenerate = onGenerate2dAnimation,
                )
            }
        } else {
        // Scene Images (Zero-Permission Android Photo Picker) + Studio Background Presets
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "দৃশ্যের ছবি (${uiState.videoImageUris.size}টি সিলেক্ট করা)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (uiState.videoImageUris.isNotEmpty()) {
                            IconButton(onClick = onClearImages) {
                                Icon(Icons.Rounded.Close, contentDescription = "সব ছবি সরান", tint = CoralPulse)
                            }
                        }
                    }
                    Text(
                        text = "একাধিক ছবি দিলে পুরো ভিডিওতে অটোমেটিক ভাগ করে জুম মোশনসহ দেখাবে। ছবি না দিলে নিচের স্টুডিও ব্যাকগ্রাউন্ড ব্যবহার হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onPickImages,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioSurfaceElevated,
                            contentColor = WaveformTeal,
                        ),
                        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pick_video_images_button"),
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("গ্যালারি থেকে ছবি যোগ করুন (ফ্রি Photo Picker)")
                    }

                    // Studio gradient background swatches
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioBgPreset.entries.forEach { preset ->
                            val selected = uiState.videoBgPreset == preset
                            Surface(
                                onClick = { onSelectBgPreset(preset) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SignalAmber else StudioBorder),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(preset.topColor), Color(preset.bottomColor))
                                            )
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.accentColor))
                                    )
                                    Text(
                                        text = preset.labelBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        } // end GALLERY_IMAGES mode

        // Subtitle Style & Motion Toggles
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Subtitles, null, tint = WaveformTeal, modifier = Modifier.size(18.dp))
                        Text(
                            text = "বাংলা সাবটাইটেল স্টাইল (বার্ন-ইন)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoSubtitleStyle.entries.forEach { style ->
                            val selected = uiState.videoSubtitleStyle == style
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSubtitleStyle(style) },
                                label = { Text(style.labelBn) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = WaveformTealDim,
                                    selectedLabelColor = WaveformTeal,
                                ),
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                    if (!is2dMode && !isCloudMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("সিনেমেটিক জুম মোশন (Ken Burns)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = uiState.videoEnableKenBurns,
                                onCheckedChange = onToggleKenBurns,
                                colors = SwitchDefaults.colors(checkedThumbColor = OnAmber, checkedTrackColor = SignalAmber),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("অ্যানিমেটেড ওয়েভফর্ম বার", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = uiState.videoShowWaveform,
                                onCheckedChange = onToggleWaveform,
                                colors = SwitchDefaults.colors(checkedThumbColor = OnAmber, checkedTrackColor = WaveformTeal),
                            )
                        }
                    }
                }
            }
        }

        // Local Render Button & Live Progress (ONLY shown in optional local fallback modes!)
        if (!isCloudMode) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (uiState.isRenderingVideo) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = StudioSurfaceElevated,
                        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.65f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = uiState.videoRenderStatus.ifBlank { "ভিডিও রেন্ডার হচ্ছে..." },
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = WaveformTeal,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = onCancelRender) {
                                    Icon(Icons.Rounded.Close, contentDescription = "বাতিল করুন", tint = CoralPulse)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { uiState.videoRenderProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = SignalAmber,
                                trackColor = StudioBorder,
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onRenderMp4,
                        enabled = activeAudioPath != null && (!is2dMode || uiState.animationHtml.isNotBlank()) && !uiState.isGeneratingAnimation,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("render_mp4_button"),
                    ) {
                        Icon(Icons.Rounded.VideoCall, null, Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (is2dMode) "2D অ্যানিমেশন MP4 রেন্ডার করুন" else "ফ্রি MP4 ভিডিও তৈরি করুন",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                        )
                    }
                }

                if (!uiState.isRenderingVideo && uiState.videoRenderStatus.isNotBlank() && !renderedExists) {
                    Text(
                        text = uiState.videoRenderStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralPulse,
                    )
                }
            }
        }

        // Completed Video Download & Share Card
        if (renderedExists && uiState.renderedVideoPath != null) {
            item {
                val path = uiState.renderedVideoPath
                val sizeMb = String.format("%.1f", File(path).length() / (1024.0 * 1024.0))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.5.dp, EmeraldSync.copy(alpha = 0.7f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldSync, modifier = Modifier.size(26.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MP4 ভিডিও তৈরি সম্পন্ন!",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "${uiState.videoAspect.labelBn} • $sizeMb MB • বার্ন-ইন বাংলা সাবটাইটেল",
                                    style = TimecodeTextStyle.copy(fontSize = 11.sp),
                                    color = EmeraldSync,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onDownloadMp4(path) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("download_mp4_button"),
                            ) {
                                Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("MP4 সেভ করুন", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onShareMp4(path) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            ) {
                                Icon(Icons.Rounded.Share, null, Modifier.size(18.dp), tint = WaveformTeal)
                                Spacer(Modifier.width(6.dp))
                                Text("শেয়ার", color = WaveformTeal)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun Animation2dGeneratorCard(
    uiState: StudioUiState,
    selectedProvider: AiProvider,
    selectedModelId: String,
    configuredProviders: List<AiProvider>,
    onSelectProvider: (AiProvider) -> Unit,
    onSelectModel: (String) -> Unit,
    onPromptChange: (String) -> Unit,
    onHtmlChange: (String) -> Unit,
    onToggleCodeEditor: () -> Unit,
    onGenerate: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Animation, null, tint = WaveformTeal, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "2D HTML / CSS / SVG অ্যানিমেশন স্টুডিও",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "যেকোনো AI সিলেক্ট করুন—কোড কপি ছাড়াই সরাসরি অ্যানিমেশন ও MP4 তৈরি হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // AI Provider Picker (Gemini / Groq / OpenRouter / Claude)
            Text(
                text = "AI প্রোভাইডার বেছে নিন",
                style = MaterialTheme.typography.labelLarge,
                color = SignalAmber,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = provider == selectedProvider
                    val hasKey = provider in configuredProviders
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectProvider(provider) },
                        label = {
                            Text(
                                text = "${provider.shortLabel} (${if (hasKey) "✓" else provider.badgeBn})",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (provider.isFreeTier) WaveformTealDim else SignalAmberDim,
                            selectedLabelColor = if (provider.isFreeTier) WaveformTeal else SignalAmber,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = StudioBorder,
                            selectedBorderColor = if (provider.isFreeTier) WaveformTeal else SignalAmber,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("anim_provider_${provider.id}"),
                    )
                }
            }

            // Model Picker for Selected Provider
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Memory, null, tint = WaveformTeal, modifier = Modifier.size(16.dp))
                selectedProvider.models.forEach { opt ->
                    val selected = opt.id == selectedModelId
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectModel(opt.id) },
                        label = { Text(opt.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalAmberDim,
                            selectedLabelColor = SignalAmber,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (selectedProvider !in configuredProviders && selectedProvider != AiProvider.GEMINI) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SignalAmberDim,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${selectedProvider.shortLabel}-এর API Key সেটিংস থেকে যোগ করুন (${selectedProvider.consoleUrl})। ${if (!selectedProvider.isFreeTier) "দ্রষ্টব্য: Claude API পেইড, বাকিগুলো ফ্রি।" else "এটি সম্পূর্ণ ফ্রি!"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SignalAmber,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            OutlinedTextField(
                value = uiState.animationPrompt,
                onValueChange = onPromptChange,
                label = { Text("2D অ্যানিমেশন দৃশ্যের বর্ণনা (খালি রাখলে SRT থেকে অটো নেবে)") },
                placeholder = { Text("যেমন: বৃষ্টির রাতে জানালার পাশে একটি ছেলে বসে আছে, আকাশে বিদ্যুৎ চমকাচ্ছে...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("animation_prompt_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WaveformTeal,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurfaceElevated,
                    unfocusedContainerColor = StudioSurfaceElevated,
                ),
            )

            Button(
                onClick = onGenerate,
                enabled = !uiState.isGeneratingAnimation && !uiState.isRenderingVideo,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WaveformTeal,
                    contentColor = Color(0xFF0A1416),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("generate_2d_animation_button"),
            ) {
                if (uiState.isGeneratingAnimation) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF0A1416),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("2D অ্যানিমেশন তৈরি হচ্ছে...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${selectedProvider.shortLabel} দিয়ে 2D অ্যানিমেশন তৈরি করুন",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (uiState.animationStatusText.isNotBlank()) {
                Text(
                    text = uiState.animationStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.animationStatusText.startsWith("ত্রুটি")) CoralPulse else WaveformTeal,
                )
            }

            // Live Interactive HTML/CSS/SVG Preview inside the app!
            if (uiState.animationHtml.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "লাইভ 2D প্রিভিউ${if (uiState.animationModelUsed.isNotBlank()) " • ${uiState.animationModelUsed}" else ""}",
                        style = TimecodeTextStyle.copy(fontSize = 11.sp),
                        color = EmeraldSync,
                    )
                    OutlinedButton(
                        onClick = onToggleCodeEditor,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Code, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (uiState.showAnimationCodeEditor) "কোড লুকান" else "কোড দেখুন")
                    }
                }

                val previewHeight = if (uiState.videoAspect == VideoAspect.REELS_9_16) 280.dp else 200.dp
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, WaveformTeal.copy(alpha = 0.7f)),
                    color = Color(0xFF0E1116),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(previewHeight),
                ) {
                    HtmlAnimationPreviewWebView(htmlContent = uiState.animationHtml)
                }

                if (uiState.showAnimationCodeEditor) {
                    OutlinedTextField(
                        value = uiState.animationHtml,
                        onValueChange = onHtmlChange,
                        label = { Text("HTML / CSS / SVG কোড (চাইলে পরিবর্তন করুন)") },
                        minLines = 6,
                        maxLines = 12,
                        textStyle = TimecodeTextStyle.copy(fontSize = 11.sp, color = MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun HtmlAnimationPreviewWebView(
    htmlContent: String,
    aspect: VideoAspect = VideoAspect.REELS_9_16,
) {
    val heightDp = when (aspect) {
        VideoAspect.YOUTUBE_16_9 -> 200.dp
        VideoAspect.SQUARE_1_1 -> 260.dp
        VideoAspect.REELS_9_16 -> 320.dp
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.defaultTextEncodingName = "utf-8"
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    tag = htmlContent.hashCode()
                    loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                }
            },
            update = { webView ->
                val nextHash = htmlContent.hashCode()
                if (webView.tag != nextHash) {
                    webView.tag = nextHash
                    webView.loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                }
            },
        )
    }
}
