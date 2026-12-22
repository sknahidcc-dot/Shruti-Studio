package com.example.domain.srt

import com.example.domain.model.IssueSeverity
import com.example.domain.model.SrtCue
import com.example.domain.model.SyncIssue
import com.example.domain.model.SyncReport
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

object SrtEngine {

    private val TIME_LINE_REGEX = Regex(
        """(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[,.]\d{1,3})"""
    )

    private var nextIdSeed = 1L

    fun nextId(): Long = synchronized(this) {
        System.nanoTime() xor (nextIdSeed++)
    }

    /**
     * Parses raw SRT file content safely, stripping UTF-8 BOM and handling CRLF/LF line endings.
     */
    fun parse(rawContent: String): List<SrtCue> {
        val cleaned = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()

        if (cleaned.isEmpty()) return emptyList()

        val blocks = cleaned.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SrtCue>()
        var fallbackIndex = 1

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue

            val timeLineIdx = lines.indexOfFirst { TIME_LINE_REGEX.containsMatchIn(it) }
            if (timeLineIdx == -1) continue

            val match = TIME_LINE_REGEX.find(lines[timeLineIdx]) ?: continue
            val startMs = parseTimestampMs(match.groupValues[1]) ?: continue
            val endMs = parseTimestampMs(match.groupValues[2]) ?: continue

            val indexValue = if (timeLineIdx > 0) {
                lines[timeLineIdx - 1].trim().toIntOrNull() ?: fallbackIndex
            } else {
                fallbackIndex
            }

            val textLines = lines.drop(timeLineIdx + 1)
            val text = textLines.joinToString("\n").trim()

            cues.add(
                SrtCue(
                    id = nextId(),
                    index = indexValue,
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                )
            )
            fallbackIndex++
        }

