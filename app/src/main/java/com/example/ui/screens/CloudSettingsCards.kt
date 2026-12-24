package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import com.example.data.cloud.BackgroundLayerPreset
import com.example.data.cloud.CloudJobStatus
import com.example.data.cloud.CloudRenderSettings
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.EmeraldSync
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPurple
import com.example.ui.theme.StudioPurpleDim
import com.example.ui.theme.StudioPurpleLight
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.WaveformTeal

@Composable
fun CloudRenderSettingsCard(
    settings: CloudRenderSettings,
    hasGitHubToken: Boolean,
    cloudStatusText: String = "",
    cloudJobs: List<CloudJobStatus> = emptyList(),
    isCheckingCloudStatus: Boolean = false,
    onSaveSettings: ((CloudRenderSettings) -> CloudRenderSettings) -> Unit,
    onSaveGitHubToken: (String) -> Unit,
    onTriggerSceneHtmlRender: (htmlContent: String?, fileName: String?) -> Unit = { _, _ -> },
    onUploadBundleAndRender: (audioBytes: ByteArray?, audioName: String?, htmlContent: String, htmlName: String) -> Unit = { _, _, _, _ -> },
    onAutoSetupRepo: () -> Unit = {},
    onRefreshCloudJobs: () -> Unit = {},
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var owner by remember(settings.githubOwner) { mutableStateOf(settings.githubOwner) }
    var repo by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }
    var workflow by remember(settings.githubWorkflowFile) { mutableStateOf(settings.githubWorkflowFile) }
    var branch by remember(settings.githubBranch) { mutableStateOf(settings.githubBranch) }
    var webhook by remember(settings.customWebhookUrl) { mutableStateOf(settings.customWebhookUrl) }
    var tokenInput by remember { mutableStateOf("") }

    // Staged files before uploading together
    var selectedAudioBytes by remember { mutableStateOf<ByteArray?>(null) }
    var selectedAudioName by remember { mutableStateOf<String?>(null) }
    var selectedHtmlText by remember { mutableStateOf<String?>(null) }
    var selectedHtmlName by remember { mutableStateOf<String?>(null) }
    var fileSelectionWarning by remember { mutableStateOf<String?>(null) }
    var showAdvancedRepoOptions by remember { mutableStateOf(false) }

    val htmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "scene.html"
        val lowerName = fileName.lowercase()
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (rawBytes == null || rawBytes.isEmpty()) {
            fileSelectionWarning = "HTML ফাইলটি পড়া যায়নি। আবার চেষ্টা করুন।"
            return@rememberLauncherForActivityResult
        }
        val looksBinaryAudio = lowerName.endsWith(".mp3") ||
            lowerName.endsWith(".wav") ||
            lowerName.endsWith(".m4a") ||
            lowerName.endsWith(".ogg") ||
            lowerName.endsWith(".mp4") ||
            rawBytes.take(16).any { it == 0.toByte() } ||
            String(rawBytes, 0, minOf(rawBytes.size, 3), Charsets.US_ASCII) == "ID3" ||
            String(rawBytes, 0, minOf(rawBytes.size, 4), Charsets.US_ASCII) == "RIFF"
        val htmlText = String(rawBytes, Charsets.UTF_8)
        val lowerHtml = htmlText.lowercase()
        val looksLikeHtml = lowerHtml.contains("<html") ||
            lowerHtml.contains("<!doctype") ||
            lowerHtml.contains("<body") ||
            lowerHtml.contains("<svg") ||
            lowerHtml.contains("<canvas") ||
            lowerHtml.contains("<script")
        if (looksBinaryAudio || !looksLikeHtml) {
            selectedHtmlText = null
            selectedHtmlName = null
            fileSelectionWarning = "'$fileName' সঠিক HTML ফাইল নয়! দয়া করে Claude থেকে পাওয়া .html ফাইলটি ২ নম্বর ঘরে দিন।"
            return@rememberLauncherForActivityResult
        }
        fileSelectionWarning = null
        selectedHtmlText = htmlText
        selectedHtmlName = fileName
    }

    val mp3Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "audio.mp3"
        val lowerName = fileName.lowercase()
        if (lowerName.endsWith(".html") || lowerName.endsWith(".htm") || lowerName.endsWith(".srt") || lowerName.endsWith(".txt")) {
            fileSelectionWarning = "'$fileName' অডিও ফাইল নয়! ১ নম্বর ঘরে শুধু MP3/WAV অডিও দিন।"
            return@rememberLauncherForActivityResult
        }
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes != null && bytes.isNotEmpty()) {
            fileSelectionWarning = null
            selectedAudioBytes = bytes
            selectedAudioName = fileName
        } else {
            fileSelectionWarning = "অডিও ফাইলটি পড়া যায়নি। আবার চেষ্টা করুন।"
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioPurple.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.CloudDone, null, tint = StudioPurpleLight, modifier = Modifier.size(22.dp))
                Column {
                    Text(
                        "ক্লাউড রেন্ডার (GitHub Actions ও Webhook)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        "ফোনে ০ চাপ দিয়ে ৬০ FPS MP4 রেন্ডারের জন্য ফ্রি ক্লাউড সংযোগ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = owner,
                    onValueChange = { owner = it },
                    label = { Text("GitHub Owner") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("cloud_gh_owner_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioPurple,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                )
                OutlinedTextField(
                    value = repo,
                    onValueChange = { repo = it },
                    label = { Text("Repo নাম") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("cloud_gh_repo_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioPurple,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = workflow,
                    onValueChange = { workflow = it },
                    label = { Text("Workflow (.yml)") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioPurple,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Branch") },
                    singleLine = true,
                    modifier = Modifier.weight(0.7f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioPurple,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = ObsidianBg,
                        unfocusedContainerColor = ObsidianBg,
                    ),
                )
            }

            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = {
                    Text(
                        if (hasGitHubToken) "GitHub Token (✓ এনক্রিপ্ট করে সেভ আছে)" else "GitHub Token (ghp_...)",
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Security, null, tint = if (hasGitHubToken) EmeraldSync else SignalAmber) },
                modifier = Modifier.fillMaxWidth().testTag("cloud_gh_token_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SignalAmber,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = ObsidianBg,
                    unfocusedContainerColor = ObsidianBg,
                ),
            )

            OutlinedTextField(
                value = webhook,
                onValueChange = { webhook = it },
                label = { Text("ঐচ্ছিক Custom Webhook URL (https://...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cloud_webhook_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StudioPurple,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = ObsidianBg,
                    unfocusedContainerColor = ObsidianBg,
                ),
            )

            Button(
                onClick = {
                    onSaveSettings {
                        it.copy(
                            githubOwner = owner.trim(),
                            githubRepo = repo.trim(),
                            githubWorkflowFile = workflow.trim().ifBlank { "render-video.yml" },
                            githubBranch = branch.trim().ifBlank { "main" },
                            customWebhookUrl = webhook.trim(),
                        )
                    }
                    if (tokenInput.isNotBlank()) {
                        onSaveGitHubToken(tokenInput)
                        tokenInput = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SignalAmber,
                    contentColor = OnAmber,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_cloud_settings_button"),
            ) {
                Icon(Icons.Rounded.Save, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("ক্লাউড সেটিংস সেভ করুন", fontWeight = FontWeight.Bold)
            }

            HorizontalDivider(color = StudioBorder.copy(alpha = 0.7f))

            Text(
                "নতুন ৬০ FPS ভিডিও তৈরি করুন (সর্বোচ্চ ২০ MB):",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )

            // Step 1: Select MP3 Audio (optional)
            Surface(
                onClick = { mp3Picker.launch(arrayOf("audio/mpeg", "audio/mp3", "audio/*")) },
                shape = RoundedCornerShape(12.dp),
                color = ObsidianBg,
                border = BorderStroke(
                    1.dp,
                    if (selectedAudioName != null) EmeraldSync.copy(alpha = 0.7f) else SignalAmber.copy(alpha = 0.55f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("select_mp3_for_render_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        if (selectedAudioName != null) Icons.Rounded.CheckCircle else Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = if (selectedAudioName != null) EmeraldSync else SignalAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = selectedAudioName ?: "১. MP3 অডিও বেছে নিন (ঐচ্ছিক)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selectedAudioName != null) Color.White else SignalAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedAudioName != null) {
                        IconButton(
                            onClick = {
                                selectedAudioBytes = null
                                selectedAudioName = null
                            },
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "অডিও বাদ দিন", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Step 2: Select Claude HTML scene file
            Surface(
                onClick = { htmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
                shape = RoundedCornerShape(12.dp),
                color = ObsidianBg,
                border = BorderStroke(
                    1.dp,
                    if (selectedHtmlName != null) EmeraldSync.copy(alpha = 0.7f) else StudioPurple.copy(alpha = 0.65f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("select_html_for_render_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        if (selectedHtmlName != null) Icons.Rounded.CheckCircle else Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = if (selectedHtmlName != null) EmeraldSync else StudioPurpleLight,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = selectedHtmlName ?: "২. HTML ফাইল বেছে নিন (scene.html)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selectedHtmlName != null) Color.White else StudioPurpleLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedHtmlName != null) {
                        IconButton(
                            onClick = {
                                selectedHtmlText = null
                                selectedHtmlName = null
                            },
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "HTML বাদ দিন", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Step 3: Single clear primary button -> Upload & Start 60 FPS Render
            if (!fileSelectionWarning.isNullOrBlank()) {
                Text(
                    text = fileSelectionWarning.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralPulse,
                )
            }

            Button(
                onClick = {
                    val html = selectedHtmlText ?: return@Button
                    val hName = selectedHtmlName ?: "scene.html"
                    fileSelectionWarning = null
                    onUploadBundleAndRender(selectedAudioBytes, selectedAudioName, html, hName)
                    selectedAudioBytes = null
                    selectedAudioName = null
                    selectedHtmlText = null
                    selectedHtmlName = null
                },
                enabled = settings.isGitHubConfigured && hasGitHubToken && selectedHtmlText != null,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioPurple,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("upload_and_render_button"),
            ) {
                Icon(Icons.Rounded.CloudUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("৩. আপলোড ও রেন্ডার শুরু করুন", fontWeight = FontWeight.Bold)
            }

            // Status refresh
            OutlinedButton(
                onClick = onRefreshCloudJobs,
                enabled = settings.isGitHubConfigured && !isCheckingCloudStatus,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("refresh_cloud_runs_button"),
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = SignalAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isCheckingCloudStatus) "স্ট্যাটাস দেখা হচ্ছে..." else "সর্বশেষ রেন্ডার স্ট্যাটাস দেখুন",
                    color = Color.White,
                )
            }

            if (cloudStatusText.isNotBlank()) {
                Text(
                    text = cloudStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = WaveformTeal,
                )
            }

            // Recent render jobs with direct download page button when completed
            cloudJobs.take(3).forEach { job ->
                val isCompleted = job.conclusion == "success"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianBg,
                    border = BorderStroke(
                        1.dp,
                        if (isCompleted) EmeraldSync.copy(alpha = 0.7f) else StudioBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = job.title.ifBlank { "Cloud Render" },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = job.statusLabelBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCompleted) EmeraldSync else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (!isCompleted && job.htmlUrl.startsWith("https://")) {
                                IconButton(
                                    onClick = { runCatching { uriHandler.openUri(job.htmlUrl) } },
                                ) {
                                    Icon(Icons.Rounded.OpenInNew, contentDescription = "GitHub-এ দেখুন", tint = SignalAmber, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (isCompleted && job.htmlUrl.startsWith("https://")) {
                            Button(
                                onClick = { runCatching { uriHandler.openUri(job.htmlUrl) } },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSync,
                                    contentColor = Color.Black,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("download_rendered_video_button"),
                            ) {
                                Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ভিডিও ডাউনলোড পেজে যান", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Collapsed advanced repo settings (setup & re-render tucked cleanly away)
            HorizontalDivider(color = StudioBorder.copy(alpha = 0.5f))
            Surface(
                onClick = { showAdvancedRepoOptions = !showAdvancedRepoOptions },
                shape = RoundedCornerShape(10.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_advanced_repo_options"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "রিপো অ্যাডভান্সড সেটিংস",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        if (showAdvancedRepoOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "অ্যাডভান্সড অপশন খুলুন বা বন্ধ করুন",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (showAdvancedRepoOptions) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "এগুলো প্রতিদিন ব্যবহারের দরকার নেই—শুধু নতুন খালি রিপো সেটআপ করতে বা আগের ফাইল দিয়ে আবার রেন্ডার করতে ব্যবহার করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onAutoSetupRepo,
                        enabled = settings.isGitHubConfigured && hasGitHubToken,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmeraldSync.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("auto_setup_github_repo_button"),
                    ) {
                        Icon(Icons.Rounded.Build, null, tint = EmeraldSync, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("নতুন রিপো অটো সেটআপ করুন (১-ক্লিক)", color = EmeraldSync, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onTriggerSceneHtmlRender(null, null) },
                        enabled = settings.isGitHubConfigured && hasGitHubToken,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("trigger_repo_render_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = WaveformTeal, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("আগের ফাইল দিয়ে রেন্ডার করুন", color = WaveformTeal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun BackgroundLayersCard(
    layers: List<BackgroundLayerPreset>,
    activeLayerId: String?,
    onSelectLayer: (String?) -> Unit,
    onAddLayer: (name: String, primary: String, secondary: String, accent: String, description: String) -> Unit,
    onDeleteLayer: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Layers, null, tint = StudioPurpleLight, modifier = Modifier.size(20.dp))
                Text(
                    "ব্যাকগ্রাউন্ড লেয়ার ও প্যালেট (${layers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
            }
            TextButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.Add, null, tint = StudioPurpleLight, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("নতুন প্যালেট", color = StudioPurpleLight)
            }
        }

        layers.forEach { layer ->
            val selected = layer.id == activeLayerId
            val pColor = runCatching { Color(android.graphics.Color.parseColor(layer.hexPrimary)) }.getOrDefault(Color.Black)
            val sColor = runCatching { Color(android.graphics.Color.parseColor(layer.hexSecondary)) }.getOrDefault(StudioPurpleDim)
            val aColor = runCatching { Color(android.graphics.Color.parseColor(layer.hexAccent)) }.getOrDefault(SignalAmber)
            Surface(
                onClick = { onSelectLayer(if (selected) null else layer.id) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (selected) StudioPurpleDim else StudioSurface,
                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) StudioPurple else StudioBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectLayer(if (selected) null else layer.id) },
                        colors = RadioButtonDefaults.colors(selectedColor = StudioPurpleLight),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(layer.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(pColor, sColor, aColor).forEach { sw ->
                                Box(modifier = Modifier.size(14.dp).background(sw, CircleShape))
                            }
                            if (layer.description.isNotBlank()) {
                                Text(
                                    layer.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (layers.size > 1) {
                        IconButton(onClick = { onDeleteLayer(layer.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "প্যালেট মুছুন", tint = CoralPulse)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var primary by remember { mutableStateOf("#000000") }
        var secondary by remember { mutableStateOf("#1D0E2E") }
        var accent by remember { mutableStateOf("#FF8A2B") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = StudioSurface,
            title = { Text("নতুন ব্যাকগ্রাউন্ড প্যালেট", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("নাম") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = primary, onValueChange = { primary = it }, label = { Text("প্রাইমারি") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = secondary, onValueChange = { secondary = it }, label = { Text("সেকেন্ডারি") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = accent, onValueChange = { accent = it }, label = { Text("অ্যাকসেন্ট হেক্স") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("দৃশ্য বিবরণ (ঐচ্ছিক)") }, maxLines = 2)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddLayer(name, primary, secondary, accent, desc)
                        showAddDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                ) {
                    Text("সেভ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("বাতিল", color = Color.White) }
            },
        )
    }
}
