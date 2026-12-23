package com.example.data.cloud

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Real HTTPS client that dispatches 60 FPS cloud render jobs to GitHub Actions
 * or a custom cloud Webhook, keeping the user's weak phone completely idle.
 */
object CloudRenderClient {

    suspend fun triggerGitHubActionsWorkflow(
        settings: CloudRenderSettings,
        githubToken: String,
        projectTitle: String,
        aspectRatioKey: String,
        fps: Int,
        resolutionId: String,
        payloadJson: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!settings.isGitHubConfigured) {
            return@withContext Result.failure(
                IllegalStateException("সেটিংস থেকে GitHub Owner, Repo এবং Workflow ফাইল সেট করুন।")
            )
        }
        val token = githubToken.trim()
        if (token.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("সেটিংস থেকে আপনার GitHub Personal Access Token (actions:write) যোগ করুন।")
            )
        }

        val url = "https://api.github.com/repos/${settings.githubOwner.trim()}/${settings.githubRepo.trim()}/actions/workflows/${settings.githubWorkflowFile.trim()}/dispatches"
        val encodedPayload = if (payloadJson.isBlank()) {
            ""
        } else {
            val encoded = Base64.encodeToString(
                payloadJson.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP,
            )
            if (encoded.length > 58_000) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "এই HTML ফাইলটি বড় (GitHub ইনপুট সীমা ৬৫ KB)। এটি GitHub রিপোর cloud-render/scene.html ফাইলে আপলোড করে 'রিপো ফাইল রেন্ডার' চাপুন।"
                    )
                )
            }
            encoded
        }

        val inputs = JSONObject()
            .put("project_title", projectTitle.take(60))
            .put("aspect_ratio", aspectRatioKey)
            .put("fps", fps.toString())
            .put("resolution", resolutionId)
            .put("payload_b64", encodedPayload)

        val body = JSONObject()
            .put("ref", settings.githubBranch.ifBlank { "main" })
            .put("inputs", inputs)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = conn.responseCode
            if (code in 200..299) {
                Result.success("GitHub Actions ক্লাউডে ৬০ FPS রেন্ডার জব পাঠানো হয়েছে!")
            } else {
                val errRaw = conn.errorStream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                Result.failure(IllegalStateException("GitHub HTTP $code: ${errRaw.take(180)}"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("GitHub সংযোগ ব্যর্থ: ${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"}"))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchLatestGitHubRuns(
        settings: CloudRenderSettings,
        githubToken: String,
    ): Result<List<CloudJobStatus>> = withContext(Dispatchers.IO) {
        if (!settings.isGitHubConfigured) {
            return@withContext Result.failure(
                IllegalStateException("আগে GitHub Owner ও Repo সেটিংসে দিন।")
            )
        }
        val url = "https://api.github.com/repos/${settings.githubOwner.trim()}/${settings.githubRepo.trim()}/actions/runs?per_page=5"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                if (githubToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${githubToken.trim()}")
                }
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("GitHub স্ট্যাটাস HTTP $code"))
            }
            val runs = JSONObject(raw).optJSONArray("workflow_runs")
            val result = mutableListOf<CloudJobStatus>()
            if (runs != null) {
                for (i in 0 until runs.length()) {
                    val item = runs.optJSONObject(i) ?: continue
                    result.add(
                        CloudJobStatus(
                            runId = item.optLong("id", 0L),
                            title = item.optString("display_title", item.optString("name", "Cloud Render")),
                            status = item.optString("status", ""),
                            conclusion = item.optString("conclusion", "").takeUnless { it == "null" }.orEmpty(),
                            htmlUrl = item.optString("html_url", ""),
                            artifactsUrl = item.optString("artifacts_url", ""),
                            updatedAt = item.optString("updated_at", ""),
                        )
                    )
                }
            }
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("স্ট্যাটাস আনা যায়নি: ${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"}"))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun triggerCustomWebhook(
        webhookUrl: String,
        payloadJson: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanUrl = webhookUrl.trim()
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            return@withContext Result.failure(
                IllegalStateException("সেটিংস থেকে সঠিক Cloud Webhook URL (https://...) দিন।")
            )
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payloadJson)
                writer.flush()
            }
            val code = conn.responseCode
            if (code in 200..299) {
                Result.success("Cloud Webhook-এ ৬০ FPS রেন্ডার পে-লোড পাঠানো হয়েছে! (HTTP $code)")
            } else {
                Result.failure(IllegalStateException("Webhook HTTP $code ত্রুটি"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Webhook পাঠানো যায়নি: ${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"}"))
        } finally {
            conn?.disconnect()
        }
    }
}
