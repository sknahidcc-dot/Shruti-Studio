package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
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
            id = "gemini-2.5-flash",
            label = "Gemini 2.5 Flash",
            noteBn = "ফ্রি ও দ্রুত — বাংলা SRT, চ্যাট ও স্ক্রিপ্টের জন্য সেরা",
        ),
        ModelOption(
            id = "gemini-2.5-flash-lite",
            label = "Gemini 2.5 Flash-Lite",
            noteBn = "সবচেয়ে দ্রুত ও হালকা — বেশি ফ্রি লিমিট",
        ),
        ModelOption(
            id = "gemini-2.5-pro",
            label = "Gemini 2.5 Pro",
            noteBn = "গভীর গল্প লেখা ও জটিল বিশ্লেষণের জন্য",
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
    val defaultTextModel: String = "gemini-2.5-flash",
    val defaultTtsModel: String = "gemini-3.8-flash-tts",
    val defaultAnimationProvider: String = "gemini",
    val defaultAnimationModel: String = "gemini-2.5-flash",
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

class StudioPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _defaults = MutableStateFlow(loadDefaults())
    val defaults: StateFlow<StudioDefaults> = _defaults.asStateFlow()

    private val _skills = MutableStateFlow(loadSkills())
    val skills: StateFlow<List<VideoSkillPreset>> = _skills.asStateFlow()

    private val _characters = MutableStateFlow(loadCharacters())
    val characters: StateFlow<List<CharacterProfile>> = _characters.asStateFlow()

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

    private fun loadDefaults(): StudioDefaults = StudioDefaults(
        defaultTextProvider = prefs.getString(K_TEXT_PROVIDER, "gemini") ?: "gemini",
        defaultTextModel = prefs.getString(K_TEXT_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash",
        defaultTtsModel = prefs.getString(K_TTS_MODEL, "gemini-3.8-flash-tts") ?: "gemini-3.8-flash-tts",
        defaultAnimationProvider = prefs.getString(K_ANIM_PROVIDER, "gemini") ?: "gemini",
        defaultAnimationModel = prefs.getString(K_ANIM_MODEL, "gemini-2.5-flash") ?: "gemini-2.5-flash",
        defaultVoiceId = prefs.getString(K_VOICE_ID, "Kore") ?: "Kore",
        defaultLanguage = prefs.getString(K_LANGUAGE, "বাংলা (Bengali)") ?: "বাংলা (Bengali)",
        activeSkillId = prefs.getString(K_ACTIVE_SKILL, "skill_reels_story"),
        activeCharacterId = prefs.getString(K_ACTIVE_CHAR, null),
    )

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
}
