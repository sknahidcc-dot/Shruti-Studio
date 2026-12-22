package com.example.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

private const val GROQ_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions"
private const val OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
private const val ANTHROPIC_ENDPOINT = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2023-06-01"

/**
 * Direct REST client for Groq, OpenRouter, and Anthropic Claude APIs.
 * Gemini calls continue using DirectGeminiRestClient (supporting native audio/TTS/multimodal).
 */
object MultiProviderAiClient {

    suspend fun testApiKey(
        provider: AiProvider,
        apiKey: String,
        modelName: String = provider.defaultModelId,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (provider == AiProvider.GEMINI) {
            return@withContext DirectGeminiRestClient.testApiKey(apiKey)
        }
        try {
            val reply = generateText(
                provider = provider,
                apiKey = apiKey,
                modelName = modelName,
                promptText = "Reply with only: OK",
                systemPrompt = "",
                maxTokens = 16,
                timeoutMs = 20_000,
            )
            if (reply.isNotBlank()) {
                Result.success("${provider.shortLabel} API Key সক্রিয় ও কাজ করছে!")
            } else {
                Result.failure(IllegalStateException("${provider.shortLabel} থেকে খালি উত্তর এসেছে।"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateText(
        provider: AiProvider,
        apiKey: String,
        modelName: String,
        promptText: String,
        systemPrompt: String = "",
        maxTokens: Int = 8192,
        timeoutMs: Int = 90_000,
    ): String = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotEmpty()) { "${provider.shortLabel} API Key খালি।" }
        val resolvedModel = AiProvider.migrateLegacyModelId(provider, modelName)

        when (provider) {
            AiProvider.GEMINI -> {
                val combined = if (systemPrompt.isNotBlank()) "$systemPrompt\n\n$promptText" else promptText
                DirectGeminiRestClient.generatePlainText(
                    apiKey = cleanKey,
                    modelName = resolvedModel,
                    promptText = combined,
                    timeoutMs = timeoutMs,
                )
            }
            AiProvider.GROQ -> callOpenAiCompatible(
                endpoint = GROQ_ENDPOINT,
                apiKey = cleanKey,
                modelName = resolvedModel,
                promptText = promptText,
                systemPrompt = systemPrompt,
                maxTokens = maxTokens,
                timeoutMs = timeoutMs,
                extraHeaders = emptyMap(),
            )
            AiProvider.OPENROUTER -> callOpenAiCompatible(
                endpoint = OPENROUTER_ENDPOINT,
                apiKey = cleanKey,
                modelName = resolvedModel,
                promptText = promptText,
                systemPrompt = systemPrompt,
                maxTokens = maxTokens,
                timeoutMs = timeoutMs,
                extraHeaders = mapOf(
                    "HTTP-Referer" to "https://shruti-studio.local",
                    "X-Title" to "Shruti Studio",
                ),
            )
            AiProvider.CLAUDE -> callAnthropicMessages(
                apiKey = cleanKey,
                modelName = resolvedModel,
                promptText = promptText,
                systemPrompt = systemPrompt,
                maxTokens = maxTokens.coerceAtMost(8192),
                timeoutMs = timeoutMs,
            )
        }
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        modelName: String,
        promptText: String,
        systemPrompt: String,
        maxTokens: Int,
        timeoutMs: Int,
        extraHeaders: Map<String, String>,
    ): String {
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        messages.put(JSONObject().put("role", "user").put("content", promptText))

        val body = JSONObject()
            .put("model", modelName)
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .put("temperature", 0.55)

        val response = postJson(
            endpoint = endpoint,
            body = body,
            headers = buildMap {
                put("Content-Type", "application/json; charset=UTF-8")
                put("Authorization", "Bearer $apiKey")
                putAll(extraHeaders)
            },
            timeoutMs = timeoutMs,
        )
        val choices = response.optJSONArray("choices") ?: return ""
        val first = choices.optJSONObject(0) ?: return ""
        val message = first.optJSONObject("message") ?: return ""
        return message.optString("content", "").trim()
    }

    private fun callAnthropicMessages(
        apiKey: String,
        modelName: String,
        promptText: String,
        systemPrompt: String,
        maxTokens: Int,
        timeoutMs: Int,
    ): String {
        val body = JSONObject()
            .put("model", modelName)
            .put("max_tokens", maxTokens)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", promptText)
                )
            )
        if (systemPrompt.isNotBlank()) {
            body.put("system", systemPrompt)
        }

        val response = postJson(
            endpoint = ANTHROPIC_ENDPOINT,
            body = body,
            headers = mapOf(
                "Content-Type" to "application/json; charset=UTF-8",
                "x-api-key" to apiKey,
                "anthropic-version" to ANTHROPIC_VERSION,
            ),
            timeoutMs = timeoutMs,
        )
        val content = response.optJSONArray("content") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until content.length()) {
            val part = content.optJSONObject(i) ?: continue
            if (part.optString("type") == "text") {
                sb.append(part.optString("text", ""))
            }
        }
        return sb.toString().trim()
    }

    private fun postJson(
        endpoint: String,
        body: JSONObject,
        headers: Map<String, String>,
        timeoutMs: Int,
    ): JSONObject {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = timeoutMs
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                val msg = extractErrorMsg(raw, code)
                throw GeminiHttpException(code, msg)
            }
            JSONObject(raw)
        } finally {
            conn.disconnect()
        }
    }

    private fun extractErrorMsg(raw: String, code: Int): String {
        return try {
            val obj = JSONObject(raw)
            val errObj = obj.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: "HTTP $code: $raw"
        } catch (_: Exception) {
            "HTTP $code: ${raw.take(240)}"
        }
    }

    /**
     * Extracts a clean self-contained HTML/CSS/SVG animation document from an LLM reply,
     * stripping markdown code fences if present and wrapping bare SVG fragments safely.
     */
    fun extractHtmlDocument(rawOutput: String): String {
        val trimmed = rawOutput.trim()
        val fencedRegex = Regex("""```(?:html|svg|xml)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE)
        val candidate = fencedRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim() ?: trimmed

        if (candidate.contains("<html", ignoreCase = true) || candidate.contains("<!doctype html", ignoreCase = true)) {
            return ensureUtf8Viewport(candidate)
        }
        if (candidate.contains("<svg", ignoreCase = true)) {
            return """
                <!DOCTYPE html>
                <html lang="bn">
                <head>
                <meta charset="utf-8" />
                <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
                <style>
                html, body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; background:#0E1116; display:flex; align-items:center; justify-content:center; }
                svg { width:100%; height:100%; display:block; }
                </style>
                </head>
                <body>
                $candidate
                </body>
                </html>
            """.trimIndent()
        }
        return candidate
    }

    private fun ensureUtf8Viewport(html: String): String {
        if (html.contains("charset", ignoreCase = true)) return html
        return html.replaceFirst(
            Regex("""<head[^>]*>""", RegexOption.IGNORE_CASE),
            "$0\n<meta charset=\"utf-8\" />\n<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\" />",
        )
    }
}
