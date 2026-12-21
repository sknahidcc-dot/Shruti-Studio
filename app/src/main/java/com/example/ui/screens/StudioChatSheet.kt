package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiProvider
import com.example.data.local.CharacterProfile
import com.example.data.local.VideoSkillPreset
import com.example.domain.model.ChatAttachment
import com.example.domain.model.StudioChatMessage
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim

private val QUICK_PROMPTS = listOf(
    "১ মিনিটের আবেগপূর্ণ গল্প লেখো",
    "২ চরিত্রের রহস্যময় অডিও ড্রামা লেখো",
    "Reels-এর জন্য ৫টি আকর্ষণীয় হুক দাও",
    "আমার SRT-র জন্য সিন প্ল্যান করো",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioChatSheet(
    messages: List<StudioChatMessage>,
    isSending: Boolean,
    statusText: String,
    activeModelLabel: String,
    selectedProvider: AiProvider,
    configuredProviders: List<AiProvider>,
    skills: List<VideoSkillPreset>,
    activeSkillId: String?,
    characters: List<CharacterProfile>,
    activeCharacterId: String?,
    pendingAttachments: List<ChatAttachment>,
    onSelectProvider: (AiProvider) -> Unit,
    onSelectSkill: (String?) -> Unit,
    onSelectCharacter: (String?) -> Unit,
    onPickImageAttachment: () -> Unit,
    onPickFileAttachment: () -> Unit,
    onRemoveAttachment: (Long) -> Unit,
    onSendMessage: (String) -> Unit,
    onSendToVoiceStudio: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onClearChat: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val canSend = (input.isNotBlank() || pendingAttachments.isNotEmpty()) && !isSending

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header + active model badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = SignalAmber)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "AI ক্রিয়েটর চ্যাট",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = WaveformTealDim,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Memory, null, tint = WaveformTeal, modifier = Modifier.size(12.dp))
                                Text(
                                    text = "মডেল: $activeModelLabel",
                                    style = TimecodeTextStyle.copy(fontSize = 10.sp),
                                    color = WaveformTeal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(onClick = onClearChat, modifier = Modifier.testTag("studio_chat_clear_button")) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            contentDescription = "চ্যাট পরিষ্কার",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Multi-provider AI switcher chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = provider == selectedProvider
                    val hasKey = provider in configuredProviders
                    val badge = if (hasKey) "✓" else if (provider.isFreeTier) "ফ্রি" else "পেইড"
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectProvider(provider) },
                        label = {
                            Text(
                                text = "${provider.shortLabel} ($badge)",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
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
                            .testTag("chat_provider_${provider.id}"),
                    )
                }
            }

            // Active Skill & Character preset chips
            if (skills.isNotEmpty() || characters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    skills.forEach { skill ->
                        val selected = skill.id == activeSkillId
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSkill(if (selected) null else skill.id) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    skill.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalAmberDim,
                                selectedLabelColor = SignalAmber,
                                selectedLeadingIconColor = SignalAmber,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = SignalAmber,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chat_skill_chip_${skill.id}"),
                        )
                    }
                    characters.forEach { ch ->
                        val selected = ch.id == activeCharacterId
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectCharacter(if (selected) null else ch.id) },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Text(
                                    ch.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = WaveformTealDim,
                                selectedLabelColor = WaveformTeal,
                                selectedLeadingIconColor = WaveformTeal,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = StudioBorder,
                                selectedBorderColor = WaveformTeal,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chat_char_chip_${ch.id}"),
                        )
                    }
                }
            }

            // Quick starter prompt chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_PROMPTS.forEach { prompt ->
                    AssistChip(
                        onClick = { if (!isSending) onSendMessage(prompt) },
                        label = { Text(prompt, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            // Chat messages
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (messages.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "উপরের স্কিল বা ক্যারেক্টার সিলেক্ট করুন, নিচে ডেমো ছবি বা ফাইল (.txt/.srt/.pdf/অডিও) আপলোড করে নির্দেশ দিন—AI সে অনুযায়ী গল্প ও ভয়েসওভার স্ক্রিপ্ট তৈরি করবে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubble(
                            msg = msg,
                            onSendToVoiceStudio = { onSendToVoiceStudio(msg.text) },
                            onCopyText = { onCopyText(msg.text) },
                        )
                    }
                }
                if (isSending) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(4.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = WaveformTeal)
                            Text(
                                text = statusText.ifBlank { "AI লিখছে..." },
                                style = MaterialTheme.typography.bodySmall,
                                color = WaveformTeal,
                            )
                        }
                    }
                }
            }

            // Pending uploaded demo files / images strip
            if (pendingAttachments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    pendingAttachments.forEach { att ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioSurface,
                            border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.6f)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                            ) {
                                Icon(
                                    imageVector = if (att.mimeType.startsWith("image/")) Icons.Rounded.Image else Icons.Rounded.InsertDriveFile,
                                    contentDescription = null,
                                    tint = WaveformTeal,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = att.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(120.dp),
                                )
                                IconButton(
                                    onClick = { onRemoveAttachment(att.id) },
                                    modifier = Modifier.testTag("remove_attachment_${att.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "সংযুক্তি সরান",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Input bar with Photo Demo + File Demo upload buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onPickImageAttachment,
                    enabled = !isSending,
                    modifier = Modifier.testTag("chat_attach_image_button"),
                ) {
                    Icon(
                        Icons.Rounded.Image,
                        contentDescription = "ক্যারেক্টার ডেমো ছবি আপলোড",
                        tint = WaveformTeal,
                    )
                }
                IconButton(
                    onClick = onPickFileAttachment,
                    enabled = !isSending,
                    modifier = Modifier.testTag("chat_attach_file_button"),
                ) {
                    Icon(
                        Icons.Rounded.AttachFile,
                        contentDescription = "স্কিল বা ডেমো ফাইল আপলোড",
                        tint = SignalAmber,
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("নির্দেশ লিখুন...") },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_chat_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WaveformTeal,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = StudioSurface,
                        unfocusedContainerColor = StudioSurface,
                    ),
                )
                Spacer(Modifier.width(4.dp))
                Surface(
                    onClick = {
                        if (canSend) {
                            val text = input.trim()
                            input = ""
                            onSendMessage(text)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (canSend) SignalAmber else StudioBorder,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("studio_chat_send_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "পাঠান",
                            tint = if (canSend) OnAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: StudioChatMessage,
    onSendToVoiceStudio: () -> Unit,
    onCopyText: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (msg.isUser) SignalAmberDim else StudioSurface,
            border = BorderStroke(1.dp, if (msg.isUser) SignalAmber.copy(alpha = 0.5f) else StudioBorder),
            modifier = Modifier.fillMaxWidth(0.92f),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (msg.isUser && msg.attachmentLabels.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        msg.attachmentLabels.forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = StudioSurface,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(Icons.Rounded.InsertDriveFile, null, tint = SignalAmber, modifier = Modifier.size(12.dp))
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = SignalAmber, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )

                if (!msg.isUser) {
                    if (msg.modelUsed.isNotBlank()) {
                        Text(
                            text = "মডেল: ${msg.modelUsed}",
                            style = TimecodeTextStyle.copy(fontSize = 10.sp),
                            color = WaveformTeal,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(WaveformTealDim.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onSendToVoiceStudio,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Rounded.RecordVoiceOver, null, Modifier.size(16.dp), tint = WaveformTeal)
                            Spacer(Modifier.width(4.dp))
                            Text("ভয়েস স্টুডিওতে পাঠান", color = WaveformTeal, style = MaterialTheme.typography.labelSmall)
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onCopyText) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "কপি", tint = SignalAmber, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}
