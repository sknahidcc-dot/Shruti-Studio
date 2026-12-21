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
import com.example.domain.model.EmotionIntensity
import com.example.domain.model.GeneratedVoiceClip
import com.example.domain.model.StoryStyle
import com.example.domain.model.VoiceCatalog
import com.example.domain.model.VoiceMode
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
    activeTtsModelLabel: String,
    activeAccountLabel: String,
    isClipPlaying: Boolean,
    clipPositionMs: Long,
    clipDurationMs: Long,
    onTitleChange: (String) -> Unit,
    onScriptChange: (String) -> Unit,
    onImportFromSrt: () -> Unit,
    onEnhanceScript: () -> Unit,
    onSelectVoice: (VoicePersona) -> Unit,
    onSelectVoiceMode: (VoiceMode) -> Unit,
    onAssignSpeakerVoice: (speaker: String, persona: VoicePersona) -> Unit,
    onSelectStyle: (StoryStyle) -> Unit,
    onSelectIntensity: (EmotionIntensity) -> Unit,
    onGenerateVoice: () -> Unit,
    onGenerateCreatorPack: () -> Unit,
    onOpenChat: () -> Unit,
    onPlayClip: (GeneratedVoiceClip) -> Unit,
    onExportClipMp3: (GeneratedVoiceClip) -> Unit,
    onExportClipSrt: (GeneratedVoiceClip) -> Unit,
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
                            .height(164.dp)
                            .clip(RoundedCornerShape(20.dp)),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(164.dp)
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
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.RecordVoiceOver, null, tint = SignalAmber, modifier = Modifier.size(22.dp))
                            Text(
                                text = "ইমোশনাল ভয়েস + SRT স্টুডিও",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Text(
                            text = "গল্প বা ডায়ালগ লিখুন—এক ক্লিকেই আবেগপূর্ণ MP3 অডিও ও নিখুঁতভাবে সিঙ্ক করা SRT ফাইল পেয়ে যাবেন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SignalAmberDim,
                            ) {
                                Text(
                                    text = "মডেল: $activeTtsModelLabel",
                                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                    color = SignalAmber,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = WaveformTealDim,
                            ) {
                                Text(
                                    text = activeAccountLabel,
                                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                    color = WaveformTeal,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        OutlinedButton(
                            onClick = onOpenChat,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WaveformTeal),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("voice_open_chat_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AI চ্যাটে গল্প/ডায়ালগ লিখুন")
                        }
                    }
                }
            }
        }

        // Voice Mode Toggle (Solo Story vs Audio Drama Multi-Character)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VoiceMode.entries.forEach { mode ->
                    val selected = uiState.voiceMode == mode
                    Surface(
                        onClick = { onSelectVoiceMode(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) SignalAmberDim else StudioSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) SignalAmber else StudioBorder,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("voice_mode_${mode.name.lowercase()}"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = mode.labelBn,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) SignalAmber else MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                        label = { Text("শিরোনাম (ফাইলের নাম)") },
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
                        label = {
                            Text(
                                if (uiState.voiceMode == VoiceMode.DRAMA) {
                                    "চরিত্র: সংলাপ আকারে লিখুন (Audio Drama)"
                                } else {
                                    "গল্পের টেক্সট লিখুন বা পেস্ট করুন (বড় গল্পও সাপোর্ট করে)"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                if (uiState.voiceMode == VoiceMode.DRAMA) {
                                    "বর্ণনাকারী: রাত তখন গভীর।\nরফিক: কে ওখানে?\nনাজমা: আমি, দরজা খোলো!"
                                } else {
                                    "অন্ধকার রাত নেমে এসেছে। জানালার বাইরে টুপটাপ বৃষ্টি পড়ছে..."
                                }
                            )
                        },
                        minLines = 5,
                        maxLines = 12,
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
                            Text("আবেগ ও ছন্দ সাজান", style = MaterialTheme.typography.bodySmall)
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

        // Storytelling Mood Chips
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "গল্পের আবেগ ও মেজাজ (Emotion Mood)",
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

        // Emotion Intensity / Pacing Selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "আবেগের গভীরতা ও গতি",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EmotionIntensity.entries.forEach { intensity ->
                        val selected = uiState.selectedIntensity == intensity
                        Surface(
                            onClick = { onSelectIntensity(intensity) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) WaveformTealDim else StudioSurface,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) WaveformTeal else StudioBorder,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = intensity.labelBn,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) WaveformTeal else MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multi-Character Voice Assigner (shown in Audio Drama Mode)
        if (uiState.voiceMode == VoiceMode.DRAMA && uiState.detectedSpeakers.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "চরিত্র অনুযায়ী কণ্ঠ সেট করুন (${uiState.detectedSpeakers.size}টি চরিত্র)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = WaveformTeal,
                        )
                        uiState.detectedSpeakers.forEach { speaker ->
                            val currentVoice = uiState.speakerVoiceMap[speaker] ?: uiState.selectedVoice
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "$speaker → ${currentVoice.nameBn}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    VoiceCatalog.personas.forEach { persona ->
                                        val picked = persona.id == currentVoice.id
                                        FilterChip(
                                            selected = picked,
                                            onClick = { onAssignSpeakerVoice(speaker, persona) },
                                            label = { Text(persona.id, style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = SignalAmberDim,
                                                selectedLabelColor = SignalAmber,
                                            ),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Voice Persona Horizontal Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (uiState.voiceMode == VoiceMode.DRAMA) "ডিফল্ট কণ্ঠশিল্পী (বাকি লাইনের জন্য)" else "কণ্ঠশিল্পী নির্বাচন করুন",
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

        // Primary Generate MP3 + SRT Button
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
                        Text("MP3 ভয়েস ও SRT তৈরি হচ্ছে...", style = MaterialTheme.typography.titleSmall)
                    } else {
                        Icon(Icons.Rounded.GraphicEq, null, Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (uiState.voiceMode == VoiceMode.DRAMA) {
                                "অডিও ড্রামা MP3 + SRT তৈরি করুন"
                            } else {
                                "ইমোশনাল MP3 ভয়েস + SRT তৈরি করুন"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                            ),
                        )
                    }
                }

                OutlinedButton(
                    onClick = onGenerateCreatorPack,
                    enabled = uiState.storyScript.isNotBlank() && !isGenerating,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WaveformTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("voice_creator_pack_button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("AI কন্টেন্ট প্যাক (টাইটেল, হুক, SEO ও Chapters)")
                }

                AiStatusBanner(
                    state = uiState.voiceAiState,
                    onDismiss = onDismissVoiceBanner,
                )
            }
        }

        // Latest Generated Clip Preview & MP3/SRT Download Card
        uiState.latestGeneratedClip?.let { clip ->
            item {
                val activeHere = uiState.activeClipPlaybackPath == clip.filePath
                val playing = activeHere && isClipPlaying
                val safeDur = (if (activeHere && clipDurationMs > 0L) clipDurationMs else clip.durationMs).coerceAtLeast(1L)
                val progress = if (activeHere) (clipPositionMs.toFloat() / safeDur).coerceIn(0f, 1f) else 0f
                val isMp3 = clip.filePath.endsWith(".mp3", ignoreCase = true)
                val cueCount = SrtEngine.fromJson(clip.srtJson).size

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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = clip.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${clip.voiceLabelBn} • ${clip.styleLabelBn}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WaveformTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SignalAmberDim,
                                    ) {
                                        Text(
                                            text = if (isMp3) "MP3 • 128kbps" else "WAV",
                                            style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                            color = SignalAmber,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = WaveformTealDim,
                                    ) {
                                        Text(
                                            text = "${SrtEngine.formatClockShort(clip.durationMs)} • ${if (cueCount > 0) "${cueCount} লাইন SRT" else "SRT প্রস্তুত"}",
                                            style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                            color = WaveformTeal,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { onShareClip(clip) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "শেয়ার", tint = SignalAmber)
                            }
                        }

                        MiniWaveformBar(
                            peaks = if (activeHere) uiState.activeClipPeaks else emptyList(),
                            progress = progress,
                        )

                        // Direct MP3 + SRT Download Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onExportClipMp3(clip) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SignalAmber,
                                    contentColor = OnAmber,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("download_mp3_button"),
                            ) {
                                Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isMp3) "MP3 ডাউনলোড" else "WAV ডাউনলোড")
                            }
                            OutlinedButton(
                                onClick = { onExportClipSrt(clip) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = WaveformTeal),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("download_clip_srt_button"),
                            ) {
                                Icon(Icons.Rounded.Subtitles, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("SRT ডাউনলোড")
                            }
                        }

                        OutlinedButton(
                            onClick = { onOpenClipInEditor(clip) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_voice_in_editor_button"),
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, Modifier.size(18.dp), tint = WaveformTeal)
                            Spacer(Modifier.width(8.dp))
                            Text("সিঙ্ক করা SRT সহ এডিটরে খুলুন", color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
            }
        }
    }
}
