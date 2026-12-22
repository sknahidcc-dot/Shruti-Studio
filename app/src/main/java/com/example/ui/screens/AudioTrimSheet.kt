package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.srt.SrtEngine
import com.example.ui.theme.CoralPulse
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
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTrimSheet(
    audioTitle: String,
    durationMs: Long,
    waveformPeaks: List<Float>,
    hasSrtCues: Boolean,
    isPlayingPreview: Boolean,
    isProcessing: Boolean,
    statusText: String,
    onPreviewRange: (Long, Long) -> Unit,
    onStopPreview: () -> Unit,
    onApplyTrim: (startMs: Long, endMs: Long, mode: SrtEngine.AudioTrimMode, updateSrt: Boolean) -> Unit,
    onSaveMp3Direct: (startMs: Long, endMs: Long, mode: SrtEngine.AudioTrimMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val safeDuration = durationMs.coerceAtLeast(1000L)
    var range by remember(safeDuration) {
        mutableStateOf(0f..safeDuration.toFloat())
    }
    var trimMode by remember { mutableStateOf(SrtEngine.AudioTrimMode.KEEP_SELECTION) }
    var updateSrt by remember { mutableStateOf(hasSrtCues) }

    val startMs = range.start.toLong().coerceIn(0L, safeDuration - 200L)
    val endMs = range.endInclusive.toLong().coerceIn(startMs + 200L, safeDuration)
    val selectedSpanMs = max(200L, endMs - startMs)
    val resultDurationMs = if (trimMode == SrtEngine.AudioTrimMode.KEEP_SELECTION) {
        selectedSpanMs
    } else {
        (safeDuration - selectedSpanMs).coerceAtLeast(0L)
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isProcessing) {
                onStopPreview()
                onDismiss()
            }
        },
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.ContentCut, null, tint = SignalAmber, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "অডিও কাটুন / ক্রপ করুন",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = audioTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = WaveformTeal,
                        maxLines = 1,
                    )
                }
            }

            // Mode selector chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = trimMode == SrtEngine.AudioTrimMode.KEEP_SELECTION,
                    onClick = { trimMode = SrtEngine.AudioTrimMode.KEEP_SELECTION },
                    label = { Text("মাঝের অংশ রাখুন") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = WaveformTealDim,
                        selectedLabelColor = WaveformTeal,
                    ),
                    modifier = Modifier.weight(1f).testTag("trim_mode_keep"),
                )
                FilterChip(
                    selected = trimMode == SrtEngine.AudioTrimMode.CUT_SELECTION,
                    onClick = { trimMode = SrtEngine.AudioTrimMode.CUT_SELECTION },
                    label = { Text("মাঝের অংশ কাটুন") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SignalAmberDim,
                        selectedLabelColor = SignalAmber,
                    ),
                    modifier = Modifier.weight(1f).testTag("trim_mode_cut"),
                )
            }

            // Waveform visual preview with highlighted window
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioSurfaceElevated,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val startFrac = (startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (endMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp),
                    ) {
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f
                        val bars = if (waveformPeaks.isNotEmpty()) waveformPeaks else List(64) { 0.35f }
                        val barStep = w / bars.size.coerceAtLeast(1)
                        val barWidth = (barStep * 0.58f).coerceAtLeast(2f)

                        // Selection overlay tint
                        drawRoundRect(
                            color = if (trimMode == SrtEngine.AudioTrimMode.KEEP_SELECTION) {
                                WaveformTeal.copy(alpha = 0.16f)
                            } else {
                                CoralPulse.copy(alpha = 0.18f)
                            },
                            topLeft = Offset(startFrac * w, 0f),
                            size = Size(((endFrac - startFrac) * w).coerceAtLeast(4f), h),
                            cornerRadius = CornerRadius(6f, 6f),
                        )

                        bars.forEachIndexed { i, peak ->
                            val frac = i.toFloat() / bars.size.coerceAtLeast(1)
                            val inSelection = frac in startFrac..endFrac
                            val keepColor = if (trimMode == SrtEngine.AudioTrimMode.KEEP_SELECTION) {
                                if (inSelection) WaveformTeal else StudioBorder.copy(alpha = 0.55f)
                            } else {
                                if (inSelection) CoralPulse.copy(alpha = 0.7f) else SignalAmber
                            }
                            val barH = (peak.coerceIn(0.08f, 1f) * (h * 0.85f)).coerceAtLeast(6f)
                            drawRoundRect(
                                color = keepColor,
                                topLeft = Offset(i * barStep, midY - barH / 2f),
                                size = Size(barWidth, barH),
                                cornerRadius = CornerRadius(3f, 3f),
                            )
                        }
                    }

                    RangeSlider(
                        value = range,
                        onValueChange = { updated ->
                            if (updated.endInclusive - updated.start >= 200f) {
                                range = updated
                            }
                        },
                        valueRange = 0f..safeDuration.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = SignalAmber,
                            activeTrackColor = if (trimMode == SrtEngine.AudioTrimMode.KEEP_SELECTION) WaveformTeal else CoralPulse,
                            inactiveTrackColor = StudioBorder,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("audio_trim_range_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "শুরু: ${SrtEngine.formatClockShort(startMs)}",
                            style = TimecodeTextStyle,
                            color = SignalAmber,
                        )
                        Text(
                            text = "নতুন দৈর্ঘ্য: ${SrtEngine.formatClockShort(resultDurationMs)}",
                            style = TimecodeTextStyle,
                            color = WaveformTeal,
                        )
                        Text(
                            text = "শেষ: ${SrtEngine.formatClockShort(endMs)}",
                            style = TimecodeTextStyle,
                            color = SignalAmber,
                        )
                    }
                }
            }

            // Preview Range Button
            OutlinedButton(
                onClick = {
                    if (isPlayingPreview) onStopPreview() else onPreviewRange(startMs, endMs)
                },
                enabled = !isProcessing,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("trim_preview_button"),
            ) {
                Icon(
                    imageVector = if (isPlayingPreview) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = WaveformTeal,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isPlayingPreview) "প্রিভিউ থামান" else "সিলেক্ট করা অংশ শুনে দেখুন",
                    color = WaveformTeal,
                )
            }

            // Update SRT automatically toggle
            if (hasSrtCues) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceElevated,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "SRT টাইমস্ট্যাম্পও অটো আপডেট করুন",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "কাটা অংশ অনুযায়ী সাবটাইটেল লাইনগুলো অটো সিঙ্ক থাকবে",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = updateSrt,
                            onCheckedChange = { updateSrt = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = WaveformTeal,
                                checkedThumbColor = StudioSurface,
                            ),
                            modifier = Modifier.testTag("trim_update_srt_switch"),
                        )
                    }
                }
            }

            if (isProcessing) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = WaveformTeal,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = statusText.ifBlank { "অডিও প্রসেস হচ্ছে..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = WaveformTeal,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onSaveMp3Direct(startMs, endMs, trimMode) },
                    enabled = !isProcessing && resultDurationMs >= 200L,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.7f)),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("trim_save_mp3_button"),
                ) {
                    Icon(Icons.Rounded.FileDownload, null, tint = SignalAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("MP3 সেভ", color = SignalAmber)
                }
                Button(
                    onClick = { onApplyTrim(startMs, endMs, trimMode, updateSrt) },
                    enabled = !isProcessing && resultDurationMs >= 200L,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                    modifier = Modifier.weight(1.3f).heightIn(min = 50.dp).testTag("trim_apply_button"),
                ) {
                    Icon(Icons.Rounded.ContentCut, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("এডিটরে প্রয়োগ করুন", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
