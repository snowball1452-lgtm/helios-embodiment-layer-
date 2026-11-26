package com.example.helios.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.helios.agent.EndpointKind
import com.example.helios.computer.AgentFileSystem
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.substrate.Blake3
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

enum class AicoreNanoAvailability(val label: String) {
    CHECKING("Checking AICore…"),
    AVAILABLE("AICore Nano Ready"),
    DOWNLOADABLE("AICore Nano Downloadable"),
    DOWNLOADING("AICore Nano Downloading…"),
    UNAVAILABLE("AICore Unavailable")
}

object LiteRtLmModelCatalog {
    data class Preset(
        val id: String,
        val label: String,
        val filename: String,
        val url: String,
        val sizeHint: String,
        val gatedHfTerms: Boolean,
        val description: String
    )

    val presets: List<Preset> = listOf(
        Preset(
            id = "gemma3-1b-it-int4",
            label = "Gemma 3 1B 4-bit (~555 MB)",
            filename = "gemma3-1b-it-int4.litertlm",
            url = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.litertlm",
            sizeHint = "~555 MB",
            gatedHfTerms = true,
            description = "LiteRT-LM 4-bit quantized Gemma 3 1B IT for offline retrieval summarization."
        ),
        Preset(
            id = "qwen3-0.6b",
            label = "Qwen 3 0.6B Open (~610 MB)",
            filename = "Qwen3-0.6B.litertlm",
            url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
            sizeHint = "~610 MB",
            gatedHfTerms = false,
            description = "Open-download LiteRT-LM small model (no HuggingFace token gating required)."
        )
    )

    const val MODEL_DIR_VIRTUAL = "/workspace/models/llm"
    const val DEFAULT_FILENAME = "gemma3-1b-it-int4.litertlm"
    const val MIN_VALID_BYTES = 1024L * 1024L // 1 MB sanity floor for real .litertlm packages
}

data class OnDeviceLlmStatus(
    val aicoreStatus: AicoreNanoAvailability = AicoreNanoAvailability.CHECKING,
    val aicoreDetail: String = "Probing Google AICore Gemini Nano runtime…",
    val aicoreDownloadedBytes: Long = 0L,
    val litertLmInstalled: Boolean = false,
    val litertLmModelName: String = "",
    val litertLmVirtualPath: String = "${LiteRtLmModelCatalog.MODEL_DIR_VIRTUAL}/${LiteRtLmModelCatalog.DEFAULT_FILENAME}",
    val litertLmSizeBytes: Long = 0L,
    val litertLmBlake3Prefix: String = "",
    val litertLmBackend: String = "Standby",
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusDetail: String = "No .litertlm weights installed in /workspace/models/llm/.",
    val error: String? = null
) {
    val isAnyOnDeviceReady: Boolean
        get() = aicoreStatus == AicoreNanoAvailability.AVAILABLE || litertLmInstalled
}

/**
 * Primary Tier 4 On-Device Engine: Gemini Nano through Android AICore + ML Kit GenAI Prompt API.
 * Enforces minSdk >= 26, checks [FeatureStatus], supports explicit download + warmup,
 * and degrades cleanly to [AicoreNanoAvailability.UNAVAILABLE] on unsupported/JVM devices.
 */
class GeminiNanoAicoreRunner(context: Context) {
    private val appContext = context.applicationContext
    private var model: GenerativeModel? = null
    private var warmedUp = false

    private fun getOrCreateClient(): GenerativeModel? {
        model?.let { return it }
        return runCatching {
            Generation.getClient().also { model = it }
        }.getOrNull()
    }

