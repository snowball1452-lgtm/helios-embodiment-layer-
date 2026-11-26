package com.example.helios.agent

import android.content.Context
import com.example.helios.ai.AicoreNanoAvailability
import com.example.helios.ai.ChatTurn
import com.example.helios.ai.GeminiCarbonClient
import com.example.helios.ai.LlmStreamEvent
import com.example.helios.ai.OllamaClient
import com.example.helios.ai.OnDeviceLlmEngine
import com.example.helios.ai.QuotaOrRateLimitException
import com.example.helios.body.BodyActionKind
import com.example.helios.body.BodyIntent
import com.example.helios.body.HeliosBody
import com.example.helios.computer.AgentComputerEngine
import com.example.helios.computer.ArtCraftMcpBridge
import com.example.helios.computer.ArtifactDescriptor
import com.example.helios.computer.ArtifactParser
import com.example.helios.computer.ArtifactShareDispatcher
import com.example.helios.computer.CavemanPrimitive
import com.example.helios.computer.DeltaAssertVerdict
import com.example.helios.computer.DriftWatchdog
import com.example.helios.computer.MujocoMotorBridge
import com.example.helios.computer.TwinPhysicsGate
import com.example.helios.data.AgentTaskEntity
import com.example.helios.data.ComputerTargetMode
import com.example.helios.data.ExecutionCheckpointEntity
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliosSettings
import com.example.helios.data.HeliocentricStore
import com.example.helios.data.OllamaEndpointMode
import com.example.helios.data.RoutingAuditEntity
import com.example.helios.data.RoutingOverride
import com.example.helios.data.TaskPriority
import com.example.helios.data.TaskStatus
import com.example.helios.google.CalendarEventItem
import com.example.helios.google.GoogleAuthManager
import com.example.helios.google.GoogleWorkspaceClient
import com.example.helios.security.AuthWallet
import com.example.helios.security.CapabilityLease
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.security.GateCoverageAuditor
import com.example.helios.security.LeaseViolationException
import com.example.helios.security.MissingVaultKeyException
import com.example.helios.security.PrivilegedActionCategory
import com.example.helios.security.VaultAliases
import com.example.helios.sensory.AtomicFactRetriever
import com.example.helios.sensory.GemmaJudgmentDaemon
import com.example.helios.sensory.JudgmentRoute
import com.example.helios.sensory.SensoryMonitor
import com.example.helios.sensory.ShopDrawerAuditEngine
import com.example.helios.sensory.VoiceSensoryBridge
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.CrtSignalField
import com.example.helios.substrate.CrtTuneStatus
import com.example.helios.substrate.GaussianSplat8D
import com.example.helios.substrate.ModelTier
import com.example.helios.substrate.PhenoDomain
import com.example.helios.substrate.ReflexAction
import com.example.helios.substrate.ReflexArcTable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class CheckpointStage(val label: String) {
    IDLE("Idle"),
    PRE_LLM("Pre-LLM & CRT Gate"),
    LLM_STREAM("LLM Stream"),
    PRE_TOOL("Pre-Tool Lease Gate"),
    POST_TOOL("Post-Tool PoW & Quarantine"),
    PAUSED_STEERING("Paused · HITL Steering"),
    AWAITING_VAULT_KEY("Paused · Vault Key Required"),
    COMPLETED("Completed"),
    INTERRUPTED("Interrupted"),
    ERROR("Error / Hard Stop")
}

data class PendingToolApproval(
    val islandId: String,
    val toolName: String,
    val summary: String,
    val argsPretty: String
)

data class PendingVaultKeyPrompt(
    val vaultAlias: String,
    val label: String,
    val checkpointKey: String
)

data class IslandRuntimeState(
    val activeIslandId: String? = null,
    val activeCheckpointKey: String? = null,
    val stage: CheckpointStage = CheckpointStage.IDLE,
    val activeTier: ModelTier? = null,
    val activeEndpointKind: EndpointKind? = null,
    val activeModel: String = "",
    val activeSpecialistRole: String = "",
    val activeCostLabel: String = "$",
    val activeTubeId: String? = null,
    val activeTubeConductance: Float = 1.0f,
    val routeReason: String = "",
    val streamingText: String = "",
    val activeLease: CapabilityLease? = null,
    val currentStep: Int = 0,
    val pendingApproval: PendingToolApproval? = null,
    val pendingVaultPrompt: PendingVaultKeyPrompt? = null,
    val pausedWorkingMemoryPreview: List<String> = emptyList(),
    val stopReason: String? = null,
    val errorMessage: String? = null,
    val isEcoShiftActive: Boolean = false,
    val activeCascadeTier: Int = 2
)

