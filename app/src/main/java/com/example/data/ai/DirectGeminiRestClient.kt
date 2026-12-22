package com.example.data.ai

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "DirectGeminiRest"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

class GeminiHttpException(
    val statusCode: Int,
    val rawMessage: String,
) : Exception(rawMessage) {
    val isQuotaOrRateLimit: Boolean
        get() = statusCode == 429 ||
            rawMessage.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
            rawMessage.contains("quota", ignoreCase = true) ||
            rawMessage.contains("rate limit", ignoreCase = true)

    val isInvalidKey: Boolean
        get() = statusCode == 400 && rawMessage.contains("API_KEY_INVALID", ignoreCase = true) ||
            statusCode == 401 ||
            (statusCode == 403 && rawMessage.contains("API key", ignoreCase = true))

    val isModelNotFound: Boolean
        get() = statusCode == 404 ||
            rawMessage.contains("NOT_FOUND", ignoreCase = true) ||
            rawMessage.contains("does not exist", ignoreCase = true) ||
            rawMessage.contains("no longer available", ignoreCase = true) ||
            rawMessage.contains("model_not_found", ignoreCase = true)

    val isRetryableOnNextKey: Boolean
        get() = isQuotaOrRateLimit || isInvalidKey || isModelNotFound || statusCode in listOf(500, 502, 503, 504)
}

data class RestAudioResult(
    val audioBytes: ByteArray,
    val mimeType: String,
)

object DirectGeminiRestClient {

