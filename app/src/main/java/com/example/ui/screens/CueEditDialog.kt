package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim
import kotlin.math.max

private val CASCADE_GAP_OPTIONS = listOf(
    0L to "0s",
    200L to "0.2s",
    500L to "0.5s",
    1000L to "1.0s",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CueEditBottomSheet(
    cue: SrtCue,
    followingCount: Int = 0,
    nextCueStartMs: Long? = null,
    currentPlaybackMs: Long,
    onDismiss: () -> Unit,
    onSave: (SrtCue, Boolean, Long) -> Unit,
    onSplit: (SrtCue) -> Unit,
    onMergeNext: (SrtCue) -> Unit,
    onDelete: (SrtCue) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember(cue.id) { mutableStateOf(cue.text) }
    var startStr by remember(cue.id) { mutableStateOf(SrtEngine.formatTimestamp(cue.startMs)) }
    var endStr by remember(cue.id) { mutableStateOf(SrtEngine.formatTimestamp(cue.endMs)) }
    var cascadeFollowing by remember(cue.id) { mutableStateOf(true) }
    var cascadeGapMs by remember(cue.id) { mutableLongStateOf(1000L) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedEndMs = SrtEngine.parseTimestampMs(endStr)
    val previewNextStartMs = remember(parsedEndMs, cue.endMs, nextCueStartMs, cascadeGapMs, cascadeFollowing) {
        if (!cascadeFollowing || parsedEndMs == null || nextCueStartMs == null) null
        else {
            val delta = parsedEndMs - cue.endMs
            val minAllowed = parsedEndMs + cascadeGapMs
            max((nextCueStartMs + delta).coerceAtLeast(0L), minAllowed)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "লাইন #${cue.index} এডিট করুন",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder),
                ) {
                    Text(
                        text = "প্লেহেড: ${SrtEngine.formatClockShort(currentPlaybackMs)}",
                        style = TimecodeTextStyle,
                        color = SignalAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("সাবটাইটেল টেক্সট (বাংলা / English)") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cue_text_input"),
                minLines = 3,
                maxLines = 6,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WaveformTeal,
                    unfocusedBorderColor = StudioBorder,
                    focusedContainerColor = StudioSurfaceElevated,
                    unfocusedContainerColor = StudioSurfaceElevated,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = startStr,
                        onValueChange = {
                            startStr = it
                            validationError = null
                        },
                        label = { Text("শুরু (Start)") },
                        singleLine = true,
                        textStyle = TimecodeTextStyle,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SignalAmber,
                            unfocusedBorderColor = StudioBorder,
                        ),
                    )
                    OutlinedButton(
                        onClick = {
                            startStr = SrtEngine.formatTimestamp(currentPlaybackMs)
                            validationError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stamp_start_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.MyLocation, null, Modifier.size(16.dp), tint = SignalAmber)
                        Spacer(Modifier.width(6.dp))
                        Text("এখানে শুরু", style = MaterialTheme.typography.bodySmall)
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = endStr,
                        onValueChange = {
                            endStr = it
                            validationError = null
                        },
                        label = { Text("শেষ (End)") },
                        singleLine = true,
                        textStyle = TimecodeTextStyle,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = WaveformTeal,
                            unfocusedBorderColor = StudioBorder,
                        ),
                    )
                    OutlinedButton(
                        onClick = {
                            endStr = SrtEngine.formatTimestamp(currentPlaybackMs)
                            validationError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stamp_end_button"),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Icon(Icons.Rounded.MyLocation, null, Modifier.size(16.dp), tint = WaveformTeal)
                        Spacer(Modifier.width(6.dp))
                        Text("এখানে শেষ", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Auto-Cascade Following Cues Card
            if (followingCount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (cascadeFollowing) WaveformTeal.copy(alpha = 0.65f) else StudioBorder,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "পরের লাইনগুলো অটো আপডেট করুন",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (cascadeFollowing) WaveformTeal else MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = if (previewNextStartMs != null && nextCueStartMs != null) {
                                        "পরের $followingCount টি লাইন সাজানো হবে (পরেরটি শুরু: ${SrtEngine.formatClockShort(previewNextStartMs)})"
                                    } else {
                                        "টাইমস্ট্যাম্প বদলালে পরের $followingCount টি লাইন ওভারল্যাপ ছাড়া অটো সরে যাবে"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = cascadeFollowing,
                                onCheckedChange = { cascadeFollowing = it },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = WaveformTeal,
                                    checkedThumbColor = StudioSurface,
                                ),
                                modifier = Modifier.testTag("cascade_toggle_switch"),
                            )
                        }

                        if (cascadeFollowing) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "গ্যাপ:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                CASCADE_GAP_OPTIONS.forEach { (gapMs, label) ->
                                    val selected = cascadeGapMs == gapMs
                                    FilterChip(
                                        selected = selected,
                                        onClick = { cascadeGapMs = gapMs },
                                        label = { Text(label, style = TimecodeTextStyle) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = WaveformTealDim,
                                            selectedLabelColor = WaveformTeal,
                                        ),
                                        modifier = Modifier.testTag("cascade_gap_$label"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralPulse,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onSplit(cue) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.CallSplit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ভাগ", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = { onMergeNext(cue) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.CallMerge, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("মার্জ", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(
                    onClick = { onDelete(cue) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralPulse),
                    border = BorderStroke(1.dp, CoralPulse.copy(alpha = 0.5f)),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("মুছুন", style = MaterialTheme.typography.bodySmall)
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("বাতিল")
                }
                Button(
                    onClick = {
                        val s = SrtEngine.parseTimestampMs(startStr)
                        val e = SrtEngine.parseTimestampMs(endStr)
                        when {
                            s == null || e == null -> {
                                validationError = "টাইমকোড সঠিক ফরম্যাটে লিখুন (যেমন 00:00:05,250)"
                            }
                            e <= s -> {
                                validationError = "শেষ সময় অবশ্যই শুরুর সময়ের চেয়ে বড় হতে হবে"
                            }
                            else -> onSave(
                                cue.copy(startMs = s, endMs = e, text = text.trim()),
                                cascadeFollowing,
                                cascadeGapMs,
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_cue_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalAmber,
                        contentColor = OnAmber,
                    ),
                ) {
                    Text("সংরক্ষণ করুন")
                }
            }
        }
    }
}
