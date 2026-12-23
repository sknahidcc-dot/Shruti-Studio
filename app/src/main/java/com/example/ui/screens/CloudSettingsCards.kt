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
    onUploadHtmlAndRender: (htmlContent: String, fileName: String) -> Unit = { _, _ -> },
    onUploadAudioToGitHub: (audioBytes: ByteArray, fileName: String) -> Unit = { _, _ -> },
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

    val htmlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "scene.html"
        val htmlText = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        if (htmlText.isNotBlank()) {
            onUploadHtmlAndRender(htmlText, fileName)
        }
    }

    val mp3Picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "audio.mp3"
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes != null && bytes.isNotEmpty()) {
            onUploadAudioToGitHub(bytes, fileName)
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
                "১) নিজের MP3 আপলোড করুন, ২) Claude-এর .html ফাইল দিয়ে ৬০ FPS MP4 রেন্ডার শুরু করুন (সর্বোচ্চ ২০ MB):",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedButton(
                onClick = { mp3Picker.launch(arrayOf("audio/mpeg", "audio/mp3", "audio/*")) },
                enabled = settings.isGitHubConfigured && hasGitHubToken,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("upload_mp3_to_github_button"),
            ) {
                Icon(Icons.Rounded.AudioFile, null, tint = SignalAmber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("১. MP3 অডিও GitHub-এ আপলোড করুন", color = SignalAmber, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { htmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
                    enabled = settings.isGitHubConfigured && hasGitHubToken,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StudioPurple,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("pick_claude_html_render_button"),
                ) {
                    Icon(Icons.Rounded.UploadFile, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("২. HTML ও রেন্ডার", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = { onTriggerSceneHtmlRender(null, null) },
                    enabled = settings.isGitHubConfigured && hasGitHubToken,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("trigger_repo_render_button"),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = WaveformTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("রিপো রেন্ডার", color = WaveformTeal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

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

            cloudJobs.take(3).forEach { job ->
                Surface(
                    onClick = {
                        if (job.htmlUrl.startsWith("https://")) {
                            runCatching { uriHandler.openUri(job.htmlUrl) }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                color = if (job.conclusion == "success") EmeraldSync else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        if (job.htmlUrl.startsWith("https://")) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = "GitHub-এ খুলুন", tint = SignalAmber, modifier = Modifier.size(18.dp))
                        }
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
