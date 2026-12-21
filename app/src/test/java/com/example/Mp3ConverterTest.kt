package com.example

import com.example.data.audio.Mp3Converter
import com.example.data.audio.PcmVoiceSegment
import com.example.data.audio.StoryScriptSegmenter
import com.example.data.audio.WavEncoder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class Mp3ConverterTest {

    @Test
    fun splitIntoChunks_respectsBengaliSentenceBoundaries() {
        val script = buildString {
            append("অন্ধকার রাত নেমে এসেছে। জানালার বাইরে টুপটাপ বৃষ্টি পড়ছে। ")
            append("ঘরের ভেতরে একা বসে আছে রফিক। হঠাৎ দরজায় কেউ কড়া নাড়ল! ")
            append("কে হতে পারে এত রাতে?\n")
            append("সে ধীরে ধীরে উঠে দরজার দিকে এগিয়ে গেল। ")
            repeat(8) {
                append("বাইরে বাতাসের শব্দ আরও তীব্র হয়ে উঠছে আর তার বুকের ধুকপুকানি বাড়ছে। ")
            }
        }

        val chunks = StoryScriptSegmenter.splitIntoChunks(script, maxCharsPerChunk = 220)
        assertTrue("Expected multiple chunks for long script", chunks.size >= 3)
        chunks.forEach { chunk ->
            assertTrue("Chunk should not be blank", chunk.isNotBlank())
            assertTrue("Chunk exceeded max size: ${chunk.length}", chunk.length <= 220)
        }
    }

    @Test
    fun mergeSegmentsWithExactSrt_computesExactNonOverlappingTimestamps() {
        val sampleRate = 24_000
        // 1.0 second = 24000 samples = 48000 bytes
        val seg1Pcm = ByteArray(sampleRate * 2)
        // 1.5 seconds = 36000 samples = 72000 bytes
        val seg2Pcm = ByteArray(sampleRate * 3)

        val result = Mp3Converter.mergeSegmentsWithExactSrt(
            segments = listOf(
                PcmVoiceSegment(text = "প্রথম বাক্য।", pcmBytes = seg1Pcm, sampleRate = sampleRate),
                PcmVoiceSegment(text = "দ্বিতীয় বাক্য। তৃতীয় বাক্য!", pcmBytes = seg2Pcm, sampleRate = sampleRate),
            ),
            pauseBetweenMs = 300L,
        )

        assertEquals(2800L, result.totalDurationMs)
        assertEquals(3, result.syncedCues.size)
        assertEquals(0L, result.syncedCues[0].startMs)
        assertEquals(1000L, result.syncedCues[0].endMs)
        assertEquals(1300L, result.syncedCues[1].startMs)
        assertEquals(2800L, result.syncedCues.last().endMs)
        for (i in 0 until result.syncedCues.size - 1) {
            assertTrue(result.syncedCues[i].endMs <= result.syncedCues[i + 1].startMs)
        }
        assertTrue("Combined WAV should have RIFF header", String(result.combinedWavBytes, 0, 4) == "RIFF")
    }

    @Test
    fun encodeWavToMp3_producesValidPlayableMp3From24kHzMonoWav() = runBlocking {
        val sampleRate = 24_000
        val numSamples = sampleRate // 1 second tone
        val pcm = ByteArray(numSamples * 2)
        for (i in 0 until numSamples) {
            val sample = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).toInt().toShort()
            pcm[i * 2] = (sample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
        }
        val wavBytes = WavEncoder.wrapPcm16MonoToWav(pcm, sampleRate)
        val wavFile = File.createTempFile("shruti_test_", ".wav")
        val mp3File = File.createTempFile("shruti_test_", ".mp3")
        try {
            wavFile.writeBytes(wavBytes)
            val ok = Mp3Converter.encodeWavToMp3(wavFile, mp3File, bitrateKbps = 128)
            assertTrue("Expected encodeWavToMp3 to return true", ok)
            assertTrue("Expected MP3 size > 1KB, was ${mp3File.length()}", mp3File.length() > 1024L)
            val header = mp3File.readBytes()
            val isId3 = header.size >= 3 &&
                header[0] == 'I'.code.toByte() &&
                header[1] == 'D'.code.toByte() &&
                header[2] == '3'.code.toByte()
            val isMpegSync = header.size >= 2 &&
                (header[0].toInt() and 0xFF) == 0xFF &&
                (header[1].toInt() and 0xE0) == 0xE0
            assertTrue("Expected valid ID3 or MPEG sync header", isId3 || isMpegSync)
        } finally {
            wavFile.delete()
            mp3File.delete()
        }
    }
}
