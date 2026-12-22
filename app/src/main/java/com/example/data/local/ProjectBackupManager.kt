package com.example.data.local

import com.example.data.cloud.BackgroundLayerPreset
import com.example.data.cloud.CloudRenderSettings
import com.example.domain.model.SavedProject
import com.example.domain.model.SrtCue
import com.example.domain.srt.SrtEngine
import org.json.JSONArray
import org.json.JSONObject

data class StudioBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val projectTitle: String = "",
    val storyScript: String = "",
    val cues: List<SrtCue> = emptyList(),
    val animationHtml: String = "",
    val savedProjects: List<SavedProject> = emptyList(),
    val skills: List<VideoSkillPreset> = emptyList(),
    val characters: List<CharacterProfile> = emptyList(),
    val backgroundLayers: List<BackgroundLayerPreset> = emptyList(),
    val defaults: StudioDefaults? = null,
    val cloudSettings: CloudRenderSettings? = null,
)

/**
 * Offline-safe JSON Export/Import backup helper.
 * Deliberately EXCLUDES all API keys and GitHub access tokens for user security.
 */
object ProjectBackupManager {

    fun encodeToJson(payload: StudioBackupPayload): String {
        val root = JSONObject()
            .put("app", "ShrutiStudio")
            .put("schemaVersion", payload.schemaVersion)
            .put("exportedAtMs", payload.exportedAtMs)
            .put("projectTitle", payload.projectTitle)
            .put("storyScript", payload.storyScript)
            .put("animationHtml", payload.animationHtml)
            .put("cuesJson", SrtEngine.toJson(payload.cues))

        val projectsArr = JSONArray()
        payload.savedProjects.forEach { p ->
            projectsArr.put(
                JSONObject()
                    .put("title", p.title)
                    .put("audioName", p.audioName ?: "")
                    .put("audioDurationMs", p.audioDurationMs)
                    .put("cueCount", p.cueCount)
                    .put("cuesJson", p.cuesJson)
                    .put("updatedAtMs", p.updatedAtMs)
            )
        }
        root.put("savedProjects", projectsArr)

        val skillsArr = JSONArray()
        payload.skills.forEach { s ->
            skillsArr.put(
                JSONObject().put("id", s.id).put("name", s.name).put("instructions", s.instructions)
            )
        }
        root.put("skills", skillsArr)

        val charsArr = JSONArray()
        payload.characters.forEach { c ->
            charsArr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("description", c.description)
                    .put("defaultVoiceId", c.defaultVoiceId)
            )
        }
        root.put("characters", charsArr)

