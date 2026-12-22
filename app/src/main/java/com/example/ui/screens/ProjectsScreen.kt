package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.GeneratedVoiceClip
import com.example.domain.model.SavedProject
import com.example.domain.srt.SrtEngine
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsScreen(
    projects: List<SavedProject>,
    voiceClips: List<GeneratedVoiceClip>,
    managedFiles: List<com.example.data.local.ManagedOutputFile>,
    activeClipPath: String?,
    isClipPlaying: Boolean,
    onNewProject: () -> Unit,
    onExportBackupJson: () -> Unit,
    onImportBackupJson: () -> Unit,
    onRefreshFiles: () -> Unit,
    onShareManagedFile: (com.example.data.local.ManagedOutputFile) -> Unit,
    onExportManagedFile: (com.example.data.local.ManagedOutputFile) -> Unit,
    onDeleteManagedFile: (com.example.data.local.ManagedOutputFile) -> Unit,
    onOpenProject: (SavedProject) -> Unit,
    onDeleteProject: (SavedProject) -> Unit,
    onPlayVoiceClip: (GeneratedVoiceClip) -> Unit,
    onExportVoiceClip: (GeneratedVoiceClip) -> Unit,
    onExportVoiceClipSrt: (GeneratedVoiceClip) -> Unit,
    onOpenVoiceClipInEditor: (GeneratedVoiceClip) -> Unit,
    onDeleteVoiceClip: (GeneratedVoiceClip) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "আপনার প্রজেক্ট লাইব্রেরি",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "সংরক্ষিত অডিও-SRT প্রজেক্ট ও AI ভয়েস ক্লিপসমূহ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = onNewProject,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalAmber,
                        contentColor = OnAmber,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("new_project_button"),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("নতুন")
                }
            }
        }

        // Offline JSON Backup & Restore Card (API keys excluded for safety)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "অফলাইন JSON ব্যাকআপ ও রিস্টোর",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "সব প্রজেক্ট, সিন, SRT, ক্যারেক্টার ও ব্যাকগ্রাউন্ড প্যালেট নিরাপদ JSON ফাইলে সংরক্ষণ করুন। (API কী ও Token এতে রাখা হয় না।)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportBackupJson,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaveformTeal,
                                contentColor = androidx.compose.ui.graphics.Color.White,
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_backup_json_button"),
                        ) {
                            Text("ব্যাকআপ সেভ (JSON)")
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = onImportBackupJson,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SignalAmber),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("import_backup_json_button"),
                        ) {
                            Text("রিস্টোর করুন", color = SignalAmber)
                        }
                    }
                }
            }
        }

        // Projects Section
        item {
            SectionTitle(
                icon = Icons.Rounded.Subtitles,
                title = "অডিও ও SRT প্রজেক্ট (${projects.size})",
            )
        }

        if (projects.isEmpty()) {
            item {
                EmptyLibraryCard(
                    icon = Icons.Rounded.FolderOpen,
                    title = "এখনো কোনো প্রজেক্ট সেভ হয়নি",
                    subtitle = "সিঙ্ক এডিটরে অডিও বা SRT আনলেই সেটি স্বয়ংক্রিয়ভাবে এখানে সংরক্ষিত থাকবে।",
                )
            }
        } else {
            items(projects, key = { "proj_${it.id}" }) { project ->
                Surface(
                    onClick = { onOpenProject(project) },
                    shape = RoundedCornerShape(16.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = WaveformTealDim,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.AudioFile,
                                    contentDescription = null,
                                    tint = WaveformTeal,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = project.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${project.cueCount} লাইন  •  ${SrtEngine.formatClockShort(project.audioDurationMs)}  •  ${formatDate(project.updatedAtMs)}",
                                style = TimecodeTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onDeleteProject(project) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "প্রজেক্ট মুছুন",
                                tint = CoralPulse.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }

        // Voice Clips Section
        item {
            Spacer(Modifier.height(6.dp))
            SectionTitle(
                icon = Icons.Rounded.GraphicEq,
                title = "তৈরি করা ভয়েস ক্লিপ (${voiceClips.size})",
            )
        }

        if (voiceClips.isEmpty()) {
            item {
                EmptyLibraryCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "কোনো AI ভয়েস ক্লিপ নেই",
                    subtitle = "ভয়েস স্টুডিও ট্যাবে গল্প লিখে স্টোরিটেলিং ভয়েস তৈরি করলে এখানে জমা হবে।",
                )
            }
        } else {
            items(voiceClips, key = { "clip_${it.id}" }) { clip ->
                val isActive = activeClipPath == clip.filePath && isClipPlaying
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, if (isActive) SignalAmber else StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                onClick = { onPlayVoiceClip(clip) },
                                shape = CircleShape,
                                color = if (isActive) WaveformTeal else SignalAmber,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isActive) "পজ" else "প্লে",
                                        tint = OnAmber,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = clip.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${if (clip.filePath.endsWith(".mp3", true)) "MP3" else "WAV"} • ${clip.voiceLabelBn} • ${SrtEngine.formatClockShort(clip.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WaveformTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onOpenVoiceClipInEditor(clip) }) {
                                Icon(Icons.Rounded.OpenInNew, contentDescription = "এডিটরে খুলুন", tint = WaveformTeal)
                            }
                            IconButton(onClick = { onExportVoiceClipSrt(clip) }) {
                                Icon(Icons.Rounded.Subtitles, contentDescription = "SRT ডাউনলোড", tint = WaveformTeal)
                            }
                            IconButton(onClick = { onExportVoiceClip(clip) }) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = "MP3 ডাউনলোড", tint = SignalAmber)
                            }
                            IconButton(onClick = { onDeleteVoiceClip(clip) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "মুছুন", tint = CoralPulse.copy(alpha = 0.85f))
                            }
                        }
                    }
                }
            }
        }

        // Output / Download Manager Section
        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionTitle(
                    icon = Icons.Rounded.FileDownload,
                    title = "ডাউনলোড ও আউটপুট ফাইল (${managedFiles.size})",
                )
                androidx.compose.material3.TextButton(
                    onClick = onRefreshFiles,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("রিফ্রেশ", color = WaveformTeal)
                }
            }
        }
        if (managedFiles.isEmpty()) {
            item {
                EmptyLibraryCard(
                    icon = Icons.Rounded.FileDownload,
                    title = "কোনো জেনারেটেড ফাইল নেই",
                    subtitle = "ক্লাউড YAML, কোড, JSON ব্যাকআপ, MP3 বা MP4 তৈরি হলে এখানে তালিকা দেখাবে।",
                )
            }
        } else {
            items(managedFiles, key = { "mf_${it.filePath}" }) { f ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                f.fileName,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${f.category.labelBn} • ${f.sizeLabel} • ${formatDate(f.modifiedAtMs)}",
                                style = TimecodeTextStyle,
                                color = WaveformTeal,
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = { onShareManagedFile(f) }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = "শেয়ার", tint = WaveformTeal)
                        }
                        IconButton(onClick = { onExportManagedFile(f) }) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "সেভ করুন", tint = SignalAmber)
                        }
                        IconButton(onClick = { onDeleteManagedFile(f) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "মুছুন", tint = CoralPulse.copy(alpha = 0.85f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = SignalAmber, modifier = Modifier.size(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun EmptyLibraryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun formatDate(timeMs: Long): String {
    val sdf = SimpleDateFormat("dd MMM", Locale.getDefault())
    return sdf.format(Date(timeMs))
}
