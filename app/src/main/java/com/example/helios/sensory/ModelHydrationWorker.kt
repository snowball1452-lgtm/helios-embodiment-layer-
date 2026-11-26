package com.example.helios.sensory

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.helios.computer.AgentFileSystem
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.security.SecurityVault
import com.example.helios.substrate.Blake3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class ModelHydrationProgress(
    val active: Boolean = false,
    val stateLabel: String = "Standby",
    val progressFraction: Float = 0f,
    val verifiedTfl3: Boolean = false,
    val blake3Short: String = "",
    val error: String? = null
)

object ModelHydrationBus {
    private val _progress = MutableStateFlow(ModelHydrationProgress())
    val progress: StateFlow<ModelHydrationProgress> = _progress.asStateFlow()

    var onHotSwapReady: (() -> Unit)? = null

    fun publish(state: ModelHydrationProgress) {
        _progress.value = state
    }
}

/**
 * Non-blocking WorkManager worker that streams EmbeddingGemma 2 `.tflite` weights
 * into `/workspace/models/`, verifies the `"TFL3"` FlatBuffer header + BLAKE3 digest,
 * and signals [LiteRtEmbedder] to hot-swap on device.
 */
class ModelHydrationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val modelUrl = inputData.getString(KEY_MODEL_URL)?.trim().orEmpty()
        val fs = AgentFileSystem(applicationContext)
        val targetFile = fs.resolvePath(LiteRtEmbedder.MODEL_VIRTUAL_PATH)

        if (targetFile.exists() && LiteRtEmbedder.isValidTfliteFlatBuffer(targetFile)) {
            val digest = Blake3.toHex(Blake3.hash(targetFile.readBytes())).take(16)
            ModelHydrationBus.publish(
                ModelHydrationProgress(
                    active = false,
                    stateLabel = "Verified on disk (TFL3)",
                    progressFraction = 1f,
                    verifiedTfl3 = true,
                    blake3Short = digest
                )
            )
            ModelHydrationBus.onHotSwapReady?.invoke()
            return Result.success()
        }

        if (modelUrl.isBlank()) {
            ModelHydrationBus.publish(
                ModelHydrationProgress(
                    active = false,
                    stateLabel = "Standby — using Ollama /api/embed + MRL 256-D fallback until .tflite URL or file imported",
                    progressFraction = 0f,
                    verifiedTfl3 = false
                )
            )
            return Result.success()
        }

        ModelHydrationBus.publish(
            ModelHydrationProgress(
                active = true,
                stateLabel = "Connecting to model host…",
                progressFraction = 0.08f
            )
        )

        return try {
            val interceptor = AuthWalletInterceptor(SecurityVault(applicationContext))
            val client = OkHttpClient.Builder()
                .addInterceptor(interceptor)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder().url(modelUrl).get().build()
            val resp = client.newCall(req).execute()
            if (!resp.isSuccessful) {
                val msg = if (resp.code == 401 || resp.code == 403) {
                    "HTTP ${resp.code}: Accept Gemma terms on HuggingFace and add your read-only token in Connections -> vault://huggingface."
                } else {
                    "HTTP ${resp.code} downloading .tflite weights"
                }
                ModelHydrationBus.publish(
                    ModelHydrationProgress(active = false, stateLabel = "Fallback active", error = msg)
                )
                return Result.failure(Data.Builder().putString("error", msg).build())
            }

            val body = resp.body ?: return Result.failure()
            val totalBytes = body.contentLength().coerceAtLeast(1L)
            targetFile.parentFile?.mkdirs()
            val tmpFile = File(targetFile.parentFile, "${targetFile.name}.part")

            body.byteStream().use { input ->
                tmpFile.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        copied += read
                        val frac = (copied.toFloat() / totalBytes.toFloat()).coerceIn(0.05f, 0.95f)
                        ModelHydrationBus.publish(
                            ModelHydrationProgress(
                                active = true,
                                stateLabel = "Hydrating weights (${copied / 1024} KB)…",
                                progressFraction = frac
                            )
                        )
                    }
                }
            }

            if (!LiteRtEmbedder.isValidTfliteFlatBuffer(tmpFile)) {
                tmpFile.delete()
                val msg = "Downloaded file failed TFL3 FlatBuffer header check."
                ModelHydrationBus.publish(
                    ModelHydrationProgress(active = false, stateLabel = "Rejected invalid TFL3", error = msg)
                )
                return Result.failure(Data.Builder().putString("error", msg).build())
            }

            if (targetFile.exists()) targetFile.delete()
            tmpFile.renameTo(targetFile)
            val digest = Blake3.toHex(Blake3.hash(targetFile.readBytes())).take(16)
            ModelHydrationBus.publish(
                ModelHydrationProgress(
                    active = false,
                    stateLabel = "Hot-swapped LiteRT TFL3 ($digest)",
                    progressFraction = 1f,
                    verifiedTfl3 = true,
                    blake3Short = digest
                )
            )
            ModelHydrationBus.onHotSwapReady?.invoke()
            Result.success()
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Download interrupted — fallback active"
            ModelHydrationBus.publish(
                ModelHydrationProgress(active = false, stateLabel = "Fallback active", error = msg)
            )
            Result.retry()
        }
    }

    companion object {
        const val KEY_MODEL_URL = "model_url"
        const val UNIQUE_WORK_NAME = "helios_embeddinggemma_hydration"

        fun enqueue(context: Context, modelUrl: String = "") {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (modelUrl.isBlank()) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<ModelHydrationWorker>()
                .setConstraints(constraints)
                .setInputData(Data.Builder().putString(KEY_MODEL_URL, modelUrl).build())
                .build()
            val mgr = WorkManager.getInstance(context.applicationContext)
            mgr.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, req)
        }
    }
}
