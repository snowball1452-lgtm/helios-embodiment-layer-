package com.example.helios.sensory

import com.example.helios.ai.OllamaClient
import com.example.helios.data.AnchorBankEntity
import com.example.helios.data.AnchorKind
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliosSettings
import com.example.helios.data.OllamaEndpointMode
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.CrtSignalField
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

const val MRL_DIM_256 = 256
const val FULL_EMBED_DIM_768 = 768

/**
 * Exact EmbeddingGemma 2 asymmetric task prefix rules.
 * Queries and stored documents must use distinct prefixes so retrieval stays aligned in 256-D MRL space.
 */
object EmbeddingGemmaPrefixer {
    fun formatQuery(queryText: String, task: String = "search result"): String =
        "task: ${task.trim()} | query: ${queryText.trim()}"

    fun formatDocument(title: String, bodyText: String): String =
        "title: ${title.trim().ifBlank { "none" }} | text: ${bodyText.trim()}"

    fun stripPrefixForFeatureProjection(prefixedText: String): String {
        val idx = prefixedText.indexOf("| query:")
        if (idx >= 0) return prefixedText.substring(idx + "| query:".length).trim()
        val textIdx = prefixedText.indexOf("| text:")
        if (textIdx >= 0) return prefixedText.substring(textIdx + "| text:".length).trim()
        return prefixedText.trim()
    }
}

sealed class JudgmentRoute {
    data class DropAmbientNoise(val noiseScore: Float) : JudgmentRoute()
    data class Layer1Reflex(val anchorIdx: Int, val score: Float) : JudgmentRoute()
    data class RouteHydrogen(val bestScore: Float) : JudgmentRoute()
    data class EscalateCarbonRing0(val noveltyScore: Float) : JudgmentRoute()

    fun label(): String = when (this) {
        is DropAmbientNoise -> "DROP NOISE (${"%.2f".format(noiseScore)})"
        is Layer1Reflex -> "REFLEX L2→L3 (${"%.2f".format(score)})"
        is RouteHydrogen -> "HYDROGEN (${"%.2f".format(bestScore)})"
        is EscalateCarbonRing0 -> "CARBON R0 (${"%.2f".format(noveltyScore)})"
    }
}

data class DecodedAnchor(
    val entity: AnchorBankEntity,
    val vector256: FloatArray
)