        val bgArr = JSONArray()
        payload.backgroundLayers.forEach { b ->
            bgArr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("name", b.name)
                    .put("hexPrimary", b.hexPrimary)
                    .put("hexSecondary", b.hexSecondary)
                    .put("hexAccent", b.hexAccent)
                    .put("description", b.description)
            )
        }
        root.put("backgroundLayers", bgArr)

        payload.defaults?.let { d ->
            root.put(
                "defaults",
                JSONObject()
                    .put("defaultTextProvider", d.defaultTextProvider)
                    .put("defaultTextModel", d.defaultTextModel)
                    .put("defaultTtsModel", d.defaultTtsModel)
                    .put("defaultAnimationProvider", d.defaultAnimationProvider)
                    .put("defaultAnimationModel", d.defaultAnimationModel)
                    .put("defaultVoiceId", d.defaultVoiceId)
                    .put("defaultLanguage", d.defaultLanguage)
            )
        }

        payload.cloudSettings?.let { c ->
            root.put(
                "cloudSettings",
                JSONObject()
                    .put("githubOwner", c.githubOwner)
                    .put("githubRepo", c.githubRepo)
                    .put("githubWorkflowFile", c.githubWorkflowFile)
                    .put("githubBranch", c.githubBranch)
                    .put("customWebhookUrl", c.customWebhookUrl)
                    .put("defaultCloudEngine", c.defaultCloudEngine)
                    .put("defaultFps", c.defaultFps)
                    .put("defaultResolution", c.defaultResolution)
            )
        }

        return root.toString(2)
    }

    fun decodeFromJson(rawJson: String): StudioBackupPayload {
        val root = JSONObject(rawJson)
        val cues = SrtEngine.fromJson(root.optString("cuesJson", "[]"))

        val savedProjects = mutableListOf<SavedProject>()
        root.optJSONArray("savedProjects")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                savedProjects.add(
                    SavedProject(
                        id = 0L,
                        title = obj.optString("title", "পুনরুদ্ধারকৃত প্রজেক্ট"),
                        audioPath = null,
                        audioName = obj.optString("audioName", "").takeIf { it.isNotBlank() },
                        audioMimeType = null,
                        audioDurationMs = obj.optLong("audioDurationMs", 0L),
                        cueCount = obj.optInt("cueCount", 0),
                        cuesJson = obj.optString("cuesJson", "[]"),
                        updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                    )
                )
            }
        }

        val skills = mutableListOf<VideoSkillPreset>()
        root.optJSONArray("skills")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                val inst = obj.optString("instructions", "").trim()
                if (name.isNotEmpty() && inst.isNotEmpty()) {
                    skills.add(VideoSkillPreset(obj.optString("id", "skill_$i"), name, inst))
                }
            }
        }

        val characters = mutableListOf<CharacterProfile>()
        root.optJSONArray("characters")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isNotEmpty()) {
                    characters.add(
                        CharacterProfile(
                            id = obj.optString("id", "char_$i"),
                            name = name,
                            description = obj.optString("description", "").trim(),
                            defaultVoiceId = obj.optString("defaultVoiceId", "Kore"),
                        )
                    )
                }
            }
        }

        val bgLayers = mutableListOf<BackgroundLayerPreset>()
        root.optJSONArray("backgroundLayers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isNotEmpty()) {
                    bgLayers.add(
                        BackgroundLayerPreset(
                            id = obj.optString("id", "bg_$i"),
                            name = name,
                            hexPrimary = obj.optString("hexPrimary", "#000000"),
                            hexSecondary = obj.optString("hexSecondary", "#14131D"),
                            hexAccent = obj.optString("hexAccent", "#A855F7"),
                            description = obj.optString("description", ""),
                        )
                    )
                }
            }
        }

        val defaults = root.optJSONObject("defaults")?.let { d ->
            val tp = com.example.data.ai.AiProvider.fromId(d.optString("defaultTextProvider", "gemini"))
            val ap = com.example.data.ai.AiProvider.fromId(d.optString("defaultAnimationProvider", "gemini"))
            StudioDefaults(
                defaultTextProvider = tp.id,
                defaultTextModel = com.example.data.ai.AiProvider.migrateLegacyModelId(tp, d.optString("defaultTextModel", "gemini-3.5-flash-lite")),
                defaultTtsModel = d.optString("defaultTtsModel", "gemini-3.8-flash-tts"),
                defaultAnimationProvider = ap.id,
                defaultAnimationModel = com.example.data.ai.AiProvider.migrateLegacyModelId(ap, d.optString("defaultAnimationModel", "gemini-3.5-flash-lite")),
                defaultVoiceId = d.optString("defaultVoiceId", "Kore"),
                defaultLanguage = d.optString("defaultLanguage", "বাংলা (Bengali)"),
            )
        }

        val cloudSettings = root.optJSONObject("cloudSettings")?.let { c ->
            CloudRenderSettings(
                githubOwner = c.optString("githubOwner", ""),
                githubRepo = c.optString("githubRepo", ""),
                githubWorkflowFile = c.optString("githubWorkflowFile", "render-video.yml"),
                githubBranch = c.optString("githubBranch", "main"),
                customWebhookUrl = c.optString("customWebhookUrl", ""),
                defaultCloudEngine = c.optString("defaultCloudEngine", "playwright_html"),
                defaultFps = c.optInt("defaultFps", 60),
                defaultResolution = c.optString("defaultResolution", "1080p"),
            )
        }

        return StudioBackupPayload(
            schemaVersion = root.optInt("schemaVersion", 1),
            exportedAtMs = root.optLong("exportedAtMs", System.currentTimeMillis()),
            projectTitle = root.optString("projectTitle", ""),
            storyScript = root.optString("storyScript", ""),
            cues = cues,
            animationHtml = root.optString("animationHtml", ""),
            savedProjects = savedProjects,
            skills = skills,
            characters = characters,
            backgroundLayers = bgLayers,
            defaults = defaults,
            cloudSettings = cloudSettings,
        )
    }
}
