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
                        "এই HTML ফাইলটি বড় (GitHub ইনপুট সীমা ৬৫ KB)। '৩. আপলোড ও রেন্ডার শুরু করুন' বাটন ব্যবহার করুন।"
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
            } else if (code == 404) {
                Result.failure(
                    IllegalStateException(
                        "HTTP 404: '${settings.githubOwner.trim()}/${settings.githubRepo.trim()}' রিপোর '${settings.githubBranch.ifBlank { "main" }}' ব্রাঞ্চে '.github/workflows/${settings.githubWorkflowFile.trim()}' ফাইলটি পাওয়া যায়নি! নিচের 'রিপো অটো-সেটআপ' বাটনে চাপুন।"
                    )
                )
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
                            runNumber = item.optInt("run_number", 0),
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

    suspend fun cancelGitHubWorkflowRun(
        settings: CloudRenderSettings,
        githubToken: String,
        runId: Long,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!settings.isGitHubConfigured) {
            return@withContext Result.failure(
                IllegalStateException("সেটিংস থেকে আগে GitHub Owner ও Repo নাম সেট করুন।")
            )
        }
        val token = githubToken.trim()
        if (token.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("রেন্ডার ক্যানসেল করতে GitHub Token সেভ থাকতে হবে।")
            )
        }
        if (runId <= 0L) {
            return@withContext Result.failure(
                IllegalStateException("ক্যানসেল করার জন্য সঠিক রেন্ডার আইডি পাওয়া যায়নি।")
            )
        }

        val url = "https://api.github.com/repos/${settings.githubOwner.trim()}/${settings.githubRepo.trim()}/actions/runs/$runId/cancel"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = false
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            val code = conn.responseCode
            when (code) {
                in 200..299 -> Result.success("চলমান রেন্ডার ক্যানসেল করার অনুরোধ পাঠানো হয়েছে!")
                409 -> Result.failure(IllegalStateException("এই রেন্ডারটি ইতিমধ্যেই শেষ হয়ে গেছে বা আর ক্যানসেল করা যাবে না।"))
                403 -> Result.failure(IllegalStateException("অনুমতি নেই (HTTP 403): GitHub Token-এ 'Actions: Read and write' পারমিশন চালু করুন।"))
                404 -> Result.failure(IllegalStateException("HTTP 404: রেন্ডার রানটি GitHub-এ পাওয়া যায়নি।"))
                else -> {
                    val errRaw = conn.errorStream?.let {
                        BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                    }.orEmpty()
                    Result.failure(IllegalStateException("ক্যানসেল ব্যর্থ (HTTP $code): ${errRaw.take(140)}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("ক্যানসেল ব্যর্থ: ${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"}"))
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Uploads or replaces a file (e.g. cloud-render/audio.mp3 or cloud-render/scene.html)
     * directly in the user's GitHub repository via the official Contents REST API.
     * Supports files up to ~20 MB — completely bypassing the 65 KB workflow_dispatch input cap.
     */
    suspend fun uploadFileToGitHubRepo(
        settings: CloudRenderSettings,
        githubToken: String,
        repoPath: String,
        fileBytes: ByteArray,
        commitMessage: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!settings.isGitHubConfigured) {
            return@withContext Result.failure(
                IllegalStateException("সেটিংস থেকে আগে GitHub Owner ও Repo নাম সেট করুন।")
            )
        }
        val token = githubToken.trim()
        if (token.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("আগে আপনার GitHub Token সেভ করুন (Contents: Read and write পারমিশনসহ)।")
            )
        }
        if (fileBytes.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("ফাইলটি খালি।"))
        }
        val maxBytes = 20L * 1024L * 1024L
        if (fileBytes.size > maxBytes) {
            return@withContext Result.failure(
                IllegalStateException("ফাইলটি ২০ MB-এর বড় (${fileBytes.size / (1024 * 1024)} MB)। ছোট MP3/HTML ফাইল ব্যবহার করুন।")
            )
        }

        val cleanPath = repoPath.trimStart('/')
        val branch = settings.githubBranch.ifBlank { "main" }
        val apiUrl = "https://api.github.com/repos/${settings.githubOwner.trim()}/${settings.githubRepo.trim()}/contents/$cleanPath"

        // Step 1: check if file already exists to retrieve its SHA for updating
        var existingSha: String? = null
        var getConn: HttpURLConnection? = null
        try {
            getConn = (URL("$apiUrl?ref=$branch").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            }
            if (getConn.responseCode in 200..299) {
                val raw = BufferedReader(InputStreamReader(getConn.inputStream, Charsets.UTF_8)).use { it.readText() }
                existingSha = JSONObject(raw).optString("sha").takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            // File may not exist yet or transient error; PUT below will report real error if any
        } finally {
            getConn?.disconnect()
        }

        // Step 2: upload base64 content
        val contentB64 = Base64.encodeToString(fileBytes, Base64.NO_WRAP)
        val body = JSONObject()
            .put("message", commitMessage)
            .put("content", contentB64)
            .put("branch", branch)
        if (!existingSha.isNullOrBlank()) {
            body.put("sha", existingSha)
        }

        var putConn: HttpURLConnection? = null
        try {
            putConn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                connectTimeout = 25_000
                readTimeout = 90_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(putConn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }
            val code = putConn.responseCode
            if (code in 200..299) {
                Result.success("'$cleanPath' GitHub রিপোতে সফলভাবে আপলোড হয়েছে!")
            } else if (code == 403) {
                val hint = if (cleanPath.startsWith(".github/workflows/")) {
                    "অনুমতি নেই (HTTP 403): GitHub Token-এ 'workflow' (Classic) অথবা 'Workflows: Read and write' ও 'Contents: Read and write' পারমিশন চালু করুন।"
                } else {
                    "অনুমতি নেই (HTTP 403): GitHub Token-এ 'Contents: Read and write' (বা Classic-এ 'repo') পারমিশন চালু করুন।"
                }
                Result.failure(IllegalStateException(hint))
            } else if (code == 404) {
                Result.failure(
                    IllegalStateException(
                        "HTTP 404: '${settings.githubOwner.trim()}/${settings.githubRepo.trim()}' রিপো বা ব্রাঞ্চ '${branch}' পাওয়া যায়নি। Owner, Repo নাম ও Token পারমিশন যাচাই করুন।"
                    )
                )
            } else {
                val errRaw = putConn.errorStream?.let {
                    BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                }.orEmpty()
                Result.failure(IllegalStateException("GitHub আপলোড HTTP $code: ${errRaw.take(160)}"))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("আপলোড ব্যর্থ: ${e.localizedMessage ?: "নেটওয়ার্ক ত্রুটি"}"))
        } finally {
            putConn?.disconnect()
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
