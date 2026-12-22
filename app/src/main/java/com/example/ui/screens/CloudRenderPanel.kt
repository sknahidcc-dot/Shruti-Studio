package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Webhook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiProvider
import com.example.data.cloud.BackgroundLayerPreset
import com.example.data.cloud.CloudRenderEngine
import com.example.data.cloud.CloudRenderSettings
import com.example.data.cloud.CloudRenderTarget
import com.example.data.cloud.CloudResolutionOption
import com.example.data.cloud.RenderFpsOption
import com.example.domain.srt.SrtEngine
import com.example.ui.StudioUiState
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.EmeraldSync
import com.example.ui.theme.EmeraldSyncDim
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPurple
import com.example.ui.theme.StudioPurpleDim
import com.example.ui.theme.StudioPurpleLight
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle

@Composable
fun CloudRenderPanel(
    uiState: StudioUiState,
    selectedProvider: AiProvider,
    selectedModelId: String,
    configuredProviders: List<AiProvider>,
    backgroundLayers: List<BackgroundLayerPreset>,
    activeBgLayerId: String?,
    cloudSettings: CloudRenderSettings,
    hasGitHubToken: Boolean,
    onSelectProvider: (AiProvider) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectEngine: (CloudRenderEngine) -> Unit,
    onSelectFps: (RenderFpsOption) -> Unit,
    onSelectResolution: (CloudResolutionOption) -> Unit,
    onSelectBgLayer: (String?) -> Unit,
    onPromptChange: (String) -> Unit,
    onGenerateCloudCode: () -> Unit,
    onGenerateScenes: () -> Unit,
    onDispatchGitHub: () -> Unit,
    onDispatchWebhook: () -> Unit,
    onRefreshCloudRuns: () -> Unit,
    onSaveBundleLocally: () -> Unit,
    onCopyYaml: () -> Unit,
    onCopyScript: () -> Unit,
    onToggleLightPreview: () -> Unit,
    onOpenSettingsHint: () -> Unit = {},
) {
    val context = LocalContext.current
    val target = CloudRenderTarget.resolve(
        aspect = uiState.videoAspect,
        resolution = uiState.cloudResolution,
        fpsOption = uiState.cloudFps,
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Zero-phone-load honest cloud banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StudioPurpleDim,
            border = BorderStroke(1.dp, StudioPurple.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.CloudDone, null, tint = StudioPurpleLight, modifier = Modifier.size(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "ক্লাউড 60 FPS মোড — ফোনে কোনো চাপ নেই",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = "AI ক্লাউড কোড/সিন/ভয়েস বানায়, আর ৬০ FPS MP4 রেন্ডার হবে GitHub Actions (ফ্রি) বা আপনার Webhook ক্লাউডে। আপনার দুর্বল ফোনের CPU/RAM ব্যবহার প্রায় শূন্য।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Cloud target spec + Engine selector
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Speed, null, tint = SignalAmber, modifier = Modifier.size(18.dp))
                        Text("আউটপুট ও ক্লাউড ইঞ্জিন", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = SignalAmberDim) {
                        Text(
                            text = "${target.width}×${target.height} • ${target.fps} FPS",
                            style = TimecodeTextStyle.copy(fontSize = 11.sp),
                            color = SignalAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // FPS & Resolution chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RenderFpsOption.entries.forEach { fpsOpt ->
                        val selected = fpsOpt == uiState.cloudFps
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFps(fpsOpt) },
                            label = { Text(fpsOpt.labelBn, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalAmberDim,
                                selectedLabelColor = SignalAmber,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cloud_fps_${fpsOpt.fps}"),
                        )
                    }
                    CloudResolutionOption.entries.forEach { resOpt ->
                        val selected = resOpt == uiState.cloudResolution
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectResolution(resOpt) },
                            label = { Text(resOpt.labelBn, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioPurpleDim,
                                selectedLabelColor = StudioPurpleLight,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cloud_res_${resOpt.id}"),
                        )
                    }
                }

                // Engine chips
                Text(
                    "ক্লাউড রেন্ডার ইঞ্জিন:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CloudRenderEngine.entries.forEach { engine ->
                        val selected = engine == uiState.cloudEngine
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectEngine(engine) },
                            label = {
                                Text(
                                    "${engine.label} (${engine.badgeBn})",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioPurpleDim,
                                selectedLabelColor = StudioPurpleLight,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = StudioPurple,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cloud_engine_${engine.id}"),
                        )
                    }
                }
                Text(
                    text = uiState.cloudEngine.descriptionBn + if (!uiState.cloudEngine.bengaliReady) {
                        " (সতর্কতা: বাংলা যুক্তাক্ষরের জন্য Playwright/Remotion সবচেয়ে নিরাপদ।)"
                    } else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.cloudEngine.bengaliReady) MaterialTheme.colorScheme.onSurfaceVariant else SignalAmber,
                )
            }
        }

        // Reusable Background Layer / Color Palette + AI Generator
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Layers, null, tint = StudioPurpleLight, modifier = Modifier.size(18.dp))
                    Text("ব্যাকগ্রাউন্ড লেয়ার ও কালার প্যালেট", style = MaterialTheme.typography.titleSmall, color = Color.White)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    backgroundLayers.forEach { layer ->
                        val selected = layer.id == activeBgLayerId
                        val swatchColor = runCatching { Color(android.graphics.Color.parseColor(layer.hexAccent)) }
                            .getOrDefault(StudioPurple)
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectBgLayer(if (selected) null else layer.id) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(swatchColor, CircleShape)
                                )
                            },
                            label = { Text(layer.name, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StudioPurpleDim,
                                selectedLabelColor = Color.White,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                // AI Provider chips
                Text("AI মডেল (কোড জেনারেট করবে AI ক্লাউডে):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AiProvider.entries.forEach { provider ->
                        val selected = provider == selectedProvider
                        val hasKey = provider in configuredProviders
                        val badge = if (hasKey) "✓" else if (provider.isFreeTier) "ফ্রি" else "পেইড"
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectProvider(provider) },
                            label = { Text("${provider.shortLabel} ($badge)", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (provider.isFreeTier) StudioPurpleDim else SignalAmberDim,
                                selectedLabelColor = if (provider.isFreeTier) StudioPurpleLight else SignalAmber,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cloud_provider_${provider.id}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    selectedProvider.models.forEach { m ->
                        val selected = m.id == selectedModelId
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectModel(m.id) },
                            label = { Text(m.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalAmberDim,
                                selectedLabelColor = SignalAmber,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.animationPrompt,
                    onValueChange = onPromptChange,
                    label = { Text("২ডি দৃশ্যের বর্ণনা / নির্দেশ") },
                    placeholder = { Text("যেমন: বৃষ্টির রাতে পার্পল নিওন আলোয় একটি ছেলে জানালার পাশে বসে আছে, ৬০ FPS স্মুথ ক্যামেরা প্যান...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cloud_scene_prompt_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioPurple,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onGenerateScenes,
                        enabled = !uiState.isGeneratingScenes && !uiState.isGeneratingCloudCode,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioPurple),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("generate_scene_breakdown_button"),
                    ) {
                        if (uiState.isGeneratingScenes) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = StudioPurpleLight)
                        } else {
                            Icon(Icons.Rounded.Movie, null, Modifier.size(16.dp), tint = StudioPurpleLight)
                            Spacer(Modifier.width(4.dp))
                            Text("সিন প্ল্যান", color = StudioPurpleLight, maxLines = 1)
                        }
                    }
                    Button(
                        onClick = onGenerateCloudCode,
                        enabled = !uiState.isGeneratingCloudCode,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalAmber,
                            contentColor = OnAmber,
                        ),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("generate_cloud_code_button"),
                    ) {
                        if (uiState.isGeneratingCloudCode) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = OnAmber)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("৬০ FPS কোড তৈরি", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                if (uiState.cloudStatusText.isNotBlank()) {
                    Text(
                        text = uiState.cloudStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.cloudStatusText.startsWith("ত্রুটি")) CoralPulse else StudioPurpleLight,
                    )
                }
            }
        }

        // Scene-by-scene breakdown list
        if (uiState.cloudScenes.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "দৃশ্যভিত্তিক ব্রেকডাউন (${uiState.cloudScenes.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                    uiState.cloudScenes.forEach { scene ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = "দৃশ্য ${scene.index}  •  ${SrtEngine.formatClockShort(scene.startMs)} – ${SrtEngine.formatClockShort(scene.endMs)}",
                                    style = TimecodeTextStyle.copy(fontSize = 11.sp),
                                    color = SignalAmber,
                                )
                                if (scene.narration.isNotBlank()) {
                                    Text(scene.narration, style = MaterialTheme.typography.bodySmall, color = Color.White)
                                }
                                Text(
                                    scene.visualPrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cloud Dispatch (GitHub Actions / Webhook) + Workflow Exporter
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioPurple.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.CloudUpload, null, tint = SignalAmber, modifier = Modifier.size(20.dp))
                        Text("ক্লাউডে পাঠান ও স্ট্যাটাস", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    }
                    IconButton(
                        onClick = onRefreshCloudRuns,
                        modifier = Modifier.testTag("refresh_cloud_runs_button"),
                    ) {
                        if (uiState.isCheckingCloudStatus) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = StudioPurpleLight)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "স্ট্যাটাস রিফ্রেশ", tint = StudioPurpleLight)
                        }
                    }
                }

                if (!cloudSettings.isGitHubConfigured || !hasGitHubToken) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SignalAmberDim,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "GitHub Actions সেট করা নেই (১০০% ফ্রি ৬০ FPS রেন্ডারিং)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = SignalAmber,
                            )
                            Text(
                                "সেটিংস → 'ক্লাউড রেন্ডার (GitHub Actions)' থেকে Owner, Repo ও Token বসালেই এক ক্লিকে ফোনে ০ চাপ দিয়ে ৬০ FPS MP4 রেন্ডার হবে।",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                            )
                            TextButton(
                                onClick = onOpenSettingsHint,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("সেটিংসে গিয়ে সংযুক্ত করুন", color = SignalAmber)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onDispatchGitHub,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StudioPurple,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dispatch_github_actions_button"),
                    ) {
                        Icon(Icons.Rounded.CloudUpload, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("GitHub রেন্ডার", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onDispatchWebhook,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SignalAmber),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dispatch_webhook_button"),
                    ) {
                        Icon(Icons.Rounded.Webhook, null, Modifier.size(16.dp), tint = SignalAmber)
                        Spacer(Modifier.width(5.dp))
                        Text("Webhook", color = SignalAmber, maxLines = 1)
                    }
                }

                // Ready-to-use Workflow YAML / Script / Payload JSON export row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onSaveBundleLocally,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(15.dp), tint = EmeraldSync)
                        Spacer(Modifier.width(4.dp))
                        Text("ফাইল সেভ (YAML/কোড/JSON)", style = MaterialTheme.typography.labelSmall, color = EmeraldSync)
                    }
                    OutlinedButton(
                        onClick = onCopyYaml,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(15.dp), tint = StudioPurpleLight)
                        Spacer(Modifier.width(4.dp))
                        Text("YAML কপি", style = MaterialTheme.typography.labelSmall, color = StudioPurpleLight)
                    }
                    OutlinedButton(
                        onClick = onCopyScript,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Rounded.Code, null, Modifier.size(15.dp), tint = SignalAmber)
                        Spacer(Modifier.width(4.dp))
                        Text("স্ক্রিপ্ট কপি", style = MaterialTheme.typography.labelSmall, color = SignalAmber)
                    }
                }

                // Optional light preview toggle (OFF by default for weak phones!)
                if (uiState.animationHtml.isNotBlank()) {
                    OutlinedButton(
                        onClick = onToggleLightPreview,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("toggle_light_webview_preview"),
                    ) {
                        Icon(
                            if (uiState.showLightWebPreview) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            null,
                            Modifier.size(16.dp),
                            tint = Color.White,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (uiState.showLightWebPreview) "প্রিভিউ বন্ধ করুন (RAM বাঁচান)" else "ঐচ্ছিক হালকা WebView প্রিভিউ চালু করুন",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                    if (uiState.showLightWebPreview) {
                        HtmlAnimationPreviewWebView(
                            htmlContent = uiState.animationHtml,
                            aspect = uiState.videoAspect,
                        )
                    }
                }

                // Latest Cloud Jobs list
                if (uiState.cloudJobs.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text("সর্বশেষ ক্লাউড রেন্ডার রানসমূহ:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    uiState.cloudJobs.forEach { job ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (job.conclusion == "success") EmeraldSyncDim else StudioSurfaceElevated,
                            border = BorderStroke(1.dp, if (job.conclusion == "success") EmeraldSync.copy(alpha = 0.6f) else StudioBorder),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        job.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        job.statusLabelBn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (job.conclusion == "success") EmeraldSync else StudioPurpleLight,
                                    )
                                }
                                if (job.htmlUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(job.htmlUrl)))
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Rounded.OpenInNew, contentDescription = "GitHub রান খুলুন", tint = SignalAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