    suspend fun checkAvailability(): Pair<AicoreNanoAvailability, String> = withContext(Dispatchers.IO) {
        val client = getOrCreateClient()
            ?: return@withContext AicoreNanoAvailability.UNAVAILABLE to "AICore / ML Kit GenAI unavailable on this host."
        runCatching {
            when (client.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    AicoreNanoAvailability.AVAILABLE to "Gemini Nano ready on-device via AICore."
                }
                FeatureStatus.DOWNLOADABLE -> {
                    AicoreNanoAvailability.DOWNLOADABLE to "Gemini Nano supported; tap Prepare Nano to download via AICore."
                }
                FeatureStatus.DOWNLOADING -> {
                    AicoreNanoAvailability.DOWNLOADING to "AICore is downloading Gemini Nano weights…"
                }
                else -> {
                    AicoreNanoAvailability.UNAVAILABLE to "Device does not expose AICore Gemini Nano — LiteRT-LM fallback active."
                }
            }
        }.getOrElse { err ->
            AicoreNanoAvailability.UNAVAILABLE to (err.localizedMessage ?: "AICore status check unavailable; using LiteRT-LM fallback.")
        }
    }

    suspend fun prepareAndDownload(
        onProgressBytes: (Long) -> Unit = {}
    ): Pair<AicoreNanoAvailability, String> = withContext(Dispatchers.IO) {
        val client = getOrCreateClient()
            ?: return@withContext AicoreNanoAvailability.UNAVAILABLE to "AICore client unavailable."
        runCatching {
            when (val status = client.checkStatus()) {
                FeatureStatus.AVAILABLE -> {
                    if (!warmedUp) {
                        runCatching { client.warmup() }
                        warmedUp = true
                    }
                    AicoreNanoAvailability.AVAILABLE to "Gemini Nano warmed up & ready via AICore."
                }
                FeatureStatus.DOWNLOADABLE -> {
                    var completed = false
                    var failedMsg: String? = null
                    client.download().collect { dl ->
                        when (dl) {
                            is DownloadStatus.DownloadStarted -> onProgressBytes(0L)
                            is DownloadStatus.DownloadProgress -> onProgressBytes(dl.totalBytesDownloaded)
                            DownloadStatus.DownloadCompleted -> completed = true
                            is DownloadStatus.DownloadFailed -> failedMsg = dl.e.localizedMessage ?: "AICore download failed"
                        }
                    }
                    if (completed) {
                        runCatching { client.warmup() }
                        warmedUp = true
                        AicoreNanoAvailability.AVAILABLE to "Gemini Nano downloaded & warmed up via AICore."
                    } else {
                        AicoreNanoAvailability.UNAVAILABLE to (failedMsg ?: "Gemini Nano download did not complete.")
                    }
                }
                FeatureStatus.DOWNLOADING -> {
                    AicoreNanoAvailability.DOWNLOADING to "AICore is currently downloading Gemini Nano…"
                }
                else -> {
                    AicoreNanoAvailability.UNAVAILABLE to "AICore FeatureStatus=$status on this device; use Gemma 3 1B LiteRT-LM fallback."
                }
            }
        }.getOrElse { err ->
            AicoreNanoAvailability.UNAVAILABLE to (err.localizedMessage ?: "AICore prepare failed.")
        }
    }

    fun streamGrounded(prompt: String, temperature: Float = 0.15f): Flow<String> = flow {
        val client = getOrCreateClient()
            ?: throw IllegalStateException("AICore Gemini Nano client unavailable.")
        val status = client.checkStatus()
        if (status != FeatureStatus.AVAILABLE) {
            throw IllegalStateException("Gemini Nano FeatureStatus is $status (not AVAILABLE).")
        }
        val req = generateContentRequest(TextPart(prompt.take(12_000))) {
            this.temperature = temperature.coerceIn(0.0f, 0.3f)
            this.topK = 16
            this.maxOutputTokens = 512
        }
        client.generateContentStream(req).collect { chunk ->
            val piece = chunk.candidates.firstOrNull()?.text.orEmpty()
            if (piece.isNotEmpty()) emit(piece)
        }
    }.flowOn(Dispatchers.IO)

    fun close() {
        runCatching { model?.close() }
        model = null
        warmedUp = false
    }
}