        return renumber(cues.sortedBy { it.startMs })
    }

    fun format(cues: List<SrtCue>): String {
        val normalized = renumber(cues.sortedBy { it.startMs })
        return buildString {
            normalized.forEachIndexed { idx, cue ->
                append(idx + 1)
                append('\n')
                append(formatTimestamp(cue.startMs))
                append(" --> ")
                append(formatTimestamp(cue.endMs))
                append('\n')
                append(cue.text.trim())
                append('\n')
                if (idx < normalized.lastIndex) {
                    append('\n')
                }
            }
        }
    }

    fun renumber(cues: List<SrtCue>): List<SrtCue> =
        cues.mapIndexed { idx, cue -> cue.copy(index = idx + 1) }

    fun shiftAll(cues: List<SrtCue>, offsetMs: Long): List<SrtCue> =
        renumber(
            cues.map { cue ->
                val newStart = (cue.startMs + offsetMs).coerceAtLeast(0L)
                val duration = max(200L, cue.endMs - cue.startMs)
                val newEnd = (cue.endMs + offsetMs).coerceAtLeast(newStart + min(200L, duration))
                cue.copy(startMs = newStart, endMs = newEnd)
            }
        )

    /**
     * Updates a single cue and optionally auto-cascades all following cues so timestamps
     * remain cleanly ordered with at least [minGapMs] gap between consecutive lines.
     * Example: if cue #1 ends at 7s (was 5s) and cue #2 was 5s–9s with minGapMs=1000L,
     * cue #2 automatically shifts to 8s–12s and every following cue shifts to match.
     */
    fun updateCueWithCascade(
        cues: List<SrtCue>,
        updatedCue: SrtCue,
        cascadeFollowing: Boolean,
        minGapMs: Long = 1000L,
    ): List<SrtCue> {
        val sorted = cues.sortedBy { it.startMs }
        val idx = sorted.indexOfFirst { it.id == updatedCue.id }
        if (idx == -1) return renumber((sorted + updatedCue).sortedBy { it.startMs })

        val safeGap = minGapMs.coerceAtLeast(0L)
        val clampedUpdated = updatedCue.copy(
            startMs = updatedCue.startMs.coerceAtLeast(0L),
            endMs = max(updatedCue.startMs.coerceAtLeast(0L) + 200L, updatedCue.endMs),
        )

        if (!cascadeFollowing) {
            return renumber(
                sorted.map { if (it.id == updatedCue.id) clampedUpdated else it }
                    .sortedBy { it.startMs }
            )
        }

        val result = sorted.toMutableList()
        val originalEndMs = sorted[idx].endMs
        result[idx] = clampedUpdated

        var runningDeltaMs = clampedUpdated.endMs - originalEndMs
        for (j in (idx + 1) until result.size) {
            val orig = sorted[j]
            val dur = max(200L, orig.endMs - orig.startMs)
            val prevEnd = result[j - 1].endMs
            val minAllowedStart = prevEnd + safeGap

            val desiredStart = (orig.startMs + runningDeltaMs).coerceAtLeast(0L)
            val newStart = if (runningDeltaMs >= 0L) {
                max(desiredStart, minAllowedStart)
            } else {
                // When shrinking an earlier line, pull later lines earlier but never overlap
                max(desiredStart, minAllowedStart)
            }
            val newEnd = newStart + dur
            result[j] = orig.copy(startMs = newStart, endMs = newEnd)
            runningDeltaMs = newEnd - orig.endMs
        }

        return renumber(result)
    }

    enum class AudioTrimMode {
        KEEP_SELECTION,
        CUT_SELECTION,
    }

    /**
     * Adjusts SRT subtitle timestamps after trimming/cropping the audio file so subtitles stay synced.
     */
    fun adjustCuesForAudioTrim(
        cues: List<SrtCue>,
        startMs: Long,
        endMs: Long,
        mode: AudioTrimMode,
    ): List<SrtCue> {
        if (cues.isEmpty() || endMs <= startMs) return cues
        val cutSpan = endMs - startMs
        val out = mutableListOf<SrtCue>()
        for (cue in cues.sortedBy { it.startMs }) {
            when (mode) {
                AudioTrimMode.KEEP_SELECTION -> {
                    if (cue.endMs <= startMs || cue.startMs >= endMs) continue
                    val clippedStart = max(cue.startMs, startMs) - startMs
                    val clippedEnd = min(cue.endMs, endMs) - startMs
                    if (clippedEnd > clippedStart + 100L) {
                        out.add(cue.copy(startMs = clippedStart, endMs = clippedEnd))
                    }
                }
                AudioTrimMode.CUT_SELECTION -> {
                    when {
                        cue.endMs <= startMs -> out.add(cue)
                        cue.startMs >= endMs -> {
                            out.add(
                                cue.copy(
                                    startMs = (cue.startMs - cutSpan).coerceAtLeast(0L),
                                    endMs = (cue.endMs - cutSpan).coerceAtLeast(200L),
                                )
                            )
                        }
                        cue.startMs < startMs && cue.endMs > endMs -> {
                            val newEnd = (cue.endMs - cutSpan).coerceAtLeast(cue.startMs + 200L)
                            out.add(cue.copy(endMs = newEnd))
                        }
                        cue.startMs < startMs -> {
                            if (startMs - cue.startMs >= 150L) {
                                out.add(cue.copy(endMs = startMs))
                            }
                        }
                        cue.endMs > endMs -> {
                            val newStart = startMs
                            val newEnd = (cue.endMs - cutSpan).coerceAtLeast(newStart + 200L)
                            if (newEnd > newStart + 150L) {
                                out.add(cue.copy(startMs = newStart, endMs = newEnd))
                            }
                        }
                        // Entirely inside cut window -> drop
                    }
                }
            }
        }
        return renumber(out)
    }

    fun splitCue(cue: SrtCue): Pair<SrtCue, SrtCue> {
        val midMs = cue.startMs + cue.durationMs / 2L
        val words = cue.text.trim().split(Regex("""\s+"""))
        val (firstText, secondText) = if (words.size >= 2) {
            val midWord = words.size / 2
            words.take(midWord).joinToString(" ") to words.drop(midWord).joinToString(" ")
        } else {
            cue.text.trim() to cue.text.trim()
        }
        val first = cue.copy(endMs = midMs.coerceAtLeast(cue.startMs + 250L), text = firstText)
        val second = SrtCue(
            id = nextId(),
            index = cue.index + 1,
            startMs = first.endMs,
            endMs = max(cue.endMs, first.endMs + 250L),
            text = secondText,
        )
        return first to second
    }

    fun mergeCues(first: SrtCue, second: SrtCue): SrtCue {
        val mergedText = listOf(first.text.trim(), second.text.trim())
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        return first.copy(
            startMs = min(first.startMs, second.startMs),
            endMs = max(first.endMs, second.endMs),
            text = mergedText,
        )
    }

    fun findActiveCueIndex(cues: List<SrtCue>, positionMs: Long): Int {
        for (i in cues.indices) {
            val cue = cues[i]
            if (positionMs in cue.startMs..cue.endMs) return i
        }
        return -1
    }

    fun parseTimestampMs(raw: String): Long? {
        val normalized = raw.trim().replace('.', ',')
        val parts = normalized.split(':')
        if (parts.size != 3) return null
        val hours = parts[0].toLongOrNull() ?: return null
        val minutes = parts[1].toLongOrNull() ?: return null
        val secMillis = parts[2].split(',')
        if (secMillis.size != 2) return null
        val seconds = secMillis[0].toLongOrNull() ?: return null
        val millisRaw = secMillis[1].padEnd(3, '0').take(3)
        val millis = millisRaw.toLongOrNull() ?: return null
        if (minutes !in 0..59 || seconds !in 0..59 || millis !in 0..999) return null
        return (hours * 3600_000L) + (minutes * 60_000L) + (seconds * 1000L) + millis
    }

    fun formatTimestamp(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3600_000L
        val minutes = (safe % 3600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1000L
        val millis = safe % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    fun formatClockShort(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        val tenths = (safe % 1000L) / 100L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
        } else {
            String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
        }
    }

    fun analyzeSync(cues: List<SrtCue>, audioDurationMs: Long): SyncReport {
        if (cues.isEmpty()) {
            return SyncReport(
                healthScore = 100,
                issues = emptyList(),
                totalCues = 0,
                coveredDurationMs = 0L,
                audioDurationMs = audioDurationMs,
            )
        }

        val sorted = renumber(cues.sortedBy { it.startMs })
        val issues = mutableListOf<SyncIssue>()
        var penalty = 0

        for (i in sorted.indices) {
            val cue = sorted[i]
            if (cue.endMs <= cue.startMs) {
                issues.add(
                    SyncIssue(
                        cueIndex = cue.index,
                        severity = IssueSeverity.ERROR,
                        messageBn = "লাইন #${cue.index}: শেষ সময় শুরুর সময়ের চেয়ে আগে বা সমান",
                    )
                )
                penalty += 18
            } else if (cue.durationMs < 400L) {
                issues.add(
                    SyncIssue(
                        cueIndex = cue.index,
                        severity = IssueSeverity.WARNING,
                        messageBn = "লাইন #${cue.index}: খুব অল্প সময় (${cue.durationMs}ms) স্ক্রিনে থাকবে",
                    )
                )
                penalty += 6
            }

            if (cue.text.isBlank()) {
                issues.add(
                    SyncIssue(
                        cueIndex = cue.index,
                        severity = IssueSeverity.WARNING,
                        messageBn = "লাইন #${cue.index}: সাবটাইটেল টেক্সট খালি",
                    )
                )
                penalty += 8
            } else if (cue.durationMs > 0L) {
                val cps = cue.text.replace("\n", "").length / (cue.durationMs / 1000.0)
                if (cps > 26.0) {
                    issues.add(
                        SyncIssue(
                            cueIndex = cue.index,
                            severity = IssueSeverity.WARNING,
                            messageBn = "লাইন #${cue.index}: পড়ার গতি খুব বেশি (${String.format(Locale.US, "%.1f", cps)} অক্ষর/সে.)",
                        )
                    )
                    penalty += 5
                }
            }

            if (i < sorted.lastIndex) {
                val next = sorted[i + 1]
                if (cue.endMs > next.startMs + 20L) {
                    val overlap = cue.endMs - next.startMs
                    issues.add(
                        SyncIssue(
                            cueIndex = cue.index,
                            severity = IssueSeverity.ERROR,
                            messageBn = "লাইন #${cue.index} ও #${next.index}: ${overlap}ms ওভারল্যাপ করছে",
                        )
                    )
                    penalty += 12
                }
            }

            if (audioDurationMs > 0L && cue.endMs > audioDurationMs + 500L) {
                val overMs = cue.endMs - audioDurationMs
                issues.add(
                    SyncIssue(
                        cueIndex = cue.index,
                        severity = IssueSeverity.ERROR,
                        messageBn = "লাইন #${cue.index}: অডিওর দৈর্ঘ্যের চেয়ে ${overMs}ms বাইরে চলে গেছে",
                    )
                )
                penalty += 14
            }
        }

        val covered = sorted.last().endMs
        val score = (100 - penalty).coerceIn(0, 100)
        return SyncReport(
            healthScore = score,
            issues = issues,
            totalCues = sorted.size,
            coveredDurationMs = covered,
            audioDurationMs = audioDurationMs,
        )
    }

    fun toJson(cues: List<SrtCue>): String {
        val arr = JSONArray()
        cues.forEach { cue ->
            arr.put(
                JSONObject().apply {
                    put("id", cue.id)
                    put("index", cue.index)
                    put("startMs", cue.startMs)
                    put("endMs", cue.endMs)
                    put("text", cue.text)
                }
            )
        }
        return arr.toString()
    }

    fun fromJson(json: String): List<SrtCue> {
        if (json.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                SrtCue(
                    id = obj.optLong("id", nextId()),
                    index = obj.optInt("index", i + 1),
                    startMs = obj.optLong("startMs", 0L),
                    endMs = obj.optLong("endMs", 2000L),
                    text = obj.optString("text", ""),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Generates a clean initial timed SRT draft from a storytelling script using word count proportions.
     */
    fun createTimedDraftFromScript(script: String, totalDurationMs: Long): List<SrtCue> {
        val cleaned = script.trim()
        if (cleaned.isEmpty() || totalDurationMs <= 0L) return emptyList()

        val rawSegments = cleaned
            .split(Regex("""(?<=[।!?.])\s+|\n+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (rawSegments.isEmpty()) return emptyList()
        val totalChars = rawSegments.sumOf { max(1, it.length) }.toDouble()
        var cursorMs = 0L

        return rawSegments.mapIndexed { idx, segment ->
            val share = (max(1, segment.length) / totalChars) * totalDurationMs
            val startMs = cursorMs
            val endMs = if (idx == rawSegments.lastIndex) {
                totalDurationMs
            } else {
                (cursorMs + share.toLong()).coerceIn(startMs + 400L, totalDurationMs)
            }
            cursorMs = endMs
            SrtCue(
                id = nextId(),
                index = idx + 1,
                startMs = startMs,
                endMs = endMs,
                text = segment,
            )
        }
    }

    /**
     * Formats cues into WebVTT (.vtt) for YouTube, HTML5 video players, and web editors.
     */
    fun formatVtt(cues: List<SrtCue>): String {
        val normalized = renumber(cues.sortedBy { it.startMs })
        return buildString {
            appendLine("WEBVTT")
            appendLine()
            normalized.forEachIndexed { idx, cue ->
                append(formatTimestamp(cue.startMs).replace(',', '.'))
                append(" --> ")
                append(formatTimestamp(cue.endMs).replace(',', '.'))
                append('\n')
                append(cue.text.trim())
                append('\n')
                if (idx < normalized.lastIndex) append('\n')
            }
        }
    }

    /**
     * Formats cues into synced lyric format (.lrc) for music/poetry/Reels players.
     */
    fun formatLrc(cues: List<SrtCue>): String {
        val normalized = cues.sortedBy { it.startMs }
        return normalized.joinToString("\n") { cue ->
            val safe = cue.startMs.coerceAtLeast(0L)
            val minutes = safe / 60_000L
            val seconds = (safe % 60_000L) / 1000L
            val centis = (safe % 1000L) / 10L
            val stamp = String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
            "$stamp ${cue.text.replace('\n', ' ').trim()}"
        }
    }

    /**
     * Formats cues into a clean readable script/transcript (.txt).
     */
    fun formatPlainText(cues: List<SrtCue>): String {
        return cues.sortedBy { it.startMs }
            .map { it.text.replace('\n', ' ').trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    /**
     * Converts subtitles into fast-paced short-form Reels/Shorts/TikTok captions (2-4 words per cue)
     * preserving exact proportional timing across each original cue.
     */
    fun convertToShortFormReels(cues: List<SrtCue>, maxWordsPerCue: Int = 3): List<SrtCue> {
        val out = mutableListOf<SrtCue>()
        val safeMax = maxWordsPerCue.coerceIn(2, 5)
        for (cue in cues.sortedBy { it.startMs }) {
            val words = cue.text.replace('\n', ' ').trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
            if (words.size <= safeMax) {
                out.add(cue)
                continue
            }
            val groups = words.chunked(safeMax).map { it.joinToString(" ") }
            val totalChars = groups.sumOf { max(1, it.length) }.toDouble()
            val spanMs = (cue.endMs - cue.startMs).coerceAtLeast(groups.size * 250L)
            var cursor = cue.startMs
            groups.forEachIndexed { idx, groupText ->
                val share = (max(1, groupText.length) / totalChars) * spanMs
                val end = if (idx == groups.lastIndex) {
                    cue.endMs.coerceAtLeast(cursor + 200L)
                } else {
                    (cursor + share.toLong()).coerceIn(cursor + 200L, cue.endMs.coerceAtLeast(cursor + 200L))
                }
                out.add(
                    SrtCue(
                        id = nextId(),
                        index = out.size + 1,
                        startMs = cursor,
                        endMs = end,
                        text = groupText,
                    )
                )
                cursor = end
            }
        }
        return renumber(out)
    }

    /**
     * Converts subtitles into comfortable YouTube horizontal reading (up to 2 balanced lines per cue).
     */
    fun convertToYouTubeFormat(cues: List<SrtCue>, maxCharsPerLine: Int = 40): List<SrtCue> {
        return renumber(
            cues.sortedBy { it.startMs }.map { cue ->
                val flat = cue.text.replace('\n', ' ').trim()
                if (flat.length <= maxCharsPerLine) {
                    cue.copy(text = flat)
                } else {
                    val words = flat.split(Regex("""\s+"""))
                    val mid = words.size / 2
                    val line1 = words.take(mid).joinToString(" ")
                    val line2 = words.drop(mid).joinToString(" ")
                    cue.copy(text = "$line1\n$line2")
                }
            }
        )
    }

    /**
     * Smartly splits long Bengali/English narration text into crisp, Reels/Shorts-friendly
     * 1–2 line subtitle phrases at natural sentence, clause, and balanced word boundaries.
     * Avoids lonely 1-word orphans and huge multi-sentence walls of text.
     */
    fun splitTextIntoShortCaptions(
        text: String,
        maxWords: Int = 6,
        maxChars: Int = 42,
        wrapAtChars: Int = 24,
    ): List<String> {
        val cleaned = text
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        // 1. Split by sentence endings and explicit newlines
        val sentences = cleaned
            .split(Regex("""(?<=[।!?.…])\s+|\n+"""))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val phrases = mutableListOf<String>()
        for (sentence in sentences) {
            if (fitsShortCue(sentence, maxWords, maxChars)) {
                phrases.add(sentence)
                continue
            }
            // 2. Split long sentence by natural clause boundaries (comma, semicolon, colon, dash)
            val clauses = sentence
                .split(Regex("""(?<=[,;:—–])\s+"""))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            for (clause in clauses) {
                if (fitsShortCue(clause, maxWords, maxChars)) {
                    phrases.add(clause)
                } else {
                    // 3. Split remaining long clause into balanced word groups
                    phrases.addAll(splitWordsBalanced(clause, maxWords, maxChars))
                }
            }
        }

        // Optional: merge a tiny orphan fragment (1 word, <= 12 chars) into neighbor if it still fits nicely
        val smoothed = mutableListOf<String>()
        for (phrase in phrases) {
            val words = phrase.split(Regex("""\s+""")).filter { it.isNotEmpty() }
            val canMergePrev = smoothed.isNotEmpty() &&
                words.size == 1 &&
                phrase.length <= 12 &&
                !smoothed.last().endsWith("।") &&
                !smoothed.last().endsWith("?") &&
                !smoothed.last().endsWith("!") &&
                fitsShortCue("${smoothed.last()} $phrase", maxWords + 1, maxChars + 8)
            if (canMergePrev) {
                smoothed[smoothed.lastIndex] = "${smoothed.last()} $phrase"
            } else {
                smoothed.add(phrase)
            }
        }

        return smoothed.map { balanceIntoTwoLines(it, wrapAtChars) }
    }

    /**
     * Converts any list of SRT cues (including huge 15–30s paragraph cues) into natural,
     * Reels/Shorts-friendly 1–2 line cues while preserving exact start/end sync boundaries.
     */
    fun splitToNaturalShortCues(
        cues: List<SrtCue>,
        maxWords: Int = 6,
        maxChars: Int = 42,
        maxDurationMs: Long = 4_500L,
        wrapAtChars: Int = 24,
    ): List<SrtCue> {
        if (cues.isEmpty()) return emptyList()
        val out = mutableListOf<SrtCue>()
        for (cue in cues.sortedBy { it.startMs }) {
            val flat = cue.text.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
            if (flat.isEmpty()) continue
            val wordCount = flat.split(' ').size
            val durationMs = (cue.endMs - cue.startMs).coerceAtLeast(300L)

            val alreadyShort = wordCount <= maxWords && flat.length <= maxChars && durationMs <= maxDurationMs
            if (alreadyShort) {
                out.add(cue.copy(text = balanceIntoTwoLines(flat, wrapAtChars)))
                continue
            }

            // If text is short in words but overly long in duration (> maxDurationMs), cap words slightly tighter
            val effectiveMaxWords = if (durationMs > maxDurationMs && wordCount > 4) {
                minOf(maxWords, 4)
            } else {
                maxWords
            }
            val parts = splitTextIntoShortCaptions(
                text = flat,
                maxWords = effectiveMaxWords,
                maxChars = maxChars,
                wrapAtChars = wrapAtChars,
            ).ifEmpty { listOf(flat) }

            if (parts.size == 1) {
                out.add(cue.copy(text = parts.first()))
                continue
            }

            val totalWeight = parts.sumOf { max(1, it.replace("\n", "").length) }.toDouble()
            val cueEndSafe = cue.endMs.coerceAtLeast(cue.startMs + parts.size * 250L)
            val spanMs = cueEndSafe - cue.startMs
            var cursor = cue.startMs
            parts.forEachIndexed { idx, partText ->
                val weight = max(1, partText.replace("\n", "").length)
                val share = ((weight / totalWeight) * spanMs).toLong()
                val remainingParts = parts.size - 1 - idx
                val maxAllowedEnd = cueEndSafe - (remainingParts * 250L)
                val end = if (idx == parts.lastIndex) {
                    cueEndSafe
                } else {
                    (cursor + share).coerceIn(cursor + 250L, maxAllowedEnd.coerceAtLeast(cursor + 250L))
                }
                out.add(
                    SrtCue(
                        id = nextId(),
                        index = out.size + 1,
                        startMs = cursor,
                        endMs = end,
                        text = partText,
                    )
                )
                cursor = end
            }
        }
        return renumber(out)
    }

    private fun fitsShortCue(text: String, maxWords: Int, maxChars: Int): Boolean {
        val words = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        return words.size <= maxWords && text.length <= maxChars
    }

    private fun splitWordsBalanced(text: String, maxWords: Int, maxChars: Int): List<String> {
        val words = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        if (words.size <= maxWords && text.length <= maxChars) return listOf(words.joinToString(" "))

        val chunks = mutableListOf<String>()
        val buf = mutableListOf<String>()
        var bufLen = 0
        for (word in words) {
            val nextLen = if (buf.isEmpty()) word.length else bufLen + 1 + word.length
            if (buf.isNotEmpty() && (buf.size >= maxWords || nextLen > maxChars)) {
                chunks.add(buf.joinToString(" "))
                buf.clear()
                bufLen = 0
            }
            buf.add(word)
            bufLen = if (buf.size == 1) word.length else bufLen + 1 + word.length
        }
        if (buf.isNotEmpty()) {
            chunks.add(buf.joinToString(" "))
        }

        // Rebalance the last two chunks if the final chunk is a lone 1-word orphan
        if (chunks.size >= 2) {
            val lastWords = chunks.last().split(' ')
            val prevWords = chunks[chunks.size - 2].split(' ')
            if (lastWords.size == 1 && prevWords.size >= 3) {
                val combined = prevWords + lastWords
                val splitAt = (combined.size + 1) / 2
                chunks[chunks.size - 2] = combined.take(splitAt).joinToString(" ")
                chunks[chunks.size - 1] = combined.drop(splitAt).joinToString(" ")
            }
        }
        return chunks
    }

    private fun balanceIntoTwoLines(text: String, wrapAtChars: Int): String {
        val flat = text.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()
        if (flat.length <= wrapAtChars) return flat
        val words = flat.split(' ').filter { it.isNotEmpty() }
        if (words.size < 2) return flat

        var bestIdx = words.size / 2
        var bestDiff = Int.MAX_VALUE
        for (i in 1 until words.size) {
            val l1 = words.take(i).joinToString(" ").length
            val l2 = words.drop(i).joinToString(" ").length
            val diff = kotlin.math.abs(l1 - l2)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = i
            }
        }
        return "${words.take(bestIdx).joinToString(" ")}\n${words.drop(bestIdx).joinToString(" ")}"
    }

    /**
     * Generates clean baseline YouTube chapter timestamps from cue intervals.
     */
    fun generateBasicChapters(cues: List<SrtCue>, targetCount: Int = 5): List<String> {
        if (cues.isEmpty()) return emptyList()
        val sorted = cues.sortedBy { it.startMs }
        val step = (sorted.size / targetCount.coerceAtLeast(1)).coerceAtLeast(1)
        val lines = mutableListOf<String>()
        var idx = 0
        while (idx < sorted.size && lines.size < targetCount) {
            val cue = if (idx == 0) sorted.first() else sorted[idx]
            val secTotal = (if (idx == 0) 0L else cue.startMs) / 1000L
            val mins = secTotal / 60L
            val secs = secTotal % 60L
            val titleSnippet = cue.text.replace('\n', ' ').trim().take(36)
            lines.add(String.format(Locale.US, "%02d:%02d %s", mins, secs, titleSnippet))
            idx += step
        }
        return lines
    }
}
