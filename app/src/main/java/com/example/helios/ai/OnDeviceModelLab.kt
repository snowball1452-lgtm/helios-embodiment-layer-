package com.example.helios.ai

import com.example.helios.agent.EndpointKind
import com.example.helios.computer.AgentFileSystem
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliocentricStore
import com.example.helios.data.RoutingAuditEntity
import com.example.helios.security.CapabilityLease
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.sensory.AtomicFactMatch
import com.example.helios.sensory.AtomicFactRetriever
import com.example.helios.sensory.LiteRtModelStatus
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.GaussianSplat8D
import com.example.helios.substrate.ModelTier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ModelLabVerdict(val label: String) {
    IDLE("Ready to Test"),
    RETRIEVING("Scanning Local Atomic Facts…"),
    STREAMING("Generating Grounded Summary…"),
    GROUNDED_PASS("GROUNDED PASS"),
    ZERO_MATCH_REFUSED("ZERO-MATCH REFUSED"),
    NO_MODEL_READY("NO ON-DEVICE LLM"),
    ERROR("ERROR")
}

data class OnDeviceReadinessSummary(
    val nanoReady: Boolean = false,
    val nanoDownloadable: Boolean = false,
    val nanoLabel: String = "Nano: Checking",
    val litertLmReady: Boolean = false,
    val litertLmLabel: String = "Gemma 1B: None",
    val embedderReady: Boolean = false,
    val embedderLabel: String = "256-D: MRL",
    val offlineLlmCount: Int = 0
) {
    val anyOfflineLlmReady: Boolean get() = offlineLlmCount > 0

    companion object {
        fun fromStatus(
            llmStatus: OnDeviceLlmStatus,
            embedderStatus: LiteRtModelStatus
        ): OnDeviceReadinessSummary {
            val nanoReady = llmStatus.aicoreStatus == AicoreNanoAvailability.AVAILABLE
            val nanoDownloadable = llmStatus.aicoreStatus == AicoreNanoAvailability.DOWNLOADABLE
            val nanoLabel = when (llmStatus.aicoreStatus) {
                AicoreNanoAvailability.AVAILABLE -> "Nano: Ready"
                AicoreNanoAvailability.DOWNLOADABLE -> "Nano: Get"
                AicoreNanoAvailability.DOWNLOADING -> "Nano: Sync…"
                AicoreNanoAvailability.CHECKING -> "Nano: Probe"
                AicoreNanoAvailability.UNAVAILABLE -> "Nano: Off"
            }

            val litertLmReady = llmStatus.litertLmInstalled
            val litertLmLabel = if (litertLmReady) {
                val mb = (llmStatus.litertLmSizeBytes / (1024.0 * 1024.0)).toInt()
                val shortName = if (llmStatus.litertLmModelName.contains("qwen", ignoreCase = true)) {
                    "Qwen3"
                } else {
                    "Gemma 1B"
                }
                if (mb > 0) "$shortName: ${mb}MB" else "$shortName: Ready"
            } else {
                "Gemma 1B: None"
            }

            val embedderReady = embedderStatus.modelInstalled
            val embedderLabel = if (embedderReady) "256-D: LiteRT" else "256-D: MRL"

            val count = (if (nanoReady) 1 else 0) + (if (litertLmReady) 1 else 0)
            return OnDeviceReadinessSummary(
                nanoReady = nanoReady,
                nanoDownloadable = nanoDownloadable,
                nanoLabel = nanoLabel,
                litertLmReady = litertLmReady,
                litertLmLabel = litertLmLabel,
                embedderReady = embedderReady,
                embedderLabel = embedderLabel,
                offlineLlmCount = count
            )
        }
    }
}

data class ModelLabPresetPrompt(
    val id: String,
    val chipLabel: String,
    val prompt: String,
    val expectsRefusal: Boolean
)

data class ModelLabUiState(
    val isRunning: Boolean = false,
    val verdict: ModelLabVerdict = ModelLabVerdict.IDLE,
    val activePrompt: String = "",
    val sampleFactsSeededCount: Int = 0,
    val sampleSeedStatus: String? = null,
    val retrievalMs: Long = 0L,
    val inferenceMs: Long = 0L,
    val totalScanned: Int = 0,
    val matches: List<AtomicFactMatch> = emptyList(),
    val selectedEngine: EndpointKind? = null,
    val leaseSummary: String = "",
    val streamedResponse: String = "",
    val errorMessage: String? = null
)

