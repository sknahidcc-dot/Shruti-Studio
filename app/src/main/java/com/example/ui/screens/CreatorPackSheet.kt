package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CreatorContentPack
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.WaveformTeal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorPackSheet(
    pack: CreatorContentPack,
    onCopyText: (label: String, text: String) -> Unit,
    onSharePack: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = StudioSurfaceElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = SignalAmber)
                Text(
                    text = "AI কন্টেন্ট ও SEO প্যাক",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onCopyText("সম্পূর্ণ প্যাক", pack.toFormattedText()) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SignalAmber, contentColor = OnAmber),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("সব কপি করুন", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onSharePack,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, WaveformTeal.copy(alpha = 0.7f)),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp), tint = WaveformTeal)
                    Spacer(Modifier.width(6.dp))
                    Text("শেয়ার", color = WaveformTeal)
                }
            }

            if (pack.hooks.isNotEmpty()) {
                PackSection(
                    title = "ভিডিও হুক (প্রথম ৩ সেকেন্ড)",
                    body = pack.hooks.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"),
                    onCopy = onCopyText,
                )
            }
            if (pack.titles.isNotEmpty()) {
                PackSection(
                    title = "আকর্ষণীয় টাইটেল",
                    body = pack.titles.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"),
                    onCopy = onCopyText,
                )
            }
            if (pack.description.isNotBlank()) {
                PackSection(
                    title = "SEO ডেসক্রিপশন",
                    body = pack.description,
                    onCopy = onCopyText,
                )
            }
            if (pack.chapters.isNotEmpty()) {
                PackSection(
                    title = "YouTube Chapters",
                    body = pack.chapters.joinToString("\n"),
                    onCopy = onCopyText,
                )
            }
            if (pack.thumbnailIdeas.isNotEmpty()) {
                PackSection(
                    title = "থাম্বনেইল আইডিয়া",
                    body = pack.thumbnailIdeas.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"),
                    onCopy = onCopyText,
                )
            }
            if (pack.hashtags.isNotEmpty()) {
                PackSection(
                    title = "হ্যাশট্যাগ",
                    body = pack.hashtags.joinToString(" ") { if (it.startsWith("#")) it else "#$it" },
                    onCopy = onCopyText,
                )
            }
        }
    }
}

@Composable
private fun PackSection(
    title: String,
    body: String,
    onCopy: (label: String, text: String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioBorder),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = WaveformTeal,
                )
                IconButton(onClick = { onCopy(title, body) }) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "$title কপি করুন",
                        tint = SignalAmber,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
