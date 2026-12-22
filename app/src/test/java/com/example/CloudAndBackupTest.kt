package com.example

import com.example.data.cloud.BackgroundLayerPreset
import com.example.data.cloud.CloudRenderEngine
import com.example.data.cloud.CloudRenderSettings
import com.example.data.cloud.CloudRenderTarget
import com.example.data.cloud.CloudResolutionOption
import com.example.data.cloud.CloudTemplateGenerator
import com.example.data.cloud.RenderFpsOption
import com.example.data.local.CharacterProfile
import com.example.data.local.ProjectBackupManager
import com.example.data.local.StudioBackupPayload
import com.example.data.local.VideoSkillPreset
import com.example.data.video.VideoAspect
import com.example.domain.model.SavedProject
import com.example.domain.model.SrtCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudAndBackupTest {

    @Test
    fun cloudRenderTarget_resolves60FpsAllAspects() {
        val reels = CloudRenderTarget.resolve(VideoAspect.REELS_9_16, CloudResolutionOption.RES_1080P, RenderFpsOption.FPS_60)
        assertEquals(1080, reels.width)
        assertEquals(1920, reels.height)
        assertEquals(60, reels.fps)

        val yt = CloudRenderTarget.resolve(VideoAspect.YOUTUBE_16_9, CloudResolutionOption.RES_1080P, RenderFpsOption.FPS_60)
        assertEquals(1920, yt.width)
        assertEquals(1080, yt.height)
        assertEquals(60, yt.fps)

        val sq = CloudRenderTarget.resolve(VideoAspect.SQUARE_1_1, CloudResolutionOption.RES_720P, RenderFpsOption.FPS_30)
        assertEquals(720, sq.width)
        assertEquals(720, sq.height)
        assertEquals(30, sq.fps)
    }

    @Test
    fun cloudTemplateGenerator_includesBengaliFontAnd60Fps() {
        val yaml = CloudTemplateGenerator.generateGitHubWorkflowYaml(
            engine = CloudRenderEngine.HTML_PLAYWRIGHT,
            aspect = VideoAspect.REELS_9_16,
            fps = 60,
            resolution = CloudResolutionOption.RES_1080P,
        )
        assertTrue(yaml.contains("fonts-noto-core"))
        assertTrue(yaml.contains("60"))
        assertTrue(yaml.contains("1080"))
        assertTrue(yaml.contains("1920"))

        val payload = CloudTemplateGenerator.buildPayloadJson(
            projectTitle = "বাংলা গল্প",
            aspect = VideoAspect.REELS_9_16,
            fps = 60,
            resolution = CloudResolutionOption.RES_1080P,
            engine = CloudRenderEngine.REMOTION,
            durationMs = 15_000L,
            scriptText = "রাতের বৃষ্টি",
            cues = listOf(SrtCue(id = 1L, index = 1, startMs = 0, endMs = 3000, text = "রাতের বৃষ্টি")),
            animationCode = "",
            activeCharacter = CharacterProfile("c1", "রাহুল", "তরুণ গল্পকার"),
            backgroundLayer = BackgroundLayerPreset("b1", "AMOLED", "#000000", "#1D0E2E", "#FF8A2B"),
        )
        assertTrue(payload.contains("Noto Sans Bengali"))
        assertTrue(payload.contains("\"fps\": 60"))
        assertTrue(payload.contains("characterSheet"))
        assertTrue(payload.contains("backgroundLayer"))
    }

    @Test
    fun projectBackupManager_roundTripsWithoutSecrets() {
        val input = StudioBackupPayload(
            projectTitle = "টেস্ট প্রজেক্ট",
            storyScript = "একদিন এক রাত ছিল...",
            cues = listOf(SrtCue(id = 1L, index = 1, startMs = 0L, endMs = 2500L, text = "একদিন এক রাত ছিল")),
            animationHtml = "<html></html>",
            savedProjects = listOf(
                SavedProject(1L, "প্রজেক্ট ১", null, "a.mp3", "audio/mpeg", 5000L, 1, "[]", 100L)
            ),
            skills = listOf(VideoSkillPreset("s1", "রিলস", "দ্রুত হুক দাও")),
            characters = listOf(CharacterProfile("c1", "মিনা", "বর্ণনাকারী", "Kore")),
            backgroundLayers = listOf(BackgroundLayerPreset("b1", "AMOLED", "#000000", "#1D0E2E", "#FF8A2B")),
            cloudSettings = CloudRenderSettings(githubOwner = "demo", githubRepo = "renders", defaultFps = 60),
        )
        val json = ProjectBackupManager.encodeToJson(input)
        assertFalse(json.contains("apiKey"))
        assertFalse(json.contains("githubToken"))

        val decoded = ProjectBackupManager.decodeFromJson(json)
        assertEquals("টেস্ট প্রজেক্ট", decoded.projectTitle)
        assertEquals(1, decoded.cues.size)
        assertEquals(1, decoded.savedProjects.size)
        assertEquals(1, decoded.skills.size)
        assertEquals(1, decoded.characters.size)
        assertEquals(1, decoded.backgroundLayers.size)
        assertEquals("demo", decoded.cloudSettings?.githubOwner)
        assertEquals(60, decoded.cloudSettings?.defaultFps)
    }
}
