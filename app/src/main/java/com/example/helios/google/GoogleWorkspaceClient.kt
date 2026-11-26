package com.example.helios.google

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val modifiedTime: String
)

data class DriveConversionResult(
    val fileId: String,
    val name: String,
    val mimeType: String,
    val webViewLink: String
)

data class GmailMessageSummary(
    val id: String,
    val subject: String,
    val from: String,
    val snippet: String,
    val date: String
)

data class GmailFullMessageSummary(
    val id: String,
    val subject: String,
    val from: String,
    val date: String,
    val snippet: String,
    val bodyPreview: String
)

data class CalendarEventItem(
    val id: String,
    val summary: String,
    val startTime: String,
    val endTime: String,
    val location: String
)

/**
 * Real OkHttp REST client for Google Drive v3, Gmail v1, Calendar v3, and OAuth UserInfo
 * authenticated with the AuthorizationClient OAuth Bearer token.
 */
class GoogleWorkspaceClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchUserInfo(accessToken: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://www.googleapis.com/oauth2/v3/userinfo")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("UserInfo HTTP ${resp.code}: $body")
            val json = JSONObject(body)
            json.optString("email", "") to json.optString("name", "")
        }
    }

    // --- GOOGLE DRIVE ---
    suspend fun listDriveFiles(accessToken: String, query: String = ""): List<DriveFileItem> =
        withContext(Dispatchers.IO) {
            val qParam = if (query.isNotBlank()) {
                val safe = query.replace("'", "\\'")
                "&q=" + URLEncoder.encode("trashed = false and name contains '$safe'", "UTF-8")
            } else {
                "&q=" + URLEncoder.encode("trashed = false", "UTF-8")
            }
            val url = "https://www.googleapis.com/drive/v3/files?pageSize=12&fields=files(id,name,mimeType,modifiedTime)$qParam"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Drive HTTP ${resp.code}: ${body.take(200)}")
                val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
                (0 until files.length()).map { i ->
                    val f = files.getJSONObject(i)
                    DriveFileItem(
                        id = f.getString("id"),
                        name = f.getString("name"),
                        mimeType = f.optString("mimeType", ""),
                        modifiedTime = f.optString("modifiedTime", "")
                    )
                }
            }
        }

    suspend fun readDriveFileText(accessToken: String, fileId: String, mimeType: String): String =
        withContext(Dispatchers.IO) {
            val url = if (mimeType.startsWith("application/vnd.google-apps.")) {
                "https://www.googleapis.com/drive/v3/files/$fileId/export?mimeType=text/plain"
            } else {
                "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Drive Read HTTP ${resp.code}: ${body.take(200)}")
                body.take(16_000)
            }
        }

    suspend fun searchDriveMedia(
        accessToken: String,
        query: String = "",
        mimePrefix: String = "image/"
    ): List<DriveFileItem> = withContext(Dispatchers.IO) {
        val safeName = query.replace("'", "\\'")
        val mimeClause = if (mimePrefix.isNotBlank()) " and mimeType contains '$mimePrefix'" else ""
        val nameClause = if (safeName.isNotBlank()) " and name contains '$safeName'" else ""
        val qParam = "&q=" + URLEncoder.encode("trashed = false$mimeClause$nameClause", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?pageSize=12&fields=files(id,name,mimeType,modifiedTime)$qParam"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Drive Media HTTP ${resp.code}: ${body.take(200)}")
            val files = JSONObject(body).optJSONArray("files") ?: JSONArray()
            (0 until files.length()).map { i ->
                val f = files.getJSONObject(i)
                DriveFileItem(
                    id = f.getString("id"),
                    name = f.getString("name"),
                    mimeType = f.optString("mimeType", ""),
                    modifiedTime = f.optString("modifiedTime", "")
                )
            }
        }
    }

    suspend fun downloadDriveFileBytes(accessToken: String, fileId: String): ByteArray =
        withContext(Dispatchers.IO) {
            val url = "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty().take(200)
                    throw IllegalStateException("Drive Download HTTP ${resp.code}: $err")
                }
                resp.body?.bytes() ?: throw IllegalStateException("Empty Drive media body")
            }
        }

    suspend fun convertCsvToGoogleSheet(
        accessToken: String,
        title: String,
        csvBytes: ByteArray
    ): DriveConversionResult = uploadMultipartConvertToWorkspace(
        accessToken = accessToken,
        title = title.removeSuffix(".csv"),
        targetWorkspaceMimeType = "application/vnd.google-apps.spreadsheet",
        sourceMediaMimeType = "text/csv",
        mediaBytes = csvBytes
    )

    suspend fun convertMarkdownToGoogleDoc(
        accessToken: String,
        title: String,
        htmlContent: String
    ): DriveConversionResult = uploadMultipartConvertToWorkspace(
        accessToken = accessToken,
        title = title.removeSuffix(".md").removeSuffix(".html"),
        targetWorkspaceMimeType = "application/vnd.google-apps.document",
        sourceMediaMimeType = "text/html",
        mediaBytes = htmlContent.toByteArray(Charsets.UTF_8)
    )

    suspend fun uploadMultipartConvertToWorkspace(
        accessToken: String,
        title: String,
        targetWorkspaceMimeType: String,
        sourceMediaMimeType: String,
        mediaBytes: ByteArray
    ): DriveConversionResult = withContext(Dispatchers.IO) {
        val boundary = "helios_drive_boundary_${System.currentTimeMillis()}"
        val metadataJson = JSONObject().apply {
            put("name", title.ifBlank { "Helios_Artifact" })
            put("mimeType", targetWorkspaceMimeType)
        }.toString()

        val prefix = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadataJson).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(sourceMediaMimeType).append("\r\n\r\n")
        }.toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val fullBody = ByteArray(prefix.size + mediaBytes.size + suffix.size)
        System.arraycopy(prefix, 0, fullBody, 0, prefix.size)
        System.arraycopy(mediaBytes, 0, fullBody, prefix.size, mediaBytes.size)
        System.arraycopy(suffix, 0, fullBody, prefix.size + mediaBytes.size, suffix.size)

        val req = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,webViewLink")
            .header("Authorization", "Bearer $accessToken")
            .post(fullBody.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Drive Convert HTTP ${resp.code}: ${body.take(220)}")
            }
            val json = JSONObject(body)
            val id = json.getString("id")
            DriveConversionResult(
                fileId = id,
                name = json.optString("name", title),
                mimeType = json.optString("mimeType", targetWorkspaceMimeType),
                webViewLink = json.optString("webViewLink", "https://drive.google.com/file/d/$id/view")
            )
        }
    }

    // --- GMAIL ---
    suspend fun listGmailMessages(accessToken: String, query: String = "", maxResults: Int = 8): List<GmailMessageSummary> =
        withContext(Dispatchers.IO) {
            val q = if (query.isNotBlank()) "&q=" + URLEncoder.encode(query, "UTF-8") else ""
            val listUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=$maxResults$q"
            val listReq = Request.Builder()
                .url(listUrl)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val ids = client.newCall(listReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Gmail HTTP ${resp.code}: ${body.take(200)}")
                val arr = JSONObject(body).optJSONArray("messages") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
            }

            ids.mapNotNull { id ->
                runCatching {
                    val msgUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages/$id?format=metadata&metadataHeaders=Subject&metadataHeaders=From&metadataHeaders=Date"
                    val msgReq = Request.Builder()
                        .url(msgUrl)
                        .header("Authorization", "Bearer $accessToken")
                        .get()
                        .build()
                    client.newCall(msgReq).execute().use { r ->
                        if (!r.isSuccessful) return@runCatching null
                        val obj = JSONObject(r.body?.string().orEmpty())
                        val headers = obj.optJSONObject("payload")?.optJSONArray("headers") ?: JSONArray()
                        var subject = "(no subject)"
                        var from = ""
                        var date = ""
                        for (i in 0 until headers.length()) {
                            val h = headers.getJSONObject(i)
                            when (h.optString("name")) {
                                "Subject" -> subject = h.optString("value", subject)
                                "From" -> from = h.optString("value", "")
                                "Date" -> date = h.optString("value", "")
                            }
                        }
                        GmailMessageSummary(
                            id = id,
                            subject = subject,
                            from = from,
                            snippet = obj.optString("snippet", ""),
                            date = date
                        )
                    }
                }.getOrNull()
            }
        }

    /**
     * Coarse-grained parallel Gmail sweep: fetches message IDs + full text previews up to 25 emails
     * in one single deterministic tool invocation.
     */
    suspend fun searchAndFetchGmailMessages(
        accessToken: String,
        query: String = "",
        maxResults: Int = 20
    ): List<GmailFullMessageSummary> = withContext(Dispatchers.IO) {
        val capped = maxResults.coerceIn(1, 25)
        val q = if (query.isNotBlank()) "&q=" + URLEncoder.encode(query, "UTF-8") else ""
        val listUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=$capped$q"
        val listReq = Request.Builder()
            .url(listUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val ids = client.newCall(listReq).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Gmail HTTP ${resp.code}: ${body.take(200)}")
            val arr = JSONObject(body).optJSONArray("messages") ?: JSONArray()
            (0 until arr.length()).map { arr.getJSONObject(it).getString("id") }
        }

        val gate = Semaphore(6)
        coroutineScope {
            ids.map { id ->
                async {
                    gate.withPermit {
                        runCatching {
                            val msgUrl = "https://gmail.googleapis.com/gmail/v1/users/me/messages/$id?format=full"
                            val msgReq = Request.Builder()
                                .url(msgUrl)
                                .header("Authorization", "Bearer $accessToken")
                                .get()
                                .build()
                            client.newCall(msgReq).execute().use { r ->
                                if (!r.isSuccessful) return@runCatching null
                                val obj = JSONObject(r.body?.string().orEmpty())
                                val payload = obj.optJSONObject("payload")
                                val headers = payload?.optJSONArray("headers") ?: JSONArray()
                                var subject = "(no subject)"
                                var from = ""
                                var date = ""
                                for (i in 0 until headers.length()) {
                                    val h = headers.getJSONObject(i)
                                    when (h.optString("name")) {
                                        "Subject" -> subject = h.optString("value", subject)
                                        "From" -> from = h.optString("value", "")
                                        "Date" -> date = h.optString("value", "")
                                    }
                                }
                                val bodyText = extractPlainBodyFromPayload(payload)
                                    .ifBlank { obj.optString("snippet", "") }
                                    .take(900)
                                GmailFullMessageSummary(
                                    id = id,
                                    subject = subject,
                                    from = from,
                                    date = date,
                                    snippet = obj.optString("snippet", ""),
                                    bodyPreview = bodyText
                                )
                            }
                        }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun extractPlainBodyFromPayload(payload: JSONObject?): String {
        if (payload == null) return ""
        val mime = payload.optString("mimeType", "")
        val directData = payload.optJSONObject("body")?.optString("data", "").orEmpty()
        if (directData.isNotBlank() && (mime.startsWith("text/plain") || mime.isBlank())) {
            val decoded = runCatching {
                String(Base64.decode(directData, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")
            if (decoded.isNotBlank()) return decoded
        }
        val parts = payload.optJSONArray("parts") ?: return ""
        for (i in 0 until parts.length()) {
            val sub = extractPlainBodyFromPayload(parts.optJSONObject(i))
            if (sub.isNotBlank()) return sub
        }
        return ""
    }

    suspend fun createGmailDraft(
        accessToken: String,
        to: String,
        subject: String,
        bodyText: String
    ): String = withContext(Dispatchers.IO) {
        val rawMime = "To: $to\r\nSubject: $subject\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n$bodyText"
        val encoded = Base64.encodeToString(
            rawMime.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        val payload = JSONObject().apply {
            put("message", JSONObject().apply { put("raw", encoded) })
        }.toString()

        val req = Request.Builder()
            .url("https://gmail.googleapis.com/gmail/v1/users/me/drafts")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(jsonType))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Gmail Draft HTTP ${resp.code}: ${body.take(200)}")
            JSONObject(body).optString("id", "created")
        }
    }

    // --- GOOGLE CALENDAR ---
    suspend fun listUpcomingEvents(accessToken: String, maxResults: Int = 10): List<CalendarEventItem> =
        withContext(Dispatchers.IO) {
            val nowIso = java.time.Instant.now().toString()
            val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events?maxResults=$maxResults&singleEvents=true&orderBy=startTime&timeMin=" +
                URLEncoder.encode(nowIso, "UTF-8")
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Calendar HTTP ${resp.code}: ${body.take(200)}")
                val items = JSONObject(body).optJSONArray("items") ?: JSONArray()
                (0 until items.length()).map { i ->
                    val ev = items.getJSONObject(i)
                    val start = ev.optJSONObject("start")
                    val end = ev.optJSONObject("end")
                    CalendarEventItem(
                        id = ev.getString("id"),
                        summary = ev.optString("summary", "(Untitled event)"),
                        startTime = start?.optString("dateTime", start.optString("date", "")) ?: "",
                        endTime = end?.optString("dateTime", end.optString("date", "")) ?: "",
                        location = ev.optString("location", "")
                    )
                }
            }
        }

    suspend fun createCalendarEvent(
        accessToken: String,
        summary: String,
        startIso: String,
        endIso: String,
        description: String = ""
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("summary", summary)
            if (description.isNotBlank()) put("description", description)
            put("start", JSONObject().apply { put("dateTime", startIso) })
            put("end", JSONObject().apply { put("dateTime", endIso) })
        }.toString()

        val req = Request.Builder()
            .url("https://www.googleapis.com/calendar/v3/calendars/primary/events")
            .header("Authorization", "Bearer $accessToken")
            .post(payload.toRequestBody(jsonType))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Calendar Create HTTP ${resp.code}: ${body.take(200)}")
            JSONObject(body).optString("htmlLink", JSONObject(body).optString("id", "created"))
        }
    }
}
