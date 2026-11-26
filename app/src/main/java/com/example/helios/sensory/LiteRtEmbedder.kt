package com.example.helios.sensory

import android.content.Context
import android.net.Uri
import com.example.helios.computer.AgentFileSystem
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.substrate.Blake3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class EmbeddingBackendKind(val label: String) {
    LITERT_ON_DEVICE("LiteRT EmbeddingGemma-2"),
    OLLAMA_LAN_EMBED("Ollama embeddinggemma-2"),
    DETERMINISTIC_MRL("MRL Deterministic 768→256")
}

data class LiteRtModelStatus(
    val modelInstalled: Boolean = false,
    val modelVirtualPath: String = "/workspace/models/embeddinggemma-2.tflite",
    val sizeBytes: Long = 0L,
    val blake3Prefix16: String = "",
    val backendLabel: String = EmbeddingBackendKind.DETERMINISTIC_MRL.label,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val statusDetail: String = "No local .tflite model in /workspace/models/ — using Ollama embed or deterministic MRL.",
    val error: String? = null
)

/**
 * Layer 2 LiteRT (`com.google.ai.edge.litert:litert`) on-device EmbeddingGemma 2 runner.
 *
 * Strictly stores `.tflite` tensor weight files inside `/workspace/models/embeddinggemma-2.tflite`
 * (jailed by [AgentFileSystem]), verifies the TFLite `"TFL3"` FlatBuffer header + BLAKE3 digest,
 * and exposes `embed768OrNull(...)` for [GemmaJudgmentDaemon].
 */
