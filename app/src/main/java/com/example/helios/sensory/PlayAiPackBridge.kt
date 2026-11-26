package com.example.helios.sensory

import android.content.Context
import com.google.android.play.core.aipacks.AiPackManager
import com.google.android.play.core.aipacks.AiPackManagerFactory
import com.google.android.play.core.aipacks.AiPackState
import com.google.android.play.core.aipacks.AiPackStateUpdateListener
import com.google.android.play.core.aipacks.model.AiPackStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class EmbeddingGemmaPreset(
    val id: String,
    val label: String,
    val detail: String,
    val url: String,
    val requiresHfTerms: Boolean = true
)

object EmbeddingGemmaCatalog {
    val presets: List<EmbeddingGemmaPreset> = listOf(
        EmbeddingGemmaPreset(
            id = "hf_seq256",
            label = "HF · EmbeddingGemma 300M (seq256)",
            detail = "Compact mobile context · Fastest Layer 2 256-D routing",
            url = "https://huggingface.co/litert-community/embeddinggemma-300m/resolve/main/EmbeddingGemma-300M_seq256.tflite"
        ),
        EmbeddingGemmaPreset(
            id = "hf_seq512",
            label = "HF · EmbeddingGemma 300M (seq512)",
            detail = "Balanced context window for tool & skill anchors",
            url = "https://huggingface.co/litert-community/embeddinggemma-300m/resolve/main/EmbeddingGemma-300M_seq512.tflite"
        ),
        EmbeddingGemmaPreset(
            id = "hf_seq1024",
            label = "HF · EmbeddingGemma 300M (seq1024)",
            detail = "Extended context build for multi-step prompts & logs",
            url = "https://huggingface.co/litert-community/embeddinggemma-300m/resolve/main/EmbeddingGemma-300M_seq1024.tflite"
        )
    )

    const val AICORE_CLARIFICATION =
        "Android AICore (com.google.android.aicore) serves Google's system Gemini Nano via ML Kit GenAI APIs—it does not load custom .tflite embedders. Use HuggingFace presets on sideloaded APKs or Play AI Packs for Play Console .aab releases."
}

enum class PlayAiPackAvailability(val label: String) {
    STANDBY("Standby"),
    SIDELOADED_OR_UNAVAILABLE("Sideloaded APK"),
    NOT_INSTALLED("Pack Not Installed"),
    DOWNLOADING("Fetching Pack…"),
    REQUIRES_CONFIRMATION("Play Prompt Needed"),
    INSTALLED("Play Pack Ready"),
    ERROR("Pack Error")
}

data class PlayAiPackStatus(
    val packName: String = PlayAiPackBridge.PACK_NAME,
    val availability: PlayAiPackAvailability = PlayAiPackAvailability.STANDBY,
    val progressFraction: Float = 0f,
    val detail: String = "Tap Check Play Pack to probe Play for On-device AI (.aab) or use HuggingFace presets for sideloaded APKs.",
    val resolvedModelPath: String? = null
)

/**
 * Play for On-device AI (`com.google.android.play:ai-delivery`) bridge for fast-follow / on-demand
 * `embeddinggemma_pack` weights on Google Play App Bundle installs. Degrades gracefully on
 * sideloaded debug APKs so direct HuggingFace hydration or Ollama `/api/embed` remains active.
 */