/**
 * Fallback Tier 4 On-Device Engine: Gemma 3 1B 4-bit (~555 MB) running through LiteRT-LM (`litertlm-android`).
 *
 * Strictly follows Android KB lifecycle rules:
 * - Single-thread background executor owns initialize, sendMessageAsync, cancelProcess, and close.
 * - Loads `.litertlm` only from app `filesDir`, never from `assets/`.
 * - Tries `Backend.GPU()` first and falls back cleanly to `Backend.CPU()`.
 * - Never calls `close()` on an engine whose `initialize()` threw.
 */
class LiteRtLmRunner(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "helios-litertlm").apply { isDaemon = true }
    }
    private val singleThreadDispatcher = executor.asCoroutineDispatcher()
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var activeConversation: Conversation? = null
    private var loadedModelPath: String = ""
    private var activeBackendLabel: String = "Standby"
    @Volatile
    private var isStreaming = false

    fun currentBackendLabel(): String = activeBackendLabel

    private fun ensureEngineOnExecutor(modelFile: File) {
        val canonical = modelFile.canonicalPath
        if (engine != null && loadedModelPath == canonical) return
        closeEngineOnlyOnExecutor()

        val cachePath = appContext.cacheDir.canonicalPath
        val attempts = listOf(Backend.GPU() to "LiteRT-LM GPU", Backend.CPU() to "LiteRT-LM CPU")
        var lastError: Throwable? = null
        for ((backend, label) in attempts) {
            try {
                val cfg = EngineConfig(
                    modelPath = canonical,
                    backend = backend,
                    cacheDir = cachePath
                )
                val candidate = Engine(cfg)
                candidate.initialize()
                engine = candidate
                loadedModelPath = canonical
                activeBackendLabel = label
                return
            } catch (t: Throwable) {
                lastError = t
            }
        }
        activeBackendLabel = "Init Failed"
        throw IllegalStateException("LiteRT-LM initialize failed: ${lastError?.localizedMessage ?: "unknown"}", lastError)
    }

    fun streamGrounded(
        modelFile: File,
        systemInstruction: String,
        prompt: String
    ): Flow<String> = flow {
        require(modelFile.exists() && modelFile.isFile) { "LiteRT-LM file missing: ${modelFile.name}" }
        val filesRoot = appContext.filesDir.canonicalPath
        require(modelFile.canonicalPath.startsWith(filesRoot)) {
            "LiteRT-LM model must reside inside app filesDir"
        }

        val conv = mutex.withLock {
            withContext(singleThreadDispatcher) {
                cancelActiveStreamOnExecutor()
                ensureEngineOnExecutor(modelFile)
                val eng = checkNotNull(engine)
                eng.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(systemInstruction),
                        samplerConfig = SamplerConfig(
                            topK = 20,
                            topP = 0.90,
                            temperature = 0.15
                        )
                    )
                ).also { activeConversation = it }
            }
        }

        isStreaming = true
        try {
            conv.sendMessageAsync(prompt)
                .flowOn(singleThreadDispatcher)
                .collect { msg ->
                    val piece = msg.toString()
                    if (piece.isNotEmpty()) emit(piece)
                }
        } catch (e: CancellationException) {
            withContext(singleThreadDispatcher) {
                runCatching { conv.cancelProcess() }
            }
            throw e
        } finally {
            isStreaming = false
            mutex.withLock {
                withContext(singleThreadDispatcher) {
                    if (activeConversation === conv) {
                        runCatching { conv.close() }
                        activeConversation = null
                    }
                }
            }
        }
    }

    suspend fun releaseEngine() {
        mutex.withLock {
            withContext(singleThreadDispatcher) {
                cancelActiveStreamOnExecutor()
                closeEngineOnlyOnExecutor()
            }
        }
    }

    fun shutdown() {
        runCatching {
            executor.submit {
                cancelActiveStreamOnExecutor()
                closeEngineOnlyOnExecutor()
            }.get(2, TimeUnit.SECONDS)
        }
        runCatching { executor.shutdownNow() }
    }

    private fun cancelActiveStreamOnExecutor() {
        val conv = activeConversation
        if (conv != null) {
            if (isStreaming) {
                runCatching { conv.cancelProcess() }
                var waited = 0
                while (isStreaming && waited < 10) {
                    runCatching { Thread.sleep(40L) }
                    waited++
                }
            }
            runCatching { conv.close() }
            activeConversation = null
        }
    }

    private fun closeEngineOnlyOnExecutor() {
        runCatching { activeConversation?.close() }
        activeConversation = null
        runCatching { engine?.close() }
        engine = null
        loadedModelPath = ""
    }
}