data class ConsoleEntry(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user", "assistant", "tool", "system"
    val content: String,
    val tierLabel: String? = null,
    val cid: String? = null,
    val triadSealHex: String? = null,
    val proofDetail: String? = null,
    val quarantined: Boolean = false,
    val artifact: ArtifactDescriptor? = null,
    val calendarEvents: List<CalendarEventItem> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

class PausedForSteeringException(val checkpointKey: String, val reason: String) :
    CancellationException(reason)

class HardStopException(val reason: String, val checkpointKey: String) :
    IllegalStateException(reason)

/**
 * Layer 4 Disposable SubagentIsland Runner with:
 * - Hardware-bound CapabilityLeases & hard TTL / Step / Token / 3-Retry stop ceilings
 * - Deterministic Room + Tri-Merkle Checkpointing & Replayable State
 * - Proof-of-Work verification (`MotorProofVerifier`) over LLM self-reporting
 * - Live HITL Pause & Steer ("tap on the shoulder") + JIT Out-of-Band Vault prompting
 * - Sentence-chunked TTS readback when triggered via VoiceSensoryBridge
 */
class SubagentIslandRunner(
    private val store: HeliocentricStore,
    private val crtField: CrtSignalField,
    private val router: HeliosRouter,
    private val computerEngine: AgentComputerEngine,
    private val ollamaClient: OllamaClient,
    private val geminiClient: GeminiCarbonClient,
    private val googleAuthManager: GoogleAuthManager,
    private val googleWorkspaceClient: GoogleWorkspaceClient,
    private val authWallet: AuthWallet,
    private val sensoryMonitor: SensoryMonitor,
    private val reflexTable: ReflexArcTable,
    private val dao: HeliosDao,
    private val gemmaJudgmentDaemon: GemmaJudgmentDaemon? = null,
    private val appContext: Context? = null,
    private val artCraftBridge: ArtCraftMcpBridge? = null,
    private val twinPhysicsGate: TwinPhysicsGate? = null,
    private val mujocoBridge: MujocoMotorBridge? = null,
    private val gateCoverageAuditor: GateCoverageAuditor? = null,
    private val onDeviceLlmEngine: OnDeviceLlmEngine? = null,
    private val atomicFactRetriever: AtomicFactRetriever? = null,
    private val physarumBody: HeliosBody? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tubeUpdater = PhysarumTubeUpdater(dao)
    private var activeJob: Job? = null
    private var pendingApprovalDeferred: CompletableDeferred<Boolean>? = null
    private var voiceBridgeRef: VoiceSensoryBridge? = null

    @Volatile
    private var pauseRequested: Boolean = false

    @Volatile
    var lastLocalOllamaReachable: Boolean = false

    private val _islandState = MutableStateFlow(IslandRuntimeState())
    val islandState: StateFlow<IslandRuntimeState> = _islandState.asStateFlow()

    private val _crtStatus = MutableStateFlow(crtField.currentStatus())
    val crtStatus: StateFlow<CrtTuneStatus> = _crtStatus.asStateFlow()

    private val _consoleFeed = MutableStateFlow<List<ConsoleEntry>>(emptyList())
    val consoleFeed: StateFlow<List<ConsoleEntry>> = _consoleFeed.asStateFlow()

    fun attachVoiceBridge(bridge: VoiceSensoryBridge) {
        voiceBridgeRef = bridge
    }

    fun tuneCrtWithBytes(bytes: ByteArray, verified: Boolean): CrtTuneStatus {
        val wave = CrtSignalField.projectBytesToWave(bytes)
        val status = crtField.tuneFrame(wave, verified)
        _crtStatus.value = status
        return status
    }

    fun updateCrtLockThreshold(threshold: Float) {
        crtField.lockThreshold = threshold
        _crtStatus.value = crtField.currentStatus()
    }

    fun resetCrtPhosphor() {
        crtField.resetPhosphor()
        _crtStatus.value = crtField.currentStatus()
    }

    fun pauseForSteering(reason: String = "Operator paused session for HITL steering") {
        if (_islandState.value.activeIslandId == null && activeJob?.isActive != true) return
        pauseRequested = true
        CapabilityLeaseGuard.revokeActiveLeases(reason)
        pendingApprovalDeferred?.complete(false)
        pendingApprovalDeferred = null
        appendConsole(
            ConsoleEntry(
                role = "system",
                content = "Pause requested ($reason) — lease frozen & checkpointing at current boundary…"
            )
        )
    }

    fun interruptActiveIsland() {
        pauseRequested = false
        pendingApprovalDeferred?.complete(false)
        pendingApprovalDeferred = null
        activeJob?.cancel(CancellationException("Interrupted by operator"))
        activeJob = null
        voiceBridgeRef?.stopSpeaking()
        _islandState.value = _islandState.value.copy(
            stage = CheckpointStage.INTERRUPTED,
            pendingApproval = null,
            activeIslandId = null
        )
        appendConsole(
            ConsoleEntry(
                role = "system",
                content = "Subagent island interrupted cleanly at checkpoint."
            )
        )
    }

    fun resolveToolApproval(approved: Boolean) {
        pendingApprovalDeferred?.complete(approved)
        pendingApprovalDeferred = null
        _islandState.value = _islandState.value.copy(pendingApproval = null)
    }

    fun dismissVaultPrompt() {
        _islandState.value = _islandState.value.copy(pendingVaultPrompt = null)
    }

    fun clearConsole() {
        _consoleFeed.value = emptyList()
    }

    fun appendConsole(entry: ConsoleEntry) {
        _consoleFeed.value = (_consoleFeed.value + entry).takeLast(140)
    }

    fun updateArtifactDriveLink(artifactId: String, driveFileId: String, webViewLink: String) {
        _consoleFeed.value = _consoleFeed.value.map { entry ->
            val art = entry.artifact
            if (art != null && art.id == artifactId) {
                entry.copy(artifact = art.copy(driveFileId = driveFileId, driveWebViewLink = webViewLink))
            } else {
                entry
            }
        }
    }

    fun launchInteractiveTurn(
        userPrompt: String,
        settings: HeliosSettings,
        sourceVoice: Boolean = false,
        initialJudgment: JudgmentRoute? = null
    ) {
        if (userPrompt.isBlank()) return
        interruptQuietlyIfRunning()
        pauseRequested = false

        val islandId = "island-${UUID.randomUUID().toString().take(8)}"
        val lease = CapabilityLease.defaultInteractiveLease(
            ownerId = islandId,
            maxSteps = settings.defaultStepBudget,
            tokenBudget = settings.defaultTokenBudget,
            ttlMs = settings.defaultWallClockSec * 1000L
        )
        activeJob = scope.launch {
            runCatching {
                runIslandPipeline(
                    islandId = islandId,
                    checkpointKey = islandId,
                    taskId = null,
                    userPrompt = userPrompt,
                    settings = settings,
                    initialLease = lease,
                    emitToConsole = true,
                    sourceVoice = sourceVoice,
                    initialJudgment = initialJudgment
                )
            }
        }
    }

    fun resumeFromCheckpointAsync(
        checkpointKey: String,
        steeringNote: String,
        settings: HeliosSettings,
        extendLeaseIfExhausted: Boolean = true
    ) {
        interruptQuietlyIfRunning()
        pauseRequested = false
        activeJob = scope.launch {
            val cp = dao.getCheckpointByKey(checkpointKey) ?: return@launch
            var restoredLease = runCatching {
                CapabilityLease.fromJson(JSONObject(cp.leaseJson))
            }.getOrElse {
                CapabilityLease.defaultInteractiveLease(cp.islandId)
            }
            if (extendLeaseIfExhausted) {
                restoredLease = restoredLease.copy(
                    maxSteps = maxOf(restoredLease.maxSteps, restoredLease.stepsUsed + 4),
                    tokenBudget = maxOf(restoredLease.tokenBudget, restoredLease.tokensUsed + 4000),
                    expiresAtMs = System.currentTimeMillis() + settings.defaultWallClockSec * 1000L,
                    revoked = false
                )
            }
            val turns = decodeTurns(cp.workingMemoryJson).toMutableList()
            if (steeringNote.isNotBlank()) {
                turns += ChatTurn("user", "[HITL STEERING DIRECTIVE]: $steeringNote")
                appendConsole(
                    ConsoleEntry(
                        role = "system",
                        content = "Injected HITL steering directive & resumed checkpoint ${checkpointKey.take(12)}:\n$steeringNote"
                    )
                )
            } else {
                appendConsole(
                    ConsoleEntry(
                        role = "system",
                        content = "Resuming checkpoint ${checkpointKey.take(12)} at step ${cp.stepIndex}…"
                    )
                )
            }
            dao.upsertCheckpoint(
                cp.copy(
                    isPausedForSteering = false,
                    steeringNotes = steeringNote.ifBlank { cp.steeringNotes },
                    consecutiveErrorCount = 0,
                    consecutiveErrorKey = "",
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            runCatching {
                runIslandPipeline(
                    islandId = cp.islandId,
                    checkpointKey = cp.checkpointKey,
                    taskId = cp.taskId,
                    userPrompt = cp.userPrompt,
                    settings = settings,
                    initialLease = restoredLease,
                    emitToConsole = true,
                    resumeFromStep = cp.stepIndex,
                    restoredTurns = turns,
                    sourceVoice = false
                )
            }
        }
    }

    /**
     * Executes an autonomous island pipeline with lease ceilings, 3-retry hard stops,
     * deterministic Room + Tri-Merkle checkpointing, Proof-of-Work verification,
     * and optional sentence-chunked TTS readback.
     */
    suspend fun runIslandPipeline(
        islandId: String,
        checkpointKey: String,
        taskId: String?,
        userPrompt: String,
        settings: HeliosSettings,
        initialLease: CapabilityLease,
        emitToConsole: Boolean,
        resumeFromStep: Int = 0,
        restoredTurns: List<ChatTurn>? = null,
        sourceVoice: Boolean = false,
        initialJudgment: JudgmentRoute? = null,
        onProgress: suspend (Float, CheckpointStage) -> Unit = { _, _ -> }
    ): Pair<String, String?> {
        val startTime = System.currentTimeMillis()
        var lastArtifactCid: String? = null
        val finalAnswer = StringBuilder()
        var activeLease = initialLease
        CapabilityLeaseGuard.clearRevocation(activeLease.leaseId)
        CapabilityLeaseGuard.registerActiveLease(activeLease)
        val historyTurns = (restoredTurns ?: listOf(ChatTurn("user", userPrompt))).toMutableList()
        var consecutiveErrorKey = ""
        var consecutiveErrorCount = 0
        var consecutiveNoChangeCount = 0
        var consecutiveLowerTierFailures = 0
        var lastStepIndex = resumeFromStep

        try {
            // --- CHECKPOINT 1: PRE_LLM ---
            _islandState.value = IslandRuntimeState(
                activeIslandId = islandId,
                activeCheckpointKey = checkpointKey,
                stage = CheckpointStage.PRE_LLM,
                activeLease = activeLease,
                currentStep = resumeFromStep
            )
            onProgress(0.12f, CheckpointStage.PRE_LLM)

            crtField.lockThreshold = settings.crtLockThreshold
            val crtStatus = tuneCrtWithBytes(userPrompt.toByteArray(Charsets.UTF_8), verified = false)

            val queryMu = GaussianSplat8D.projectTextToMu8D(userPrompt)
            val userReceipt = store.ingestBlob(
                payload = userPrompt.toByteArray(Charsets.UTF_8),
                modality = BlobModality.UserUtterance,
                originIslandId = islandId,
                parentCids = emptyList(),
                splat = GaussianSplat8D.fromSigma(queryMu, sigma = 0.45f),
                trustedInternal = true
            )
            lastArtifactCid = userReceipt.envelope.cid

            if (emitToConsole && resumeFromStep == 0 && restoredTurns == null) {
                appendConsole(
                    ConsoleEntry(
                        role = "user",
                        content = if (sourceVoice) "[VOICE] $userPrompt" else userPrompt,
                        cid = userReceipt.envelope.cid,
                        triadSealHex = userReceipt.vertex.triadSealHex
                    )
                )
            }

            val fieldHits = store.queryGaussianField(queryMu, topK = 4, minRelevance = 0.1f)
            val phenotypes = store.ring3Flow.first()
            val queuedTasks = dao.getQueuedTasks().size
            val authState = googleAuthManager.authState.value
            val telemetry = sensoryMonitor.refreshTelemetry()
            val wallRemainingMs = (activeLease.expiresAtMs - System.currentTimeMillis()).coerceIn(5_000L, 600_000L)

            val skillMatch = SkillRegistry.matchSkillForPrompt(
                prompt = userPrompt,
                dao = dao,
                daemon = gemmaJudgmentDaemon,
                settings = settings
            )
            val matchedSkill = skillMatch?.skill
            if (matchedSkill != null) {
                dao.upsertSkill(matchedSkill.copy(lastUsedMs = System.currentTimeMillis()))
                val skillAllowed = matchedSkill.allowedToolsCsv
                    .split(',')
                    .map { HeliosToolSchemas.normalizeToolName(it.trim()) }
                    .filter { it.isNotBlank() }
                    .toSet()
                if (skillAllowed.isNotEmpty() && activeLease.allowedTools.isNotEmpty()) {
                    val scoped = activeLease.allowedTools.intersect(skillAllowed)
                    if (scoped.isNotEmpty()) {
                        activeLease = activeLease.copy(allowedTools = scoped)
                    }
                }
                if (emitToConsole && resumeFromStep == 0 && restoredTurns == null) {
                    appendConsole(
                        ConsoleEntry(
                            role = "system",
                            content = "Activated SKILL.md '${matchedSkill.name}' (match ${"%.2f".format(skillMatch.similarityScore)}, tier=${matchedSkill.preferredTier}, scoped ${activeLease.allowedTools.size} tools)"
                        )
                    )
                }
            }

            withTimeout(wallRemainingMs) {
                for (step in resumeFromStep until activeLease.maxSteps) {
                    lastStepIndex = step

                    if (pauseRequested) {
                        throw PausedForSteeringException(checkpointKey, "Paused by operator at step $step")
                    }

                    val primitiveGraph = sensoryMonitor.capturePrimitiveGraph(
                        activeSurface = if (taskId != null) "TaskWorker:$taskId" else "IslandConsole",
                        queuedTasks = queuedTasks,
                        pausedTasks = 0,
                        activeLeaseSummary = activeLease.toSummaryLabel()
                    )
                    val systemPrompt = router.buildSystemPrompt(
                        settings = settings,
                        authState = authState,
                        primitiveGraph = primitiveGraph,
                        lease = activeLease,
                        telemetry = telemetry,
                        fieldHits = fieldHits,
                        phenotypes = phenotypes,
                        activeSkill = matchedSkill
                    )

                    val excludedTubeIds = mutableSetOf<String>()
                    val onDevStatus = onDeviceLlmEngine?.status?.value
                    val nanoReady = onDevStatus?.aicoreStatus == AicoreNanoAvailability.AVAILABLE
                    val litertLmReady = onDevStatus?.litertLmInstalled == true
                    var activeDecision = router.decideRoute(
                        prompt = userPrompt,
                        settings = settings,
                        crtLocked = crtStatus.locked,
                        activeIslands = 1,
                        localOllamaOnline = lastLocalOllamaReachable,
                        telemetry = telemetry,
                        judgmentRoute = initialJudgment,
                        consecutiveLowerTierFailures = consecutiveLowerTierFailures,
                        isVoiceSource = sourceVoice,
                        excludedTubeIds = excludedTubeIds,
                        preferredTierHint = matchedSkill?.preferredTier,
                        onDeviceNanoAvailable = nanoReady,
                        onDeviceLiteRtLmReady = litertLmReady
                    )

                    if (activeDecision.endpointKind == EndpointKind.ON_DEVICE_NANO ||
                        activeDecision.endpointKind == EndpointKind.ON_DEVICE_LITERT_LM
                    ) {
                        activeLease = CapabilityLease.tier4RetrievalLease(islandId)
                        CapabilityLeaseGuard.registerActiveLease(activeLease)
                        _islandState.value = _islandState.value.copy(
                            stage = CheckpointStage.LLM_STREAM,
                            activeTier = activeDecision.tier,
                            activeEndpointKind = activeDecision.endpointKind,
                            activeModel = activeDecision.modelName,
                            activeSpecialistRole = activeDecision.specialistRole,
                            activeCostLabel = activeDecision.costLabel,
                            activeTubeId = activeDecision.selectedTubeId,
                            activeTubeConductance = activeDecision.conductance.toFloat(),
                            routeReason = activeDecision.reason,
                            streamingText = "",
                            activeLease = activeLease,
                            currentStep = step,
                            isEcoShiftActive = true,
                            activeCascadeTier = 4
                        )
                        onProgress(0.45f, CheckpointStage.LLM_STREAM)
                        val tier4Reply = executeTier4GroundedRetrievalTurn(
                            islandId = islandId,
                            checkpointKey = checkpointKey,
                            taskId = taskId,
                            userPrompt = userPrompt,
                            settings = settings,
                            decision = activeDecision,
                            lease = activeLease,
                            userReceiptCid = userReceipt.envelope.cid,
                            startTime = startTime,
                            emitToConsole = emitToConsole,
                            sourceVoice = sourceVoice,
                            step = step,
                            historyTurns = historyTurns
                        )
                        if (tier4Reply.isNotBlank()) {
                            if (finalAnswer.isNotEmpty()) finalAnswer.append("\n\n")
                            finalAnswer.append(tier4Reply)
                        }
                        break
                    }

                    _islandState.value = _islandState.value.copy(
                        stage = CheckpointStage.LLM_STREAM,
                        activeTier = activeDecision.tier,
                        activeEndpointKind = activeDecision.endpointKind,
                        activeModel = activeDecision.modelName,
                        activeSpecialistRole = activeDecision.specialistRole,
                        activeCostLabel = activeDecision.costLabel,
                        activeTubeId = activeDecision.selectedTubeId,
                        activeTubeConductance = activeDecision.conductance.toFloat(),
                        routeReason = activeDecision.reason,
                        streamingText = "",
                        activeLease = activeLease,
                        currentStep = step,
                        isEcoShiftActive = activeDecision.isEcoShift || activeDecision.cascadeTier >= 3,
                        activeCascadeTier = activeDecision.cascadeTier
                    )
                    onProgress((0.25f + (step.toFloat() / activeLease.maxSteps) * 0.65f).coerceAtMost(0.95f), CheckpointStage.LLM_STREAM)

                    val streamBuf = StringBuilder()
                    val emittedToolCalls = mutableListOf<ParsedToolCall>()
                    var activeTierUsed = activeDecision.tier
                    var activeEndpointUsed = activeDecision.endpointKind
                    var activeModelUsed = activeDecision.modelName
                    var activeTubeId = activeDecision.selectedTubeId
                    var escalatedFrom = activeDecision.escalatedFrom
                    var activeReason = activeDecision.reason
                    val llmStartMs = System.currentTimeMillis()
                    var preAuthWitnessHex = ""

                    var attempt = 0
                    while (true) {
                        try {
                            router.streamTierWithTools(
                                decision = activeDecision,
                                settings = settings,
                                systemPrompt = systemPrompt,
                                turns = historyTurns,
                                googleConnected = authState.isWorkspaceConnected,
                                onPreAuthWitness = { preAuthWitnessHex = it }
                            ).collect { event ->
                                when (event) {
                                    is LlmStreamEvent.TextChunk -> {
                                        streamBuf.append(event.text)
                                        _islandState.value = _islandState.value.copy(streamingText = streamBuf.toString())
                                        if (sourceVoice || settings.ttsEnabled) {
                                            voiceBridgeRef?.feedStreamingToken(event.text)
                                        }
                                    }
                                    is LlmStreamEvent.ToolCallEmitted -> {
                                        emittedToolCalls += event.toolCall
                                    }
                                }
                                if (pauseRequested) {
                                    throw PausedForSteeringException(checkpointKey, "Paused mid-stream at step $step")
                                }
                            }
                            if (sourceVoice || settings.ttsEnabled) {
                                voiceBridgeRef?.flushSpeechBuffer()
                            }
                            break
                        } catch (e: PausedForSteeringException) {
                            throw e
                        } catch (e: MissingVaultKeyException) {
                            reflexTable.evaluateErrorSignature(e.message ?: "missingvaultkey")
                            persistCheckpoint(
                                checkpointKey = checkpointKey,
                                taskId = taskId,
                                islandId = islandId,
                                stepIndex = step,
                                stage = CheckpointStage.AWAITING_VAULT_KEY,
                                userPrompt = userPrompt,
                                turns = historyTurns,
                                lease = activeLease,
                                consecutiveErrorKey = "VAULT_${e.vaultAlias}",
                                consecutiveErrorCount = 1,
                                lastArtifactCid = lastArtifactCid,
                                isPaused = true,
                                stopReason = e.message
                            )
                            _islandState.value = _islandState.value.copy(
                                stage = CheckpointStage.AWAITING_VAULT_KEY,
                                pendingVaultPrompt = PendingVaultKeyPrompt(
                                    vaultAlias = e.vaultAlias,
                                    label = e.label,
                                    checkpointKey = checkpointKey
                                ),
                                stopReason = e.message
                            )
                            throw PausedForSteeringException(checkpointKey, "Vault key required: ${e.label}")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            reflexTable.evaluateErrorSignature(e.message ?: e.javaClass.simpleName)
                            val isQuotaHit = e is QuotaOrRateLimitException
                            activeTubeId?.let { failedTubeId ->
                                excludedTubeIds += failedTubeId
                                if (isQuotaHit) {
                                    PhysarumRegistry.markCooldown(dao, failedTubeId, PhysarumRegistry.DEFAULT_COOLDOWN_MS)
                                }
                                tubeUpdater.recordOutcome(
                                    tubeId = failedTubeId,
                                    taskSignature = activeDecision.taskSignature,
                                    deltaAssertPassed = false,
                                    latencyMs = (System.currentTimeMillis() - llmStartMs).coerceAtLeast(100L)
                                )
                            }
                            attempt += 1
                            val allowCascade = if (isQuotaHit) {
                                attempt <= 4
                            } else {
                                attempt <= 2 &&
                                    activeDecision.endpointKind != EndpointKind.GEMINI_CARBON &&
                                    settings.routingOverride == RoutingOverride.AUTO_PHYSARUM
                            }
                            if (!allowCascade) {
                                throw e
                            }
                            streamBuf.clear()
                            emittedToolCalls.clear()

                            val nextMinTier = if (isQuotaHit) {
                                (activeDecision.cascadeTier + 1).coerceIn(2, 4)
                            } else {
                                (activeDecision.cascadeTier).coerceIn(1, 4)
                            }
                            val effectiveSettings = if (isQuotaHit && settings.routingOverride != RoutingOverride.AUTO_PHYSARUM) {
                                settings.copy(routingOverride = RoutingOverride.AUTO_PHYSARUM)
                            } else {
                                settings
                            }

                            val nextCandidate = router.decideRoute(
                                prompt = userPrompt,
                                settings = effectiveSettings,
                                crtLocked = crtStatus.locked,
                                activeIslands = 1,
                                localOllamaOnline = lastLocalOllamaReachable,
                                telemetry = telemetry,
                                judgmentRoute = initialJudgment,
                                consecutiveLowerTierFailures = consecutiveLowerTierFailures + attempt,
                                isVoiceSource = sourceVoice,
                                excludedTubeIds = excludedTubeIds,
                                preferredTierHint = null,
                                minCascadeTier = nextMinTier,
                                onDeviceNanoAvailable = nanoReady,
                                onDeviceLiteRtLmReady = litertLmReady
                            )

                            if (nextCandidate.selectedTubeId in excludedTubeIds &&
                                nextCandidate.modelName == activeDecision.modelName &&
                                nextCandidate.endpointKind == activeDecision.endpointKind
                            ) {
                                throw e
                            }

                            val nextDecision = nextCandidate.copy(
                                reason = if (isQuotaHit) {
                                    "Quota/429 Cascade T${activeDecision.cascadeTier}->T${nextCandidate.cascadeTier} (${activeDecision.modelName}) -> ${nextCandidate.modelName}"
                                } else {
                                    "Failover #$attempt (${activeDecision.modelName}: ${e.message?.take(32)}) -> ${nextCandidate.modelName}"
                                },
                                escalatedFrom = activeDecision.modelName,
                                isEcoShift = nextCandidate.isEcoShift || nextCandidate.cascadeTier >= 3
                            )
                            activeDecision = nextDecision
                            activeTierUsed = nextDecision.tier
                            activeEndpointUsed = nextDecision.endpointKind
                            activeModelUsed = nextDecision.modelName
                            activeTubeId = nextDecision.selectedTubeId
                            escalatedFrom = nextDecision.escalatedFrom
                            activeReason = nextDecision.reason
                            _islandState.value = _islandState.value.copy(
                                activeTier = activeTierUsed,
                                activeEndpointKind = activeEndpointUsed,
                                activeModel = activeModelUsed,
                                activeSpecialistRole = nextDecision.specialistRole,
                                activeCostLabel = nextDecision.costLabel,
                                activeTubeId = activeTubeId,
                                routeReason = activeReason,
                                streamingText = "",
                                isEcoShiftActive = nextDecision.isEcoShift,
                                activeCascadeTier = nextDecision.cascadeTier
                            )
                        }
                    }

                    val llmLatencyMs = (System.currentTimeMillis() - llmStartMs).coerceAtLeast(1L)
                    if (activeEndpointUsed == EndpointKind.LOCAL_OLLAMA) {
                        sensoryMonitor.refreshTelemetry(lastOllamaLatencyMs = llmLatencyMs)
                    }

                    val replyText = streamBuf.toString().trim()
                    val estimatedStepTokens = ((systemPrompt.length / 8) + (replyText.length / 4)).coerceAtLeast(32)
                    activeLease = CapabilityLeaseGuard.recordTokenUsage(activeLease, estimatedStepTokens)
                    activeTubeId?.let { tubeId ->
                        PhysarumRegistry.recordUsage(dao, tubeId, estimatedStepTokens)
                    }

                    val thoughtPayload = buildString {
                        append(replyText)
                        if (emittedToolCalls.isNotEmpty()) {
                            append("\n[native_tools:${emittedToolCalls.joinToString(",") { it.toolName }}]")
                        }
                        if (preAuthWitnessHex.isNotBlank()) {
                            append("\n[pre_auth_blake3:$preAuthWitnessHex]")
                        }
                    }
                    val thoughtReceipt = store.ingestBlob(
                        payload = thoughtPayload.toByteArray(Charsets.UTF_8),
                        modality = BlobModality.AgentThought,
                        originIslandId = islandId,
                        parentCids = listOf(userReceipt.envelope.cid),
                        splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(replyText.ifBlank { activeModelUsed }), 0.40f),
                        trustedInternal = true
                    )
                    lastArtifactCid = thoughtReceipt.envelope.cid

                    dao.insertRoutingAudit(
                        RoutingAuditEntity(
                            islandId = islandId,
                            stepIndex = step,
                            tier = activeTierUsed.name,
                            modelName = activeModelUsed,
                            endpointKind = activeEndpointUsed.name,
                            viscosity = activeDecision.viscosity,
                            latencyMs = llmLatencyMs,
                            estimatedTokens = estimatedStepTokens,
                            escalatedFrom = escalatedFrom,
                            reason = buildString {
                                append(activeReason)
                                if (initialJudgment != null) {
                                    append(" · [256D:${initialJudgment.label()}]")
                                }
                            },
                            artifactCid = thoughtReceipt.envelope.cid
                        )
                    )

                    val dtSecs = ((System.currentTimeMillis() - startTime).coerceAtLeast(100L)) / 1000.0
                    store.stepSynapse(
                        fromCidHex = userReceipt.envelope.cid,
                        toCidHex = thoughtReceipt.envelope.cid,
                        tier = activeTierUsed,
                        fluxQ = 1.1,
                        verifiedGroundTruth = true,
                        neighborMeanTheta = 0.1,
                        dtSecs = dtSecs.coerceAtMost(10.0)
                    )

                    val toolCalls = emittedToolCalls.ifEmpty { router.extractToolCalls(replyText) }
                    val cleanText = replyText.replace(Regex("<tool_call>.*?</tool_call>", RegexOption.DOT_MATCHES_ALL), "").trim()

                    if (cleanText.isNotEmpty()) {
                        if (finalAnswer.isNotEmpty()) finalAnswer.append("\n\n")
                        finalAnswer.append(cleanText)
                        if (emitToConsole) {
                            val inlineArtifact = buildArtifactFromAssistantText(cleanText)
                            appendConsole(
                                ConsoleEntry(
                                    role = "assistant",
                                    content = cleanText,
                                    tierLabel = buildString {
                                        append(activeDecision.specialistRole.ifBlank { activeEndpointUsed.label })
                                        append(" · ")
                                        append(activeModelUsed)
                                        if (activeDecision.costLabel.isNotBlank()) append(" (${activeDecision.costLabel})")
                                    },
                                    cid = thoughtReceipt.envelope.cid,
                                    triadSealHex = thoughtReceipt.vertex.triadSealHex,
                                    artifact = inlineArtifact
                                )
                            )
                        }
                    }

                    if (toolCalls.isEmpty()) {
                        tuneCrtWithBytes(replyText.toByteArray(Charsets.UTF_8), verified = true)
                        activeTubeId?.let { tubeId ->
                            tubeUpdater.recordOutcome(
                                tubeId = tubeId,
                                taskSignature = activeDecision.taskSignature,
                                deltaAssertPassed = true,
                                latencyMs = llmLatencyMs
                            )
                        }
                        store.expressPhenoTrait(
                            traitKey = if (activeTierUsed == ModelTier.HydrogenFast) "reflex.hydrogen_stream" else "bias.carbon_reasoning",
                            domain = PhenoDomain.CommunicationReflex,
                            signalDelta = 0.25,
                            evidenceCid = thoughtReceipt.envelope.cid,
                            plasticityLambda = 0.05
                        )
                        persistCheckpoint(
                            checkpointKey = checkpointKey,
                            taskId = taskId,
                            islandId = islandId,
                            stepIndex = step + 1,
                            stage = CheckpointStage.COMPLETED,
                            userPrompt = userPrompt,
                            turns = historyTurns + ChatTurn("assistant", replyText),
                            lease = activeLease,
                            consecutiveErrorKey = "",
                            consecutiveErrorCount = 0,
                            lastArtifactCid = lastArtifactCid,
                            isPaused = false,
                            stopReason = null
                        )
                        break
                    }

                    // --- CHECKPOINT 3: PRE_TOOL CAPABILITY LEASE + PARALLEL READ-ONLY vs MUTATION GATE ---
                    _islandState.value = _islandState.value.copy(
                        stage = CheckpointStage.PRE_TOOL,
                        activeLease = activeLease
                    )
                    onProgress((0.35f + (step.toFloat() / activeLease.maxSteps) * 0.55f).coerceAtMost(0.95f), CheckpointStage.PRE_TOOL)

                    activeLease = try {
                        CapabilityLeaseGuard.validateBatchAndConsumeTurn(
                            lease = activeLease,
                            calls = toolCalls.map { call ->
                                val targetPath = call.args.optString("path").ifBlank { null }
                                call.toolName to targetPath
                            }
                        )
                    } catch (e: LeaseViolationException) {
                        reflexTable.evaluateErrorSignature(e.message ?: "lease")
                        persistCheckpoint(
                            checkpointKey = checkpointKey,
                            taskId = taskId,
                            islandId = islandId,
                            stepIndex = step,
                            stage = CheckpointStage.PAUSED_STEERING,
                            userPrompt = userPrompt,
                            turns = historyTurns,
                            lease = activeLease,
                            consecutiveErrorKey = "LEASE",
                            consecutiveErrorCount = 1,
                            lastArtifactCid = lastArtifactCid,
                            isPaused = true,
                            stopReason = e.reason
                        )
                        if (e.reason.contains("kill-switch", ignoreCase = true) ||
                            e.reason.contains("Barge-In", ignoreCase = true)
                        ) {
                            throw PausedForSteeringException(checkpointKey, "Capability Lease frozen: ${e.reason}")
                        }
                        throw HardStopException("Capability Lease hard stop: ${e.reason}", checkpointKey)
                    }

                    val (readOnlyCalls, mutatingCalls) = toolCalls.partition { HeliosToolSchemas.isReadOnlyTool(it.toolName) }

                    // --- CHECKPOINT 4: MOTOR EXECUTION (PARALLEL READ-ONLY + GATED MUTATIONS) ---
                    _islandState.value = _islandState.value.copy(
                        stage = CheckpointStage.POST_TOOL,
                        activeLease = activeLease
                    )
                    onProgress((0.40f + (step.toFloat() / activeLease.maxSteps) * 0.55f).coerceAtMost(0.96f), CheckpointStage.POST_TOOL)

                    val readOnlyOutcomes: List<Pair<ParsedToolCall, ToolExecOutcome>> = if (readOnlyCalls.isNotEmpty()) {
                        coroutineScope {
                            readOnlyCalls.map { call ->
                                async { call to executeToolWithProofOfWork(call, settings, islandId, activeLease) }
                            }.awaitAll()
                        }
                    } else emptyList()

                    val mutatingOutcomes = mutableListOf<Pair<ParsedToolCall, ToolExecOutcome>>()
                    for (call in mutatingCalls) {
                        if (isSensitiveTool(call, settings, activeLease)) {
                            val deferred = CompletableDeferred<Boolean>()
                            pendingApprovalDeferred = deferred
                            _islandState.value = _islandState.value.copy(
                                pendingApproval = PendingToolApproval(
                                    islandId = islandId,
                                    toolName = call.toolName,
                                    summary = describeToolCall(call, activeLease),
                                    argsPretty = call.args.toString(2)
                                )
                            )
                            val approved = deferred.await()
                            if (!approved) {
                                val deniedMsg = "Tool `${call.toolName}` denied by operator at PRE_TOOL gate."
                                mutatingOutcomes += call to ToolExecOutcome(
                                    output = deniedMsg,
                                    isUntrustedExternal = false,
                                    succeeded = false,
                                    powDetail = "Operator denied at PRE_TOOL gate",
                                    deltaVerdict = DeltaAssertVerdict.MISMATCH
                                )
                                continue
                            }
                        }
                        mutatingOutcomes += call to executeToolWithProofOfWork(call, settings, islandId, activeLease)
                    }

                    val allOutcomes = readOnlyOutcomes + mutatingOutcomes
                    historyTurns += ChatTurn("assistant", replyText, nativeToolCalls = toolCalls)

                    var allVerifiedInBatch = true
                    for ((call, execResult) in allOutcomes) {
                        val verifiedOracle = execResult.succeeded && execResult.deltaVerdict == DeltaAssertVerdict.PASS
                        if (!verifiedOracle) allVerifiedInBatch = false

                        val toolReceipt = store.ingestBlob(
                            payload = "${execResult.output}\n[${execResult.powDetail}]".toByteArray(Charsets.UTF_8),
                            modality = BlobModality.ToolArtifact,
                            originIslandId = islandId,
                            parentCids = listOf(thoughtReceipt.envelope.cid),
                            splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(execResult.output), 0.55f),
                            trustedInternal = !execResult.isUntrustedExternal && verifiedOracle
                        )
                        lastArtifactCid = toolReceipt.envelope.cid

                        tuneCrtWithBytes(execResult.output.toByteArray(Charsets.UTF_8), verified = verifiedOracle)
                        store.stepSynapse(
                            fromCidHex = thoughtReceipt.envelope.cid,
                            toCidHex = toolReceipt.envelope.cid,
                            tier = activeTierUsed,
                            fluxQ = if (verifiedOracle) 1.1 else 2.4,
                            verifiedGroundTruth = verifiedOracle,
                            neighborMeanTheta = 0.1,
                            dtSecs = 1.5
                        )

                        consecutiveNoChangeCount = if (execResult.deltaVerdict == DeltaAssertVerdict.NO_CHANGE) {
                            consecutiveNoChangeCount + 1
                        } else {
                            0
                        }

                        if (!execResult.succeeded) {
                            val errKey = "${call.toolName}:${execResult.output.take(64)}"
                            if (errKey == consecutiveErrorKey) {
                                consecutiveErrorCount += 1
                            } else {
                                consecutiveErrorKey = errKey
                                consecutiveErrorCount = 1
                            }
                            reflexTable.evaluateErrorSignature(execResult.output)
                        } else {
                            consecutiveErrorKey = ""
                            consecutiveErrorCount = 0
                        }

                        var quarantined = execResult.isUntrustedExternal
                        if (execResult.isUntrustedExternal && execResult.succeeded) {
                            val verdict = runCatching {
                                geminiClient.auditQuarantinedBlob(call.toolName, execResult.output)
                            }.getOrNull()
                            if (verdict != null && verdict.safeToPromote && verdict.trustScore >= 0.70) {
                                store.promoteFromQuarantine(toolReceipt.envelope.cid, verdict.trustScore, thoughtReceipt.envelope.cid)
                                quarantined = false
                            }
                        }

                        val primitiveSummary = CavemanPrimitive.tryParseToolAsPrimitive(call.toolName, call.args)
                            ?.formatCompact() ?: call.toolName

                        if (emitToConsole && (!execResult.isHeadless || execResult.artifact != null || execResult.calendarEvents.isNotEmpty())) {
                            appendConsole(
                                ConsoleEntry(
                                    role = if (execResult.isHeadless) "assistant" else "tool",
                                    content = if (execResult.isHeadless) {
                                        execResult.output
                                    } else {
                                        "[$primitiveSummary]\n${execResult.output}"
                                    },
                                    tierLabel = if (execResult.isHeadless) "Headless ArtCraft Craft" else null,
                                    cid = toolReceipt.envelope.cid,
                                    triadSealHex = toolReceipt.vertex.triadSealHex,
                                    proofDetail = execResult.powDetail,
                                    quarantined = quarantined,
                                    artifact = execResult.artifact,
                                    calendarEvents = execResult.calendarEvents
                                )
                            )
                        }

                        historyTurns += ChatTurn(
                            role = "tool",
                            content = "Tool output ($primitiveSummary):\n${execResult.output}\nVerification: ${execResult.powDetail}",
                            toolName = call.toolName
                        )
                    }

                    // Closed-loop Physarum conductance update on active specialist tube
                    activeTubeId?.let { tubeId ->
                        tubeUpdater.recordOutcome(
                            tubeId = tubeId,
                            taskSignature = activeDecision.taskSignature,
                            deltaAssertPassed = allVerifiedInBatch,
                            latencyMs = llmLatencyMs
                        )
                    }
                    consecutiveLowerTierFailures = if (!allVerifiedInBatch && activeDecision.costTier < 4) {
                        consecutiveLowerTierFailures + 1
                    } else if (allVerifiedInBatch) {
                        0
                    } else {
                        consecutiveLowerTierFailures
                    }

                    val liveSynapses = store.ring2Flow.first()
                    val driftScore = DriftWatchdog.computeDriftScore(
                        synapses = liveSynapses,
                        meanCrtBurnIn = crtField.currentStatus().meanBurnIn,
                        consecutiveNoChangeCount = maxOf(consecutiveNoChangeCount, consecutiveErrorCount)
                    )
                    gemmaJudgmentDaemon?.updateDriftScore(driftScore)

                    if (consecutiveErrorCount >= 3 ||
                        consecutiveNoChangeCount >= 3 ||
                        driftScore > DriftWatchdog.DRIFT_HARD_STOP_THRESHOLD
                    ) {
                        val failedName = allOutcomes.lastOrNull()?.first?.toolName ?: "tool"
                        val stopMsg = when {
                            consecutiveNoChangeCount >= 3 ->
                                "3 consecutive NO_CHANGE verdicts on `$failedName`. Lithium impedance spiked -> HITL Steering."
                            driftScore > DriftWatchdog.DRIFT_HARD_STOP_THRESHOLD ->
                                "DriftWatchdog exceeded 0.94 ceiling (${"%.2f".format(driftScore)}). Lease frozen -> HITL Steering."
                            else ->
                                "3 consecutive identical failures on `$failedName`. Halted & paused for HITL steering."
                        }
                        CapabilityLeaseGuard.revokeLease(activeLease.leaseId, stopMsg)
                        persistCheckpoint(
                            checkpointKey = checkpointKey,
                            taskId = taskId,
                            islandId = islandId,
                            stepIndex = step + 1,
                            stage = CheckpointStage.PAUSED_STEERING,
                            userPrompt = userPrompt,
                            turns = historyTurns,
                            lease = activeLease.copy(revoked = true),
                            consecutiveErrorKey = consecutiveErrorKey.ifBlank { "DRIFT_NO_CHANGE" },
                            consecutiveErrorCount = maxOf(consecutiveErrorCount, consecutiveNoChangeCount),
                            lastArtifactCid = lastArtifactCid,
                            isPaused = true,
                            stopReason = stopMsg
                        )
                        throw HardStopException(stopMsg, checkpointKey)
                    }

                    persistCheckpoint(
                        checkpointKey = checkpointKey,
                        taskId = taskId,
                        islandId = islandId,
                        stepIndex = step + 1,
                        stage = CheckpointStage.POST_TOOL,
                        userPrompt = userPrompt,
                        turns = historyTurns,
                        lease = activeLease,
                        consecutiveErrorKey = consecutiveErrorKey,
                        consecutiveErrorCount = consecutiveErrorCount,
                        lastArtifactCid = lastArtifactCid,
                        isPaused = false,
                        stopReason = null
                    )
                }
            }

            _islandState.value = _islandState.value.copy(
                activeIslandId = null,
                stage = CheckpointStage.COMPLETED,
                streamingText = "",
                activeLease = activeLease
            )
            onProgress(1.0f, CheckpointStage.COMPLETED)
            return finalAnswer.toString().ifBlank { "Task completed & verified." } to lastArtifactCid
        } catch (e: PausedForSteeringException) {
            persistCheckpoint(
                checkpointKey = checkpointKey,
                taskId = taskId,
                islandId = islandId,
                stepIndex = lastStepIndex,
                stage = CheckpointStage.PAUSED_STEERING,
                userPrompt = userPrompt,
                turns = historyTurns,
                lease = activeLease,
                consecutiveErrorKey = consecutiveErrorKey,
                consecutiveErrorCount = consecutiveErrorCount,
                lastArtifactCid = lastArtifactCid,
                isPaused = true,
                stopReason = e.reason
            )
            _islandState.value = _islandState.value.copy(
                activeIslandId = null,
                activeCheckpointKey = checkpointKey,
                stage = if (_islandState.value.pendingVaultPrompt != null) {
                    CheckpointStage.AWAITING_VAULT_KEY
                } else {
                    CheckpointStage.PAUSED_STEERING
                },
                streamingText = "",
                activeLease = activeLease,
                pausedWorkingMemoryPreview = historyTurns.takeLast(6).map { "${it.role}: ${it.content.take(120)}" },
                stopReason = e.reason
            )
            if (emitToConsole) {
                appendConsole(ConsoleEntry(role = "system", content = e.reason))
            }
            throw e
        } catch (e: HardStopException) {
            _islandState.value = _islandState.value.copy(
                activeIslandId = null,
                activeCheckpointKey = checkpointKey,
                stage = CheckpointStage.PAUSED_STEERING,
                streamingText = "",
                activeLease = activeLease,
                pausedWorkingMemoryPreview = historyTurns.takeLast(6).map { "${it.role}: ${it.content.take(120)}" },
                stopReason = e.reason,
                errorMessage = e.reason
            )
            if (emitToConsole) {
                appendConsole(ConsoleEntry(role = "system", content = e.reason))
            }
            throw e
        } catch (e: CancellationException) {
            _islandState.value = _islandState.value.copy(
                activeIslandId = null,
                stage = CheckpointStage.INTERRUPTED,
                streamingText = "",
                pendingApproval = null
            )
            throw e
        } catch (e: Exception) {
            val errMsg = e.localizedMessage ?: e.javaClass.simpleName
            _islandState.value = _islandState.value.copy(
                activeIslandId = null,
                stage = CheckpointStage.ERROR,
                streamingText = "",
                errorMessage = errMsg,
                pendingApproval = null
            )
            if (emitToConsole) {
                appendConsole(ConsoleEntry(role = "system", content = "Island error: $errMsg"))
            }
            throw e
        } finally {
            CapabilityLeaseGuard.releaseLease(activeLease.leaseId)
        }
    }

    private suspend fun persistCheckpoint(
        checkpointKey: String,
        taskId: String?,
        islandId: String,
        stepIndex: Int,
        stage: CheckpointStage,
        userPrompt: String,
        turns: List<ChatTurn>,
        lease: CapabilityLease,
        consecutiveErrorKey: String,
        consecutiveErrorCount: Int,
        lastArtifactCid: String?,
        isPaused: Boolean,
        stopReason: String?
    ) {
        val memJson = encodeTurns(turns)
        val leaseJson = lease.toJson().toString()
        val stateHash = Blake3.toHex(
            Blake3.hash("$checkpointKey|$stepIndex|${stage.name}|$memJson|$leaseJson".toByteArray(Charsets.UTF_8))
        ).take(24)
        dao.upsertCheckpoint(
            ExecutionCheckpointEntity(
                checkpointKey = checkpointKey,
                taskId = taskId,
                islandId = islandId,
                stepIndex = stepIndex,
                stage = stage.name,
                userPrompt = userPrompt,
                workingMemoryJson = memJson,
                leaseJson = leaseJson,
                consecutiveErrorKey = consecutiveErrorKey,
                consecutiveErrorCount = consecutiveErrorCount,
                lastArtifactCid = lastArtifactCid,
                stateHashHex = stateHash,
                isPausedForSteering = isPaused,
                stopReason = stopReason,
                tokensUsed = lease.tokensUsed,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    private fun encodeTurns(turns: List<ChatTurn>): String {
        val arr = JSONArray()
        turns.takeLast(24).forEach { t ->
            arr.put(JSONObject().apply {
                put("role", t.role)
                put("content", t.content)
                t.toolName?.let { put("toolName", it) }
            })
        }
        return arr.toString()
    }

    private fun decodeTurns(rawJson: String): List<ChatTurn> = runCatching {
        val arr = JSONArray(rawJson)
        (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ChatTurn(
                role = obj.getString("role"),
                content = obj.getString("content"),
                toolName = obj.optString("toolName", "").ifBlank { null }
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun isSensitiveTool(
        call: ParsedToolCall,
        settings: HeliosSettings,
        lease: CapabilityLease
    ): Boolean {
        return when (call.toolName) {
            "google.gmail.draft", "google.calendar.create", "twin.send_mujoco" -> true
            "artcraft_generate_image", "artcraft_generate_video", "artcraft_studio_gen2" -> {
                val est = artCraftBridge?.checkPreSpendExceedsBudget(call.toolName, call.args, lease)
                est?.exceedsLeaseCap == true || (est?.estimatedCredits ?: 0) >= 20
            }
            "computer.exec" -> {
                val cmd = call.args.optString("command", "").trim().lowercase()
                settings.computerMode == ComputerTargetMode.REMOTE_BRIDGE ||
                    cmd.startsWith("rm ") || cmd.startsWith("mv ")
            }
            else -> false
        }
    }

    private suspend fun describeToolCall(call: ParsedToolCall, lease: CapabilityLease): String = when (call.toolName) {
        "google.gmail.draft" -> "Create Gmail draft to ${call.args.optString("to")} (${call.args.optString("subject")})"
        "google.calendar.create" -> "Create Calendar event '${call.args.optString("summary")}'"
        "twin.send_mujoco" -> "Dispatch 6-DOF SO-ARM101 MuJoCo trajectory (${call.args.optString("jointAnglesCsv")}) after 500ms CVaR safety gate"
        "artcraft_generate_image", "artcraft_generate_video", "artcraft_studio_gen2" -> {
            val est = artCraftBridge?.checkPreSpendExceedsBudget(call.toolName, call.args, lease)
            "Pre-Spend Craft Gate: ${est?.breakdown ?: call.toolName}"
        }
        "computer.exec" -> "Execute command: ${call.args.optString("command")}"
        else -> "Execute ${call.toolName}"
    }

    private data class ToolExecOutcome(
        val output: String,
        val isUntrustedExternal: Boolean,
        val succeeded: Boolean,
        val powDetail: String,
        val deltaVerdict: DeltaAssertVerdict = if (succeeded) DeltaAssertVerdict.PASS else DeltaAssertVerdict.MISMATCH,
        val artifact: ArtifactDescriptor? = null,
        val isHeadless: Boolean = false,
        val calendarEvents: List<CalendarEventItem> = emptyList()
    )

    suspend fun executeToolForLiveSession(
        rawToolName: String,
        argsJson: JSONObject,
        settings: HeliosSettings
    ): String {
        val canonicalName = HeliosToolSchemas.normalizeToolName(rawToolName)
        val lease = CapabilityLease.defaultInteractiveLease("live-voice", maxSteps = 4)
        val call = ParsedToolCall(canonicalName, argsJson)
        if (!HeliosToolSchemas.isReadOnlyTool(canonicalName) && isSensitiveTool(call, settings, lease)) {
            return "Blocked: Sensitive mutation `$canonicalName` requires operator PRE_TOOL approval in Console."
        }
        val checkedLease = CapabilityLeaseGuard.validateToolAndConsumeStep(
            lease = lease,
            toolName = canonicalName,
            targetPath = argsJson.optString("path").ifBlank { null }
        )
        val outcome = executeToolWithProofOfWork(call, settings, "live-voice", checkedLease)
        if (outcome.calendarEvents.isNotEmpty() || outcome.artifact != null) {
            appendConsole(
                ConsoleEntry(
                    role = "tool",
                    content = outcome.output,
                    proofDetail = outcome.powDetail,
                    artifact = outcome.artifact,
                    calendarEvents = outcome.calendarEvents
                )
            )
        }
        return "${outcome.output}\nVerification: ${outcome.powDetail}"
    }

    private suspend fun buildArtifactFromAssistantText(text: String): ArtifactDescriptor? {
        val directive = ArtifactParser.extractArtifactDirectives(text).firstOrNull()
        if (directive != null) {
            val resolved = runCatching { computerEngine.fileSystem.resolvePath(directive.virtualPath) }.getOrNull()
            if (resolved != null && resolved.exists() && resolved.isFile) {
                val bytes = resolved.readBytes()
                val rawText = bytes.toString(Charsets.UTF_8)
                val digest = Blake3.toHex(Blake3.hash(bytes))
                val rows = when (directive.type) {
                    "csv" -> ArtifactParser.parseCsv(rawText)
                    "md" -> ArtifactParser.parseMarkdownTable(rawText)
                    else -> emptyList()
                }
                return directive.copy(
                    blake3Cid = digest,
                    sizeBytes = bytes.size.toLong(),
                    previewRows = rows.take(12),
                    totalRows = rows.size
                )
            }
            return directive
        }
        val mdRows = ArtifactParser.parseMarkdownTable(text)
        if (mdRows.size >= 2) {
            val path = "/workspace/artifacts/console_table_${System.currentTimeMillis() % 10000}.md"
            runCatching {
                computerEngine.fileSystem.writeFile(path, text)
            }
            val digest = Blake3.toHex(Blake3.hash(text.toByteArray(Charsets.UTF_8)))
            return ArtifactDescriptor(
                name = "Structured Table Preview",
                type = "md",
                virtualPath = path,
                mimeType = "text/markdown",
                blake3Cid = digest,
                sizeBytes = text.toByteArray(Charsets.UTF_8).size.toLong(),
                previewRows = mdRows.take(12),
                totalRows = mdRows.size
            )
        }
        return null
    }

    private suspend fun buildArtifactFromFile(
        virtualPath: String,
        titleOverride: String? = null,
        driveFileId: String? = null,
        driveWebViewLink: String? = null,
        isDiffAlert: Boolean = false
    ): ArtifactDescriptor? {
        val file = runCatching { computerEngine.fileSystem.resolvePath(virtualPath) }.getOrNull() ?: return null
        if (!file.exists() || !file.isFile) return null
        val type = ArtifactParser.inferTypeFromPath(virtualPath)
        val mime = ArtifactParser.mimeTypeForPath(virtualPath, type)
        val bytes = file.readBytes()
        val digest = Blake3.toHex(Blake3.hash(bytes))
        val text = if (type in setOf("csv", "md", "txt", "json", "html")) bytes.toString(Charsets.UTF_8) else ""
        val rows = when (type) {
            "csv" -> ArtifactParser.parseCsv(text)
            "md" -> ArtifactParser.parseMarkdownTable(text)
            else -> emptyList()
        }
        return ArtifactDescriptor(
            name = titleOverride?.ifBlank { file.name } ?: file.name,
            type = type,
            virtualPath = virtualPath,
            mimeType = mime,
            blake3Cid = digest,
            sizeBytes = bytes.size.toLong(),
            previewRows = rows.take(12),
            totalRows = rows.size,
            driveFileId = driveFileId,
            driveWebViewLink = driveWebViewLink,
            isDiffAlert = isDiffAlert || file.name.contains("lost", ignoreCase = true)
        )
    }

    private suspend fun executeToolWithProofOfWork(
        call: ParsedToolCall,
        settings: HeliosSettings,
        islandId: String,
        lease: CapabilityLease
    ): ToolExecOutcome {
        val args = call.args
        val startMs = System.currentTimeMillis()
        val verifier = computerEngine.proofVerifier
        return try {
            CapabilityLeaseGuard.assertActive(lease)
            when (call.toolName) {
                "computer.exec" -> {
                    val cmd = args.optString("command")
                    gateCoverageAuditor?.enforceAndRecord(
                        category = PrivilegedActionCategory.SHELL_EXEC,
                        actionName = "computer.exec:${cmd.take(24)}",
                        hasGateVerdict = true,
                        note = "Lease ${lease.leaseId} active & PRE_TOOL gated"
                    )
                    val pre = verifier.capturePreHash(null)
                    val res = computerEngine.executeCommand(cmd, settings, islandId, lease)
                    val ok = res.exitCode == 0
                    val pow = verifier.verifyGenericMotorOutput(
                        toolName = "computer.exec",
                        primitiveSummary = CavemanPrimitive.Exec(cmd).formatCompact(),
                        preHashHex = pre,
                        outputText = res.output,
                        succeeded = ok,
                        startMs = startMs
                    )
                    ToolExecOutcome(
                        output = res.output,
                        isUntrustedExternal = settings.computerMode == ComputerTargetMode.REMOTE_BRIDGE,
                        succeeded = ok,
                        powDetail = if (res.verifiedOnDisk && pow.deltaVerdict == DeltaAssertVerdict.PASS) {
                            "PoW PASSED (blake3:${res.proofHashHex})"
                        } else {
                            pow.detail
                        },
                        deltaVerdict = pow.deltaVerdict
                    )
                }
                "computer.read_file" -> {
                    val path = args.optString("path")
                    val pre = verifier.capturePreHash(path)
                    val text = computerEngine.fileSystem.readFile(path)
                    val pow = verifier.verifyGenericMotorOutput("computer.read_file", "READ($path)", pre, text, true, startMs)
                    ToolExecOutcome(text, false, true, pow.detail, pow.deltaVerdict)
                }
                "computer.read_batch" -> {
                    val rawPaths = args.optJSONArray("paths")
                    val pathsList = if (rawPaths != null) {
                        (0 until rawPaths.length()).mapNotNull { idx -> rawPaths.optString(idx).trim().ifBlank { null } }
                    } else {
                        args.optString("paths", "").split(",").mapNotNull { it.trim().ifBlank { null } }
                    }.distinct().take(lease.maxParallelReads)
                    require(pathsList.isNotEmpty()) { "paths array is required for computer.read_batch" }
                    pathsList.forEach { CapabilityLeaseGuard.validatePathAllowed(lease, it) }
                    val sections = coroutineScope {
                        pathsList.map { p ->
                            async {
                                val body = runCatching { computerEngine.fileSystem.readFile(p) }
                                    .getOrElse { "[ERROR reading $p: ${it.localizedMessage}]" }
                                "=== $p ===\n${body.take(4096)}"
                            }
                        }.awaitAll()
                    }
                    val combined = sections.joinToString("\n\n")
                    val pre = verifier.capturePreHash(pathsList.first())
                    val pow = verifier.verifyGenericMotorOutput(
                        "computer.read_batch",
                        "READ_BATCH(${pathsList.size} files)",
                        pre,
                        combined,
                        true,
                        startMs
                    )
                    ToolExecOutcome(combined, false, true, pow.detail, pow.deltaVerdict)
                }
                "computer.write_file" -> {
                    val path = args.optString("path")
                    val content = args.optString("content")
                    val pre = verifier.capturePreHash(path)
                    val savedPath = computerEngine.fileSystem.writeFile(path, content)
                    val pow = verifier.verifyFileWriteProof(savedPath, content, pre, startMs)
                    val isCsv = savedPath.endsWith(".csv", ignoreCase = true)
                    val artPow = if (isCsv || savedPath.endsWith(".md", ignoreCase = true) || savedPath.startsWith("/workspace/artifacts")) {
                        verifier.verifyArtifactIntegrity(savedPath, requireUniformCsv = isCsv, startMs = startMs)
                    } else null
                    val ok = pow.proofVerified && (artPow?.proofVerified ?: true)
                    val artifact = if (ok && artPow != null) buildArtifactFromFile(savedPath) else null
                    ToolExecOutcome(
                        output = "Saved file $savedPath",
                        isUntrustedExternal = false,
                        succeeded = ok,
                        powDetail = artPow?.detail ?: pow.detail,
                        deltaVerdict = if (ok) pow.deltaVerdict else DeltaAssertVerdict.MISMATCH,
                        artifact = artifact
                    )
                }
                "computer.mkdir" -> {
                    val path = args.optString("path")
                    val pre = verifier.capturePreHash(path)
                    val created = computerEngine.fileSystem.createDirectory(path)
                    val pow = verifier.verifyDirectoryProof(created, pre, startMs)
                    ToolExecOutcome("Created directory $created", false, pow.proofVerified, pow.detail, pow.deltaVerdict)
                }
                "computer.list_dir" -> {
                    val path = args.optString("path", computerEngine.fileSystem.getCurrentVirtualPath())
                    val pre = verifier.capturePreHash(path)
                    val list = computerEngine.fileSystem.listDirectory(path)
                    val out = list.joinToString("\n") {
                        "${if (it.isDirectory) "dir " else "file"} ${it.relativePath} (${it.sizeBytes}B)"
                    }.ifEmpty { "(empty directory)" }
                    val pow = verifier.verifyGenericMotorOutput("computer.list_dir", "LS($path)", pre, out, true, startMs)
                    ToolExecOutcome(out, false, true, pow.detail, pow.deltaVerdict)
                }
                "artifact.share", "artifact.open" -> {
                    val path = args.optString("path")
                    val isCsv = path.endsWith(".csv", ignoreCase = true)
                    val artPow = verifier.verifyArtifactIntegrity(path, requireUniformCsv = isCsv, startMs = startMs)
                    if (!artPow.proofVerified) {
                        ToolExecOutcome(artPow.detail, false, false, artPow.detail, DeltaAssertVerdict.MISMATCH)
                    } else {
                        val mime = ArtifactParser.mimeTypeForPath(path)
                        val dispatchRes = if (appContext != null) {
                            if (call.toolName == "artifact.share") {
                                ArtifactShareDispatcher.shareArtifact(appContext, computerEngine.fileSystem, path, mime)
                            } else {
                                ArtifactShareDispatcher.openArtifactExternally(appContext, computerEngine.fileSystem, path, mime)
                            }
                        } else {
                            Result.success("Verified $path ($mime) ready for ShareSheet")
                        }
                        ToolExecOutcome(
                            output = dispatchRes.getOrElse { it.localizedMessage ?: "Share failed" },
                            isUntrustedExternal = false,
                            succeeded = dispatchRes.isSuccess,
                            powDetail = artPow.detail,
                            artifact = buildArtifactFromFile(path)
                        )
                    }
                }
                "google.drive.convert_sheet" -> {
                    val token = requireGoogleToken()
                    val path = args.optString("path")
                    val artPow = verifier.verifyArtifactIntegrity(path, requireUniformCsv = true, startMs = startMs)
                    if (!artPow.proofVerified) {
                        ToolExecOutcome(artPow.detail, false, false, artPow.detail, DeltaAssertVerdict.MISMATCH)
                    } else {
                        val bytes = computerEngine.fileSystem.readBytes(path)
                        val title = args.optString("title", path.substringAfterLast('/'))
                        val res = googleWorkspaceClient.convertCsvToGoogleSheet(token, title, bytes)
                        ToolExecOutcome(
                            output = "Converted CSV to live Google Sheet '${res.name}': ${res.webViewLink}",
                            isUntrustedExternal = false,
                            succeeded = true,
                            powDetail = "PoW PASSED + Drive Sheet id=${res.fileId}",
                            artifact = buildArtifactFromFile(path, res.name, res.fileId, res.webViewLink)
                        )
                    }
                }
                "google.drive.convert_doc" -> {
                    val token = requireGoogleToken()
                    val path = args.optString("path")
                    val artPow = verifier.verifyArtifactIntegrity(path, requireUniformCsv = false, startMs = startMs)
                    if (!artPow.proofVerified) {
                        ToolExecOutcome(artPow.detail, false, false, artPow.detail, DeltaAssertVerdict.MISMATCH)
                    } else {
                        val raw = computerEngine.fileSystem.readFile(path)
                        val title = args.optString("title", path.substringAfterLast('/'))
                        val html = if (path.endsWith(".html", ignoreCase = true)) raw else ArtifactParser.markdownToHtml(raw, title)
                        val res = googleWorkspaceClient.convertMarkdownToGoogleDoc(token, title, html)
                        ToolExecOutcome(
                            output = "Converted Markdown to live Google Doc '${res.name}': ${res.webViewLink}",
                            isUntrustedExternal = false,
                            succeeded = true,
                            powDetail = "PoW PASSED + Drive Doc id=${res.fileId}",
                            artifact = buildArtifactFromFile(path, res.name, res.fileId, res.webViewLink)
                        )
                    }
                }
                "google.drive.fetch_asset" -> {
                    val token = requireGoogleToken()
                    val query = args.optString("query", "")
                    val mimePrefix = args.optString("mimePrefix", "image/")
                    val matches = googleWorkspaceClient.searchDriveMedia(token, query, mimePrefix)
                    if (matches.isEmpty()) {
                        ToolExecOutcome("No matching Drive media found for '$query'.", true, false, "PoW FAIL: no media match")
                    } else {
                        val top = matches.first()
                        val bytes = googleWorkspaceClient.downloadDriveFileBytes(token, top.id)
                        val ext = top.name.substringAfterLast('.', "jpg")
                        val staged = if (gemmaJudgmentDaemon != null) {
                            ShopDrawerAuditEngine.stageMediaBytes(
                                fileSystem = computerEngine.fileSystem,
                                gemmaDaemon = gemmaJudgmentDaemon,
                                settings = settings,
                                bytes = bytes,
                                extension = ext,
                                sourceLabel = top.name
                            )
                        } else {
                            val cid = Blake3.toHex(Blake3.hash(bytes)).take(12)
                            val p = computerEngine.fileSystem.writeBytes("/workspace/staging/frame_$cid.$ext", bytes)
                            com.example.helios.sensory.StagedMediaItem(p, cid, cid, bytes.size, top.name, "Staged", 1L)
                        }
                        ToolExecOutcome(
                            output = "Fetched '${top.name}' -> staged at ${staged.virtualPath} (blake3:${staged.cidPrefix12}, ${staged.byteSize}B)",
                            isUntrustedExternal = true,
                            succeeded = true,
                            powDetail = "PoW PASSED: staged Drive asset blake3:${staged.cidPrefix12}"
                        )
                    }
                }
                "shop.audit_drawer" -> {
                    val stagedPath = args.optString("stagedPath")
                    val bayId = args.optString("bayOrBoxId", "Bay-1")
                    val drawerNum = args.optString("drawerNumber", "D1")
                    val bytes = computerEngine.fileSystem.readBytes(stagedPath)
                    val frameCid = Blake3.toHex(Blake3.hash(bytes)).take(12)
                    val bmp = ShopDrawerAuditEngine.decodeSampledBitmap(bytes)
                        ?: error("Unable to decode image bitmap from $stagedPath")
                    val baseline = dao.getLatestAuditBaseline()
                    val vision = geminiClient.auditShopDrawerKeyframe(
                        bayOrBoxId = bayId,
                        drawerNumber = drawerNum,
                        bitmap = bmp,
                        frameCid = frameCid,
                        baselineHint = baseline?.let { "${it.label} (${it.itemCount} tools)" }.orEmpty()
                    )
                    val newRows = ShopDrawerAuditEngine.buildDrawerAuditRows(bayId, drawerNum, frameCid, vision)
                    val existingCsv = runCatching {
                        computerEngine.fileSystem.readFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH)
                    }.getOrDefault("")
                    val mergedCsv = ShopDrawerAuditEngine.mergeDrawerRowsIntoCsv(existingCsv, newRows)
                    val pre = verifier.capturePreHash(ShopDrawerAuditEngine.TOOL_AUDIT_PATH)
                    computerEngine.fileSystem.writeFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH, mergedCsv)
                    val pow = verifier.verifyArtifactIntegrity(ShopDrawerAuditEngine.TOOL_AUDIT_PATH, true, startMs)
                    ToolExecOutcome(
                        output = "Audited $bayId Drawer $drawerNum (${newRows.size} tools) -> ${ShopDrawerAuditEngine.TOOL_AUDIT_PATH}\n${vision.summary}",
                        isUntrustedExternal = false,
                        succeeded = pow.proofVerified,
                        powDetail = pow.detail,
                        deltaVerdict = if (pow.proofVerified && pre != pow.postStateHashHex) DeltaAssertVerdict.PASS else pow.deltaVerdict,
                        artifact = buildArtifactFromFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH, "Shop Tool Audit (9-Col CSV)")
                    )
                }
                "shop.diff_lost_report" -> {
                    val baseline = dao.getLatestAuditBaseline()
                        ?: error("No Morning Baseline R1 pinned yet. Pin a Morning Baseline first.")
                    val currentCsv = computerEngine.fileSystem.readFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH)
                    val afterRoot = ShopDrawerAuditEngine.computeInventoryRootHex(currentCsv)
                    val diff = ShopDrawerAuditEngine.diffMorningAndAfternoonPasses(
                        morningCsv = baseline.csvContent,
                        afternoonCsv = currentCsv,
                        morningR1Root = baseline.r1RootHex,
                        afternoonR1Root = afterRoot
                    )
                    computerEngine.fileSystem.writeFile(ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH, diff.lostReportCsv)
                    val pow = verifier.verifyArtifactIntegrity(ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH, true, startMs)
                    ToolExecOutcome(
                        output = "Two-Pass R1 Diff Complete: Morning R1:${diff.morningR1Root} vs Afternoon R1:${diff.afternoonR1Root}. Flagged ${diff.missingOrLostRows.size} missing/lost tools -> ${ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH}",
                        isUntrustedExternal = false,
                        succeeded = pow.proofVerified,
                        powDetail = pow.detail,
                        artifact = buildArtifactFromFile(
                            ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH,
                            "Missing / Lost Tools Report (${diff.missingOrLostRows.size})",
                            isDiffAlert = true
                        )
                    )
                }
                "artcraft_estimate_image_cost", "artcraft_estimate_video_cost", "artcraft_list_video_models",
                "artcraft_generate_image", "artcraft_generate_video", "artcraft_studio_gen2" -> {
                    val bridge = artCraftBridge ?: error("ArtCraft MCP Bridge not initialized")
                    val res = bridge.executeHeadlessTool(
                        toolName = call.toolName,
                        args = args,
                        settings = settings,
                        lease = lease,
                        fileSystem = computerEngine.fileSystem,
                        proofVerifier = verifier
                    )
                    ToolExecOutcome(
                        output = res.summary,
                        isUntrustedExternal = false,
                        succeeded = res.succeeded,
                        powDetail = if (res.succeeded) "Headless ArtCraft PoW PASSED (${res.estimatedCredits} cr)" else "ArtCraft FAIL",
                        artifact = res.artifact,
                        isHeadless = true
                    )
                }
                "audit.probe_endpoints" -> {
                    val localHealth = ollamaClient.probeServer(settings.ollamaUrl, useCloudAuth = false)
                    lastLocalOllamaReachable = localHealth.reachable
                    if (localHealth.reachable && localHealth.models.isNotEmpty()) {
                        PhysarumRegistry.syncDiscoveredModels(dao, localHealth.models, isCloud = false)
                    }
                    val hasCloudKey = authWallet.hasSecret(VaultAliases.OLLAMA_CLOUD)
                    val cloudHealth = if (hasCloudKey) {
                        ollamaClient.probeServer(settings.ollamaCloudUrl, useCloudAuth = true).also { ch ->
                            if (ch.reachable && ch.models.isNotEmpty()) {
                                PhysarumRegistry.syncDiscoveredModels(dao, ch.models, isCloud = true)
                            }
                        }
                    } else null
                    val bridgeOk = runCatching {
                        computerEngine.remoteBridge.checkHealth(settings.remoteBridgeUrl, settings.remoteBridgeToken).online
                    }.getOrDefault(false)
                    val scan = computerEngine.scanWorkspaceWithBlake3(islandId)
                    val report = buildString {
                        appendLine("Local Ollama (${settings.ollamaUrl}): ${if (localHealth.reachable) "ONLINE (${localHealth.latencyMs}ms, ${localHealth.models.size} models)" else "OFFLINE (${localHealth.error})"}")
                        appendLine("Ollama Cloud Vault (${VaultAliases.OLLAMA_CLOUD}): ${if (hasCloudKey) "CONFIGURED (${cloudHealth?.let { if (it.reachable) "ONLINE ${it.latencyMs}ms (${it.models.size} models)" else it.error } ?: "skipped"})" else "EMPTY"}")
                        appendLine("Remote Bridge (${settings.remoteBridgeUrl}): ${if (bridgeOk) "ONLINE" else "STANDBY"}")
                        appendLine("Google Workspace OAuth: ${if (googleAuthManager.authState.value.isWorkspaceConnected) "AUTHORIZED" else "DISCONNECTED"}")
                        appendLine("Workspace Integrity: ${scan.fileCount} files (${scan.totalBytes}B) · root blake3:${scan.rootDigestHex.take(16)}")
                    }
                    ToolExecOutcome(
                        output = report,
                        isUntrustedExternal = false,
                        succeeded = true,
                        powDetail = "PoW PASSED: sealed audit receipt cid:${scan.artifactCid.take(12)}"
                    )
                }
                "task.create" -> {
                    val priorityStr = args.optString("priority", "NORMAL").uppercase()
                    val priority = runCatching { TaskPriority.valueOf(priorityStr) }.getOrDefault(TaskPriority.NORMAL)
                    val task = AgentTaskEntity(
                        id = "tsk-${UUID.randomUUID().toString().take(6)}",
                        title = args.optString("title", "Agent Subtask"),
                        description = args.optString("description", ""),
                        priority = priority.name,
                        status = TaskStatus.QUEUED.name
                    )
                    dao.upsertTask(task)
                    ToolExecOutcome(
                        output = "Enqueued task ${task.id}: '${task.title}' [${priority.name}]",
                        isUntrustedExternal = false,
                        succeeded = true,
                        powDetail = "PoW PASSED: persisted task ${task.id} in HeliosRoom"
                    )
                }
                "task.list" -> {
                    val tasks = dao.observeAllTasks().first()
                    val text = if (tasks.isEmpty()) "No tasks in queue." else tasks.joinToString("\n") {
                        "[${it.priority}] ${it.status} · ${it.title} (${it.id})"
                    }
                    ToolExecOutcome(text, false, true, "PoW PASSED: ${tasks.size} tasks inspected")
                }
                "helios.query_field" -> {
                    val q = args.optString("query", "")
                    val hits = store.queryGaussianField(GaussianSplat8D.projectTextToMu8D(q), 5, 0.05f)
                    val text = if (hits.isEmpty()) "No matching Ring 1 splats." else hits.joinToString("\n") {
                        "rel=${"%.2f".format(it.relevance)} cid=${it.cid.take(12)}: ${it.previewText}"
                    }
                    ToolExecOutcome(text, false, true, "PoW PASSED: ${hits.size} Ring 1 hits")
                }
                "google.drive.search" -> {
                    val token = requireGoogleToken()
                    val files = googleWorkspaceClient.listDriveFiles(token, args.optString("query", ""))
                    val text = if (files.isEmpty()) "No Drive files found." else files.joinToString("\n") {
                        "${it.name} | id=${it.id} | ${it.mimeType}"
                    }
                    ToolExecOutcome(text, true, true, "PoW PASSED: ${files.size} Drive manifests")
                }
                "google.drive.read" -> {
                    val token = requireGoogleToken()
                    val text = googleWorkspaceClient.readDriveFileText(token, args.getString("fileId"), args.optString("mimeType", ""))
                    ToolExecOutcome(text, true, true, "PoW PASSED: Drive content hashed (${text.length} chars)")
                }
                "google.gmail.list" -> {
                    val token = requireGoogleToken()
                    val msgs = googleWorkspaceClient.listGmailMessages(token, args.optString("query", ""))
                    val text = if (msgs.isEmpty()) "No messages found." else msgs.joinToString("\n\n") {
                        "From: ${it.from}\nSubject: ${it.subject}\nSnippet: ${it.snippet}"
                    }
                    ToolExecOutcome(text, true, true, "PoW PASSED: ${msgs.size} Gmail messages")
                }
                "google.gmail.search_and_fetch" -> {
                    val token = requireGoogleToken()
                    val query = args.optString("query", "")
                    val maxRes = args.optInt("max_results", 15).coerceIn(1, 25)
                    val msgs = googleWorkspaceClient.searchAndFetchGmailMessages(token, query, maxRes)
                    val text = if (msgs.isEmpty()) {
                        "No Gmail messages matched '$query'."
                    } else {
                        msgs.joinToString("\n\n---\n") { m ->
                            "ID: ${m.id}\nDate: ${m.date}\nFrom: ${m.from}\nSubject: ${m.subject}\nBody: ${m.bodyPreview}"
                        }
                    }
                    ToolExecOutcome(text, true, true, "PoW PASSED: coarse Gmail sweep fetched ${msgs.size} messages")
                }
                "google.gmail.draft" -> {
                    val token = requireGoogleToken()
                    val draftId = googleWorkspaceClient.createGmailDraft(
                        token,
                        args.getString("to"),
                        args.getString("subject"),
                        args.getString("body")
                    )
                    ToolExecOutcome("Created Gmail draft id=$draftId", false, true, "PoW PASSED: draft=$draftId")
                }
                "google.calendar.list" -> {
                    val token = requireGoogleToken()
                    val events = googleWorkspaceClient.listUpcomingEvents(token)
                    val text = if (events.isEmpty()) "No upcoming calendar events." else events.joinToString("\n") {
                        "${it.startTime} — ${it.summary} ${if (it.location.isNotBlank()) "(${it.location})" else ""}"
                    }
                    ToolExecOutcome(
                        output = text,
                        isUntrustedExternal = true,
                        succeeded = true,
                        powDetail = "PoW PASSED: ${events.size} Calendar events",
                        calendarEvents = events
                    )
                }
                "google.calendar.create" -> {
                    val token = requireGoogleToken()
                    val link = googleWorkspaceClient.createCalendarEvent(
                        token,
                        args.getString("summary"),
                        args.getString("startIso"),
                        args.getString("endIso"),
                        args.optString("description", "")
                    )
                    ToolExecOutcome("Created Calendar event: $link", false, true, "PoW PASSED: event link=$link")
                }
                "twin.rehearse_trajectory" -> {
                    val gate = twinPhysicsGate ?: error("Digital Twin Physics Gate not initialized")
                    val jointsCsv = args.optString("jointAnglesCsv", "18,-32,44,-18,12")
                    val joints = jointsCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }
                        .ifEmpty { listOf(18f, -32f, 44f, -18f, 12f) }
                    val payloadKg = args.optString("payloadKg", "0.85").toFloatOrNull() ?: 0.85f
                    val injectFault = args.optBoolean("injectFault", false)
                    val verdict = gate.runSafetyRehearsal(
                        targetJointsDeg = joints,
                        baseFriction = settings.twinBaseFriction,
                        frictionSigma = settings.twinFrictionSigma,
                        maxAllowedTorqueNm = settings.twinMaxTorqueNm,
                        payloadKg = payloadKg,
                        injectFault = injectFault
                    )
                    val statusMsg = if (verdict.approvedForActuator) {
                        "Twin 500ms Monte Carlo APPROVED (${verdict.rolloutsRun} rollouts, CVaR ${(verdict.cvarRiskScore * 100).toInt()}%, worst ${"%.1f".format(verdict.worstTorqueNm)} Nm, sealed Ring 1 cid:${verdict.receiptCid?.take(10)})"
                    } else {
                        "Twin Layer-1 VETOED (${verdict.vetoReason}; near-miss sealed Ring 0 cid:${verdict.receiptCid?.take(10)})"
                    }
                    ToolExecOutcome(
                        output = statusMsg,
                        isUntrustedExternal = !verdict.approvedForActuator,
                        succeeded = verdict.approvedForActuator,
                        powDetail = if (verdict.approvedForActuator) "Twin CVaR PASS (<5%)" else "Layer 1 Reflex VETO -> Ring 0"
                    )
                }
                "twin.get_telemetry" -> {
                    val gate = twinPhysicsGate ?: error("Digital Twin Physics Gate not initialized")
                    val k = gate.kinematics.value
                    val v = gate.latestVerdict.value
                    val summary = buildString {
                        append("Mode: ${k.modeLabel} | EE=(${"%.2f".format(k.endEffectorX)}, ${"%.2f".format(k.endEffectorY)}, ${"%.2f".format(k.endEffectorZ)})m ")
                        append("| IMU pitch=${"%.1f".format(k.imuPitchDeg)}° roll=${"%.1f".format(k.imuRollDeg)}° | Torque=${"%.1f".format(k.peakTorqueNm)}Nm")
                        if (v != null) {
                            append(" | LastVerdict=${if (v.approvedForActuator) "APPROVED" else "VETOED"} CVaR=${(v.cvarRiskScore * 100).toInt()}%")
                        }
                    }
                    ToolExecOutcome(summary, false, true, "PoW PASSED: Digital Twin telemetry snapshot")
                }
                "body.sense" -> {
                    val body = physarumBody ?: error("HeliosBody (${HeliosBody::class.simpleName}) not attached")
                    val limit = args.optInt("limit", 1).coerceIn(1, 10)
                    if (activeLease.maxMutations <= 0) {
                        val snaps = body.readSealedSnapshots(
                            lease = activeLease,
                            limit = limit,
                            leaseAlreadyConsumedForTurn = true
                        )
                        val msg = if (snaps.isEmpty()) {
                            "No sealed Ring-1 body snapshots yet for ${body.bodyName} (read-only Tier 4 probe; gate=${body.safetyGate.gateName})."
                        } else {
                            snaps.joinToString("\n") { s ->
                                "[step=${s.stepNumber}] pose=(${"%.2f".format(s.x)}, ${"%.2f".format(s.y)}) target=(${"%.2f".format(s.attractorX)}, ${"%.2f".format(s.attractorY)}) Geff=${"%.3f".format(s.meanConductance)} Z_dend=${"%.3f".format(s.meanDendriteImpedance)} cid:${s.ring1Cid.take(12)}"
                            }
                        }
                        ToolExecOutcome(msg, false, true, "PoW PASSED: Tier-4 read-only body snapshot (${snaps.size})")
                    } else {
                        val snap = body.sense()
                        val msg = buildString {
                            append("${snap.bodyName} [step=${snap.stepNumber}] pose=(${"%.2f".format(snap.x)}, ${"%.2f".format(snap.y)}) ")
                            append("vel=(${"%.2f".format(snap.vx)}, ${"%.2f".format(snap.vy)}) ")
                            append("target=(${"%.2f".format(snap.attractorX)}, ${"%.2f".format(snap.attractorY)}) ")
                            append("Geff=${"%.3f".format(snap.meanConductance)} θ_Li=${"%.3f".format(snap.meanLiTheta)} Z_dend=${"%.3f".format(snap.meanDendriteImpedance)} ")
                            append("| gate=${body.safetyGate.gateName} | Ring1 cid:${snap.ring1Cid.take(12)} triad:${snap.triadSealHex.take(10)}")
                        }
                        ToolExecOutcome(msg, false, true, "PoW PASSED: Ring 0->1 sealed cid:${snap.ring1Cid.take(10)}")
                    }
                }
                "body.act" -> {
                    val body = physarumBody ?: error("HeliosBody (${HeliosBody::class.simpleName}) not attached")
                    val rawKind = args.optString("actionKind", "MOVE_TOWARD").trim().uppercase()
                    val kind = BodyActionKind.entries.firstOrNull { it.name == rawKind } ?: BodyActionKind.MOVE_TOWARD
                    val targetX = if (args.has("targetX")) {
                        val s = args.optString("targetX", "").trim()
                        s.toFloatOrNull() ?: args.optDouble("targetX", Double.NaN).toFloat()
                    } else 0f
                    val targetY = if (args.has("targetY")) {
                        val s = args.optString("targetY", "").trim()
                        s.toFloatOrNull() ?: args.optDouble("targetY", Double.NaN).toFloat()
                    } else 0f
                    val fluxQ = if (args.has("fluxQ")) {
                        val s = args.optString("fluxQ", "").trim()
                        s.toDoubleOrNull() ?: args.optDouble("fluxQ", 1.45)
                    } else 1.45
                    val verified = args.optBoolean("verifiedGroundTruth", true)

                    val receipt = body.act(
                        BodyIntent(
                            actionKind = kind,
                            targetX = targetX,
                            targetY = targetY,
                            fluxQ = fluxQ,
                            verifiedGroundTruth = verified,
                            lease = activeLease,
                            leaseAlreadyConsumedForTurn = true
                        )
                    )
                    if (receipt.accepted && receipt.postSnapshot != null) {
                        val post = receipt.postSnapshot
                        val v = receipt.safetyVerdict
                        val msg = "Body ${kind.name} ACCEPTED -> pose=(${"%.2f".format(post.x)}, ${"%.2f".format(post.y)}) " +
                            "Geff=${"%.3f".format(post.meanConductance)} Z_dend=${"%.3f".format(post.meanDendriteImpedance)} " +
                            "(${v?.gateKind ?: body.safetyGate.gateName}: ${v?.detail ?: "OK"}) | Ring1 cid:${post.ring1Cid.take(12)}"
                        ToolExecOutcome(msg, false, true, "PoW PASSED: ${v?.gateKind ?: "BodySafetyGate"} + Ring 1 cid:${post.ring1Cid.take(10)}")
                    } else {
                        val msg = "Body act BLOCKED by ${receipt.blockedBy ?: "Gate"}: ${receipt.blockReason}"
                        ToolExecOutcome(msg, receipt.blockedBy == body.safetyGate.gateName, false, "BLOCKED: ${receipt.blockedBy}")
                    }
                }
                "computer.search_files" -> {
                    val query = args.optString("query", "").trim()
                    require(query.isNotBlank()) { "search query is required" }
                    val basePath = args.optString("path", "/workspace").ifBlank { "/workspace" }
                    val pre = verifier.capturePreHash(basePath)
                    val fileMatches = computerEngine.fileSystem.findFiles(basePath, query)
                    val grepMatches = computerEngine.fileSystem.grep(query, basePath)
                    val report = buildString {
                        appendLine("Filename matches (${fileMatches.size}):")
                        if (fileMatches.isEmpty()) appendLine("  (none)") else fileMatches.take(25).forEach { appendLine("  $it") }
                        appendLine("Content grep matches (${grepMatches.size}):")
                        if (grepMatches.isEmpty()) appendLine("  (none)") else grepMatches.take(35).forEach { appendLine("  $it") }
                    }.trim()
                    val pow = verifier.verifyGenericMotorOutput("computer.search_files", "SEARCH($basePath,$query)", pre, report, true, startMs)
                    ToolExecOutcome(report, false, true, pow.detail, pow.deltaVerdict)
                }
                "skill.list" -> {
                    val skills = dao.getAllSkills()
                    val text = if (skills.isEmpty()) {
                        "No SKILL.md packs installed."
                    } else {
                        skills.joinToString("\n") { s ->
                            val status = if (s.enabled) "ON" else "OFF"
                            "[$status|${s.kind}] id=${s.id} | name=${s.name} | tier=${s.preferredTier} | trigger=\"${s.triggerPhrase}\" | tools=${s.allowedToolsCsv.ifBlank { "all" }}"
                        }
                    }
                    ToolExecOutcome(text, false, true, "PoW PASSED: ${skills.size} registered skills")
                }
                "skill.read" -> {
                    val key = args.optString("skill", "").trim()
                    require(key.isNotBlank()) { "skill id or name is required" }
                    val skills = dao.getAllSkills()
                    val match = skills.firstOrNull {
                        it.id.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
                    } ?: skills.firstOrNull {
                        it.id.contains(key, ignoreCase = true) || it.name.contains(key, ignoreCase = true)
                    }
                    if (match == null) {
                        ToolExecOutcome("Skill '$key' not found.", false, false, "PoW FAIL: unknown skill")
                    } else {
                        val out = buildString {
                            appendLine("# ${match.name} (id=${match.id}, kind=${match.kind}, enabled=${match.enabled})")
                            appendLine("Preferred Tier: ${match.preferredTier}")
                            appendLine("Trigger: ${match.triggerPhrase}")
                            appendLine("Allowed Tools: ${match.allowedToolsCsv.ifBlank { "all leased tools" }}")
                            if (match.referenceFilesCsv.isNotBlank()) {
                                appendLine("Reference Files: ${match.referenceFilesCsv}")
                            }
                            appendLine("Directory: ${match.skillDirPath}")
                            appendLine()
                            append(match.markdownBody)
                        }.trim()
                        ToolExecOutcome(out, false, true, "PoW PASSED: read skill ${match.id}")
                    }
                }
                "ollama.list_models" -> {
                    val probeLive = args.optBoolean("probeLive", false)
                    PhysarumRegistry.ensureSeeded(dao)
                    val probeNotes = mutableListOf<String>()
                    if (probeLive) {
                        val localHealth = ollamaClient.probeServer(settings.ollamaUrl, useCloudAuth = false)
                        lastLocalOllamaReachable = localHealth.reachable
                        if (localHealth.reachable && localHealth.models.isNotEmpty()) {
                            val synced = PhysarumRegistry.syncDiscoveredModels(dao, localHealth.models, isCloud = false)
                            probeNotes += "Local ${settings.ollamaUrl}: ONLINE ($synced tags synced)"
                        } else {
                            probeNotes += "Local ${settings.ollamaUrl}: ${if (localHealth.reachable) "ONLINE (0 tags)" else "OFFLINE"}"
                        }
                        if (authWallet.hasSecret(VaultAliases.OLLAMA_CLOUD)) {
                            val cloudHealth = ollamaClient.probeServer(settings.ollamaCloudUrl, useCloudAuth = true)
                            if (cloudHealth.reachable && cloudHealth.models.isNotEmpty()) {
                                val synced = PhysarumRegistry.syncDiscoveredModels(dao, cloudHealth.models, isCloud = true)
                                probeNotes += "Cloud ${settings.ollamaCloudUrl}: ONLINE ($synced tags synced)"
                            } else {
                                probeNotes += "Cloud ${settings.ollamaCloudUrl}: ${cloudHealth.error ?: "reachable (0 tags)"}"
                            }
                        } else {
                            probeNotes += "Cloud: vault://ollama_cloud empty"
                        }
                    }
                    val tubes = dao.getAllModelTubes()
                    val text = buildString {
                        if (probeNotes.isNotEmpty()) {
                            probeNotes.forEach { appendLine(it) }
                            appendLine()
                        }
                        appendLine("Active Override: ${settings.routingOverride.name}" +
                            if (settings.routingOverride == RoutingOverride.PIN_SPECIALIST) " (${settings.pinnedModelId})" else "")
                        tubes.forEach { t ->
                            val state = if (t.enabled) "ON" else "OFF"
                            val live = if (t.roleDescription.contains("[Live /api/tags]")) " LIVE" else ""
                            appendLine("[$state$live] ${t.id} | ${t.providerKind} | ${t.costLabel} | cond=${"%.2f".format(t.conductance)} | ${t.specialistRole} | caps=${t.capabilitiesCsv}")
                        }
                    }.trim()
                    ToolExecOutcome(text, false, true, "PoW PASSED: ${tubes.size} model tubes")
                }
                "twin.send_mujoco" -> {
                    val gate = twinPhysicsGate ?: error("Digital Twin Physics Gate not initialized")
                    val jointsCsv = args.optString("jointAnglesCsv", "15,-25,40,-15,10,20")
                    val joints = jointsCsv.split(",").mapNotNull { it.trim().toFloatOrNull() }
                        .ifEmpty { listOf(15f, -25f, 40f, -15f, 10f, 20f) }
                    val payloadKg = args.optString("payloadKg", "0.50").toFloatOrNull() ?: 0.50f
                    val verdict = gate.runSafetyRehearsal(
                        targetJointsDeg = joints,
                        baseFriction = settings.twinBaseFriction,
                        frictionSigma = settings.twinFrictionSigma,
                        maxAllowedTorqueNm = settings.twinMaxTorqueNm,
                        payloadKg = payloadKg,
                        injectFault = false
                    )
                    if (!verdict.approvedForActuator) {
                        runCatching {
                            gateCoverageAuditor?.enforceAndRecord(
                                category = PrivilegedActionCategory.ACTUATOR_MOVE,
                                actionName = "twin.send_mujoco",
                                hasGateVerdict = false,
                                note = verdict.vetoReason ?: "Two-Tier Physics Gate VETOED move"
                            )
                        }
                        ToolExecOutcome(
                            output = "Actuator blocked by Layer 1 Dual-Gate VETO: ${verdict.vetoReason}",
                            isUntrustedExternal = true,
                            succeeded = false,
                            powDetail = "Layer 1 Reflex VETO -> Ring 0"
                        )
                    } else {
                        gateCoverageAuditor?.enforceAndRecord(
                            category = PrivilegedActionCategory.ACTUATOR_MOVE,
                            actionName = "twin.send_mujoco",
                            hasGateVerdict = true,
                            note = "Fast ${verdict.fastBoundLatencyMicros}µs + MC ${verdict.monteCarloLatencyMs}ms + MuJoCo Parity OK"
                        )
                        val bridge = mujocoBridge
                        val dispatched = bridge?.sendVerifiedTrajectory(joints, verdict) == true
                        val status = bridge?.status?.value
                        val msg = if (dispatched) {
                            "Dispatched SO-ARM101 MuJoCo trajectory ${joints.take(6)} to ${status?.activeUrl} (CVaR ${(verdict.cvarRiskScore * 100).toInt()}%, receipt cid:${verdict.receiptCid?.take(10)})"
                        } else {
                            "Two-Tier Physics Gate APPROVED (CVaR ${(verdict.cvarRiskScore * 100).toInt()}%), MuJoCo bridge offline (${status?.lastMessage ?: "no active WebSocket"})"
                        }
                        ToolExecOutcome(
                            output = msg,
                            isUntrustedExternal = false,
                            succeeded = dispatched,
                            powDetail = if (dispatched) "PoW PASSED: MuJoCo WebSocket actuator dispatched" else "Safety PASS · Bridge offline"
                        )
                    }
                }
                "web.search" -> {
                    val query = args.optString("query", "").trim()
                    require(query.isNotBlank()) { "web.search query is required" }
                    val maxResults = args.optInt("max_results", 5).coerceIn(1, 10)
                    val res = if (authWallet.hasSecret(VaultAliases.OLLAMA_CLOUD)) {
                        runCatching {
                            ollamaClient.webSearch(settings.ollamaCloudUrl, query, maxResults)
                        }.getOrElse {
                            geminiClient.groundedWebSearch(query, maxResults)
                        }
                    } else {
                        geminiClient.groundedWebSearch(query, maxResults)
                    }
                    val formatted = buildString {
                        appendLine("Provider: ${res.provider}")
                        if (res.answerSummary.isNotBlank()) {
                            appendLine(res.answerSummary)
                            appendLine()
                        }
                        res.results.forEachIndexed { idx, r ->
                            appendLine("${idx + 1}. ${r.title}")
                            appendLine("   URL: ${r.url}")
                            if (r.content.isNotBlank()) appendLine("   ${r.content}")
                        }
                    }.trim()
                    ToolExecOutcome(
                        output = formatted,
                        isUntrustedExternal = true,
                        succeeded = true,
                        powDetail = "Ring-0 Quarantined Web Search (${res.provider})"
                    )
                }
                "web.fetch" -> {
                    val url = args.optString("url", "").trim()
                    require(url.startsWith("http://") || url.startsWith("https://")) {
                        "Valid http/https URL is required for web.fetch"
                    }
                    val res = if (authWallet.hasSecret(VaultAliases.OLLAMA_CLOUD)) {
                        runCatching {
                            ollamaClient.webFetch(settings.ollamaCloudUrl, url)
                        }.getOrElse {
                            geminiClient.groundedUrlRead(url)
                        }
                    } else {
                        geminiClient.groundedUrlRead(url)
                    }
                    val formatted = buildString {
                        appendLine("Title: ${res.title}")
                        appendLine("URL: ${res.url} (${res.provider})")
                        appendLine()
                        appendLine(res.content)
                        if (res.links.isNotEmpty()) {
                            appendLine("\nDiscovered Links (${res.links.size}):")
                            res.links.forEach { appendLine("- $it") }
                        }
                    }.trim()
                    ToolExecOutcome(
                        output = formatted,
                        isUntrustedExternal = true,
                        succeeded = true,
                        powDetail = "Ring-0 Quarantined Web Fetch (${res.provider})"
                    )
                }
                "device.telemetry" -> {
                    val hw = sensoryMonitor.refreshTelemetry()
                    val graph = sensoryMonitor.capturePrimitiveGraph(
                        activeSurface = "Island:$islandId",
                        queuedTasks = dao.getQueuedTasks().size,
                        pausedTasks = 0,
                        activeLeaseSummary = lease.toSummaryLabel()
                    )
                    val out = buildString {
                        appendLine("Battery: ${hw.batteryPct}% (charging=${hw.isCharging})")
                        appendLine("Thermal: ${hw.thermalLabel} (throttled=${hw.isThermalThrottled})")
                        appendLine("Network: ${hw.networkKind} | Ollama RTT=${hw.lastOllamaLatencyMs}ms")
                        appendLine("Compute: ${hw.cpuCores} cores | RAM=${hw.totalRamMb}MB | FreeStorage=${hw.availableStorageMb}MB")
                        appendLine("PrimitiveGraph[${graph.graphHashHex}]: ${graph.compactGraphText}")
                    }.trim()
                    ToolExecOutcome(out, false, true, "PoW PASSED: live Android proprioception snapshot")
                }
                else -> ToolExecOutcome("Unknown tool: ${call.toolName}", false, false, "PoW FAIL: unknown tool")
            }
        } catch (e: Exception) {
            ToolExecOutcome(
                output = "Tool error (${call.toolName}): ${e.localizedMessage ?: e.javaClass.simpleName}",
                isUntrustedExternal = false,
                succeeded = false,
                powDetail = "PoW FAIL: ${e.javaClass.simpleName}"
            )
        }
    }

    private fun requireGoogleToken(): String {
        val token = googleAuthManager.authState.value.accessToken
        require(token.isNotBlank()) { "Google Workspace OAuth is not connected. Open Connections to authorize." }
        return token
    }

    private fun interruptQuietlyIfRunning() {
        if (activeJob?.isActive == true) {
            interruptActiveIsland()
        }
    }

    private suspend fun executeTier4GroundedRetrievalTurn(
        islandId: String,
        checkpointKey: String,
        taskId: String?,
        userPrompt: String,
        settings: HeliosSettings,
        decision: RoutingDecision,
        lease: CapabilityLease,
        userReceiptCid: String,
        startTime: Long,
        emitToConsole: Boolean,
        sourceVoice: Boolean,
        step: Int,
        historyTurns: MutableList<ChatTurn>
    ): String {
        val llmStartMs = System.currentTimeMillis()
        var currentLease = CapabilityLeaseGuard.validateBatchAndConsumeTurn(
            lease = lease,
            calls = listOf("helios.query_field" to null)
        )
        val retriever = atomicFactRetriever
        val retrieval = retriever?.retrieveFacts(userPrompt, topK = 6)

        if (emitToConsole) {
            val scanSummary = if (retrieval == null) {
                "[ATOMIC_FACT_RETRIEVER] Retriever unavailable."
            } else if (retrieval.matches.isEmpty()) {
                "[ATOMIC_FACT_RETRIEVER] Scanned ${retrieval.totalScanned} local Ring-1/Anchor/Skill/Workspace entries in ${retrieval.queryMs}ms -> 0 matches."
            } else {
                buildString {
                    appendLine("[ATOMIC_FACT_RETRIEVER] Matched ${retrieval.matches.size} verified local fact(s) in ${retrieval.queryMs}ms (maxMutations=0):")
                    retrieval.matches.forEach { m ->
                        appendLine("• [${m.sourceId}] (${m.sourceKind.label}, score=${"%.2f".format(m.score)}) ${m.snippet.take(110).replace("\n", " ")}")
                    }
                }.trim()
            }
            appendConsole(
                ConsoleEntry(
                    role = "tool",
                    content = scanSummary,
                    proofDetail = "Deterministic Offline Fact Lookup · maxMutations=0"
                )
            )
        }

        // Strict Zero-Match Refusal Gate: never answer factual queries from frozen 1B / Nano weights
        if (retrieval == null || retrieval.zeroMatchRefusal) {
            val refusalText = AtomicFactRetriever.buildZeroMatchRefusalText(
                query = userPrompt,
                totalScanned = retrieval?.totalScanned ?: 0
            )
            val thoughtReceipt = store.ingestBlob(
                payload = refusalText.toByteArray(Charsets.UTF_8),
                modality = BlobModality.AgentThought,
                originIslandId = islandId,
                parentCids = listOf(userReceiptCid),
                splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(refusalText), 0.35f),
                trustedInternal = true
            )
            val latencyMs = (System.currentTimeMillis() - llmStartMs).coerceAtLeast(1L)
            dao.insertRoutingAudit(
                RoutingAuditEntity(
                    islandId = islandId,
                    stepIndex = step,
                    tier = decision.tier.name,
                    modelName = decision.modelName,
                    endpointKind = decision.endpointKind.name,
                    viscosity = decision.viscosity,
                    latencyMs = latencyMs,
                    estimatedTokens = 0,
                    escalatedFrom = "Tier4:ZeroMatchRefusal",
                    reason = "${decision.reason} · ZeroMatchRefusal",
                    artifactCid = thoughtReceipt.envelope.cid
                )
            )
            if (emitToConsole) {
                appendConsole(
                    ConsoleEntry(
                        role = "assistant",
                        content = refusalText,
                        tierLabel = "Tier 4 Safety Refusal · Zero-Match Gate",
                        cid = thoughtReceipt.envelope.cid,
                        triadSealHex = thoughtReceipt.vertex.triadSealHex,
                        proofDetail = "Frozen weights blocked · 0 ungrounded tokens generated"
                    )
                )
            }
            persistCheckpoint(
                checkpointKey = checkpointKey,
                taskId = taskId,
                islandId = islandId,
                stepIndex = step + 1,
                stage = CheckpointStage.COMPLETED,
                userPrompt = userPrompt,
                turns = historyTurns + ChatTurn("assistant", refusalText),
                lease = currentLease,
                consecutiveErrorKey = "",
                consecutiveErrorCount = 0,
                lastArtifactCid = thoughtReceipt.envelope.cid,
                isPaused = false,
                stopReason = "Zero-Match Refusal Gate"
            )
            return refusalText
        }

        val engine = onDeviceLlmEngine
            ?: throw IllegalStateException("OnDeviceLlmEngine unavailable for Tier 4 execution.")

        val groundedSystem = "You are Helios Tier 4 Offline Summarizer (maxMutations=0). Summarize ONLY verified local facts provided to you. Always cite [sourceId]."
        val promptPass1 = AtomicFactRetriever.buildGroundedPrompt(
            userPrompt = userPrompt,
            retrieval = retrieval,
            includeRefinementOption = true
        )

        val streamBuf = StringBuilder()
        var actualEndpoint = decision.endpointKind
        engine.streamGroundedSummary(
            systemInstruction = groundedSystem,
            groundedPrompt = promptPass1,
            preferredEndpoint = decision.endpointKind
        ).collect { (usedEndpoint, chunk) ->
            actualEndpoint = usedEndpoint
            streamBuf.append(chunk)
            _islandState.value = _islandState.value.copy(
                activeEndpointKind = usedEndpoint,
                activeModel = if (usedEndpoint == EndpointKind.ON_DEVICE_NANO) {
                    "gemini-nano-aicore"
                } else {
                    engine.status.value.litertLmModelName.ifBlank { "gemma3-1b-int4" }
                },
                streamingText = streamBuf.toString()
            )
            if (sourceVoice || settings.ttsEnabled) {
                voiceBridgeRef?.feedStreamingToken(chunk)
            }
        }

        var finalReply = streamBuf.toString().trim()
        val refinementQuery = AtomicFactRetriever.extractRefinementLookupQuery(finalReply)
        var mergedMatches = retrieval.matches
        if (refinementQuery != null && currentLease.stepsUsed < currentLease.maxSteps) {
            currentLease = CapabilityLeaseGuard.validateBatchAndConsumeTurn(
                lease = currentLease,
                calls = listOf("helios.query_field" to null)
            )
            val pass2Retrieval = retriever.retrieveFacts(refinementQuery, topK = 4)
            if (pass2Retrieval.matches.isNotEmpty()) {
                mergedMatches = (retrieval.matches + pass2Retrieval.matches)
                    .distinctBy { it.sourceId to it.snippet.take(64) }
                    .take(8)
                val mergedResult = retrieval.copy(matches = mergedMatches, zeroMatchRefusal = false)
                val promptPass2 = AtomicFactRetriever.buildGroundedPrompt(
                    userPrompt = userPrompt,
                    retrieval = mergedResult,
                    includeRefinementOption = false
                )
                streamBuf.clear()
                engine.streamGroundedSummary(
                    systemInstruction = groundedSystem,
                    groundedPrompt = promptPass2,
                    preferredEndpoint = actualEndpoint
                ).collect { (usedEndpoint, chunk) ->
                    actualEndpoint = usedEndpoint
                    streamBuf.append(chunk)
                    _islandState.value = _islandState.value.copy(streamingText = streamBuf.toString())
                    if (sourceVoice || settings.ttsEnabled) {
                        voiceBridgeRef?.feedStreamingToken(chunk)
                    }
                }
                finalReply = streamBuf.toString().trim()
            }
        }

        if (sourceVoice || settings.ttsEnabled) {
            voiceBridgeRef?.flushSpeechBuffer()
        }

        val latencyMs = (System.currentTimeMillis() - llmStartMs).coerceAtLeast(1L)
        val estimatedTokens = ((promptPass1.length / 6) + (finalReply.length / 4)).coerceAtLeast(24)
        currentLease = CapabilityLeaseGuard.recordTokenUsage(currentLease, estimatedTokens)

        val actualModelName = if (actualEndpoint == EndpointKind.ON_DEVICE_NANO) {
            "gemini-nano-aicore"
        } else {
            engine.status.value.litertLmModelName.ifBlank { "gemma3-1b-int4" }
        }
        val actualBackendTag = if (actualEndpoint == EndpointKind.ON_DEVICE_NANO) {
            "Tier 4 · AICore Nano"
        } else {
            "Tier 4 · ${engine.status.value.litertLmBackend} ($actualModelName)"
        }

        val thoughtReceipt = store.ingestBlob(
            payload = finalReply.toByteArray(Charsets.UTF_8),
            modality = BlobModality.AgentThought,
            originIslandId = islandId,
            parentCids = listOf(userReceiptCid),
            splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(finalReply.ifBlank { actualModelName }), 0.36f),
            trustedInternal = true
        )
        dao.insertRoutingAudit(
            RoutingAuditEntity(
                islandId = islandId,
                stepIndex = step,
                tier = decision.tier.name,
                modelName = actualModelName,
                endpointKind = actualEndpoint.name,
                viscosity = decision.viscosity,
                latencyMs = latencyMs,
                estimatedTokens = estimatedTokens,
                escalatedFrom = if (actualEndpoint != decision.endpointKind) decision.modelName else decision.escalatedFrom,
                reason = "${decision.reason} · Grounded=${mergedMatches.size} facts (maxMutations=0)",
                artifactCid = thoughtReceipt.envelope.cid
            )
        )
        decision.selectedTubeId?.let { tubeId ->
            tubeUpdater.recordOutcome(
                tubeId = tubeId,
                taskSignature = decision.taskSignature,
                deltaAssertPassed = finalReply.isNotBlank(),
                latencyMs = latencyMs
            )
        }
        val dtSecs = ((System.currentTimeMillis() - startTime).coerceAtLeast(100L)) / 1000.0
        store.stepSynapse(
            fromCidHex = userReceiptCid,
            toCidHex = thoughtReceipt.envelope.cid,
            tier = decision.tier,
            fluxQ = 1.0,
            verifiedGroundTruth = true,
            neighborMeanTheta = 0.1,
            dtSecs = dtSecs.coerceAtMost(10.0)
        )

        if (emitToConsole && finalReply.isNotBlank()) {
            appendConsole(
                ConsoleEntry(
                    role = "assistant",
                    content = finalReply,
                    tierLabel = actualBackendTag,
                    cid = thoughtReceipt.envelope.cid,
                    triadSealHex = thoughtReceipt.vertex.triadSealHex,
                    proofDetail = "Grounded Retrieval · ${mergedMatches.size} fact(s) · maxMutations=0"
                )
            )
        }

        persistCheckpoint(
            checkpointKey = checkpointKey,
            taskId = taskId,
            islandId = islandId,
            stepIndex = step + 1,
            stage = CheckpointStage.COMPLETED,
            userPrompt = userPrompt,
            turns = historyTurns + ChatTurn("assistant", finalReply),
            lease = currentLease,
            consecutiveErrorKey = "",
            consecutiveErrorCount = 0,
            lastArtifactCid = thoughtReceipt.envelope.cid,
            isPaused = false,
            stopReason = null
        )
        return finalReply
    }
}
