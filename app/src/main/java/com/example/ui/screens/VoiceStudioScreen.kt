package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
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
import androidx.compose.runtime.Composable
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
import com.example.domain.model.AiTaskState
import com.example.domain.model.GeneratedVoiceClip
import com.example.domain.model.StoryStyle
import com.example.domain.model.VoiceCatalog
import com.example.domain.model.VoicePersona
import com.example.domain.srt.SrtEngine
import com.example.ui.StudioUiState
import com.example.ui.components.AiStatusBanner
import com.example.ui.components.MiniWaveformBar
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnAmber
import com.example.ui.theme.OnTeal
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim

@Composable
fun VoiceStudioScreen(
    uiState: StudioUiState,
    isClipPlaying: Boolean,
    clipPositionMs: Long,
    clipDurationMs: Long,
    onTitleChange: (String) -> Unit,
    onScriptChange: (String) -> Unit,
    onImportFromSrt: () -> Unit,
    onEnhanceScript: () -> Unit,
    onSelectVoice: (VoicePersona) -> Unit,
    onSelectStyle: (StoryStyle) -> Unit,
    onGenerateVoice: () -> Unit,
    onPlayClip: (GeneratedVoiceClip) -> Unit,
    onExportClip: (GeneratedVoiceClip) -> Unit,
    onShareClip: (GeneratedVoiceClip) -> Unit,
    onOpenClipInEditor: (GeneratedVoiceClip) -> Unit,
    onDismissVoiceBanner: () -> Unit,
    onDismissEnhanceBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isGenerating = uiState.voiceAiState is AiTaskState.Loading || uiState.voiceAiState is AiTaskState.Streaming
    val isEnhancing = uiState.scriptEnhanceState is AiTaskState.Loading || uiState.scriptEnhanceState is AiTaskState.Streaming

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Atmospheric Voice Studio Header
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero_1797854411026),
                        contentDescription = "ভয়েস স্টুডিও ব্যাকগ্রাউন্ড",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xE60E1116), Color(0x990E1116))
                                )
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.RecordVoiceOver, null, tint = SignalAmber, modifier = Modifier.size(22.dp))
                            Text(
                                text = "স্টোরিটেলিং ভয়েস স্টুডিও",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Text(
                            text = "যেকোনো বাংলা গল্প বা টেক্সট লিখুন—AI সেটিকে স্বাভাবিক, আবেগপূর্ণ গল্প বলার কণ্ঠে রূপান্তর করবে।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Script Input Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = StudioSurface,
                border = BorderStroke(1.dp, StudioBorder),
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
                        Text(
                            text = "আপনার গল্প বা স্ক্রিপ্ট",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${uiState.storyScript.length} অক্ষর",
                            style = TimecodeTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedTextField(
                        value = uiState.storyTitle,
                        onValueChange = onTitleChange,
                        label = { Text("শিরোনাম (ঐচ্ছিক)") },
                        placeholder = { Text("যেমন: এক বৃষ্টির রাতের গল্প") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalAmber,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioSurfaceElevated,
                            unfocusedContainerColor = StudioSurfaceElevated,
                        ),
                    )

                    OutlinedTextField(
                        value = uiState.storyScript,
                        onValueChange = onScriptChange,
                        label = { Text("গল্পের টেক্সট লিখুন বা পেস্ট করুন") },
                        placeholder = {
                            Text("অন্ধকার রাত নেমে এসেছে। জানালার বাইরে টুপটাপ বৃষ্টি পড়ছে...")
                        },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_script_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = WaveformTeal,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioSurfaceElevated,
                            unfocusedContainerColor = StudioSurfaceElevated,
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onImportFromSrt,
                            enabled = uiState.cues.isNotEmpty() && !isEnhancing,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("import_from_srt_button"),
                        ) {
                            Icon(Icons.Rounded.Subtitles, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("SRT থেকে আনুন", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(
                            onClick = onEnhanceScript,
                            enabled = uiState.storyScript.isNotBlank() && !isEnhancing,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WaveformTeal),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("enhance_script_button"),
                        ) {
                            if (isEnhancing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = WaveformTeal,
                                )
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("গল্পের ছন্দ সাজান", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (uiState.scriptEnhanceState !is AiTaskState.Idle) {
                        AiStatusBanner(
                            state = uiState.scriptEnhanceState,
                            onDismiss = onDismissEnhanceBanner,
                        )
                    }
                }
            }
        }

        // Storytelling Style Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "কণ্ঠের ধরন (Storytelling Mood)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StoryStyle.entries.forEach { style ->
                        val selected = uiState.selectedStyle == style
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectStyle(style) },
                            label = { Text(style.labelBn) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalAmberDim,
                                selectedLabelColor = SignalAmber,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = SignalAmber,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }

        // Voice Persona Horizontal Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "কণ্ঠশিল্পী নির্বাচন করুন",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VoiceCatalog.personas.forEach { persona ->
                        val selected = uiState.selectedVoice.id == persona.id
                        Surface(
                            onClick = { onSelectVoice(persona) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) WaveformTealDim else StudioSurface,
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) WaveformTeal else StudioBorder),
                            modifier = Modifier
                                .width(190.dp)
                                .testTag("voice_card_${persona.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Mic,
                                        contentDescription = null,
                                        tint = if (selected) WaveformTeal else SignalAmber,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = persona.nameBn,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) WaveformTeal else MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = persona.toneBn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SignalAmber,
                                )
                                Text(
                                    text = persona.descriptionBn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Generate Button
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onGenerateVoice,
                    enabled = uiState.storyScript.isNotBlank() && !isGenerating,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalAmber,
                        contentColor = OnAmber,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("generate_voice_button"),
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = OnAmber,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("ন্যাচারাল ভয়েস তৈরি হচ্ছে...", style = MaterialTheme.typography.titleSmall)
                    } else {
                        Icon(Icons.Rounded.GraphicEq, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "স্টোরিটেলিং ভয়েস তৈরি করুন",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            ),
                        )
                    }
                }

                AiStatusBanner(
                    state = uiState.voiceAiState,
                    onDismiss = onDismissVoiceBanner,
                )
            }
        }

        // Latest Generated Clip Preview Player
        uiState.latestGeneratedClip?.let { clip ->
            item {
                val activeHere = uiState.activeClipPlaybackPath == clip.filePath
                val playing = activeHere && isClipPlaying
                val safeDur = (if (activeHere && clipDurationMs > 0L) clipDurationMs else clip.durationMs).coerceAtLeast(1L)
                val progress = if (activeHere) (clipPositionMs.toFloat() / safeDur).coerceIn(0f, 1f) else 0f

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.5.dp, WaveformTeal.copy(alpha = 0.65f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                onClick = { onPlayClip(clip) },
                                shape = CircleShape,
                                color = SignalAmber,
                                modifier = Modifier
                                    .size(52.dp)
                                    .testTag("play_generated_voice_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playing) "পজ করুন" else "ভয়েস শুনুন",
                                        tint = OnAmber,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = clip.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${clip.voiceLabelBn}  •  ${clip.styleLabelBn}  •  ${SrtEngine.formatClockShort(clip.durationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WaveformTeal,
                                )
                            }
                            IconButton(onClick = { onShareClip(clip) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "শেয়ার", tint = SignalAmber)
                            }
                            IconButton(onClick = { onExportClip(clip) }) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = "সেভ WAV", tint = WaveformTeal)
                            }
                        }

                        MiniWaveformBar(
                            peaks = if (activeHere) uiState.activeClipPeaks else emptyList(),
                            progress = progress,
                        )

                        Button(
                            onClick = { onOpenClipInEditor(clip) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WaveformTeal,
                                contentColor = OnTeal,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_voice_in_editor_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("খসড়া SRT সহ সিঙ্ক এডিটরে খুলুন")
                        }
                    }
                }
            }
        }
    }
}