/**
 * Coordinates Tier 4 Dual On-Device Engines:
 * 1. Gemini Nano (AICore via ML Kit GenAI Prompt API)
 * 2. Gemma 3 1B 4-bit (~555 MB `.litertlm`) via LiteRT-LM fallback
 *
 * Plus HuggingFace downloader (via [AuthWalletInterceptor] for optional `vault://huggingface`)
 * and Android SAF local `.litertlm` file importer inside app `filesDir`.
 */
class OnDeviceLlmEngine(
    context: Context,
    private val fileSystem: AgentFileSystem,
    authWalletInterceptor: AuthWalletInterceptor? = null
) {
    private val appContext = context.applicationContext
    val aicoreRunner = GeminiNanoAicoreRunner(appContext)
    val liteRtLmRunner = LiteRtLmRunner(appContext)

    private val httpClient = OkHttpClient.Builder()
        .apply {
            if (authWalletInterceptor != null) {
                addInterceptor(authWalletInterceptor)
            }
        }
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(OnDeviceLlmStatus())
    val status: StateFlow<OnDeviceLlmStatus> = _status.asStateFlow()

    init {
        ensureModelsDirectory()
        refreshInstalledLiteRtLm()
    }

    private fun ensureModelsDirectory(): File {
        val dir = fileSystem.resolvePath(LiteRtLmModelCatalog.MODEL_DIR_VIRTUAL)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun findInstalledLiteRtLmFile(minBytes: Long = LiteRtLmModelCatalog.MIN_VALID_BYTES): File? {
        val dir = ensureModelsDirectory()
        val files = dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) && it.length() >= minBytes }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        return files.firstOrNull { it.name == LiteRtLmModelCatalog.DEFAULT_FILENAME } ?: files.firstOrNull()
    }

    fun refreshInstalledLiteRtLm(minBytes: Long = LiteRtLmModelCatalog.MIN_VALID_BYTES) {
        val file = findInstalledLiteRtLmFile(minBytes)
        if (file != null) {
            val vPath = fileSystem.toVirtualPath(file)
            val digestPrefix = runCatching {
                val head = file.inputStream().use { ins ->
                    val buf = ByteArray(minOf(file.length(), 1_048_576L).toInt())
                    val read = ins.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
                Blake3.toHex(Blake3.hash(head)).take(16)
            }.getOrDefault("")
            val sizeMb = file.length() / (1024.0 * 1024.0)
            _status.value = _status.value.copy(
                litertLmInstalled = true,
                litertLmModelName = file.name,
                litertLmVirtualPath = vPath,
                litertLmSizeBytes = file.length(),
                litertLmBlake3Prefix = digestPrefix,
                litertLmBackend = liteRtLmRunner.currentBackendLabel(),
                isDownloading = false,
                statusDetail = "${file.name} (${"%.1f".format(sizeMb)} MB · b3:$digestPrefix) ready for Tier 4 fallback.",
                error = null
            )
        } else {
            _status.value = _status.value.copy(
                litertLmInstalled = false,
                litertLmModelName = "",
                litertLmVirtualPath = "${LiteRtLmModelCatalog.MODEL_DIR_VIRTUAL}/${LiteRtLmModelCatalog.DEFAULT_FILENAME}",
                litertLmSizeBytes = 0L,
                litertLmBlake3Prefix = "",
                litertLmBackend = "Standby",
                isDownloading = false,
                statusDetail = "No .litertlm weights in /workspace/models/llm/ — download Gemma 3 1B 4-bit (~555 MB) or import a local .litertlm file."
            )
        }
    }

    suspend fun probeAicoreNano(): OnDeviceLlmStatus {
        val (avail, detail) = aicoreRunner.checkAvailability()
        _status.value = _status.value.copy(
            aicoreStatus = avail,
            aicoreDetail = detail
        )
        return _status.value
    }

    suspend fun prepareAicoreNano(): OnDeviceLlmStatus {
        _status.value = _status.value.copy(
            aicoreStatus = AicoreNanoAvailability.CHECKING,
            aicoreDetail = "Preparing Gemini Nano via AICore…"
        )
        val (avail, detail) = aicoreRunner.prepareAndDownload { bytes ->
            _status.value = _status.value.copy(
                aicoreStatus = AicoreNanoAvailability.DOWNLOADING,
                aicoreDownloadedBytes = bytes,
                aicoreDetail = "Downloading Gemini Nano (${bytes / (1024 * 1024)} MB)…"
            )
        }
        _status.value = _status.value.copy(
            aicoreStatus = avail,
            aicoreDetail = detail
        )
        return _status.value
    }

    suspend fun downloadLiteRtLmFromUrl(
        url: String,
        targetFilename: String = ""
    ): Result<OnDeviceLlmStatus> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Model URL must start with http:// or https://"))
        }
        val inferredName = targetFilename.trim().ifBlank {
            cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { LiteRtLmModelCatalog.DEFAULT_FILENAME }
        }.let { name ->
            if (name.endsWith(".litertlm", ignoreCase = true)) name else "$name.litertlm"
        }

        _status.value = _status.value.copy(
            isDownloading = true,
            downloadProgress = 0.02f,
            error = null,
            statusDetail = "Downloading $inferredName into /workspace/models/llm/…"
        )

        runCatching {
            val dir = ensureModelsDirectory()
            val finalFile = fileSystem.resolvePath("${LiteRtLmModelCatalog.MODEL_DIR_VIRTUAL}/$inferredName")
            val partFile = File(dir, "$inferredName.part")

            val req = Request.Builder().url(cleanUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) {
                        throw IllegalStateException(
                            "HTTP ${resp.code}: Gated HuggingFace repo requires accepting Gemma terms and sealing your read token in vault://huggingface."
                        )
                    }
                    throw IllegalStateException("Download HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download response")
                val totalBytes = body.contentLength().coerceAtLeast(1L)
                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            copied += read
                            val frac = (copied.toFloat() / totalBytes.toFloat()).coerceIn(0.02f, 0.98f)
                            _status.value = _status.value.copy(
                                downloadProgress = frac,
                                statusDetail = "Downloading $inferredName (${copied / (1024 * 1024)} MB)…"
                            )
                        }
                    }
                }
            }

            if (partFile.length() < LiteRtLmModelCatalog.MIN_VALID_BYTES) {
                partFile.delete()
                throw IllegalArgumentException("Downloaded file is too small (${partFile.length()} B) to be a valid .litertlm bundle.")
            }
            liteRtLmRunner.releaseEngine()
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            refreshInstalledLiteRtLm()
            _status.value
        }.onFailure { err ->
            _status.value = _status.value.copy(
                isDownloading = false,
                downloadProgress = 0f,
                error = err.localizedMessage ?: "Download failed"
            )
        }
    }

    suspend fun importLiteRtLmFromUri(uri: Uri): Result<OnDeviceLlmStatus> = withContext(Dispatchers.IO) {
        _status.value = _status.value.copy(
            isDownloading = true,
            downloadProgress = 0.25f,
            error = null,
            statusDetail = "Importing .litertlm bundle into /workspace/models/llm/…"
        )
        runCatching {
            val resolver = appContext.contentResolver
            val displayName = runCatching {
                resolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: LiteRtLmModelCatalog.DEFAULT_FILENAME

            val cleanName = if (displayName.endsWith(".litertlm", ignoreCase = true)) {
                displayName
            } else {
                "$displayName.litertlm"
            }.replace(Regex("[^a-zA-Z0-9._-]"), "_")

            val dir = ensureModelsDirectory()
            val target = fileSystem.resolvePath("${LiteRtLmModelCatalog.MODEL_DIR_VIRTUAL}/$cleanName")
            val tempFile = File(dir, "$cleanName.import")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Unable to open selected .litertlm file.")

            if (tempFile.length() < LiteRtLmModelCatalog.MIN_VALID_BYTES) {
                tempFile.delete()
                throw IllegalArgumentException("Selected file (${tempFile.length()} B) is smaller than 1 MB; please select a valid .litertlm package.")
            }

            liteRtLmRunner.releaseEngine()
            if (target.exists()) target.delete()
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
            refreshInstalledLiteRtLm()
            _status.value
        }.onFailure { err ->
            _status.value = _status.value.copy(
                isDownloading = false,
                downloadProgress = 0f,
                error = err.localizedMessage ?: "Import failed"
            )
        }
    }

    suspend fun importLiteRtLmFileForTest(
        sourceFile: File,
        minBytes: Long = 1024L
    ): Result<OnDeviceLlmStatus> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceFile.exists() && sourceFile.isFile && sourceFile.length() >= minBytes) {
                "Invalid .litertlm file"
            }
            val cleanName = if (sourceFile.name.endsWith(".litertlm", ignoreCase = true)) {
                sourceFile.name
            } else {
                "${sourceFile.name}.litertlm"
            }
            val target = fileSystem.resolvePath("${LiteRtLmModelCatalog.MODEL_DIR_VIRTUAL}/$cleanName")
            target.parentFile?.mkdirs()
            if (sourceFile.canonicalPath != target.canonicalPath) {
                sourceFile.copyTo(target, overwrite = true)
            }
            refreshInstalledLiteRtLm(minBytes = minBytes)
            _status.value
        }
    }

    suspend fun deleteInstalledLiteRtLm() = withContext(Dispatchers.IO) {
        liteRtLmRunner.releaseEngine()
        val dir = ensureModelsDirectory()
        dir.listFiles()?.filter { it.isFile && it.name.endsWith(".litertlm", ignoreCase = true) }?.forEach {
            it.delete()
        }
        refreshInstalledLiteRtLm()
    }

    /**
     * Streams a grounded low-viscosity summary using AICore Gemini Nano first,
     * falling back to Gemma 3 1B 4-bit LiteRT-LM if Nano is unavailable or pinned to LiteRT-LM.
     */
    fun streamGroundedSummary(
        systemInstruction: String,
        groundedPrompt: String,
        preferredEndpoint: EndpointKind = EndpointKind.ON_DEVICE_NANO
    ): Flow<Pair<EndpointKind, String>> = flow {
        val nanoReady = _status.value.aicoreStatus == AicoreNanoAvailability.AVAILABLE
        val liteFile = findInstalledLiteRtLmFile()

        if (preferredEndpoint == EndpointKind.ON_DEVICE_NANO && nanoReady) {
            var emittedFromNano = false
            try {
                aicoreRunner.streamGrounded("$systemInstruction\n\n$groundedPrompt", temperature = 0.15f)
                    .collect { chunk ->
                        emittedFromNano = true
                        emit(EndpointKind.ON_DEVICE_NANO to chunk)
                    }
                if (emittedFromNano) return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (liteFile == null) throw IllegalStateException("AICore Gemini Nano failed and no .litertlm fallback is installed.")
            }
        }

        val fallbackFile = liteFile
            ?: throw IllegalStateException("Neither AICore Gemini Nano nor a .litertlm model is ready on-device.")

        liteRtLmRunner.streamGrounded(
            modelFile = fallbackFile,
            systemInstruction = systemInstruction,
            prompt = groundedPrompt
        ).collect { chunk ->
            emit(EndpointKind.ON_DEVICE_LITERT_LM to chunk)
        }
    }

    fun shutdown() {
        runCatching { aicoreRunner.close() }
        runCatching { liteRtLmRunner.shutdown() }
    }
}
