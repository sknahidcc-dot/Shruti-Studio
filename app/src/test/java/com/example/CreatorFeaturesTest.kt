package com.example

import com.example.domain.audio.AudioDramaParser
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CreatorFeaturesTest {

    @Test
    fun audioDramaParser_detectsBengaliSpeakersAndInheritsPrevious() {
        val script = """
            বর্ণনাকারী: রাত তখন গভীর।
            রফিক: কে ওখানে?
            এত রাতে কে দরজায় নক করছে?
            নাজমাঃ আমি, দরজা খোলো!
        """.trimIndent()

        val lines = AudioDramaParser.parseScript(script)
        assertEquals(4, lines.size)
        assertEquals("বর্ণনাকারী", lines[0].speaker)
        assertEquals("রফিক", lines[1].speaker)
        assertEquals("রফিক", lines[2].speaker)
        assertEquals("নাজমা", lines[3].speaker)

        val speakers = AudioDramaParser.detectSpeakers(script)
        assertEquals(listOf("বর্ণনাকারী", "রফিক", "নাজমা"), speakers)
    }

    @Test
    fun subtitleFormats_andReelsYouTubeReflow_workAccurately() {
        val cues = listOf(
            SrtCue(1L, 1, 0L, 4000L, "আজ আমরা একটি অসাধারণ রহস্যময় গল্প শুনব"),
            SrtCue(2L, 2, 4000L, 8000L, "বৃষ্টিভেজা রাতে হঠাৎ দরজায় কেউ কড়া নাড়ল"),
        )

        val vtt = SrtEngine.formatVtt(cues)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:00.000 --> 00:00:04.000"))

        val lrc = SrtEngine.formatLrc(cues)
        assertTrue(lrc.contains("[00:00.00] আজ আমরা"))
        assertTrue(lrc.contains("[00:04.00] বৃষ্টিভেজা রাতে"))

        val txt = SrtEngine.formatPlainText(cues)
        assertEquals(2, txt.lines().size)

        val reels = SrtEngine.convertToShortFormReels(cues, maxWordsPerCue = 3)
        assertTrue("Reels format should split into shorter chunks", reels.size >= 4)
        assertEquals(0L, reels.first().startMs)
        assertEquals(8000L, reels.last().endMs)

        val yt = SrtEngine.convertToYouTubeFormat(cues, maxCharsPerLine = 20)
        assertTrue("Long YouTube cue should wrap to 2 lines", yt.first().text.contains("\n"))

        val chapters = SrtEngine.generateBasicChapters(cues, targetCount = 2)
        assertEquals(2, chapters.size)
        assertTrue(chapters.first().startsWith("00:00"))
    }
}
