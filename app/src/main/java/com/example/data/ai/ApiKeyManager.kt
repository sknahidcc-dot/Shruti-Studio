package com.example.data.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PREFS_NAME = "shruti_api_keys_secure"
private const val KEYSTORE_ALIAS = "shruti_studio_api_key_aes"
private const val KEY_ENTRIES = "entries_enc"
private const val KEY_ACTIVE_ID = "active_id"
private const val KEY_AUTO_FAILOVER = "auto_failover"
private const val GCM_IV_LEN = 12
private const val GCM_TAG_BITS = 128

enum class ApiKeyStatus(val labelBn: String) {
    READY("প্রস্তুত"),
    VERIFIED("যাচাইকৃত"),
    QUOTA_EXCEEDED("কোটা শেষ"),
    INVALID("অকার্যকর key"),
}

data class ApiKeyEntry(
    val id: String,
    val label: String,
    val apiKey: String,
    val provider: AiProvider = AiProvider.GEMINI,
    val isEnabled: Boolean = true,
    val status: ApiKeyStatus = ApiKeyStatus.READY,
    val lastUsedAtMs: Long = 0L,
) {
    val maskedKey: String
        get() = if (apiKey.length <= 10) {
            "••••••••"
        } else {
            "${apiKey.take(6)}••••${apiKey.takeLast(4)}"
        }
}

class ApiKeyManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _entries = MutableStateFlow(loadEntries())
    val entries: StateFlow<List<ApiKeyEntry>> = _entries.asStateFlow()

    private val _activeKeyId = MutableStateFlow(prefs.getString(KEY_ACTIVE_ID, null))
    val activeKeyId: StateFlow<String?> = _activeKeyId.asStateFlow()

    private val _autoFailover = MutableStateFlow(prefs.getBoolean(KEY_AUTO_FAILOVER, true))
    val autoFailover: StateFlow<Boolean> = _autoFailover.asStateFlow()

    fun addKey(label: String, rawKey: String, provider: AiProvider = AiProvider.GEMINI): ApiKeyEntry {
        val cleanedKey = rawKey.trim()
        require(cleanedKey.isNotEmpty()) { "API Key খালি রাখা যাবে না।" }
        require(cleanedKey.length >= 16) { "সঠিক ${provider.shortLabel} API Key পেস্ট করুন।" }

        val cleanLabel = label.trim().ifBlank { "${provider.shortLabel} ${_entries.value.size + 1}" }
        val entry = ApiKeyEntry(
            id = UUID.randomUUID().toString(),
            label = cleanLabel,
            apiKey = cleanedKey,
            provider = provider,
            isEnabled = true,
            status = ApiKeyStatus.READY,
        )
        val updated = _entries.value + entry
        saveEntries(updated)
        if (_activeKeyId.value.isNullOrBlank() || updated.none { it.id == _activeKeyId.value }) {
            setActiveKey(entry.id)
        }
        return entry
    }

    fun removeKey(id: String) {
        val updated = _entries.value.filterNot { it.id == id }
        saveEntries(updated)
        if (_activeKeyId.value == id) {
            setActiveKey(updated.firstOrNull { it.isEnabled }?.id)
        }
    }

    fun setKeyEnabled(id: String, enabled: Boolean) {
        val updated = _entries.value.map {
            if (it.id == id) it.copy(isEnabled = enabled, status = if (enabled && it.status == ApiKeyStatus.QUOTA_EXCEEDED) ApiKeyStatus.READY else it.status)
            else it
        }
        saveEntries(updated)
        if (!enabled && _activeKeyId.value == id) {
            setActiveKey(updated.firstOrNull { it.isEnabled }?.id)
        }
    }

    fun setActiveKey(id: String?) {
        _activeKeyId.value = id
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
    }

    fun setAutoFailover(enabled: Boolean) {
        _autoFailover.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_FAILOVER, enabled).apply()
    }

    fun markKeyStatus(id: String, status: ApiKeyStatus, promoteToActive: Boolean = false) {
        val now = System.currentTimeMillis()
        val updated = _entries.value.map {
            if (it.id == id) it.copy(status = status, lastUsedAtMs = now) else it
        }
        saveEntries(updated)
        if (promoteToActive) {
            setActiveKey(id)
        }
    }

    fun resetQuotaFlags() {
        val updated = _entries.value.map {
            if (it.status == ApiKeyStatus.QUOTA_EXCEEDED) it.copy(status = ApiKeyStatus.READY) else it
        }
        saveEntries(updated)
    }

    /**
     * Returns enabled user API keys ordered with the active key first, followed by healthy keys,
     * and finally quota-flagged keys (in case their per-minute window has reset).
     * Defaults to Gemini keys when [provider] is specified as GEMINI so TTS/audio calls never hit non-Gemini keys.
     */
    fun getOrderedFailoverKeys(provider: AiProvider = AiProvider.GEMINI): List<ApiKeyEntry> {
        val enabled = _entries.value.filter {
            it.isEnabled && it.provider == provider && it.status != ApiKeyStatus.INVALID
        }
        if (enabled.isEmpty()) return emptyList()
        val activeId = _activeKeyId.value
        val ordered = enabled.sortedWith(
            compareBy<ApiKeyEntry>(
                { if (it.id == activeId) 0 else 1 },
                { if (it.status == ApiKeyStatus.QUOTA_EXCEEDED) 1 else 0 },
                { it.lastUsedAtMs },
            )
        )
        return if (_autoFailover.value) ordered else listOf(ordered.first())
    }

    fun hasEnabledUserKeys(provider: AiProvider = AiProvider.GEMINI): Boolean =
        _entries.value.any { it.isEnabled && it.provider == provider && it.status != ApiKeyStatus.INVALID }

    fun hasAnyEnabledKey(): Boolean =
        _entries.value.any { it.isEnabled && it.status != ApiKeyStatus.INVALID }

    fun configuredProviders(): List<AiProvider> =
        _entries.value
            .filter { it.isEnabled && it.status != ApiKeyStatus.INVALID }
            .map { it.provider }
            .distinct()

    private fun saveEntries(list: List<ApiKeyEntry>) {
        _entries.value = list
        val arr = JSONArray()
        list.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("label", entry.label)
                    put("apiKey", entry.apiKey)
                    put("provider", entry.provider.id)
                    put("isEnabled", entry.isEnabled)
                    put("status", entry.status.name)
                    put("lastUsedAtMs", entry.lastUsedAtMs)
                }
            )
        }
        val encrypted = encryptString(arr.toString())
        prefs.edit().putString(KEY_ENTRIES, encrypted).apply()
    }

    private fun loadEntries(): List<ApiKeyEntry> {
        val blob = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val json = decryptString(blob) ?: return emptyList()
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val key = obj.optString("apiKey", "").trim()
                if (key.isEmpty()) return@mapNotNull null
                val statusName = obj.optString("status", ApiKeyStatus.READY.name)
                val status = runCatching { ApiKeyStatus.valueOf(statusName) }.getOrDefault(ApiKeyStatus.READY)
                val provider = AiProvider.fromId(obj.optString("provider", AiProvider.GEMINI.id))
                ApiKeyEntry(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    label = obj.optString("label", "অ্যাকাউন্ট ${i + 1}"),
                    apiKey = key,
                    provider = provider,
                    isEnabled = obj.optBoolean("isEnabled", true),
                    status = status,
                    lastUsedAtMs = obj.optLong("lastUsedAtMs", 0L),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun getOrCreateSecretKey(): SecretKey? = try {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null)
        if (existing is SecretKey) {
            existing
        } else {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            gen.generateKey()
        }
    } catch (_: Exception) {
        null
    }

    private fun encryptString(plain: String): String {
        val key = getOrCreateSecretKey() ?: return "PLAIN:" + Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherText.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
        return "GCM:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptString(blob: String): String? {
        if (blob.startsWith("PLAIN:")) {
            return String(Base64.decode(blob.removePrefix("PLAIN:"), Base64.NO_WRAP), Charsets.UTF_8)
        }
        if (blob.startsWith("GCM:")) {
            val key = getOrCreateSecretKey() ?: return null
            val combined = Base64.decode(blob.removePrefix("GCM:"), Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LEN) return null
            val iv = combined.copyOfRange(0, GCM_IV_LEN)
            val cipherText = combined.copyOfRange(GCM_IV_LEN, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            return String(cipher.doFinal(cipherText), Charsets.UTF_8)
        }
        return null
    }

    fun saveGitHubToken(rawToken: String) {
        val cleaned = rawToken.trim()
        if (cleaned.isEmpty()) {
            prefs.edit().remove("github_pat_enc").apply()
        } else {
            prefs.edit().putString("github_pat_enc", encryptString(cleaned)).apply()
        }
    }

    fun getGitHubToken(): String {
        val blob = prefs.getString("github_pat_enc", null) ?: return ""
        return try {
            decryptString(blob).orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun hasGitHubToken(): Boolean = getGitHubToken().isNotBlank()
}
