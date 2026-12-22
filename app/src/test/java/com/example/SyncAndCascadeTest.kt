package com.example

import com.example.data.ai.AiProvider
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAndCascadeTest {

    @Test
    fun updateCueWithCascade_matchesUserExample_5sTo7s_pushesNextTo8s() {
        val cues = listOf(
            SrtCue(id = 1L, index = 1, startMs = 2_000L, endMs = 5_000L, text = "প্রথম লাইন"),
            SrtCue(id = 2L, index = 2, startMs = 5_000L, endMs = 9_000L, text = "দ্বিতীয় লাইন"),
            SrtCue(id = 3L, index = 3, startMs = 9_000L, endMs = 12_000L, text = "তৃতীয় লাইন"),
        )

        val edited = cues[0].copy(startMs = 5_000L, endMs = 7_000L)
        val result = SrtEngine.updateCueWithCascade(
            cues = cues,
            updatedCue = edited,
            cascadeFollowing = true,
            minGapMs = 1_000L,
        )

        assertEquals(3, result.size)
        assertEquals(5_000L, result[0].startMs)
        assertEquals(7_000L, result[0].endMs)

        // Second cue starts at 8s (after 7s + 1s gap) and keeps its 4s duration (8s -> 12s)
        assertEquals(8_000L, result[1].startMs)
        assertEquals(12_000L, result[1].endMs)

        // Third cue cascades automatically after second cue with 1s gap (13s -> 16s)
        assertEquals(13_000L, result[2].startMs)
        assertEquals(16_000L, result[2].endMs)
    }

    @Test
    fun updateCueWithCascade_zeroGap_packsTightlyWithoutOverlap() {
        val cues = listOf(
            SrtCue(id = 1L, index = 1, startMs = 0L, endMs = 5_000L, text = "এক"),
            SrtCue(id = 2L, index = 2, startMs = 5_000L, endMs = 8_000L, text = "দুই"),
        )

        val result = SrtEngine.updateCueWithCascade(
            cues = cues,
            updatedCue = cues[0].copy(endMs = 7_000L),
            cascadeFollowing = true,
            minGapMs = 0L,
        )

        assertEquals(7_000L, result[1].startMs)
        assertEquals(10_000L, result[1].endMs)
    }

    @Test
    fun updateCueWithCascade_disabled_onlyEditsTargetCue() {
        val cues = listOf(
            SrtCue(id = 1L, index = 1, startMs = 0L, endMs = 5_000L, text = "এক"),
            SrtCue(id = 2L, index = 2, startMs = 5_000L, endMs = 9_000L, text = "দুই"),
        )

        val result = SrtEngine.updateCueWithCascade(
            cues = cues,
            updatedCue = cues[0].copy(endMs = 7_000L),
            cascadeFollowing = false,
            minGapMs = 1_000L,
        )

        assertEquals(5_000L, result.first { it.id == 2L }.startMs)
        assertEquals(9_000L, result.first { it.id == 2L }.endMs)
    }

    @Test
    fun adjustCuesForAudioTrim_keepSelection_clipsAndShiftsToZero() {
        val cues = listOf(
            SrtCue(id = 1L, index = 1, startMs = 0L, endMs = 2_000L, text = "বাদ"),
            SrtCue(id = 2L, index = 2, startMs = 4_000L, endMs = 7_000L, text = "থাকবে"),
            SrtCue(id = 3L, index = 3, startMs = 9_000L, endMs = 12_000L, text = "শেষের অংশ"),
            SrtCue(id = 4L, index = 4, startMs = 15_000L, endMs = 18_000L, text = "বাইরে"),
        )

        val trimmed = SrtEngine.adjustCuesForAudioTrim(
            cues = cues,
            startMs = 3_000L,
            endMs = 10_000L,
            mode = SrtEngine.AudioTrimMode.KEEP_SELECTION,
        )

        assertEquals(2, trimmed.size)
        assertEquals(1_000L, trimmed[0].startMs)
        assertEquals(4_000L, trimmed[0].endMs)
        assertEquals(6_000L, trimmed[1].startMs)
        assertEquals(7_000L, trimmed[1].endMs)
    }

    @Test
    fun adjustCuesForAudioTrim_cutSelection_removesMiddleAndPullsLaterEarlier() {
        val cues = listOf(
            SrtCue(id = 1L, index = 1, startMs = 0L, endMs = 3_000L, text = "শুরু"),
            SrtCue(id = 2L, index = 2, startMs = 4_000L, endMs = 7_000L, text = "কাটা অংশ"),
            SrtCue(id = 3L, index = 3, startMs = 9_000L, endMs = 12_000L, text = "শেষ"),
        )

        val trimmed = SrtEngine.adjustCuesForAudioTrim(
            cues = cues,
            startMs = 3_000L,
            endMs = 8_000L,
            mode = SrtEngine.AudioTrimMode.CUT_SELECTION,
        )

        assertEquals(2, trimmed.size)
        assertEquals(0L, trimmed[0].startMs)
        assertEquals(3_000L, trimmed[0].endMs)
        // 5s removed (3s..8s), so 9s..12s shifts to 4s..7s
        assertEquals(4_000L, trimmed[1].startMs)
        assertEquals(7_000L, trimmed[1].endMs)
    }

    @Test
    fun migrateLegacyModelId_updatesRetiredIdsToActiveModels() {
        assertEquals(
            "gemini-3.5-flash-lite",
            AiProvider.migrateLegacyModelId(AiProvider.GEMINI, "gemini-2.5-flash"),
        )
        assertEquals(
            "gemini-3.5-flash-lite",
            AiProvider.migrateLegacyModelId(AiProvider.GEMINI, "gemini-2.0-flash"),
        )
        assertEquals(
            "openai/gpt-oss-120b",
            AiProvider.migrateLegacyModelId(AiProvider.GROQ, "llama-3.3-70b-versatile"),
        )
        assertEquals(
            "openrouter/free",
            AiProvider.migrateLegacyModelId(AiProvider.OPENROUTER, "qwen/qwen3-coder:free"),
        )
        assertEquals(
            "openrouter/free",
            AiProvider.migrateLegacyModelId(AiProvider.OPENROUTER, "meta-llama/llama-3.3-70b-instruct:free"),
        )
        // Valid current models remain untouched
        assertEquals(
            "gemini-3.5-flash",
            AiProvider.migrateLegacyModelId(AiProvider.GEMINI, "gemini-3.5-flash"),
        )
        assertTrue(AiProvider.GEMINI.models.none { it.id.contains("2.5") })
        assertTrue(AiProvider.GROQ.models.none { it.id.contains("llama-3.3-70b") })
    }

    @Test
    fun splitToNaturalShortCues_breaksScreenshot22sBengaliParagraphIntoShortReelsLines() {
        val longCue = SrtCue(
            id = 3L,
            index = 3,
            startMs = 18_544L,
            endMs = 40_306L,
            text = "দুজনের ঘামে ব্যবসা দাঁড়ালেও, হঠাৎ কাঁচামালের দাম বেড়ে যাওয়ায় এক বড় সাপ্লায়ার শর্ত দিল: “পরের চালান নিতে হলে আগের বকেয়া ছয় লাখ টাকা আজই ক্যাশ দিতে হবে, নইলে রেট বাড়বে।” ব্যাংকে গিয়ে দেখা গেল ফিক্সড ডিপোজিট ভাঙতে গেলে পেনাল্টি পড়বে, আর হাতে আছে মাত্র চার লাখ।",
        )

        val split = SrtEngine.splitToNaturalShortCues(
            cues = listOf(longCue),
            maxWords = 6,
            maxChars = 42,
            maxDurationMs = 4_500L,
            wrapAtChars = 24,
        )

        assertTrue("Expected many short cues, got ${split.size}", split.size >= 6)
        assertEquals(18_544L, split.first().startMs)
        assertEquals(40_306L, split.last().endMs)
        for (i in 0 until split.size) {
            val lines = split[i].text.split('\n')
            assertTrue("Cue #${i + 1} has more than 2 lines: ${split[i].text}", lines.size <= 2)
            assertTrue("Cue #${i + 1} duration too long: ${split[i].endMs - split[i].startMs}ms", (split[i].endMs - split[i].startMs) <= 5_500L)
            if (i < split.lastIndex) {
                assertTrue("Cues must be strictly non-overlapping", split[i].endMs <= split[i + 1].startMs)
            }
        }
    }
}
