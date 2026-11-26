package com.example.helios.ai

import com.example.helios.agent.HeliosToolSchemas
import com.example.helios.agent.ParsedToolCall
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.security.MissingVaultKeyException
import com.example.helios.security.VaultAliases
import com.example.helios.substrate.Blake3
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class OllamaModelInfo(
    val name: String,
    val sizeBytes: Long,
    val parameterSize: String = "",
    val quantization: String = ""
)

data class OllamaHealthStatus(
    val reachable: Boolean,
    val version: String = "",
    val models: List<OllamaModelInfo> = emptyList(),
    val latencyMs: Long = 0L,
    val isCloud: Boolean = false,
    val error: String? = null
)

data class ChatTurn(
    val role: String,
    val content: String,
    val toolName: String? = null,
    val nativeToolCalls: List<ParsedToolCall> = emptyList()
)

sealed class LlmStreamEvent {
    data class TextChunk(val text: String) : LlmStreamEvent()
    data class ToolCallEmitted(val toolCall: ParsedToolCall) : LlmStreamEvent()
}

class QuotaOrRateLimitException(
    val httpCode: Int,
    val model: String,
    val providerKind: String,
    message: String
) : IllegalStateException(message)

data class WebSearchResult(
    val title: String,
    val url: String,
    val content: String
)

data class WebSearchResponse(
    val query: String,
    val provider: String,
    val answerSummary: String = "",
    val results: List<WebSearchResult> = emptyList()
)

data class WebFetchResponse(
    val url: String,
    val provider: String,
    val title: String,
    val content: String,
    val links: List<String> = emptyList()
)

/**
 * Streaming NDJSON client for both Local/LAN Ollama (`http://...`) and Ollama Cloud (`https://ollama.com/api`).
 * Uses [AuthWalletInterceptor] so Bearer tokens are injected exclusively at the HTTP transport boundary
 * AFTER [computePreAuthWitnessHex] hashes the clean model + payload request.
 */
