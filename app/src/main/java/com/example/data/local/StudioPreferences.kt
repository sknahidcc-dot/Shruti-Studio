package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.cloud.BackgroundLayerPreset
import com.example.data.cloud.CloudRenderEngine
import com.example.data.cloud.CloudRenderSettings
import com.example.data.cloud.CloudResolutionOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ModelOption(
    val id: String,
    val label: String,
    val noteBn: String,
)

object StudioModelCatalog {
    val ttsModels = listOf(
        ModelOption(
            id = "gemini-3.8-flash-tts",
            label = "Gemini 3.8 Flash TTS",
            noteBn = "স্টুডিও-মানের আবেগপূর্ণ কণ্ঠ (ডিফল্ট • কোনো পুরনো ব্যাকআপ নেই)",
        ),
        ModelOption(
            id = "gemini-3.8-flash-lite-tts",
            label = "Gemini 3.8 Flash-Lite TTS",
            noteBn = "দ্রুত ও হালকা ভয়েস জেনারেশন (বেশি ফ্রি কোটা)",
        ),
    )

    val textModels = listOf(
        ModelOption(
            id = "gemini-3.5-flash-lite",
            label = "Gemini 3.5 Flash-Lite",
            noteBn = "ফ্রি ও দ্রুত — বাংলা SRT, চ্যাট ও স্ক্রিপ্টের জন্য সেরা",
        ),
        ModelOption(
            id = "gemini-3.5-flash",
            label = "Gemini 3.5 Flash",
            noteBn = "আরও শক্তিশালী অডিও ট্রান্সক্রিপশন ও বাংলা লেখা",
        ),
    )

    val languages = listOf(
        "বাংলা (Bengali)",
        "English",
        "हिंदी (Hindi)",
        "বাংলা + English (Bilingual)",
    )
}

data class VideoSkillPreset(
    val id: String,
    val name: String,
    val instructions: String,
)

data class CharacterProfile(
    val id: String,
    val name: String,
    val description: String,
    val defaultVoiceId: String = "Kore",
)

data class StudioDefaults(
    val defaultTextProvider: String = "gemini",
    val defaultTextModel: String = "gemini-3.5-flash-lite",
    val defaultTtsModel: String = "gemini-3.8-flash-tts",
    val defaultAnimationProvider: String = "gemini",
    val defaultAnimationModel: String = "gemini-3.5-flash-lite",
    val defaultVoiceId: String = "Kore",
    val defaultLanguage: String = "বাংলা (Bengali)",
    val activeSkillId: String? = "skill_reels_story",
    val activeCharacterId: String? = null,
)

private const val PREFS_NAME = "shruti_studio_defaults"
private const val K_TEXT_PROVIDER = "default_text_provider"
private const val K_TEXT_MODEL = "default_text_model"
private const val K_TTS_MODEL = "default_tts_model"
private const val K_ANIM_PROVIDER = "default_anim_provider"
private const val K_ANIM_MODEL = "default_anim_model"
private const val K_VOICE_ID = "default_voice_id"
private const val K_LANGUAGE = "default_language"
private const val K_ACTIVE_SKILL = "active_skill_id"
private const val K_ACTIVE_CHAR = "active_char_id"
private const val K_SKILLS_JSON = "skills_json"
private const val K_CHARS_JSON = "chars_json"
private const val K_BG_LAYERS_JSON = "bg_layers_json"
private const val K_ACTIVE_BG_LAYER = "active_bg_layer_id"
private const val K_CLOUD_OWNER = "cloud_gh_owner"
private const val K_CLOUD_REPO = "cloud_gh_repo"
private const val K_CLOUD_WORKFLOW = "cloud_gh_workflow"
private const val K_CLOUD_BRANCH = "cloud_gh_branch"
private const val K_CLOUD_WEBHOOK = "cloud_webhook_url"
private const val K_CLOUD_ENGINE = "cloud_engine"
private const val K_CLOUD_FPS = "cloud_fps"
private const val K_CLOUD_RES = "cloud_res"

class StudioPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _defaults = MutableStateFlow(loadDefaults())
    val defaults: StateFlow<StudioDefaults> = _defaults.asStateFlow()

    private val _skills = MutableStateFlow(loadSkills())
    val skills: StateFlow<List<VideoSkillPreset>> = _skills.asStateFlow()

    private val _characters = MutableStateFlow(loadCharacters())
    val characters: StateFlow<List<CharacterProfile>> = _characters.asStateFlow()

    private val _backgroundLayers = MutableStateFlow(loadBackgroundLayers())
    val backgroundLayers: StateFlow<List<BackgroundLayerPreset>> = _backgroundLayers.asStateFlow()

    private val _activeBgLayerId = MutableStateFlow(prefs.getString(K_ACTIVE_BG_LAYER, "bg_amoled_purple"))
    val activeBgLayerId: StateFlow<String?> = _activeBgLayerId.asStateFlow()

    private val _cloudSettings = MutableStateFlow(loadCloudSettings())
    val cloudSettings: StateFlow<CloudRenderSettings> = _cloudSettings.asStateFlow()

    fun updateDefaults(transform: (StudioDefaults) -> StudioDefaults) {
        val next = transform(_defaults.value)
        _defaults.value = next
        prefs.edit()
            .putString(K_TEXT_PROVIDER, next.defaultTextProvider)
            .putString(K_TEXT_MODEL, next.defaultTextModel)
            .putString(K_TTS_MODEL, next.defaultTtsModel)
            .putString(K_ANIM_PROVIDER, next.defaultAnimationProvider)
            .putString(K_ANIM_MODEL, next.defaultAnimationModel)
            .putString(K_VOICE_ID, next.defaultVoiceId)
            .putString(K_LANGUAGE, next.defaultLanguage)
            .putString(K_ACTIVE_SKILL, next.activeSkillId)
            .putString(K_ACTIVE_CHAR, next.activeCharacterId)
            .apply()
    }

    fun saveSkill(preset: VideoSkillPreset) {
        val current = _skills.value.toMutableList()
        val idx = current.indexOfFirst { it.id == preset.id }
        if (idx >= 0) current[idx] = preset else current.add(preset)
        persistSkills(current)
    }

    fun addSkill(name: String, instructions: String): VideoSkillPreset {
        val preset = VideoSkillPreset(
            id = "skill_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            instructions = instructions.trim(),
        )
        saveSkill(preset)
        return preset
    }

    fun deleteSkill(id: String) {
        val next = _skills.value.filterNot { it.id == id }
        persistSkills(next)
        if (_defaults.value.activeSkillId == id) {
            updateDefaults { it.copy(activeSkillId = null) }
        }
    }

    fun addCharacter(name: String, description: String, voiceId: String): CharacterProfile {
        val profile = CharacterProfile(
            id = "char_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            description = description.trim(),
            defaultVoiceId = voiceId,
        )
        val next = _characters.value + profile
        persistCharacters(next)
        return profile
    }

    fun deleteCharacter(id: String) {
        val next = _characters.value.filterNot { it.id == id }
        persistCharacters(next)
        if (_defaults.value.activeCharacterId == id) {
            updateDefaults { it.copy(activeCharacterId = null) }
        }
    }

    fun activeSkill(): VideoSkillPreset? =
        _defaults.value.activeSkillId?.let { id -> _skills.value.firstOrNull { it.id == id } }

    fun activeCharacter(): CharacterProfile? =
        _defaults.value.activeCharacterId?.let { id -> _characters.value.firstOrNull { it.id == id } }

    private fun loadDefaults(): StudioDefaults {
        val textProviderId = prefs.getString(K_TEXT_PROVIDER, "gemini") ?: "gemini"
        val animProviderId = prefs.getString(K_ANIM_PROVIDER, "gemini") ?: "gemini"
        val textProvider = com.example.data.ai.AiProvider.fromId(textProviderId)
        val animProvider = com.example.data.ai.AiProvider.fromId(animProviderId)
        val migratedTextModel = com.example.data.ai.AiProvider.migrateLegacyModelId(
            textProvider,
            prefs.getString(K_TEXT_MODEL, "gemini-3.5-flash-lite"),
        )
        val migratedAnimModel = com.example.data.ai.AiProvider.migrateLegacyModelId(
            animProvider,
            prefs.getString(K_ANIM_MODEL, "gemini-3.5-flash-lite"),
        )
        return StudioDefaults(
            defaultTextProvider = textProvider.id,
            defaultTextModel = migratedTextModel,
            defaultTtsModel = prefs.getString(K_TTS_MODEL, "gemini-3.8-flash-tts") ?: "gemini-3.8-flash-tts",
            defaultAnimationProvider = animProvider.id,
            defaultAnimationModel = migratedAnimModel,
            defaultVoiceId = prefs.getString(K_VOICE_ID, "Kore") ?: "Kore",
            defaultLanguage = prefs.getString(K_LANGUAGE, "বাংলা (Bengali)") ?: "বাংলা (Bengali)",
            activeSkillId = prefs.getString(K_ACTIVE_SKILL, "skill_reels_story"),
            activeCharacterId = prefs.getString(K_ACTIVE_CHAR, null),
        )
    }

    private fun loadSkills(): List<VideoSkillPreset> {
        val raw = prefs.getString(K_SKILLS_JSON, null)
        if (raw.isNullOrBlank()) {
            return defaultStarterSkills()
        }
        return try {
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name", "").trim()
                val instructions = obj.optString("instructions", "").trim()
                if (name.isEmpty() || instructions.isEmpty()) return@mapNotNull null
                VideoSkillPreset(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = name,
                    instructions = instructions,
                )
            }
            list.ifEmpty { defaultStarterSkills() }
        } catch (_: Exception) {
            defaultStarterSkills()
        }
    }

    private fun persistSkills(list: List<VideoSkillPreset>) {
        _skills.value = list
        val arr = JSONArray()
        list.forEach { skill ->
            arr.put(
                JSONObject()
                    .put("id", skill.id)
                    .put("name", skill.name)
                    .put("instructions", skill.instructions)
            )
        }
        prefs.edit().putString(K_SKILLS_JSON, arr.toString()).apply()
    }

    private fun loadCharacters(): List<CharacterProfile> {
        val raw = prefs.getString(K_CHARS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) return@mapNotNull null
                CharacterProfile(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = name,
                    description = obj.optString("description", "").trim(),
                    defaultVoiceId = obj.optString("defaultVoiceId", "Kore"),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistCharacters(list: List<CharacterProfile>) {
        _characters.value = list
        val arr = JSONArray()
        list.forEach { ch ->
            arr.put(
                JSONObject()
                    .put("id", ch.id)
                    .put("name", ch.name)
                    .put("description", ch.description)
                    .put("defaultVoiceId", ch.defaultVoiceId)
            )
        }
        prefs.edit().putString(K_CHARS_JSON, arr.toString()).apply()
    }

    private fun defaultStarterSkills(): List<VideoSkillPreset> = listOf(
        VideoSkillPreset(
            id = "skill_reels_story",
            name = "ভাইরাল রিলস গল্প",
            instructions = "প্রথম ৩ সেকেন্ডে শক্তিশালী প্রশ্ন বা চমক দিয়ে শুরু করো। প্রতি লাইন ছোট ও আবেগপূর্ণ রাখো (৪৫–৬০ সেকেন্ডে বলার উপযোগী)। শেষে একটি ভাবনাজাগানো লাইন ও সংক্ষিপ্ত CTA দাও।",
        ),
        VideoSkillPreset(
            id = "skill_mystery_yt",
            name = "রহস্যময় YouTube গল্প",
            instructions = "সাসপেন্সপূর্ণ ও সিনেমেটিক বাংলায় গল্প লেখো। পরিবেশের শব্দ ও অনুভূতির বর্ণনা দাও। মাঝে মাঝে <short pause> ও <sigh> ভোকাল ট্যাগ ব্যবহার করো যাতে ভয়েসওভার বাস্তব মনে হয়।",
        ),
        VideoSkillPreset(
            id = "skill_audio_drama",
            name = "অডিও ড্রামা সংলাপ",
            instructions = "প্রতিটি লাইন 'চরিত্রের নাম: সংলাপ' আকারে লেখো। ২–৩টি স্পষ্ট চরিত্র রাখো, কথোপকথন স্বাভাবিক ও নাটকীয় করো এবং আবেগের টানাপোড়েন বজায় রাখো।",
        ),
    )

    fun updateCloudSettings(transform: (CloudRenderSettings) -> CloudRenderSettings) {
        val next = transform(_cloudSettings.value)
        _cloudSettings.value = next
        prefs.edit()
            .putString(K_CLOUD_OWNER, next.githubOwner.trim())
            .putString(K_CLOUD_REPO, next.githubRepo.trim())
            .putString(K_CLOUD_WORKFLOW, next.githubWorkflowFile.trim().ifBlank { "render-video.yml" })
            .putString(K_CLOUD_BRANCH, next.githubBranch.trim().ifBlank { "main" })
            .putString(K_CLOUD_WEBHOOK, next.customWebhookUrl.trim())
            .putString(K_CLOUD_ENGINE, next.defaultCloudEngine)
            .putInt(K_CLOUD_FPS, next.defaultFps)
            .putString(K_CLOUD_RES, next.defaultResolution)
            .apply()
    }

    private fun loadCloudSettings(): CloudRenderSettings = CloudRenderSettings(
        githubOwner = prefs.getString(K_CLOUD_OWNER, "") ?: "",
        githubRepo = prefs.getString(K_CLOUD_REPO, "") ?: "",
        githubWorkflowFile = prefs.getString(K_CLOUD_WORKFLOW, "render-video.yml") ?: "render-video.yml",
        githubBranch = prefs.getString(K_CLOUD_BRANCH, "main") ?: "main",
        customWebhookUrl = prefs.getString(K_CLOUD_WEBHOOK, "") ?: "",
        defaultCloudEngine = prefs.getString(K_CLOUD_ENGINE, CloudRenderEngine.HTML_PLAYWRIGHT.id)
            ?: CloudRenderEngine.HTML_PLAYWRIGHT.id,
        defaultFps = prefs.getInt(K_CLOUD_FPS, 60),
        defaultResolution = prefs.getString(K_CLOUD_RES, CloudResolutionOption.RES_1080P.id)
            ?: CloudResolutionOption.RES_1080P.id,
    )

    fun setActiveBackgroundLayer(id: String?) {
        _activeBgLayerId.value = id
        prefs.edit().putString(K_ACTIVE_BG_LAYER, id).apply()
    }

    fun activeBackgroundLayer(): BackgroundLayerPreset? =
        _activeBgLayerId.value?.let { id -> _backgroundLayers.value.firstOrNull { it.id == id } }

    fun addBackgroundLayer(
        name: String,
        hexPrimary: String,
        hexSecondary: String,
        hexAccent: String,
        description: String = "",
    ): BackgroundLayerPreset {
        val layer = BackgroundLayerPreset(
            id = "bg_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            hexPrimary = hexPrimary.trim().ifBlank { "#000000" },
            hexSecondary = hexSecondary.trim().ifBlank { "#1A102B" },
            hexAccent = hexAccent.trim().ifBlank { "#FF8A2B" },
            description = description.trim(),
        )
        persistBackgroundLayers(_backgroundLayers.value + layer)
        setActiveBackgroundLayer(layer.id)
        return layer
    }

    fun deleteBackgroundLayer(id: String) {
        val next = _backgroundLayers.value.filterNot { it.id == id }
        persistBackgroundLayers(next.ifEmpty { defaultBackgroundLayers() })
        if (_activeBgLayerId.value == id) {
            setActiveBackgroundLayer(_backgroundLayers.value.firstOrNull()?.id)
        }
    }

    fun replaceAllPresetsFromBackup(
        newSkills: List<VideoSkillPreset>,
        newCharacters: List<CharacterProfile>,
        newBgLayers: List<BackgroundLayerPreset>,
    ) {
        if (newSkills.isNotEmpty()) persistSkills(newSkills)
        if (newCharacters.isNotEmpty()) persistCharacters(newCharacters)
        if (newBgLayers.isNotEmpty()) persistBackgroundLayers(newBgLayers)
    }

    private fun loadBackgroundLayers(): List<BackgroundLayerPreset> {
        val raw = prefs.getString(K_BG_LAYERS_JSON, null)
        if (raw.isNullOrBlank()) return defaultBackgroundLayers()
        return try {
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) return@mapNotNull null
                BackgroundLayerPreset(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    name = name,
                    hexPrimary = obj.optString("hexPrimary", "#000000"),
                    hexSecondary = obj.optString("hexSecondary", "#14131D"),
                    hexAccent = obj.optString("hexAccent", "#A855F7"),
                    description = obj.optString("description", ""),
                )
            }
            list.ifEmpty { defaultBackgroundLayers() }
        } catch (_: Exception) {
            defaultBackgroundLayers()
        }
    }

    private fun persistBackgroundLayers(list: List<BackgroundLayerPreset>) {
        _backgroundLayers.value = list
        val arr = JSONArray()
        list.forEach { layer ->
            arr.put(
                JSONObject()
                    .put("id", layer.id)
                    .put("name", layer.name)
                    .put("hexPrimary", layer.hexPrimary)
                    .put("hexSecondary", layer.hexSecondary)
                    .put("hexAccent", layer.hexAccent)
                    .put("description", layer.description)
            )
        }
        prefs.edit().putString(K_BG_LAYERS_JSON, arr.toString()).apply()
    }

    private fun defaultBackgroundLayers(): List<BackgroundLayerPreset> = listOf(
        BackgroundLayerPreset(
            id = "bg_amoled_purple",
            name = "AMOLED পার্পল ও অরেঞ্জ",
            hexPrimary = "#000000",
            hexSecondary = "#1D0E2E",
            hexAccent = "#FF8A2B",
            description = "পিওর কালো ব্যাকগ্রাউন্ডে গ্লোয়িং পার্পল গ্রেডিয়েন্ট ও অরেঞ্জ হাইলাইট",
        ),
        BackgroundLayerPreset(
            id = "bg_neon_story",
            name = "সিনেমেটিক রাতের শহর",
            hexPrimary = "#05030D",
            hexSecondary = "#22103D",
            hexAccent = "#A855F7",
            description = "গভীর রাত, হালকা কুয়াশা, পার্পল নিওন আলো ও নরম বকেহ",
        ),
        BackgroundLayerPreset(
            id = "bg_warm_drama",
            name = "আবেগপূর্ণ অরেঞ্জ সন্ধ্যা",
            hexPrimary = "#0C0502",
            hexSecondary = "#331908",
            hexAccent = "#FFB067",
            description = "উষ্ণ সূর্যাস্তের আলো ও নাটকীয় ছায়া",
        ),
    )
}
