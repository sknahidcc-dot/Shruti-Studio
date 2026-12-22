package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AiTaskState
import com.example.domain.model.SrtCue
import com.example.domain.model.SyncReport
import com.example.domain.srt.SrtEngine
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.CoralPulseDim
import com.example.ui.theme.EmeraldSync
import com.example.ui.theme.EmeraldSyncDim
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalAmberDim
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TimecodeTextStyle
import com.example.ui.theme.WaveformTeal
import com.example.ui.theme.WaveformTealDim

@Composable
fun InteractiveWaveformTimeline(
    peaks: List<Float>,
    cues: List<SrtCue>,
    positionMs: Long,
    durationMs: Long,
    isLoading: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    val playedAmber = SignalAmber
    val unplayedBar = StudioBorder
    val cueTrackColor = WaveformTeal.copy(alpha = 0.28f)
    val activeCueTrackColor = WaveformTeal.copy(alpha = 0.72f)
    val needleColor = SignalAmber

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder.copy(alpha = 0.75f)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = WaveformTeal,
                    trackColor = StudioSurfaceHigh,
                )
                Spacer(Modifier.height(6.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0B0F14),
                                Color(0xFF121822),
                            )
                        )
                    )
                    .pointerInput(safeDuration) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSeek((ratio * safeDuration).toLong())
                        }
                    }
                    .pointerInput(safeDuration) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSeek((ratio * safeDuration).toLong())
                        }
                    }
                    .testTag("waveform_timeline"),
            ) {
                Canvas(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    val waveHeight = h - 18f
                    val centerY = waveHeight / 2f

                    // Subtle center baseline
                    drawLine(
                        color = StudioBorder.copy(alpha = 0.5f),
                        start = Offset(0f, centerY),
                        end = Offset(w, centerY),
                        strokeWidth = 1f,
                    )

                    // Real amplitude peaks
                    val displayPeaks = if (peaks.isNotEmpty()) peaks else List(80) { 0.16f }
                    val barCount = displayPeaks.size
                    val step = w / barCount.toFloat()
                    val barW = (step * 0.62f).coerceAtLeast(2f)

                    for (i in displayPeaks.indices) {
                        val amp = displayPeaks[i].coerceIn(0.08f, 1f)
                        val barH = (amp * waveHeight * 0.88f).coerceAtLeast(4f)
                        val x = i * step + (step - barW) / 2f
                        val ratio = i.toFloat() / barCount.toFloat()
                        val color = if (ratio <= progress) playedAmber else unplayedBar
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, centerY - barH / 2f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                    }

                    // Subtitle sync blocks track at bottom
                    val trackY = h - 12f
                    drawRoundRect(
                        color = StudioSurfaceHigh,
                        topLeft = Offset(0f, trackY),
                        size = Size(w, 8f),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                    if (durationMs > 0L) {
                        cues.forEach { cue ->
                            val startX = (cue.startMs.toFloat() / safeDuration) * w
                            val endX = (cue.endMs.toFloat() / safeDuration) * w
                            val segW = (endX - startX).coerceAtLeast(3f)
                            val isActive = positionMs in cue.startMs..cue.endMs
                            drawRoundRect(
                                color = if (isActive) activeCueTrackColor else cueTrackColor,
                                topLeft = Offset(startX.coerceIn(0f, w), trackY),
                                size = Size(segW.coerceAtMost(w - startX.coerceAtLeast(0f)), 8f),
                                cornerRadius = CornerRadius(3f, 3f),
                            )
                        }
                    }

                    // Playhead needle
                    val headX = (progress * w).coerceIn(0f, w)
                    drawLine(
                        color = needleColor,
                        start = Offset(headX, 0f),
                        end = Offset(headX, h),
                        strokeWidth = 3f,
                    )
                    drawCircle(
                        color = needleColor,
                        radius = 5.5f,
                        center = Offset(headX, 4f),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = SrtEngine.formatClockShort(positionMs),
                    style = TimecodeTextStyle,
                    color = SignalAmber,
                )
                Text(
                    text = "ট্যাপ বা ড্র্যাগ করে টাইমলাইন সিঙ্ক দেখুন",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = SrtEngine.formatClockShort(durationMs),
                    style = TimecodeTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun LiveCaptionStage(
    activeCue: SrtCue?,
    hasAudio: Boolean,
    hasCues: Boolean,
    modifier: Modifier = Modifier,
) {
    val borderColor by animateColorAsState(
        targetValue = if (activeCue != null) WaveformTeal.copy(alpha = 0.7f) else StudioBorder.copy(alpha = 0.6f),
        label = "caption_stage_border",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0A0D12),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (activeCue != null) {
                val cueLength = activeCue.text.replace("\n", "").length
                val captionStyle = when {
                    cueLength <= 48 -> MaterialTheme.typography.titleMedium.copy(
                        fontSize = 19.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    cueLength <= 90 -> MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    else -> MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = activeCue.text,
                        style = captionStyle,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "#${activeCue.index}  •  ${SrtEngine.formatTimestamp(activeCue.startMs)} → ${SrtEngine.formatTimestamp(activeCue.endMs)}",
                        style = TimecodeTextStyle.copy(fontSize = 11.sp),
                        color = WaveformTeal,
                    )
                }
            } else {
                val hint = when {
                    !hasAudio && !hasCues -> "অডিও ও SRT আনুন, অথবা AI দিয়ে বাংলা SRT তৈরি করুন"
                    hasAudio && !hasCues -> "এখনই 'AI বাংলা SRT' বাটনে চাপুন বা SRT ফাইল আনুন"
                    else -> "এই মুহূর্তে কোনো সাবটাইটেল সক্রিয় নেই"
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun AudioTransportBar(
    isPlaying: Boolean,
    enabled: Boolean,
    speed: Float,
    onTogglePlay: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onCycleSpeed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onCycleSpeed,
            enabled = enabled,
            shape = RoundedCornerShape(12.dp),
            color = StudioSurfaceElevated,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("speed_button"),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${String.format("%.2g", speed)}x",
                    style = TimecodeTextStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (enabled) WaveformTeal else StudioBorder,
                )
            }
        }

        IconButton(
            onClick = onRewind,
            enabled = enabled,
            modifier = Modifier.testTag("rewind_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Replay5,
                contentDescription = "৫ সেকেন্ড পিছনে",
                tint = if (enabled) MaterialTheme.colorScheme.onBackground else StudioBorder,
                modifier = Modifier.size(28.dp),
            )
        }

        Surface(
            onClick = onTogglePlay,
            enabled = enabled,
            shape = CircleShape,
            color = if (enabled) SignalAmber else StudioSurfaceHigh,
            shadowElevation = if (enabled) 6.dp else 0.dp,
            modifier = Modifier
                .size(58.dp)
                .testTag("play_pause_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "পজ করুন" else "প্লে করুন",
                    tint = if (enabled) Color(0xFF1A1102) else StudioBorder,
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        IconButton(
            onClick = onForward,
            enabled = enabled,
            modifier = Modifier.testTag("forward_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Forward5,
                contentDescription = "৫ সেকেন্ড সামনে",
                tint = if (enabled) MaterialTheme.colorScheme.onBackground else StudioBorder,
                modifier = Modifier.size(28.dp),
            )
        }

        Spacer(modifier = Modifier.width(48.dp))
    }
}

@Composable
fun SyncHealthBadge(
    report: SyncReport,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isHealthy = report.issues.isEmpty()
    val hasErrors = report.healthScore < 75
    val bgColor = when {
        isHealthy -> EmeraldSyncDim
        hasErrors -> CoralPulseDim
        else -> SignalAmberDim
    }
    val fgColor = when {
        isHealthy -> EmeraldSync
        hasErrors -> CoralPulse
        else -> SignalAmber
    }
    val icon = when {
        isHealthy -> Icons.Rounded.CheckCircle
        hasErrors -> Icons.Rounded.ErrorOutline
        else -> Icons.Rounded.WarningAmber
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("sync_health_badge"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "সিঙ্ক স্বাস্থ্য",
                tint = fgColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = if (isHealthy) "সিঙ্ক ${report.healthScore}%" else "${report.issues.size}টি সতর্কতা (${report.healthScore}%)",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                color = fgColor,
            )
        }
    }
}

@Composable
fun AiStatusBanner(
    state: AiTaskState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = state !is AiTaskState.Idle,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        val (bg, accent, text, showSpinner) = when (state) {
            is AiTaskState.Loading -> StatusVisual(WaveformTealDim, WaveformTeal, state.messageBn, true)
            is AiTaskState.Streaming -> StatusVisual(WaveformTealDim, WaveformTeal, state.statusBn, true)
            is AiTaskState.Success -> StatusVisual(EmeraldSyncDim, EmeraldSync, state.messageBn, false)
            is AiTaskState.Error -> StatusVisual(CoralPulseDim, CoralPulse, state.messageBn, false)
            AiTaskState.Idle -> StatusVisual(StudioSurface, SignalAmber, "", false)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = bg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showSpinner) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = accent,
                        strokeWidth = 2.5.dp,
                    )
                } else {
                    Icon(
                        imageVector = if (state is AiTaskState.Error) Icons.Rounded.ErrorOutline else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = if (showSpinner) "বাতিল করুন" else "বন্ধ করুন",
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private data class StatusVisual(
    val bg: Color,
    val accent: Color,
    val text: String,
    val showSpinner: Boolean,
)

@Composable
fun MiniWaveformBar(
    peaks: List<Float>,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(34.dp)) {
        val display = if (peaks.isNotEmpty()) peaks else List(48) { 0.2f }
        val step = size.width / display.size.toFloat()
        val barW = (step * 0.6f).coerceAtLeast(2f)
        val midY = size.height / 2f
        display.forEachIndexed { idx, amp ->
            val bh = (amp * size.height * 0.9f).coerceAtLeast(4f)
            val x = idx * step + (step - barW) / 2f
            val ratio = idx.toFloat() / display.size.toFloat()
            drawRoundRect(
                color = if (ratio <= progress) SignalAmber else StudioBorder,
                topLeft = Offset(x, midY - bh / 2f),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }
    }
}