    /**
     * Quickly validates a user-supplied Google AI Studio API key using a lightweight models list request.
     */
    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        var conn: HttpURLConnection? = null
        try {
            val url = URL("$GEMINI_API_BASE?pageSize=1&key=$cleanKey")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
            }
            val code = conn.responseCode
            if (code in 200..299) {
                Result.success("API Key সক্রিয় ও কাজ করছে!")
            } else {
                val errBody = readErrorStream(conn)
                Result.failure(GeminiHttpException(code, extractErrorMessage(errBody, code)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun generateJsonWithAudio(
        apiKey: String,
        modelName: String,
        audioBytes: ByteArray,
        audioMimeType: String,
        promptText: String,
        responseSchema: JSONObject,
        timeoutMs: Int = 60_000,
    ): String = withContext(Dispatchers.IO) {
        val b64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray()
                            .put(
                                JSONObject().put(
                                    "inline_data",
                                    JSONObject()
                                        .put("mime_type", audioMimeType)
                                        .put("data", b64Audio)
                                )
                            )
                            .put(JSONObject().put("text", promptText))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", responseSchema)
                    .put("maxOutputTokens", 8192)
            )
        }
        val responseJson = postGenerateContent(apiKey, modelName, body, timeoutMs)
        extractText(responseJson)
    }

    suspend fun generateJsonText(
        apiKey: String,
        modelName: String,
        promptText: String,
        responseSchema: JSONObject,
        timeoutMs: Int = 55_000,
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", promptText))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", responseSchema)
                    .put("maxOutputTokens", 8192)
            )
        }
        val responseJson = postGenerateContent(apiKey, modelName, body, timeoutMs)
        extractText(responseJson)
    }

    suspend fun generatePlainText(
        apiKey: String,
        modelName: String,
        promptText: String,
        timeoutMs: Int = 55_000,
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", promptText))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().put("maxOutputTokens", 4096)
            )
        }
        val responseJson = postGenerateContent(apiKey, modelName, body, timeoutMs)
        extractText(responseJson)
    }

    /**
     * Sends text prompt + optional binary attachments (images/character demos, PDFs, audio)
     * directly to the selected Gemini REST model.
     */
    suspend fun generateMultimodalText(
        apiKey: String,
        modelName: String,
        promptText: String,
        binaryParts: List<Pair<String, ByteArray>>,
        timeoutMs: Int = 75_000,
    ): String = withContext(Dispatchers.IO) {
        val partsArray = JSONArray()
        for ((mimeType, bytes) in binaryParts) {
            if (bytes.isNotEmpty()) {
                partsArray.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", mimeType)
                            .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    )
                )
            }
        }
        partsArray.put(JSONObject().put("text", promptText))
        val body = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(JSONObject().put("parts", partsArray))
            )
            put(
                "generationConfig",
                JSONObject().put("maxOutputTokens", 4096)
            )
        }
        val responseJson = postGenerateContent(apiKey, modelName, body, timeoutMs)
        extractText(responseJson)
    }

    suspend fun generateSpeechAudio(
        apiKey: String,
        modelName: String,
        voiceName: String,
        promptText: String,
        styleDirection: String = "",
        useVoiceField: Boolean = false,
        timeoutMs: Int = 90_000,
    ): RestAudioResult = withContext(Dispatchers.IO) {
        val voiceConfigObj = if (useVoiceField) {
            JSONObject().put("voice", voiceName)
        } else {
            JSONObject().put(
                "prebuiltVoiceConfig",
                JSONObject().put("voiceName", voiceName)
            )
        }

        fun buildRequestBody(includeStyleMetadata: Boolean): JSONObject {
            val partObj = JSONObject().put("text", promptText)
            if (includeStyleMetadata && styleDirection.isNotBlank()) {
                partObj.put(
                    "speechMetadata",
                    JSONObject().put("style", styleDirection.trim())
                )
            }
            return JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(partObj))
                    )
                )
                put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put("voiceConfig", voiceConfigObj)
                        )
                )
            }
        }

        val responseJson = try {
            postGenerateContent(
                apiKey = apiKey,
                modelName = modelName,
                body = buildRequestBody(includeStyleMetadata = styleDirection.isNotBlank()),
                timeoutMs = timeoutMs,
            )
        } catch (e: GeminiHttpException) {
            val mentionsMetadata = e.statusCode == 400 && (
                e.rawMessage.contains("speechMetadata", ignoreCase = true) ||
                    e.rawMessage.contains("speech_metadata", ignoreCase = true) ||
                    e.rawMessage.contains("Unknown name", ignoreCase = true)
                )
            if (styleDirection.isNotBlank() && mentionsMetadata) {
                Log.w(TAG, "Model rejected speechMetadata; retrying with pure verbatim transcript text only.")
                postGenerateContent(
                    apiKey = apiKey,
                    modelName = modelName,
                    body = buildRequestBody(includeStyleMetadata = false),
                    timeoutMs = timeoutMs,
                )
            } else {
                throw e
            }
        }
        extractAudio(responseJson)
    }

    private fun postGenerateContent(
        apiKey: String,
        modelName: String,
        body: JSONObject,
        timeoutMs: Int,
    ): JSONObject {
        val url = URL("$GEMINI_API_BASE/$modelName:generateContent?key=${apiKey.trim()}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = timeoutMs
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val raw = conn.inputStream.bufferedReader(Charsets.UTF_8).use(BufferedReader::readText)
                JSONObject(raw)
            } else {
                val errBody = readErrorStream(conn)
                val msg = extractErrorMessage(errBody, code)
                Log.w(TAG, "Gemini REST $modelName failed ($code): $msg")
                throw GeminiHttpException(code, msg)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun extractText(root: JSONObject): String {
        val candidates = root.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val text = part.optString("text", "")
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    private fun extractAudio(root: JSONObject): RestAudioResult {
        val candidates = root.optJSONArray("candidates")
            ?: throw IllegalStateException("AI থেকে কোনো অডিও রেসপন্স পাওয়া যায়নি।")
        val first = candidates.optJSONObject(0)
            ?: throw IllegalStateException("AI থেকে কোনো অডিও ক্যান্ডিডেট পাওয়া যায়নি।")
        val parts = first.optJSONObject("content")?.optJSONArray("parts")
            ?: throw IllegalStateException("ভয়েস অডিও ডেটা খালি।")

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
            if (inlineData != null) {
                val b64 = inlineData.optString("data", "")
                val mime = inlineData.optString("mimeType", inlineData.optString("mime_type", "audio/L16;rate=24000"))
                if (b64.isNotEmpty()) {
                    return RestAudioResult(
                        audioBytes = Base64.decode(b64, Base64.DEFAULT),
                        mimeType = mime,
                    )
                }
            }
        }
        throw IllegalStateException("AI রেসপন্সে অডিও বাইট পাওয়া যায়নি।")
    }

    private fun readErrorStream(conn: HttpURLConnection): String {
        val stream = conn.errorStream ?: return ""
        return try {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use(BufferedReader::readText)
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractErrorMessage(errBody: String, statusCode: Int): String {
        if (errBody.isBlank()) return "HTTP $statusCode ত্রুটি"
        return try {
            val errObj = JSONObject(errBody).optJSONObject("error")
            val message = errObj?.optString("message", "").orEmpty()
            val status = errObj?.optString("status", "").orEmpty()
            listOf(status, message).filter { it.isNotBlank() }.joinToString(": ")
                .ifBlank { "HTTP $statusCode ত্রুটি" }
        } catch (_: Exception) {
            errBody.take(240)
        }
    }
}