class OllamaClient(
    authWalletInterceptor: AuthWalletInterceptor? = null
) {
    private val client = OkHttpClient.Builder().apply {
        if (authWalletInterceptor != null) {
            addInterceptor(authWalletInterceptor)
        }
        connectTimeout(8, TimeUnit.SECONDS)
        readTimeout(60, TimeUnit.SECONDS)
        writeTimeout(15, TimeUnit.SECONDS)
    }.build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildEndpoint(baseUrl: String, endpoint: String): String {
        val clean = baseUrl.trim().trimEnd('/')
        return if (clean.endsWith("/api", ignoreCase = true)) {
            "$clean/$endpoint"
        } else {
            "$clean/api/$endpoint"
        }
    }

    fun computePreAuthWitnessHex(model: String, payloadJson: String): String =
        Blake3.toHex(Blake3.hash("OLLAMA_PRE_AUTH|$model|$payloadJson".toByteArray(Charsets.UTF_8))).take(24)

    suspend fun probeServer(baseUrl: String, useCloudAuth: Boolean = false): OllamaHealthStatus =
        withContext(Dispatchers.IO) {
            val clean = baseUrl.trim().trimEnd('/')
            if (clean.isBlank()) {
                return@withContext OllamaHealthStatus(false, isCloud = useCloudAuth, error = "Ollama URL is empty")
            }
            val startMs = System.currentTimeMillis()
            try {
                val versionBuilder = Request.Builder().url(buildEndpoint(clean, "version")).get()
                if (useCloudAuth) {
                    versionBuilder.header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
                }
                val version = runCatching {
                    client.newCall(versionBuilder.build()).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            runCatching { JSONObject(body).optString("version", "ok") }.getOrDefault("ok")
                        } else ""
                    }
                }.getOrDefault("")

                val tagsBuilder = Request.Builder().url(buildEndpoint(clean, "tags")).get()
                if (useCloudAuth) {
                    tagsBuilder.header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
                    tagsBuilder.header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
                }

                client.newCall(tagsBuilder.build()).execute().use { resp ->
                    val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext OllamaHealthStatus(
                            reachable = false,
                            latencyMs = latency,
                            isCloud = useCloudAuth,
                            error = "HTTP ${resp.code} from /api/tags"
                        )
                    }
                    val root = JSONObject(body)
                    val modelsArr = root.optJSONArray("models") ?: JSONArray()
                    val models = (0 until modelsArr.length()).map { idx ->
                        val m = modelsArr.getJSONObject(idx)
                        val details = m.optJSONObject("details")
                        OllamaModelInfo(
                            name = m.getString("name"),
                            sizeBytes = m.optLong("size", 0L),
                            parameterSize = details?.optString("parameter_size", "").orEmpty(),
                            quantization = details?.optString("quantization_level", "").orEmpty()
                        )
                    }
                    OllamaHealthStatus(
                        reachable = true,
                        version = version.ifBlank { if (useCloudAuth) "cloud" else "local" },
                        models = models,
                        latencyMs = latency,
                        isCloud = useCloudAuth
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: MissingVaultKeyException) {
                OllamaHealthStatus(
                    reachable = false,
                    isCloud = useCloudAuth,
                    error = "Vault key missing for ${e.label}"
                )
            } catch (e: Exception) {
                OllamaHealthStatus(
                    reachable = false,
                    isCloud = useCloudAuth,
                    error = e.localizedMessage ?: "Cannot reach Ollama at $clean"
                )
            }
        }

    fun streamChat(
        baseUrl: String,
        model: String,
        systemPrompt: String,
        messages: List<ChatTurn>,
        useCloudAuth: Boolean = false,
        onPreAuthWitness: ((String) -> Unit)? = null
    ): Flow<String> = flow {
        streamChatWithTools(
            baseUrl = baseUrl,
            model = model,
            systemPrompt = systemPrompt,
            messages = messages,
            toolsJson = null,
            useCloudAuth = useCloudAuth,
            onPreAuthWitness = onPreAuthWitness
        ).collect { ev ->
            if (ev is LlmStreamEvent.TextChunk) emit(ev.text)
        }
    }

    fun streamChatWithTools(
        baseUrl: String,
        model: String,
        systemPrompt: String,
        messages: List<ChatTurn>,
        toolsJson: JSONArray? = null,
        useCloudAuth: Boolean = false,
        onPreAuthWitness: ((String) -> Unit)? = null
    ): Flow<LlmStreamEvent> = flow {
        val clean = baseUrl.trim().trimEnd('/')
        require(clean.isNotBlank()) { "Ollama URL is not configured" }
        require(model.isNotBlank()) { "Ollama model is not selected" }

        val msgArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            })
            for (turn in messages) {
                put(JSONObject().apply {
                    put("role", turn.role)
                    put("content", turn.content)
                    if (!turn.toolName.isNullOrBlank()) {
                        put("tool_name", turn.toolName)
                    }
                    if (turn.nativeToolCalls.isNotEmpty()) {
                        put("tool_calls", JSONArray().apply {
                            turn.nativeToolCalls.forEach { tc ->
                                put(JSONObject().apply {
                                    put("function", JSONObject().apply {
                                        put("name", tc.toolName)
                                        put("arguments", tc.args)
                                    })
                                })
                            }
                        })
                    }
                })
            }
        }

        suspend fun executeChatStream(includeTools: Boolean): Boolean {
            val payload = JSONObject().apply {
                put("model", model)
                put("messages", msgArray)
                put("stream", true)
                if (includeTools && toolsJson != null && toolsJson.length() > 0) {
                    put("tools", toolsJson)
                }
            }.toString()

            val preAuthHash = computePreAuthWitnessHex(model, payload)
            onPreAuthWitness?.invoke(preAuthHash)

            val reqBuilder = Request.Builder()
                .url(buildEndpoint(clean, "chat"))
                .post(payload.toRequestBody(jsonMediaType))

            val isCloudTarget = useCloudAuth || clean.contains("ollama.com", ignoreCase = true)
            if (isCloudTarget) {
                reqBuilder.header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
                reqBuilder.header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
            }

            try {
                withTimeout(60_000L) {
                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            val errBody = resp.body?.string().orEmpty().take(240)
                            if (includeTools && resp.code == 400 && errBody.contains("does not support tools", ignoreCase = true)) {
                                return@withTimeout false
                            }
                            if (resp.code == 429 || resp.code == 403 || resp.code == 503 || resp.code == 529) {
                                throw QuotaOrRateLimitException(
                                    httpCode = resp.code,
                                    model = model,
                                    providerKind = if (isCloudTarget) "OLLAMA_CLOUD" else "LOCAL_OLLAMA",
                                    message = "Ollama HTTP ${resp.code}: $errBody"
                                )
                            }
                            throw IllegalStateException("Ollama HTTP ${resp.code}: $errBody")
                        }
                    val body = resp.body ?: throw IllegalStateException("Empty Ollama response body")
                    BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isBlank()) continue
                            val obj = JSONObject(line)
                            if (obj.has("error")) {
                                throw IllegalStateException(obj.getString("error"))
                            }
                            val msgObj = obj.optJSONObject("message")
                            val token = msgObj?.optString("content").orEmpty()
                            if (token.isNotEmpty()) {
                                emit(LlmStreamEvent.TextChunk(token))
                            }
                            val toolCallsArr = msgObj?.optJSONArray("tool_calls")
                            if (toolCallsArr != null) {
                                parseOllamaToolCalls(toolCallsArr).forEach { parsed ->
                                    emit(LlmStreamEvent.ToolCallEmitted(parsed))
                                }
                            }
                            if (obj.optBoolean("done", false)) break
                        }
                    }
                    true
                    }
                }
            } catch (e: TimeoutCancellationException) {
                throw QuotaOrRateLimitException(
                    httpCode = 504,
                    model = model,
                    providerKind = if (isCloudTarget) "OLLAMA_CLOUD" else "LOCAL_OLLAMA",
                    message = "Ollama timed out after 60s for $model"
                )
            }.let { completed ->
                return completed
            }
        }

        val okWithTools = executeChatStream(includeTools = toolsJson != null && toolsJson.length() > 0)
        if (!okWithTools) {
            executeChatStream(includeTools = false)
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        fun parseOllamaToolCalls(toolCallsArr: JSONArray): List<ParsedToolCall> {
            val out = mutableListOf<ParsedToolCall>()
            for (i in 0 until toolCallsArr.length()) {
                val entry = toolCallsArr.optJSONObject(i) ?: continue
                val fn = entry.optJSONObject("function") ?: entry
                val rawName = fn.optString("name", "").ifBlank { continue }
                val rawArgs = fn.opt("arguments")
                val argsObj = when (rawArgs) {
                    is JSONObject -> rawArgs
                    is String -> runCatching { JSONObject(rawArgs) }.getOrElse { JSONObject() }
                    else -> JSONObject()
                }
                out += ParsedToolCall(
                    toolName = HeliosToolSchemas.normalizeToolName(rawName),
                    args = argsObj
                )
            }
            return out
        }
    }

    /**
     * Optional fast Ollama `/api/embed` probe returning a 768-D embedding when an embedding-capable
     * model is hosted locally or on Ollama Cloud; returns null cleanly if offline or unsupported.
     */
    suspend fun embed768OrNull(
        baseUrl: String,
        model: String,
        prefixedInput: String,
        useCloudAuth: Boolean = false
    ): FloatArray? = withContext(Dispatchers.IO) {
        val clean = baseUrl.trim().trimEnd('/')
        if (clean.isBlank() || model.isBlank() || prefixedInput.isBlank()) return@withContext null
        runCatching {
            val embedClient = client.newBuilder()
                .connectTimeout(450, TimeUnit.MILLISECONDS)
                .readTimeout(900, TimeUnit.MILLISECONDS)
                .build()
            val payload = JSONObject().apply {
                put("model", model)
                put("input", prefixedInput)
            }.toString()
            val reqBuilder = Request.Builder()
                .url(buildEndpoint(clean, "embed"))
                .post(payload.toRequestBody(jsonMediaType))
            if (useCloudAuth || clean.contains("ollama.com", ignoreCase = true)) {
                reqBuilder.header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
            }
            embedClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val vecArr = root.optJSONArray("embeddings")?.optJSONArray(0)
                    ?: root.optJSONArray("embedding")
                    ?: return@withContext null
                if (vecArr.length() < 256) return@withContext null
                val size = minOf(vecArr.length(), 768)
                FloatArray(768) { idx ->
                if (idx < size) vecArr.optDouble(idx, 0.0).toFloat() else 0f
                }
            }
        }.getOrNull()
    }

    /**
     * Native Ollama Cloud Web Search (`POST https://ollama.com/api/web_search`) routed through
     * [AuthWalletInterceptor] with the Tink vault secret (`vault://ollama_cloud`).
     */
    suspend fun webSearch(
        baseUrl: String = "https://ollama.com/api",
        query: String,
        maxResults: Int = 5
    ): WebSearchResponse = withContext(Dispatchers.IO) {
        val targetBase = if (baseUrl.contains("ollama.com", ignoreCase = true)) {
            baseUrl.trim().trimEnd('/')
        } else {
            "https://ollama.com/api"
        }
        val payload = JSONObject().apply {
            put("query", query)
            put("max_results", maxResults.coerceIn(1, 10))
        }.toString()

        val req = Request.Builder()
            .url(buildEndpoint(targetBase, "web_search"))
            .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
            .header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 429 || resp.code == 403 || resp.code == 503) {
                    throw QuotaOrRateLimitException(resp.code, "ollama-web-search", "OLLAMA_CLOUD", "Web Search HTTP ${resp.code}: ${body.take(180)}")
                }
                throw IllegalStateException("Ollama Web Search HTTP ${resp.code}: ${body.take(180)}")
            }
            val arr = JSONObject(body).optJSONArray("results") ?: JSONArray()
            val results = (0 until arr.length()).mapNotNull { i ->
                val r = arr.optJSONObject(i) ?: return@mapNotNull null
                WebSearchResult(
                    title = r.optString("title", "Result ${i + 1}"),
                    url = r.optString("url", ""),
                    content = r.optString("content", "").take(900)
                )
            }
            WebSearchResponse(
                query = query,
                provider = "Ollama Cloud /api/web_search",
                results = results
            )
        }
    }

    /**
     * Native Ollama Cloud Web Fetch (`POST https://ollama.com/api/web_fetch`) returning clean text + links.
     */
    suspend fun webFetch(
        baseUrl: String = "https://ollama.com/api",
        url: String
    ): WebFetchResponse = withContext(Dispatchers.IO) {
        val targetBase = if (baseUrl.contains("ollama.com", ignoreCase = true)) {
            baseUrl.trim().trimEnd('/')
        } else {
            "https://ollama.com/api"
        }
        val payload = JSONObject().apply {
            put("url", url.trim())
        }.toString()

        val req = Request.Builder()
            .url(buildEndpoint(targetBase, "web_fetch"))
            .header(AuthWalletInterceptor.HEADER_VAULT_ALIAS, VaultAliases.OLLAMA_CLOUD)
            .header(AuthWalletInterceptor.HEADER_VAULT_REQUIRED, "true")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                if (resp.code == 429 || resp.code == 403 || resp.code == 503) {
                    throw QuotaOrRateLimitException(resp.code, "ollama-web-fetch", "OLLAMA_CLOUD", "Web Fetch HTTP ${resp.code}: ${body.take(180)}")
                }
                throw IllegalStateException("Ollama Web Fetch HTTP ${resp.code}: ${body.take(180)}")
            }
            val obj = JSONObject(body)
            val linksArr = obj.optJSONArray("links") ?: JSONArray()
            val links = (0 until linksArr.length()).mapNotNull { idx -> linksArr.optString(idx).takeIf { it.isNotBlank() } }.take(20)
            WebFetchResponse(
                url = url.trim(),
                provider = "Ollama Cloud /api/web_fetch",
                title = obj.optString("title", url),
                content = obj.optString("content", "").take(12_000),
                links = links
            )
        }
    }
}