class PlayAiPackBridge(
    context: Context,
    private val onPackModelLocated: (File) -> Unit = {}
) {
    companion object {
        const val PACK_NAME = "embeddinggemma_pack"
        const val MODEL_ASSET_NAME = "embeddinggemma-2.tflite"
    }

    private val appContext = context.applicationContext
    private val _status = MutableStateFlow(PlayAiPackStatus())
    val status: StateFlow<PlayAiPackStatus> = _status.asStateFlow()

    private var manager: AiPackManager? = null
    private var listenerRegistered = false

    private val stateListener = AiPackStateUpdateListener { state: AiPackState ->
        if (state.name() == PACK_NAME) {
            handlePackState(state)
        }
    }

    fun probePackStatus(fetchIfMissing: Boolean = false) {
        val aiMgr = runCatching {
            manager ?: AiPackManagerFactory.getInstance(appContext).also { manager = it }
        }.getOrElse { err ->
            _status.value = _status.value.copy(
                availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                detail = "Play AI Delivery unavailable on this install (${err.localizedMessage ?: "sideloaded APK"}). Use HuggingFace presets or local .tflite picker."
            )
            return
        }

        if (!listenerRegistered) {
            runCatching {
                aiMgr.registerListener(stateListener)
                listenerRegistered = true
            }
        }

        val packLoc = runCatching { aiMgr.getPackLocation(PACK_NAME) }.getOrNull()
        val assetsPath = packLoc?.assetsPath()
        if (!assetsPath.isNullOrBlank()) {
            val located = resolveValidTfliteInDir(File(assetsPath))
            if (located != null) {
                _status.value = PlayAiPackStatus(
                    packName = PACK_NAME,
                    availability = PlayAiPackAvailability.INSTALLED,
                    progressFraction = 1f,
                    detail = "Play AI Pack ready (${located.name} · ${located.length() / 1024} KB).",
                    resolvedModelPath = located.absolutePath
                )
                onPackModelLocated(located)
                return
            }
        }

        if (!fetchIfMissing) {
            runCatching {
                aiMgr.getPackStates(listOf(PACK_NAME))
                    .addOnSuccessListener { states ->
                        val st = states.packStates()[PACK_NAME]
                        if (st != null) {
                            handlePackState(st)
                        } else {
                            _status.value = _status.value.copy(
                                availability = PlayAiPackAvailability.NOT_INSTALLED,
                                detail = "Play AI Pack '$PACK_NAME' not delivered on this APK install. Use HuggingFace preset below for sideloaded devices."
                            )
                        }
                    }
                    .addOnFailureListener {
                        _status.value = _status.value.copy(
                            availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                            detail = "Sideloaded APK detected — Play AI Packs activate when installed via Google Play Console (.aab)."
                        )
                    }
            }.onFailure {
                _status.value = _status.value.copy(
                    availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                    detail = "Sideloaded APK detected — Play AI Packs activate when installed via Google Play Console (.aab)."
                )
            }
            return
        }

        _status.value = _status.value.copy(
            availability = PlayAiPackAvailability.DOWNLOADING,
            progressFraction = 0.05f,
            detail = "Requesting Play AI Pack '$PACK_NAME'…"
        )
        runCatching {
            aiMgr.fetch(listOf(PACK_NAME))
                .addOnSuccessListener { states ->
                    val st = states.packStates()[PACK_NAME]
                    if (st != null) {
                        handlePackState(st)
                    } else {
                        _status.value = _status.value.copy(
                            availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                            progressFraction = 0f,
                            detail = "Pack '$PACK_NAME' is not bundled in this sideloaded APK. Use a HuggingFace preset or local .tflite file."
                        )
                    }
                }
                .addOnFailureListener { err ->
                    _status.value = _status.value.copy(
                        availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                        progressFraction = 0f,
                        detail = "Play AI Pack unavailable on sideloaded APK (${err.localizedMessage ?: "Play Store delivery inactive"}). Use HuggingFace presets."
                    )
                }
        }.onFailure { err ->
            _status.value = _status.value.copy(
                availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                progressFraction = 0f,
                detail = "Play AI Delivery fallback active (${err.localizedMessage ?: "no Play session"})."
            )
        }
    }

    private fun handlePackState(state: AiPackState) {
        when (state.status()) {
            AiPackStatus.COMPLETED -> {
                val assetsPath = runCatching { manager?.getPackLocation(PACK_NAME)?.assetsPath() }.getOrNull()
                val located = assetsPath?.let { resolveValidTfliteInDir(File(it)) }
                if (located != null) {
                    _status.value = PlayAiPackStatus(
                        packName = PACK_NAME,
                        availability = PlayAiPackAvailability.INSTALLED,
                        progressFraction = 1f,
                        detail = "Play AI Pack hydrated (${located.name} · ${located.length() / 1024} KB).",
                        resolvedModelPath = located.absolutePath
                    )
                    onPackModelLocated(located)
                } else {
                    _status.value = _status.value.copy(
                        availability = PlayAiPackAvailability.NOT_INSTALLED,
                        progressFraction = 0f,
                        detail = "Play AI Pack completed, but no valid TFL3 .tflite file was found."
                    )
                }
            }
            AiPackStatus.DOWNLOADING, AiPackStatus.TRANSFERRING, AiPackStatus.PENDING -> {
                val total = state.totalBytesToDownload().coerceAtLeast(1L)
                val frac = (state.bytesDownloaded().toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f)
                _status.value = _status.value.copy(
                    availability = PlayAiPackAvailability.DOWNLOADING,
                    progressFraction = frac,
                    detail = "Downloading Play AI Pack (${state.bytesDownloaded() / (1024 * 1024)} MB / ${total / (1024 * 1024)} MB)…"
                )
            }
            AiPackStatus.WAITING_FOR_WIFI -> {
                _status.value = _status.value.copy(
                    availability = PlayAiPackAvailability.DOWNLOADING,
                    detail = "Play AI Pack waiting for Wi-Fi connection…"
                )
            }
            AiPackStatus.REQUIRES_USER_CONFIRMATION -> {
                _status.value = _status.value.copy(
                    availability = PlayAiPackAvailability.REQUIRES_CONFIRMATION,
                    detail = "Play Store confirmation needed for large cellular AI Pack download."
                )
            }
            AiPackStatus.FAILED, AiPackStatus.CANCELED -> {
                _status.value = _status.value.copy(
                    availability = PlayAiPackAvailability.SIDELOADED_OR_UNAVAILABLE,
                    progressFraction = 0f,
                    detail = "Play AI Pack unavailable (code=${state.errorCode()}) — use HuggingFace presets for sideloaded APKs."
                )
            }
            else -> {
                _status.value = _status.value.copy(
                    availability = PlayAiPackAvailability.NOT_INSTALLED,
                    progressFraction = 0f,
                    detail = "Play AI Pack '$PACK_NAME' not installed on this sideloaded build."
                )
            }
        }
    }

    private fun resolveValidTfliteInDir(dir: File): File? {
        if (!dir.exists() || !dir.isDirectory) return null
        val preferred = File(dir, MODEL_ASSET_NAME)
        if (preferred.exists() && LiteRtEmbedder.isValidTfliteFlatBuffer(preferred)) {
            return preferred
        }
        return dir.walkTopDown()
            .firstOrNull { it.isFile && it.extension.equals("tflite", ignoreCase = true) && LiteRtEmbedder.isValidTfliteFlatBuffer(it) }
    }

    fun shutdown() {
        if (listenerRegistered) {
            runCatching { manager?.unregisterListener(stateListener) }
            listenerRegistered = false
        }
    }
}