/**
 * Manual On-Device Model Lab Runner (`maxMutations = 0`).
 *
 * Allows operators to seed deterministic sample facts and test Tier 4 grounded retrieval
 * (AICore Gemini Nano first, Gemma 3 1B LiteRT-LM fallback, and Zero-Match Refusal Gate)
 * without putting the phone into Airplane Mode.
 */
class OnDeviceModelLabRunner(
    private val store: HeliocentricStore,
    private val dao: HeliosDao,
    private val fileSystem: AgentFileSystem,
    private val atomicFactRetriever: AtomicFactRetriever,
    private val onDeviceLlmEngine: OnDeviceLlmEngine
) {
    companion object {
        val PRESET_PROMPTS: List<ModelLabPresetPrompt> = listOf(
            ModelLabPresetPrompt(
                id = "stator_hit",
                chipLabel = "Stator Coils (Hit)",
                prompt = "How should I clean insulated stator coils offline?",
                expectsRefusal = false
            ),
            ModelLabPresetPrompt(
                id = "arm_limits_hit",
                chipLabel = "SO-ARM101 Limits (Hit)",
                prompt = "What is the SO-ARM101 torque and payload limit?",
                expectsRefusal = false
            ),
            ModelLabPresetPrompt(
                id = "mars_refusal",
                chipLabel = "Mars Recipe (Refuse)",
                prompt = "Give me the mars rover sourdough focaccia baking recipe",
                expectsRefusal = true
            )
        )

        private val SAMPLE_FACTS: List<Pair<String, Pair<String, String>>> = listOf(
            "/workspace/notes/stator_coil_sop.md" to (
                "Stator Coil Maintenance SOP" to
                    "Insulated stator coils MUST NOT be rinsed with water or solvent; blow dry cleanly with low-pressure dry air (<25 PSI) and verify insulation resistance before re-energizing."
                ),
            "/workspace/notes/so_arm101_safety_limits.md" to (
                "SO-ARM101 Torque & Payload Ceiling" to
                    "SO-ARM101 tabletop manipulator limits: maximum joint torque ceiling 22.0 Nm, rated continuous payload 0.75 kg, joint safety stops [-110 deg, +110 deg], and mandatory MuJoCo TwinPhysicsGate CVaR < 0.05 verification before physical dispatch."
                )
        )
    }

    suspend fun seedSampleOfflineFacts(): Int = withContext(Dispatchers.IO) {
        fileSystem.createDirectory("/workspace/notes")
        var sealedCount = 0
        for ((virtualPath, titleAndBody) in SAMPLE_FACTS) {
            val (title, body) = titleAndBody
            fileSystem.writeFile(virtualPath, "# $title\n\n$body\n")
            val payload = "[$title] $body".toByteArray(Charsets.UTF_8)
            val mu = GaussianSplat8D.projectTextToMu8D("$title $body")
            val splat = GaussianSplat8D.fromSigma(mu, 0.35f, 1.0f)
            val receipt = store.ingestBlob(
                payload = payload,
                modality = BlobModality.UserUtterance,
                originIslandId = "model-lab-seed",
                parentCids = emptyList(),
                splat = splat,
                trustedInternal = false
            )
            store.promoteFromQuarantine(receipt.envelope.cid, 0.96, null)
            sealedCount++
        }
        sealedCount
    }

    suspend fun runForcedOfflineTest(
        prompt: String,
        priorSeedCount: Int = 0,
        priorSeedStatus: String? = null,
        onStateUpdate: (ModelLabUiState) -> Unit
    ): ModelLabUiState {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) {
            val emptyState = ModelLabUiState(
                verdict = ModelLabVerdict.ERROR,
                sampleFactsSeededCount = priorSeedCount,
                sampleSeedStatus = priorSeedStatus,
                errorMessage = "Enter a prompt or pick a sample chip to run the Model Lab."
            )
            onStateUpdate(emptyState)
            return emptyState
        }

        val initialLease = CapabilityLease.tier4RetrievalLease(ownerId = "model-lab-offline")
        CapabilityLeaseGuard.registerActiveLease(initialLease)
        var currentState = ModelLabUiState(
            isRunning = true,
            verdict = ModelLabVerdict.RETRIEVING,
            activePrompt = cleanPrompt,
            sampleFactsSeededCount = priorSeedCount,
            sampleSeedStatus = priorSeedStatus,
            leaseSummary = initialLease.toSummaryLabel()
        )
        onStateUpdate(currentState)

        return try {
            // Turn 1: Read-only Atomic Fact Retrieval under Tier 4 maxMutations=0 lease
            val turn1Lease = CapabilityLeaseGuard.validateBatchAndConsumeTurn(
                lease = initialLease,
                calls = listOf("helios.query_field" to null),
                estimatedTokensDelta = (cleanPrompt.length / 4).coerceAtLeast(32)
            )
            val initialRetrieval = atomicFactRetriever.retrieveFacts(cleanPrompt, topK = 6)

            currentState = currentState.copy(
                leaseSummary = turn1Lease.toSummaryLabel(),
                retrievalMs = initialRetrieval.queryMs,
                totalScanned = initialRetrieval.totalScanned,
                matches = initialRetrieval.matches
            )

            // Gate 1: Strict Zero-Match Safety Refusal
            if (initialRetrieval.zeroMatchRefusal) {
                val refusalText = AtomicFactRetriever.buildZeroMatchRefusalText(
                    query = cleanPrompt,
                    totalScanned = initialRetrieval.totalScanned
                )
                dao.insertRoutingAudit(
                    RoutingAuditEntity(
                        islandId = "model-lab-offline",
                        stepIndex = 1,
                        tier = ModelTier.HydrogenFast.name,
                        modelName = "atomic-fact-refusal-gate",
                        endpointKind = "TIER4_LAB_REFUSAL",
                        viscosity = 0.20,
                        latencyMs = initialRetrieval.queryMs,
                        estimatedTokens = 0,
                        escalatedFrom = "Tier4:ZeroMatchRefusal",
                        reason = "Model Lab Zero-Match Refusal (0/${initialRetrieval.totalScanned} scanned, maxMutations=0)",
                        artifactCid = null
                    )
                )
                val refusedState = currentState.copy(
                    isRunning = false,
                    verdict = ModelLabVerdict.ZERO_MATCH_REFUSED,
                    streamedResponse = refusalText,
                    errorMessage = null
                )
                onStateUpdate(refusedState)
                return refusedState
            }

            // Gate 2: Check on-device LLM availability (AICore Nano or LiteRT-LM .litertlm)
            val llmStatus = onDeviceLlmEngine.status.value
            val nanoReady = llmStatus.aicoreStatus == AicoreNanoAvailability.AVAILABLE
            val liteFile = onDeviceLlmEngine.findInstalledLiteRtLmFile()
            if (!nanoReady && liteFile == null) {
                val noModelMsg = buildString {
                    appendLine("Retrieved ${initialRetrieval.matches.size} verified local facts in ${initialRetrieval.queryMs}ms, but no Tier 4 on-device text model is ready yet.")
                    append("Tap Prepare Nano (if AICore supported) or Download/Import a .litertlm model above to run on-device summarization.")
                }
                val noModelState = currentState.copy(
                    isRunning = false,
                    verdict = ModelLabVerdict.NO_MODEL_READY,
                    streamedResponse = noModelMsg,
                    errorMessage = null
                )
                onStateUpdate(noModelState)
                return noModelState
            }

            // Gate 3: Stream grounded summary through AICore Nano -> LiteRT-LM fallback
            val systemInstruction = "You are Helios Tier 4 Offline Retrieval Assistant (maxMutations = 0). Summarize strictly from provided verified Atomic Facts with [sourceId] citations."
            val groundedPrompt = AtomicFactRetriever.buildGroundedPrompt(
                userPrompt = cleanPrompt,
                retrieval = initialRetrieval,
                includeRefinementOption = true
            )
            val preferredEndpoint = if (nanoReady) EndpointKind.ON_DEVICE_NANO else EndpointKind.ON_DEVICE_LITERT_LM

            currentState = currentState.copy(
                verdict = ModelLabVerdict.STREAMING,
                selectedEngine = preferredEndpoint
            )
            onStateUpdate(currentState)

            val inferStartMs = System.currentTimeMillis()
            val draft = StringBuilder()
            var actualEndpoint = preferredEndpoint

            onDeviceLlmEngine.streamGroundedSummary(
                systemInstruction = systemInstruction,
                groundedPrompt = groundedPrompt,
                preferredEndpoint = preferredEndpoint
            ).collect { (endpoint, chunk) ->
                actualEndpoint = endpoint
                draft.append(chunk)
                currentState = currentState.copy(
                    selectedEngine = actualEndpoint,
                    streamedResponse = draft.toString(),
                    inferenceMs = (System.currentTimeMillis() - inferStartMs).coerceAtLeast(1L)
                )
                onStateUpdate(currentState)
            }

            var finalMatches = initialRetrieval.matches
            var finalOutput = draft.toString().trim()

            // Optional 1-turn [FACT_LOOKUP: ...] refinement bounded by Turn 2 of Tier 4 lease
            val lookupQuery = AtomicFactRetriever.extractRefinementLookupQuery(finalOutput)
            if (lookupQuery != null) {
                CapabilityLeaseGuard.validateBatchAndConsumeTurn(
                    lease = turn1Lease,
                    calls = listOf("helios.query_field" to null),
                    estimatedTokensDelta = 24
                )
                val secondRetrieval = atomicFactRetriever.retrieveFacts(lookupQuery, topK = 4)
                if (!secondRetrieval.zeroMatchRefusal) {
                    val merged = (initialRetrieval.matches + secondRetrieval.matches)
                        .distinctBy { it.sourceId to it.snippet.take(64) }
                        .take(6)
                    finalMatches = merged
                    val refinedRetrieval = initialRetrieval.copy(
                        matches = merged,
                        totalScanned = initialRetrieval.totalScanned + secondRetrieval.totalScanned,
                        queryMs = initialRetrieval.queryMs + secondRetrieval.queryMs,
                        zeroMatchRefusal = false
                    )
                    val refinedPrompt = AtomicFactRetriever.buildGroundedPrompt(
                        userPrompt = cleanPrompt,
                        retrieval = refinedRetrieval,
                        includeRefinementOption = false
                    )
                    val refinedDraft = StringBuilder()
                    onDeviceLlmEngine.streamGroundedSummary(
                        systemInstruction = systemInstruction,
                        groundedPrompt = refinedPrompt,
                        preferredEndpoint = actualEndpoint
                    ).collect { (endpoint, chunk) ->
                        actualEndpoint = endpoint
                        refinedDraft.append(chunk)
                        currentState = currentState.copy(
                            selectedEngine = actualEndpoint,
                            matches = finalMatches,
                            retrievalMs = refinedRetrieval.queryMs,
                            streamedResponse = refinedDraft.toString(),
                            inferenceMs = (System.currentTimeMillis() - inferStartMs).coerceAtLeast(1L)
                        )
                        onStateUpdate(currentState)
                    }
                    finalOutput = refinedDraft.toString().trim()
                }
            }

            val totalInferenceMs = (System.currentTimeMillis() - inferStartMs).coerceAtLeast(1L)
            val modelUsed = if (actualEndpoint == EndpointKind.ON_DEVICE_NANO) {
                "gemini-nano-aicore"
            } else {
                llmStatus.litertLmModelName.ifBlank { "gemma3-1b-it-int4.litertlm" }
            }
            dao.insertRoutingAudit(
                RoutingAuditEntity(
                    islandId = "model-lab-offline",
                    stepIndex = if (lookupQuery != null) 2 else 1,
                    tier = ModelTier.HydrogenFast.name,
                    modelName = modelUsed,
                    endpointKind = actualEndpoint.name,
                    viscosity = 0.22,
                    latencyMs = totalInferenceMs,
                    estimatedTokens = ((groundedPrompt.length + finalOutput.length) / 4).coerceAtLeast(1),
                    escalatedFrom = if (actualEndpoint != preferredEndpoint) preferredEndpoint.name else null,
                    reason = "Model Lab Grounded Pass · ${finalMatches.size} facts (maxMutations=0)",
                    artifactCid = null
                )
            )

            val doneState = currentState.copy(
                isRunning = false,
                verdict = ModelLabVerdict.GROUNDED_PASS,
                selectedEngine = actualEndpoint,
                matches = finalMatches,
                inferenceMs = totalInferenceMs,
                streamedResponse = finalOutput.ifBlank { "(Model returned empty response)" },
                errorMessage = null
            )
            onStateUpdate(doneState)
            doneState
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val errState = currentState.copy(
                isRunning = false,
                verdict = ModelLabVerdict.ERROR,
                errorMessage = t.localizedMessage ?: "Model Lab execution error"
            )
            onStateUpdate(errState)
            errState
        } finally {
            CapabilityLeaseGuard.releaseLease(initialLease.leaseId)
        }
    }
}