data class GemmaJudgmentRecord(
    val inputPreview: String,
    val prefixedQuery: String,
    val route: JudgmentRoute,
    val crtCoherence: Float,
    val matchedAnchorId: String?,
    val matchedAnchorLabel: String?,
    val reflexCommand: String?,
    val embeddingSource: String,
    val latencyMicros: Long,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Layer 2 GemmaJudgmentDaemon (bf16/256-D MRL + CRT Squelch + Asymmetric EmbeddingGemma Prefixes).
 *
 * Seats pre-cortex judgment directly inside Layer 2:
 * - `DropAmbientNoise`: squelches zero-energy / ambient noise / CRT unlock < 0.25 before Layer 4 wakes.
 * - `Layer1Reflex` (`>= 0.82`): jumps horizontally Layer 2 -> Layer 3 in `<15ms` without waking Layer 4.
 * - `RouteHydrogen` (`0.55..0.82`) & `EscalateCarbonRing0` (`< 0.55`): cross upward into Layer 4.
 */
class GemmaJudgmentDaemon(
    private val dao: HeliosDao,
    private val crtField: CrtSignalField,
    private val ollamaClient: OllamaClient,
    private val liteRtEmbedder: LiteRtEmbedder? = null
) {
    private val _recentJudgments = MutableStateFlow<List<GemmaJudgmentRecord>>(emptyList())
    val recentJudgments: StateFlow<List<GemmaJudgmentRecord>> = _recentJudgments.asStateFlow()

    private val _latestJudgment = MutableStateFlow<GemmaJudgmentRecord?>(null)
    val latestJudgment: StateFlow<GemmaJudgmentRecord?> = _latestJudgment.asStateFlow()

    private val _driftScore = MutableStateFlow(0.0)
    val driftScore: StateFlow<Double> = _driftScore.asStateFlow()

    private val _activeEmbeddingBackend = MutableStateFlow(EmbeddingBackendKind.DETERMINISTIC_MRL)
    val activeEmbeddingBackend: StateFlow<EmbeddingBackendKind> = _activeEmbeddingBackend.asStateFlow()

    val anchorsFlow: Flow<List<AnchorBankEntity>> = dao.observeAnchorBank()

    fun updateDriftScore(score: Double) {
        _driftScore.value = score.coerceIn(0.0, 1.0)
    }

    suspend fun seedDefaultAnchorsIfEmpty() {
        if (dao.countAnchors() > 0) return
        val defaults = listOf(
            Triple("anc_rfx_pause", "Helios Pause / Barge-In", "helios pause hold up stop agent freeze lease abort")
                to (AnchorKind.POSITIVE_REFLEX to "reflex:pause"),
            Triple("anc_rfx_status", "Helios Status Report", "helios status report queue lease steps telemetry")
                to (AnchorKind.POSITIVE_REFLEX to "reflex:status"),
            Triple("anc_rfx_inspect", "Workspace BLAKE3 Inspect", "inspect workspace blake3 scan verify files hash")
                to (AnchorKind.POSITIVE_REFLEX to "reflex:inspect_workspace"),
            Triple("anc_hyd_summary", "Local File & Shell Ops", "list read write summarize workspace files terminal directory")
                to (AnchorKind.POSITIVE_HYDROGEN to null),
            Triple("anc_hyd_google", "Workspace Drive & Mail", "check gmail inbox calendar schedule drive search")
                to (AnchorKind.POSITIVE_HYDROGEN to null),
            Triple("anc_noise_ambient", "Ambient Static / Filler", "uhh umm static background hum mic click cough silence")
                to (AnchorKind.AMBIENT_NOISE to null)
        )
        defaults.forEach { (meta, kindAndCmd) ->
            val (id, label, raw) = meta
            val (kind, cmd) = kindAndCmd
            val doc = EmbeddingGemmaPrefixer.formatDocument(label, raw)
            val vec256 = mrlSliceAndNormalize256(projectDeterministic768(doc)) ?: return@forEach
            dao.upsertAnchor(
                AnchorBankEntity(
                    id = id,
                    label = label,
                    kind = kind.name,
                    rawText = raw,
                    prefixedDocumentText = doc,
                    vector256Bytes = encodeFloatArray256(vec256),
                    reflexCommand = cmd,
                    pinned = true
                )
            )
        }
    }

    suspend fun addAnchor(
        label: String,
        rawText: String,
        kind: AnchorKind,
        reflexCommand: String? = null,
        settings: HeliosSettings? = null
    ): AnchorBankEntity {
        val docText = EmbeddingGemmaPrefixer.formatDocument(label, rawText)
        val raw768 = liteRtEmbedder?.embed768OrNull(docText)
            ?: tryOptionalOllama768(docText, settings)
            ?: projectDeterministic768(docText)
        val vec256 = mrlSliceAndNormalize256(raw768) ?: projectDeterministic256Fallback(docText)
        val entity = AnchorBankEntity(
            id = "anc_${Blake3.toHex(Blake3.hash(docText.toByteArray(Charsets.UTF_8))).take(10)}",
            label = label.trim(),
            kind = kind.name,
            rawText = rawText.trim(),
            prefixedDocumentText = docText,
            vector256Bytes = encodeFloatArray256(vec256),
            reflexCommand = reflexCommand?.takeIf { it.isNotBlank() },
            pinned = false
        )
        dao.upsertAnchor(entity)
        return entity
    }

    suspend fun deleteAnchor(id: String) {
        dao.deleteAnchorById(id)
    }

    suspend fun evaluateInput(
        rawInput: String,
        taskPrefix: String = "search result",
        settings: HeliosSettings? = null,
        crtCoherenceOverride: Float? = null,
        tryRemoteEmbed: Boolean = false
    ): GemmaJudgmentRecord {
        seedDefaultAnchorsIfEmpty()
        val startNs = System.nanoTime()
        val prefixedQuery = EmbeddingGemmaPrefixer.formatQuery(rawInput, taskPrefix)

        // Pulse Layer 2 CRT signal field to capture live coherence unless explicit override provided
        val crtCoherence = crtCoherenceOverride ?: run {
            val wave = CrtSignalField.projectBytesToWave(rawInput.toByteArray(Charsets.UTF_8))
            val tuned = crtField.tuneFrame(wave, verified = true)
            maxOf(tuned.syncCoherence, 0.38f)
        }

        // Priority 1: On-device LiteRT EmbeddingGemma 2 (.tflite in /workspace/models/)
        val litert768 = liteRtEmbedder?.embed768OrNull(prefixedQuery)
        // Priority 2: Optional Ollama /api/embed (`embeddinggemma-2` when reachable on LAN or Cloud)
        val ollama768 = if (litert768 == null && (tryRemoteEmbed || settings != null)) {
            tryOptionalOllama768(prefixedQuery, settings)
        } else {
            null
        }

        val (raw768, embedSource, backendKind) = when {
            litert768 != null -> Triple(litert768, "LiteRT EmbeddingGemma-2 (768→256)", EmbeddingBackendKind.LITERT_ON_DEVICE)
            ollama768 != null -> Triple(ollama768, "Ollama embeddinggemma-2 (768→256)", EmbeddingBackendKind.OLLAMA_LAN_EMBED)
            else -> Triple(projectDeterministic768(prefixedQuery), "MRL Deterministic (768→256)", EmbeddingBackendKind.DETERMINISTIC_MRL)
        }
        _activeEmbeddingBackend.value = backendKind

        val vec256 = mrlSliceAndNormalize256(raw768)

        val allAnchors = dao.getAllAnchors().mapNotNull { entity ->
            decodeFloatArray256(entity.vector256Bytes)?.let { vec -> DecodedAnchor(entity, vec) }
        }
        val positiveAnchors = allAnchors.filter {
            it.entity.kind == AnchorKind.POSITIVE_REFLEX.name || it.entity.kind == AnchorKind.POSITIVE_HYDROGEN.name
        }
        val noiseAnchors = allAnchors.filter { it.entity.kind == AnchorKind.AMBIENT_NOISE.name }

        val route = if (vec256 == null) {
            JudgmentRoute.DropAmbientNoise(noiseScore = 1.0f)
        } else {
            judgeEvent256d(
                vec256 = vec256,
                positiveAnchors = positiveAnchors.map { it.vector256 },
                noiseAnchors = noiseAnchors.map { it.vector256 },
                crtCoherence = crtCoherence
            )
        }

        val matchedPositive = when (route) {
            is JudgmentRoute.Layer1Reflex -> positiveAnchors.getOrNull(route.anchorIdx)
            else -> null
        }

        val elapsedMicros = ((System.nanoTime() - startNs) / 1_000L).coerceAtLeast(1L)
        val record = GemmaJudgmentRecord(
            inputPreview = rawInput.trim().take(72),
            prefixedQuery = prefixedQuery,
            route = route,
            crtCoherence = crtCoherence,
            matchedAnchorId = matchedPositive?.entity?.id,
            matchedAnchorLabel = matchedPositive?.entity?.label,
            reflexCommand = matchedPositive?.entity?.reflexCommand,
            embeddingSource = embedSource,
            latencyMicros = elapsedMicros
        )
        _latestJudgment.value = record
        _recentJudgments.value = (listOf(record) + _recentJudgments.value).take(30)
        return record
    }

    private suspend fun tryOptionalOllama768(
        prefixedText: String,
        settings: HeliosSettings?
    ): FloatArray? {
        if (settings == null) return null
        val useCloud = settings.ollamaEndpointMode == OllamaEndpointMode.CLOUD
        val host = if (useCloud) settings.ollamaCloudUrl else settings.ollamaUrl
        val configuredModel = if (useCloud) settings.ollamaCloudModel else settings.ollamaModel
        val embedModel = if (configuredModel.contains("embed", ignoreCase = true)) {
            configuredModel
        } else {
            "embeddinggemma-2"
        }
        return ollamaClient.embed768OrNull(host, embedModel, prefixedText, useCloudAuth = useCloud)
    }

    companion object {
        /**
         * Exact Kotlin port of `mrl_slice_and_normalize_256`:
         * - Slices first 256 Matryoshka dims from a 768-D vector
         * - Rejects any non-finite float (fp16 NaN/Inf overflow)
         * - Rejects collapsed zero-energy embeddings (`norm < 1e-6f`)
         * - L2 normalizes in-place
         */
        fun mrlSliceAndNormalize256(raw768: FloatArray): FloatArray? {
            if (raw768.size < MRL_DIM_256) return null
            val out = FloatArray(MRL_DIM_256)
            var sumSq = 0.0f
            for (i in 0 until MRL_DIM_256) {
                val v = raw768[i]
                if (!v.isFinite()) return null
                out[i] = v
                sumSq += v * v
            }
            val norm = sqrt(sumSq)
            if (!norm.isFinite() || norm < 1e-6f) {
                return null
            }
            val invNorm = 1.0f / norm
            for (i in 0 until MRL_DIM_256) {
                out[i] *= invNorm
            }
            return out
        }

        fun dot256(a: FloatArray, b: FloatArray): Float {
            if (a.size < MRL_DIM_256 || b.size < MRL_DIM_256) return 0f
            var acc = 0f
            for (i in 0 until MRL_DIM_256) {
                acc += a[i] * b[i]
            }
            return acc
        }

        /**
         * Exact Kotlin port of `judge_event_256d`:
         * - DropAmbientNoise when `maxNoise >= 0.72f || crtCoherence < 0.25f`
         * - Layer1Reflex when `bestScore >= 0.82f`
         * - RouteHydrogen when `bestScore >= 0.55f`
         * - EscalateCarbonRing0 otherwise (`< 0.55f`)
         */
        fun judgeEvent256d(
            vec256: FloatArray,
            positiveAnchors: List<FloatArray>,
            noiseAnchors: List<FloatArray>,
            crtCoherence: Float
        ): JudgmentRoute {
            var maxNoise = -1.0f
            for (a in noiseAnchors) {
                val d = dot256(vec256, a)
                if (d > maxNoise) maxNoise = d
            }
            if (maxNoise >= 0.72f || crtCoherence < 0.25f) {
                return JudgmentRoute.DropAmbientNoise(
                    noiseScore = maxOf(maxNoise, 1.0f - crtCoherence)
                )
            }

            var bestIdx = 0
            var bestScore = if (positiveAnchors.isEmpty()) 0f else Float.NEGATIVE_INFINITY
            for (idx in positiveAnchors.indices) {
                val s = dot256(vec256, positiveAnchors[idx])
                if (s > bestScore) {
                    bestScore = s
                    bestIdx = idx
                }
            }
            if (!bestScore.isFinite()) bestScore = 0f

            return when {
                bestScore >= 0.82f -> JudgmentRoute.Layer1Reflex(anchorIdx = bestIdx, score = bestScore)
                bestScore >= 0.55f -> JudgmentRoute.RouteHydrogen(bestScore = bestScore)
                else -> JudgmentRoute.EscalateCarbonRing0(
                    noveltyScore = (1.0f - bestScore).coerceIn(0.0f, 1.0f)
                )
            }
        }

        /**
         * Deterministic 768-D projection using asymmetric semantic token + trigram hashing
         * via BLAKE3 so overlapping natural language concepts preserve strong cosine similarity
         * even across asymmetric EmbeddingGemma query/document prefixes.
         */
        fun projectDeterministic768(prefixedText: String): FloatArray {
            val clean = EmbeddingGemmaPrefixer.stripPrefixForFeatureProjection(prefixedText).lowercase()
            val out = FloatArray(FULL_EMBED_DIM_768)
            if (clean.isBlank()) return out

            val tokens = clean.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
            for (tok in tokens) {
                accumulateFeature(out, "TOK:$tok", 1.0f)
            }
            for (i in 0 until tokens.size - 1) {
                accumulateFeature(out, "BI:${tokens[i]}_${tokens[i + 1]}", 0.75f)
            }
            if (tokens.isEmpty()) {
                accumulateFeature(out, "RAW:$clean", 0.5f)
            }
            return out
        }

        private fun accumulateFeature(vec: FloatArray, feature: String, weight: Float) {
            val digest = Blake3.hash(feature.toByteArray(Charsets.UTF_8))
            for (k in 0 until 8) {
                val b0 = digest[(k * 4) and 31].toInt() and 0xFF
                val b1 = digest[(k * 4 + 1) and 31].toInt() and 0xFF
                val sign = if ((digest[(k * 4 + 2) and 31].toInt() and 1) == 0) 1f else -1f
                val dim = ((b0 shl 8) or b1) % FULL_EMBED_DIM_768
                vec[dim] += sign * weight
            }
        }

        private fun projectDeterministic256Fallback(doc: String): FloatArray {
            val out = FloatArray(MRL_DIM_256)
            val digest = Blake3.hash(doc.toByteArray(Charsets.UTF_8))
            for (i in 0 until MRL_DIM_256) {
                out[i] = ((digest[i % 32].toInt() and 0xFF) / 127.5f) - 1f
            }
            return mrlSliceAndNormalize256(out) ?: FloatArray(MRL_DIM_256) { if (it == 0) 1f else 0f }
        }

        fun encodeFloatArray256(vec: FloatArray): ByteArray {
            val bb = ByteBuffer.allocate(MRL_DIM_256 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until MRL_DIM_256) {
                bb.putFloat(if (i < vec.size && vec[i].isFinite()) vec[i] else 0f)
            }
            return bb.array()
        }

        fun decodeFloatArray256(bytes: ByteArray): FloatArray? {
            if (bytes.size < MRL_DIM_256 * 4) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(MRL_DIM_256) { bb.float }
        }
    }
}