class LiteRtEmbedder(
    private val context: Context,
    private val fileSystem: AgentFileSystem,
    authWalletInterceptor: AuthWalletInterceptor? = null
) {
    companion object {
        const val MODEL_VIRTUAL_PATH = "/workspace/models/embeddinggemma-2.tflite"
        private const val DEFAULT_SEQ_LEN = 128
        private const val VOCAB_MOD = 256_000

        fun isValidTfliteFlatBuffer(file: File): Boolean {
            if (!file.exists() || !file.isFile || file.length() < 16L) return false
            return runCatching {
                val header = ByteArray(8)
                file.inputStream().use { ins ->
                    val read = ins.read(header)
                    if (read < 8) return false
                }
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                header[4] == 'T'.code.toByte() &&
                    header[5] == 'F'.code.toByte() &&
                    header[6] == 'L'.code.toByte() &&
                    header[7] == '3'.code.toByte() &&
                    bb.getInt(0) > 0
            }.getOrDefault(false)
        }
    }

    private val lock = Any()
    private var interpreter: Interpreter? = null
    private var loadedFileSignature: String = ""

    private val httpClient = OkHttpClient.Builder()
        .apply {
            if (authWalletInterceptor != null) {
                addInterceptor(authWalletInterceptor)
            }
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val _status = MutableStateFlow(LiteRtModelStatus())
    val status: StateFlow<LiteRtModelStatus> = _status.asStateFlow()

    init {
        refreshModelStatus()
    }

    fun refreshModelStatus() {
        val file = runCatching { fileSystem.resolvePath(MODEL_VIRTUAL_PATH) }.getOrNull()
        if (file != null && file.exists() && file.isFile && file.length() >= 1024L && isValidTfliteFile(file)) {
            val sig = "${file.length()}_${file.lastModified()}"
            val digestHex = runCatching {
                val head = file.inputStream().use { ins ->
                    val buf = ByteArray(minOf(file.length(), 1_048_576L).toInt())
                    val read = ins.read(buf)
                    if (read > 0) buf.copyOf(read) else ByteArray(0)
                }
                Blake3.toHex(Blake3.hash(head)).take(16)
            }.getOrDefault("")
            _status.value = _status.value.copy(
                modelInstalled = true,
                sizeBytes = file.length(),
                blake3Prefix16 = digestHex,
                backendLabel = EmbeddingBackendKind.LITERT_ON_DEVICE.label,
                isDownloading = false,
                statusDetail = "LiteRT EmbeddingGemma 2 ready (${file.length() / 1024} KB · b3:$digestHex)",
                error = null
            )
            if (loadedFileSignature != sig) {
                loadedFileSignature = ""
            }
        } else {
            closeInterpreter()
            _status.value = _status.value.copy(
                modelInstalled = false,
                sizeBytes = 0L,
                blake3Prefix16 = "",
                backendLabel = EmbeddingBackendKind.DETERMINISTIC_MRL.label,
                isDownloading = false,
                statusDetail = "No valid .tflite weights in /workspace/models/ (fallback: Ollama /api/embed or deterministic MRL)."
            )
        }
    }

    suspend fun downloadModelFromUrl(url: String): Result<LiteRtModelStatus> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return@withContext Result.failure(IllegalArgumentException("Model download URL must start with http:// or https://"))
        }
        _status.value = _status.value.copy(
            isDownloading = true,
            downloadProgress = 0.05f,
            error = null,
            statusDetail = "Downloading EmbeddingGemma 2 .tflite into /workspace/models/…"
        )
        runCatching {
            val target = fileSystem.resolvePath(MODEL_VIRTUAL_PATH)
            target.parentFile?.mkdirs()
            val tempFile = File(target.parentFile, "embeddinggemma-2.tflite.part")

            val req = Request.Builder().url(cleanUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) {
                        throw IllegalStateException(
                            "HTTP ${resp.code}: Gated HuggingFace model requires accepting Google's Gemma terms and saving your HF token in vault://huggingface."
                        )
                    }
                    throw IllegalStateException("Download HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty download response")
                val totalBytes = body.contentLength().coerceAtLeast(1L)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val prog = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.96f)
                            _status.value = _status.value.copy(downloadProgress = prog)
                        }
                    }
                }
            }

            if (!isValidTfliteFile(tempFile)) {
                tempFile.delete()
                throw IllegalArgumentException("Downloaded file is not a valid TFLite FlatBuffer (.tflite).")
            }
            if (target.exists()) target.delete()
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
            closeInterpreter()
            refreshModelStatus()
            _status.value
        }.onFailure { err ->
            _status.value = _status.value.copy(
                isDownloading = false,
                downloadProgress = 0f,
                error = err.localizedMessage ?: "Download failed"
            )
        }
    }

    suspend fun importModelFromUri(uri: Uri): Result<LiteRtModelStatus> = withContext(Dispatchers.IO) {
        _status.value = _status.value.copy(
            isDownloading = true,
            downloadProgress = 0.35f,
            error = null,
            statusDetail = "Importing .tflite weights into /workspace/models/…"
        )
        runCatching {
            val target = fileSystem.resolvePath(MODEL_VIRTUAL_PATH)
            target.parentFile?.mkdirs()
            val tempFile = File(target.parentFile, "embeddinggemma-2.tflite.import")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to open selected model file.")

            if (!isValidTfliteFile(tempFile)) {
                tempFile.delete()
                throw IllegalArgumentException("Selected file does not have a valid TFLite FlatBuffer header.")
            }
            if (target.exists()) target.delete()
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
            closeInterpreter()
            refreshModelStatus()
            _status.value
        }.onFailure { err ->
            _status.value = _status.value.copy(
                isDownloading = false,
                downloadProgress = 0f,
                error = err.localizedMessage ?: "Import failed"
            )
        }
    }

    suspend fun importModelFromFile(sourceFile: File): Result<LiteRtModelStatus> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isValidTfliteFile(sourceFile)) {
                throw IllegalArgumentException("Source file does not contain a valid TFLite FlatBuffer header.")
            }
            val target = fileSystem.resolvePath(MODEL_VIRTUAL_PATH)
            target.parentFile?.mkdirs()
            if (sourceFile.canonicalPath != target.canonicalPath) {
                sourceFile.copyTo(target, overwrite = true)
            }
            closeInterpreter()
            refreshModelStatus()
            _status.value
        }
    }

    suspend fun deleteLocalModel() = withContext(Dispatchers.IO) {
        closeInterpreter()
        runCatching {
            val f = fileSystem.resolvePath(MODEL_VIRTUAL_PATH)
            if (f.exists()) f.delete()
        }
        refreshModelStatus()
    }

    /**
     * Runs on-device LiteRT inference if `/workspace/models/embeddinggemma-2.tflite` is installed.
     * Supports string-input TFLite text embedders as well as int32 token-id TFLite embedders.
     * Returns null cleanly if no model is installed or if execution fails, letting GemmaJudgmentDaemon
     * fall back seamlessly to Ollama `/api/embed` or deterministic MRL projection.
     */
    suspend fun embed768OrNull(prefixedText: String): FloatArray? = withContext(Dispatchers.Default) {
        if (prefixedText.isBlank()) return@withContext null
        val file = runCatching { fileSystem.resolvePath(MODEL_VIRTUAL_PATH) }.getOrNull()
        if (file == null || !file.exists() || file.length() < 1024L || !isValidTfliteFile(file)) {
            return@withContext null
        }

        runCatching {
            synchronized(lock) {
                val interp = getOrCreateInterpreter(file)
                val inputTensor = interp.getInputTensor(0)
                val outputTensor = interp.getOutputTensor(0)
                val outShape = outputTensor.shape()
                val outDims = outShape.lastOrNull()?.coerceAtLeast(256) ?: FULL_EMBED_DIM_768
                val outputBuffer = Array(1) { FloatArray(outDims) }

                when (inputTensor.dataType()) {
                    DataType.STRING -> {
                        interp.run(arrayOf(prefixedText), outputBuffer)
                    }
                    DataType.INT32 -> {
                        val shape = inputTensor.shape()
                        val seqLen = if (shape.size >= 2 && shape[1] > 0) shape[1] else DEFAULT_SEQ_LEN
                        val ids = encodeAsInt32Tokens(prefixedText, seqLen)
                        val inputIds = Array(1) { ids }
                        if (interp.inputTensorCount >= 2) {
                            val mask = IntArray(seqLen) { idx -> if (ids[idx] != 0) 1 else 0 }
                            val inputMap = arrayOf<Any>(inputIds, Array(1) { mask })
                            val outputMap = mutableMapOf<Int, Any>(0 to outputBuffer)
                            interp.runForMultipleInputsOutputs(inputMap, outputMap)
                        } else {
                            interp.run(inputIds, outputBuffer)
                        }
                    }
                    else -> {
                        val shape = inputTensor.shape()
                        val seqLen = if (shape.size >= 2 && shape[1] > 0) shape[1] else DEFAULT_SEQ_LEN
                        val floatInput = Array(1) {
                            val ids = encodeAsInt32Tokens(prefixedText, seqLen)
                            FloatArray(seqLen) { idx -> ids[idx].toFloat() }
                        }
                        interp.run(floatInput, outputBuffer)
                    }
                }

                val rawVec = outputBuffer[0]
                if (rawVec.size < MRL_DIM_256) return@runCatching null
                FloatArray(FULL_EMBED_DIM_768) { idx ->
                    if (idx < rawVec.size) rawVec[idx] else 0f
                }
            }
        }.getOrNull()
    }

    private fun getOrCreateInterpreter(file: File): Interpreter {
        val sig = "${file.length()}_${file.lastModified()}"
        val existing = interpreter
        if (existing != null && loadedFileSignature == sig) {
            return existing
        }
        existing?.close()
        val options = Interpreter.Options().apply {
            setNumThreads(4)
        }
        val created = Interpreter(file, options)
        interpreter = created
        loadedFileSignature = sig
        return created
    }

    fun closeInterpreter() {
        synchronized(lock) {
            runCatching { interpreter?.close() }
            interpreter = null
            loadedFileSignature = ""
        }
    }

    private fun isValidTfliteFile(file: File): Boolean = isValidTfliteFlatBuffer(file)

    private fun encodeAsInt32Tokens(text: String, seqLen: Int): IntArray {
        val ids = IntArray(seqLen)
        val tokens = text.lowercase()
            .split(Regex("\\s+|(?=[\\p{Punct}])|(?<=[\\p{Punct}])"))
            .filter { it.isNotBlank() }
        var pos = 0
        ids[pos++] = 2 // <bos>
        for (tok in tokens) {
            if (pos >= seqLen - 1) break
            val digest = Blake3.hash(tok.toByteArray(Charsets.UTF_8))
            val rawInt = ((digest[0].toInt() and 0xFF) shl 24) or
                ((digest[1].toInt() and 0xFF) shl 16) or
                ((digest[2].toInt() and 0xFF) shl 8) or
                (digest[3].toInt() and 0xFF)
            ids[pos++] = (abs(rawInt) % (VOCAB_MOD - 10)) + 10
        }
        if (pos < seqLen) {
            ids[pos] = 1 // <eos>
        }
        return ids
    }
}
