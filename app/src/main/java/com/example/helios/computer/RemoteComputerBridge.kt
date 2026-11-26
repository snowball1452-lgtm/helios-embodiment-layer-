package com.example.helios.computer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemoteCommandResult(
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val cwd: String = "~"
)

data class RemoteHealthStatus(
    val online: Boolean,
    val hostname: String = "",
    val osInfo: String = "",
    val error: String? = null
)

/**
 * HTTP/REST Companion Computer Bridge client for connecting Helios Agent
 * to an external Linux, macOS, or Docker companion host.
 */
class RemoteComputerBridge {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun checkHealth(baseUrl: String, bearerToken: String): RemoteHealthStatus =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) {
                return@withContext RemoteHealthStatus(false, error = "Bridge URL is empty")
            }
            val cleanUrl = baseUrl.trim().trimEnd('/')
            val req = Request.Builder()
                .url("$cleanUrl/health")
                .apply {
                    if (bearerToken.isNotBlank()) {
                        header("Authorization", "Bearer $bearerToken")
                    }
                }
                .get()
                .build()

            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext RemoteHealthStatus(
                            online = false,
                            error = "HTTP ${resp.code}: ${body.take(140)}"
                        )
                    }
                    val json = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
                    RemoteHealthStatus(
                        online = true,
                        hostname = json.optString("hostname", "companion-host"),
                        osInfo = json.optString("os", json.optString("status", "ok"))
                    )
                }
            } catch (e: Exception) {
                RemoteHealthStatus(false, error = e.localizedMessage ?: "Connection failed")
            }
        }

    suspend fun exec(
        baseUrl: String,
        bearerToken: String,
        command: String,
        cwd: String? = null
    ): RemoteCommandResult = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val payload = JSONObject().apply {
            put("command", command)
            if (!cwd.isNullOrBlank()) put("cwd", cwd)
        }.toString()

        val req = Request.Builder()
            .url("$cleanUrl/exec")
            .apply {
                if (bearerToken.isNotBlank()) header("Authorization", "Bearer $bearerToken")
            }
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Remote bridge HTTP ${resp.code}: ${body.take(240)}")
            }
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (json != null) {
                RemoteCommandResult(
                    stdout = json.optString("stdout", ""),
                    stderr = json.optString("stderr", ""),
                    exitCode = json.optInt("exit_code", json.optInt("exitCode", 0)),
                    cwd = json.optString("cwd", cwd ?: "~")
                )
            } else {
                RemoteCommandResult(stdout = body, stderr = "", exitCode = 0, cwd = cwd ?: "~")
            }
        }
    }

    suspend fun listRemoteFiles(
        baseUrl: String,
        bearerToken: String,
        path: String
    ): List<AgentFileEntry> = withContext(Dispatchers.IO) {
        val cleanUrl = baseUrl.trim().trimEnd('/')
        val req = Request.Builder()
            .url("$cleanUrl/files?path=${java.net.URLEncoder.encode(path, "UTF-8")}")
            .apply {
                if (bearerToken.isNotBlank()) header("Authorization", "Bearer $bearerToken")
            }
            .get()
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Remote files HTTP ${resp.code}: ${body.take(180)}")
            }
            val json = JSONObject(body)
            val arr = json.optJSONArray("entries") ?: return@withContext emptyList()
            (0 until arr.length()).map { i ->
                val item = arr.getJSONObject(i)
                AgentFileEntry(
                    name = item.getString("name"),
                    relativePath = item.optString("path", item.getString("name")),
                    isDirectory = item.optBoolean("is_dir", item.optBoolean("isDirectory", false)),
                    sizeBytes = item.optLong("size", 0L),
                    lastModifiedMs = item.optLong("mtime_ms", System.currentTimeMillis())
                )
            }
        }
    }
}
