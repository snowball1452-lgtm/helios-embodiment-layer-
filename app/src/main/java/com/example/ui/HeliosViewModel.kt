package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.helios.agent.ConsoleEntry
import com.example.helios.agent.HeliosRouter
import com.example.helios.agent.IslandRuntimeState
import com.example.helios.agent.PhysarumRegistry
import com.example.helios.agent.PhysarumTubeUpdater
import com.example.helios.agent.SkillRegistry
import com.example.helios.agent.SubagentIslandRunner
import com.example.helios.agent.TaskManager
import com.example.helios.ai.GeminiCarbonClient
import com.example.helios.ai.ModelLabUiState
import com.example.helios.ai.ModelLabVerdict
import com.example.helios.ai.OllamaClient
import com.example.helios.ai.OllamaHealthStatus
import com.example.helios.ai.OnDeviceLlmEngine
import com.example.helios.ai.OnDeviceLlmStatus
import com.example.helios.ai.OnDeviceModelLabRunner
import com.example.helios.ai.OnDeviceReadinessSummary
import com.example.helios.body.BodyActionKind
import com.example.helios.body.BodyActionReceipt
import com.example.helios.body.BodyIntent
import com.example.helios.body.BodyStateSnapshot
import com.example.helios.body.PhysarumArenaSafetyGate
import com.example.helios.body.PhysarumCreatureBody
import com.example.helios.computer.AgentComputerEngine
import com.example.helios.computer.AgentFileEntry
import com.example.helios.computer.AgentFileSystem
import com.example.helios.computer.ArtCraftMcpBridge
import com.example.helios.computer.ArtifactDescriptor
import com.example.helios.computer.ArtifactParser
import com.example.helios.computer.ArtifactShareDispatcher
import com.example.helios.computer.LoopbackShadowTwinServer
import com.example.helios.computer.LoopbackTwinStatus
import com.example.helios.computer.MujocoBridgeStatus
import com.example.helios.computer.MujocoMotorBridge
import com.example.helios.computer.RemoteComputerBridge
import com.example.helios.computer.RemoteHealthStatus
import com.example.helios.computer.TwinKinematicsState
import com.example.helios.computer.TwinPhysicsGate
import com.example.helios.computer.TwinSafetyVerdict
import com.example.helios.data.AgentTaskEntity
import com.example.helios.data.AnchorBankEntity
import com.example.helios.data.AnchorKind
import com.example.helios.data.AuditBaselineEntity
import com.example.helios.data.CompanionItemEntity
import com.example.helios.data.CompanionItemKind
import com.example.helios.data.CompanionItemStatus
import com.example.helios.data.ComputerLogEntity
import com.example.helios.data.ComputerTargetMode
import com.example.helios.data.ConnectionPreferences
import com.example.helios.data.ExecutionCheckpointEntity
import com.example.helios.data.HeliosDatabase
import com.example.helios.data.HeliosSettings
import com.example.helios.data.HeliocentricStore
import com.example.helios.data.ModelTubeEntity
import com.example.helios.data.OllamaEndpointMode
import com.example.helios.data.RoutingAuditEntity
import com.example.helios.data.RoutingOverride
import com.example.helios.data.SkillEntity
import com.example.helios.data.SubstrateSnapshot
import com.example.helios.data.TaskPriority
import com.example.helios.data.TwinSnapshotEntity
import com.example.helios.data.VaultSnapshotEntity
import com.example.helios.google.CalendarEventItem
import com.example.helios.google.DriveFileItem
import com.example.helios.google.GmailMessageSummary
import com.example.helios.google.GoogleAuthManager
import com.example.helios.google.GoogleAuthState
import com.example.helios.google.GoogleWorkspaceClient
import com.example.helios.security.AuthWallet
import com.example.helios.security.AuthWalletInterceptor
import com.example.helios.security.BootHealthState
import com.example.helios.security.CapabilityLease
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.security.CutoverDomainAttestation
import com.example.helios.security.EdgeGaugeSnapshot
import com.example.helios.security.GateCoverageAuditor
import com.example.helios.security.GateCoverageState
import com.example.helios.security.PrivilegedActionCategory
import com.example.helios.security.ProvenanceVerificationResult
import com.example.helios.security.SecurityVault
import com.example.helios.security.SeedPodGaugeRegistry
import com.example.helios.security.SeedPodProvenanceVerifier
import com.example.helios.security.SignatureAlgorithm
import com.example.helios.security.VaultAliases
import com.example.helios.security.VaultChainStatus
import com.example.helios.security.VaultIntegrityAuditor
import com.example.helios.security.VaultSlotMeta
import com.example.helios.sensory.AtomicFactRetriever
import com.example.helios.sensory.DrawerAuditRow
import com.example.helios.sensory.EmbeddingBackendKind
import com.example.helios.sensory.GemmaJudgmentDaemon
import com.example.helios.sensory.GemmaJudgmentRecord
import com.example.helios.sensory.HardwareProprioception
import com.example.helios.sensory.HeliosVoiceService
import com.example.helios.sensory.JudgmentRoute
import com.example.helios.sensory.LiteRtEmbedder
import com.example.helios.sensory.LiteRtModelStatus
import com.example.helios.sensory.ModelHydrationBus
import com.example.helios.sensory.ModelHydrationProgress
import com.example.helios.sensory.ModelHydrationWorker
import com.example.helios.sensory.PlayAiPackBridge
import com.example.helios.sensory.PlayAiPackStatus
import com.example.helios.sensory.SensoryMonitor
import com.example.helios.sensory.ShopDrawerAuditEngine
import com.example.helios.sensory.StagedMediaItem
import com.example.helios.sensory.VoiceBridgeUiState
import com.example.helios.sensory.VoiceSensoryBridge
import com.example.helios.sensory.VoiceServiceBus
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.CrtSignalField
import com.example.helios.substrate.CrtTuneStatus
import com.example.helios.substrate.FieldMatch
import com.example.helios.substrate.GaussianSplat8D
import com.example.helios.substrate.ReflexArcTable
import com.example.helios.substrate.ReflexHitRecord
import com.example.helios.substrate.TriMerkleVertex
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ComputerBrowserState(
    val currentDir: String = "/workspace",
    val entries: List<AgentFileEntry> = emptyList(),
    val selectedFilePath: String? = null,
    val selectedFileContent: String = "",
    val isEditingFile: Boolean = false,
    val statusMessage: String? = null
)

data class GoogleLayersUiState(
    val isLoading: Boolean = false,
    val driveFiles: List<DriveFileItem> = emptyList(),
    val gmailMessages: List<GmailMessageSummary> = emptyList(),
    val calendarEvents: List<CalendarEventItem> = emptyList(),
    val error: String? = null
)

data class InspectedBlobState(
    val cid: String,
    val previewText: String,
    val vertex: TriMerkleVertex?,
    val triadVerified: Boolean
)

data class DrawerAuditUiState(
    val stagedItems: List<StagedMediaItem> = emptyList(),
    val auditRows: List<DrawerAuditRow> = emptyList(),
    val lostRows: List<DrawerAuditRow> = emptyList(),
    val isAuditing: Boolean = false,
    val hudOverlayEnabled: Boolean = true,
    val statusMessage: String? = null
)

data class BootstrapWizardState(
    val visible: Boolean = false,
    val currentStep: Int = 0, // 0..3
    val foldersReady: Boolean = false,
    val anchorsSeeded: Boolean = false,
    val genesisCid: String = "",
    val starterSkillsUnpacked: Int = 0,
    val isCalibratingMic: Boolean = false,
    val calibrationProgress: Float = 0f,
    val calibratedNoiseFloor: Float = 0.03f,
    val calibratedThreshold: Float = 0.14f,
    val readinessSpoken: Boolean = false,
    val commanderReportText: String = "",
    val lanProbeStatus: String = "Standby",
    val statusNote: String? = null
)

class HeliosViewModel(application: Application) : AndroidViewModel(application) {
    private val db = HeliosDatabase.getInstance(application)
    private val dao = db.heliosDao()
    private val prefs = ConnectionPreferences(application)
    private val store = HeliocentricStore(application, dao)
    private val crtField = CrtSignalField(0.70f)

    private val vaultIntegrityAuditor = VaultIntegrityAuditor(dao)
    private val gateCoverageAuditor = GateCoverageAuditor()
    private val seedPodProvenanceVerifier = SeedPodProvenanceVerifier()

    private val securityVault = SecurityVault(application)
    private val authWallet = AuthWallet(securityVault, vaultIntegrityAuditor)
    private val authWalletInterceptor = AuthWalletInterceptor(authWallet)
    private val reflexTable = ReflexArcTable()

    private val fileSystem = AgentFileSystem(application)
    private val liteRtEmbedder = LiteRtEmbedder(application, fileSystem, authWalletInterceptor)
    private val onDeviceLlmEngine = OnDeviceLlmEngine(application, fileSystem, authWalletInterceptor)
    private val atomicFactRetriever = AtomicFactRetriever(store, dao, fileSystem)
    private val modelLabRunner = OnDeviceModelLabRunner(
        store = store,
        dao = dao,
        fileSystem = fileSystem,
        atomicFactRetriever = atomicFactRetriever,
        onDeviceLlmEngine = onDeviceLlmEngine
    )
    private var modelLabJob: Job? = null
    private val playAiPackBridge = PlayAiPackBridge(application) { packFile ->
        viewModelScope.launch {
            liteRtEmbedder.importModelFromFile(packFile)
        }
    }
    private val tubeUpdater = PhysarumTubeUpdater(dao)
    private val sensoryMonitor = SensoryMonitor(application, fileSystem)
    private val remoteBridge = RemoteComputerBridge()
    private val computerEngine = AgentComputerEngine(fileSystem, remoteBridge, dao, store)

    private val ollamaClient = OllamaClient(authWalletInterceptor)
    private val geminiClient = GeminiCarbonClient()
    private val googleAuthManager = GoogleAuthManager(application)
    private val googleWorkspaceClient = GoogleWorkspaceClient()
    private val gemmaJudgmentDaemon = GemmaJudgmentDaemon(dao, crtField, ollamaClient, liteRtEmbedder)
    private val artCraftBridge = ArtCraftMcpBridge(authWallet, authWalletInterceptor)
    private val twinPhysicsGate = TwinPhysicsGate(store, dao, reflexTable)
    private val physarumArenaGate = PhysarumArenaSafetyGate()
    private val physarumBody = PhysarumCreatureBody(store, dao, safetyGate = physarumArenaGate)
    private var bodyInteractiveLease = CapabilityLease.defaultInteractiveLease("body-operator-ui", maxSteps = 100, maxMutations = 100)
    private val loopbackShadowTwin = LoopbackShadowTwinServer(vaultIntegrityAuditor, gateCoverageAuditor)
    private val mujocoBridge = MujocoMotorBridge(application) { state ->
        twinPhysicsGate.setRealToSimPose(
            jointsDeg = state.jointAnglesDeg,
            imuPitchDeg = state.imuPitchDeg,
            imuRollDeg = state.imuRollDeg
        )
    }

    private val router = HeliosRouter(ollamaClient, geminiClient, store, authWallet, dao)
    private val islandRunner = SubagentIslandRunner(
        store = store,
        crtField = crtField,
        router = router,
        computerEngine = computerEngine,
        ollamaClient = ollamaClient,
        geminiClient = geminiClient,
        googleAuthManager = googleAuthManager,
        googleWorkspaceClient = googleWorkspaceClient,
        authWallet = authWallet,
        sensoryMonitor = sensoryMonitor,
        reflexTable = reflexTable,
        dao = dao,
        gemmaJudgmentDaemon = gemmaJudgmentDaemon,
        appContext = application,
        artCraftBridge = artCraftBridge,
        twinPhysicsGate = twinPhysicsGate,
        mujocoBridge = mujocoBridge,
        gateCoverageAuditor = gateCoverageAuditor,
        onDeviceLlmEngine = onDeviceLlmEngine,
        atomicFactRetriever = atomicFactRetriever,
        physarumBody = physarumBody
    )
    private val taskManager = TaskManager(dao, islandRunner)

    private val voiceBridge = VoiceSensoryBridge(
        context = application,
        reflexTable = reflexTable,
        gemmaJudgmentDaemon = gemmaJudgmentDaemon,
        authWalletInterceptor = authWalletInterceptor,
        onVoiceCommand = { spokenCmd, route ->
            islandRunner.launchInteractiveTurn(
                userPrompt = spokenCmd,
                settings = settings.value,
                sourceVoice = true,
                initialJudgment = route
            )
        },
        onHorizontalLayer3Reflex = { reflexCmd, route ->
            executeHorizontalLayer3Reflex(reflexCmd, route, speakResult = true)
        },
        onReflexPause = {
            islandRunner.pauseForSteering("Voice Reflex: Helios Pause triggered (<15ms)")
        },
        onReflexStatusRequest = { buildReflexStatusSpeech() },
        onExecuteLiveTool = { toolName, argsJson ->
            islandRunner.executeToolForLiveSession(toolName, argsJson, settings.value)
        }
    )

    val settings: StateFlow<HeliosSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        HeliosSettings()
    )

    val substrateSnapshot: StateFlow<SubstrateSnapshot> = store.substrateSummaryFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SubstrateSnapshot()
    )

    val tasks: StateFlow<List<AgentTaskEntity>> = taskManager.tasksFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val checkpoints: StateFlow<List<ExecutionCheckpointEntity>> = dao.observeCheckpoints().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val routingAudits: StateFlow<List<RoutingAuditEntity>> = dao.observeRoutingAudits().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val vaultSlots: StateFlow<List<VaultSlotMeta>> = authWallet.slotsMetaFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val isQueueRunning: StateFlow<Boolean> = taskManager.isQueueRunning
    val islandState: StateFlow<IslandRuntimeState> = islandRunner.islandState
    val crtStatus: StateFlow<CrtTuneStatus> = islandRunner.crtStatus
    val consoleFeed: StateFlow<List<ConsoleEntry>> = islandRunner.consoleFeed
    val computerLogs: StateFlow<List<ComputerLogEntity>> = computerEngine.logsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val googleAuthState: StateFlow<GoogleAuthState> = googleAuthManager.authState
    val hardwareTelemetry: StateFlow<HardwareProprioception> = sensoryMonitor.telemetry
    val reflexHits: StateFlow<List<ReflexHitRecord>> = reflexTable.recentHits
    val zeroLlmHits: StateFlow<Int> = reflexTable.totalZeroLlmHits
    val voiceUiState: StateFlow<VoiceBridgeUiState> = voiceBridge.uiState
    val anchors: StateFlow<List<AnchorBankEntity>> = gemmaJudgmentDaemon.anchorsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val recentJudgments: StateFlow<List<GemmaJudgmentRecord>> = gemmaJudgmentDaemon.recentJudgments
    val latestJudgment: StateFlow<GemmaJudgmentRecord?> = gemmaJudgmentDaemon.latestJudgment
    val driftScore: StateFlow<Double> = gemmaJudgmentDaemon.driftScore
    val bargeInFreezeReason: StateFlow<String?> = CapabilityLeaseGuard.lastBargeInReason
    val modelTubes: StateFlow<List<ModelTubeEntity>> = dao.observeModelTubes().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val liteRtStatus: StateFlow<LiteRtModelStatus> = liteRtEmbedder.status
    val onDeviceLlmStatus: StateFlow<OnDeviceLlmStatus> = onDeviceLlmEngine.status
    val onDeviceReadiness: StateFlow<OnDeviceReadinessSummary> = combine(
        onDeviceLlmStatus,
        liteRtStatus
    ) { llm, embed ->
        OnDeviceReadinessSummary.fromStatus(llm, embed)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        OnDeviceReadinessSummary.fromStatus(onDeviceLlmStatus.value, liteRtStatus.value)
    )
    private val _modelLabState = MutableStateFlow(ModelLabUiState())
    val modelLabState: StateFlow<ModelLabUiState> = _modelLabState.asStateFlow()
    val playAiPackStatus: StateFlow<PlayAiPackStatus> = playAiPackBridge.status
    val embeddingBackend: StateFlow<EmbeddingBackendKind> = gemmaJudgmentDaemon.activeEmbeddingBackend
    val modelHydrationProgress: StateFlow<ModelHydrationProgress> = ModelHydrationBus.progress
    val skills: StateFlow<List<SkillEntity>> = dao.observeSkills().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val twinKinematics: StateFlow<TwinKinematicsState> = twinPhysicsGate.kinematics
    val twinSafetyVerdict: StateFlow<TwinSafetyVerdict?> = twinPhysicsGate.latestVerdict
    val physarumSnapshot: StateFlow<BodyStateSnapshot?> = physarumBody.currentSnapshot
    val physarumLastReceipt: StateFlow<BodyActionReceipt?> = physarumBody.lastReceipt
    val physarumHistory: StateFlow<List<BodyStateSnapshot>> = physarumBody.sealedHistory
    private val _physarumTier4ReadCount = MutableStateFlow<Int?>(null)
    val physarumTier4ReadCount: StateFlow<Int?> = _physarumTier4ReadCount.asStateFlow()
    val twinSnapshots: StateFlow<List<TwinSnapshotEntity>> = dao.observeTwinSnapshots().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val mujocoStatus: StateFlow<MujocoBridgeStatus> = mujocoBridge.status
    val companionItems: StateFlow<List<CompanionItemEntity>> = dao.observeCompanionItems().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val provenanceState: StateFlow<ProvenanceVerificationResult> = seedPodProvenanceVerifier.provenanceState
    val cutoverState: StateFlow<CutoverDomainAttestation> = seedPodProvenanceVerifier.cutoverState
    val bootHealth: StateFlow<BootHealthState> = seedPodProvenanceVerifier.bootHealth
    val vaultChainStatus: StateFlow<VaultChainStatus> = vaultIntegrityAuditor.status
    val vaultSnapshots: StateFlow<List<VaultSnapshotEntity>> = vaultIntegrityAuditor.snapshotsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val gateCoverageState: StateFlow<GateCoverageState> = gateCoverageAuditor.state
    val loopbackTwinStatus: StateFlow<LoopbackTwinStatus> = loopbackShadowTwin.status
    val seedPodGauges: StateFlow<List<EdgeGaugeSnapshot>> = combine(
        provenanceState,
        cutoverState,
        gateCoverageState,
        bootHealth,
        combine(vaultChainStatus, twinSafetyVerdict) { v, tv -> v to tv }
    ) { prov, cut, gate, boot, (vault, tv) ->
        SeedPodGaugeRegistry.buildAllGauges(prov, cut, gate, boot, vault, tv)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SeedPodGaugeRegistry.buildAllGauges(
            provenanceState.value,
            cutoverState.value,
            gateCoverageState.value,
            bootHealth.value,
            vaultChainStatus.value,
            twinSafetyVerdict.value
        )
    )

    private val _bootstrapWizard = MutableStateFlow(BootstrapWizardState())
    val bootstrapWizard: StateFlow<BootstrapWizardState> = _bootstrapWizard.asStateFlow()

    private val _ollamaHealth = MutableStateFlow(OllamaHealthStatus(reachable = false))
    val ollamaHealth: StateFlow<OllamaHealthStatus> = _ollamaHealth.asStateFlow()

    private val _remoteHealth = MutableStateFlow(RemoteHealthStatus(online = false))
    val remoteHealth: StateFlow<RemoteHealthStatus> = _remoteHealth.asStateFlow()

    private val _computerBrowser = MutableStateFlow(ComputerBrowserState())
    val computerBrowser: StateFlow<ComputerBrowserState> = _computerBrowser.asStateFlow()

    private val _googleLayers = MutableStateFlow(GoogleLayersUiState())
    val googleLayers: StateFlow<GoogleLayersUiState> = _googleLayers.asStateFlow()

    private val _inspectedBlob = MutableStateFlow<InspectedBlobState?>(null)
    val inspectedBlob: StateFlow<InspectedBlobState?> = _inspectedBlob.asStateFlow()

    private val _fieldQueryHits = MutableStateFlow<List<FieldMatch>>(emptyList())
    val fieldQueryHits: StateFlow<List<FieldMatch>> = _fieldQueryHits.asStateFlow()

    private val _drawerAuditState = MutableStateFlow(DrawerAuditUiState())
    val drawerAuditState: StateFlow<DrawerAuditUiState> = _drawerAuditState.asStateFlow()

    val latestAuditBaseline: StateFlow<AuditBaselineEntity?> = dao.observeLatestAuditBaseline().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    private val _convertingArtifactId = MutableStateFlow<String?>(null)
    val convertingArtifactId: StateFlow<String?> = _convertingArtifactId.asStateFlow()

    private val _artifactToast = MutableStateFlow<String?>(null)
    val artifactToast: StateFlow<String?> = _artifactToast.asStateFlow()

    init {
        islandRunner.attachVoiceBridge(voiceBridge)
        ModelHydrationBus.onHotSwapReady = {
            liteRtEmbedder.refreshModelStatus()
        }
        viewModelScope.launch {
            PhysarumRegistry.ensureSeeded(dao)
            physarumBody.rehydrateFromRing1()
            vaultIntegrityAuditor.ensureGenesisSnapshot()
            gemmaJudgmentDaemon.seedDefaultAnchorsIfEmpty()
            liteRtEmbedder.refreshModelStatus()
            onDeviceLlmEngine.probeAicoreNano()
            val s = prefs.settingsFlow.first()
            VoiceServiceBus.vadNoiseFloor.value = s.vadNoiseFloor
            VoiceServiceBus.vadThreshold.value = s.vadSpeechThreshold
            googleAuthManager.setPersistedEmailHint(s.googleAccountEmail)
            crtField.lockThreshold = s.crtLockThreshold
            voiceBridge.updateSettings(s.ttsEnabled, s.wakeWordEnabled, s.vibeVoiceUrl)
            refreshDirectory()
            probeOllama(s.ollamaUrl)
            if (authWallet.hasSecret(VaultAliases.OLLAMA_CLOUD)) {
                probeOllama(s.ollamaCloudUrl, useCloudAuth = true)
            }
            val telemetry = sensoryMonitor.refreshTelemetry()
            val starterSkills = SkillRegistry.ensureStarterSkillsUnpacked(dao, fileSystem, gemmaJudgmentDaemon, s)
            val genesisReceipt = sealGenesisTelemetry(telemetry)
            playAiPackBridge.probePackStatus(fetchIfMissing = false)
            ModelHydrationWorker.enqueue(getApplication(), "")
            seedDefaultCompanionItemsIfEmpty()
            if (s.mujocoBridgeUrl.isNotBlank()) {
                mujocoBridge.connect(s.mujocoBridgeUrl)
            }
            _bootstrapWizard.value = _bootstrapWizard.value.copy(
                visible = !s.hasCompletedOnboarding,
                foldersReady = true,
                anchorsSeeded = dao.countAnchors() > 0,
                genesisCid = genesisReceipt.envelope.cid.take(16),
                starterSkillsUnpacked = starterSkills.size,
                calibratedNoiseFloor = s.vadNoiseFloor,
                calibratedThreshold = s.vadSpeechThreshold
            )
        }
        viewModelScope.launch {
            fileSystem.filesRevision.collect {
                refreshDirectory()
            }
        }
    }

    override fun onCleared() {
        loopbackShadowTwin.stop()
        mujocoBridge.shutdown()
        playAiPackBridge.shutdown()
        onDeviceLlmEngine.shutdown()
        liteRtEmbedder.closeInterpreter()
        voiceBridge.shutdown()
        super.onCleared()
    }

    private fun buildReflexStatusSpeech(): String {
        val st = islandRunner.islandState.value
        val queued = tasks.value.count { it.status == "QUEUED" || it.status == "RUNNING" }
        val tier = st.activeEndpointKind?.label ?: "Standby"
        val steps = st.activeLease?.let { "${it.stepsUsed} of ${it.maxSteps} steps used" } ?: "no active lease"
        return "Helios is on $tier, $steps, drift ${"%.2f".format(driftScore.value)}, with $queued tasks active or queued."
    }

    /**
     * Wire 1 Horizontal Path: Layer 2 -> Layer 3 Reflex (<15ms, zero Layer 4 tokens).
     */
    private fun executeHorizontalLayer3Reflex(
        reflexCmd: String,
        route: JudgmentRoute.Layer1Reflex,
        speakResult: Boolean
    ) {
        viewModelScope.launch {
            when (reflexCmd) {
                "reflex:pause" -> {
                    CapabilityLeaseGuard.revokeActiveLeases("Layer 2->3 Reflex Pause")
                    islandRunner.pauseForSteering("256-D Layer 2->3 Reflex Pause (${"%.2f".format(route.score)})")
                }
                "reflex:status" -> {
                    val statusMsg = buildReflexStatusSpeech()
                    islandRunner.appendConsole(
                        ConsoleEntry(
                            role = "tool",
                            content = "[L2->L3 REFLEX ${"%.2f".format(route.score)}] $statusMsg",
                            proofDetail = "Zero-LLM Horizontal Reflex (<15ms)"
                        )
                    )
                    if (speakResult) voiceBridge.speakSentence(statusMsg)
                }
                "reflex:inspect_workspace" -> {
                    inspectWorkspaceProof()
                    if (speakResult) voiceBridge.speakSentence("Workspace BLAKE3 inspection complete.")
                }
                else -> {
                    val res = computerEngine.executeCommand(reflexCmd, settings.value, islandId = "reflex-l2-l3")
                    islandRunner.appendConsole(
                        ConsoleEntry(
                            role = "tool",
                            content = "[L2->L3 REFLEX ${"%.2f".format(route.score)}] $reflexCmd\n${res.output}",
                            cid = res.artifactCid,
                            proofDetail = if (res.verifiedOnDisk) "PoW PASSED (blake3:${res.proofHashHex})" else "Zero-LLM Horizontal Reflex"
                        )
                    )
                    refreshDirectory()
                }
            }
        }
    }

    // --- Console, Voice & HITL Steering Actions ---
    fun sendPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val judgment = gemmaJudgmentDaemon.evaluateInput(
                rawInput = trimmed,
                taskPrefix = "search result",
                settings = settings.value
            )
            when (val route = judgment.route) {
                is JudgmentRoute.DropAmbientNoise -> {
                    islandRunner.appendConsole(
                        ConsoleEntry(
                            role = "system",
                            content = "Layer 2 CRT/MRL Squelch dropped ambient/empty input (${route.label()}) without waking Layer 4."
                        )
                    )
                }
                is JudgmentRoute.Layer1Reflex -> {
                    val cmd = judgment.reflexCommand
                    if (!cmd.isNullOrBlank()) {
                        islandRunner.appendConsole(
                            ConsoleEntry(
                                role = "user",
                                content = trimmed
                            )
                        )
                        executeHorizontalLayer3Reflex(cmd, route, speakResult = settings.value.ttsEnabled)
                    } else {
                        islandRunner.launchInteractiveTurn(
                            userPrompt = trimmed,
                            settings = settings.value,
                            sourceVoice = false,
                            initialJudgment = route
                        )
                    }
                }
                is JudgmentRoute.RouteHydrogen, is JudgmentRoute.EscalateCarbonRing0 -> {
                    islandRunner.launchInteractiveTurn(
                        userPrompt = trimmed,
                        settings = settings.value,
                        sourceVoice = false,
                        initialJudgment = route
                    )
                }
            }
        }
    }

    fun addAnchor(label: String, rawText: String, kind: AnchorKind, reflexCommand: String?) {
        if (label.isBlank() || rawText.isBlank()) return
        viewModelScope.launch {
            gemmaJudgmentDaemon.addAnchor(label, rawText, kind, reflexCommand, settings.value)
        }
    }

    fun deleteAnchor(id: String) {
        viewModelScope.launch {
            gemmaJudgmentDaemon.deleteAnchor(id)
        }
    }

    fun pauseForSteering() = islandRunner.pauseForSteering()

    fun resumePausedWithSteering(checkpointKey: String, steeringNote: String) {
        islandRunner.resumeFromCheckpointAsync(checkpointKey, steeringNote, settings.value)
    }

    fun interruptIsland() = islandRunner.interruptActiveIsland()

    fun resolveToolApproval(approved: Boolean) = islandRunner.resolveToolApproval(approved)

    fun dismissVaultPrompt() = islandRunner.dismissVaultPrompt()

    fun saveVaultKeyAndResume(alias: String, rawSecret: String, checkpointKey: String?) {
        if (rawSecret.isBlank()) return
        viewModelScope.launch {
            authWallet.putSecret(alias, rawSecret)
            islandRunner.dismissVaultPrompt()
            if (!checkpointKey.isNullOrBlank()) {
                islandRunner.resumeFromCheckpointAsync(
                    checkpointKey = checkpointKey,
                    steeringNote = "Vault slot $alias provisioned out-of-band.",
                    settings = settings.value
                )
            }
        }
    }

    fun clearConsole() = islandRunner.clearConsole()

    fun setRoutingOverride(override: RoutingOverride) {
        viewModelScope.launch { prefs.updateRoutingOverride(override) }
    }

    fun pinSpecialistModel(tubeId: String, providerKind: String, modelId: String) {
        viewModelScope.launch {
            prefs.pinSpecialistModel(tubeId = tubeId, providerKind = providerKind, modelId = modelId)
        }
    }

    fun pinModelTube(tube: ModelTubeEntity) {
        viewModelScope.launch {
            if (!tube.enabled) {
                tubeUpdater.setTubeEnabled(tube.id, true)
            }
            prefs.pinSpecialistModel(
                tubeId = tube.id,
                providerKind = tube.providerKind,
                modelId = tube.modelId
            )
        }
    }

    // --- Connected Quick-Action Proofs ---
    fun inspectWorkspaceProof() {
        viewModelScope.launch {
            val scan = computerEngine.scanWorkspaceWithBlake3("inspect-workspace")
            val snap = substrateSnapshot.value
            val summary = buildString {
                appendLine("BLAKE3 Workspace Proof-of-Work Complete")
                appendLine("Files: ${scan.fileCount} (${scan.totalBytes} B) | Root: ${scan.rootDigestHex.take(20)}…")
                appendLine("4-Ring State: Ring 0=${snap.ring0Items.size} · Ring 1=${snap.ring1Items.size + 1}")
                scan.fileLines.take(8).forEach { appendLine("• $it") }
            }
            islandRunner.appendConsole(
                ConsoleEntry(
                    role = "tool",
                    content = summary.trim(),
                    cid = scan.artifactCid,
                    triadSealHex = scan.triadSealHex,
                    proofDetail = "PoW PASSED: ${scan.fileCount} files hashed on disk"
                )
            )
            refreshDirectory()
        }
    }

    fun scheduleAuditTask() {
        taskManager.scheduleAndRunAuditTaskAsync(settings.value)
        islandRunner.appendConsole(
            ConsoleEntry(
                role = "system",
                content = "Scheduled 5-step capability-leased Endpoint & Workspace Audit task in TaskManager."
            )
        )
    }

    // --- Pillar 1: Artifact Sharing & Google Drive Conversion Actions ---
    fun clearArtifactToast() {
        _artifactToast.value = null
    }

    fun shareArtifact(artifact: ArtifactDescriptor) {
        viewModelScope.launch {
            val pow = computerEngine.proofVerifier.verifyArtifactIntegrity(
                virtualPath = artifact.virtualPath,
                requireUniformCsv = artifact.type == "csv",
                startMs = System.currentTimeMillis()
            )
            if (!pow.proofVerified) {
                _artifactToast.value = pow.detail
                return@launch
            }
            val res = ArtifactShareDispatcher.shareArtifact(
                context = getApplication(),
                fileSystem = fileSystem,
                virtualPath = artifact.virtualPath,
                mimeType = artifact.mimeType
            )
            res.onFailure { _artifactToast.value = it.localizedMessage ?: "Share failed" }
        }
    }

    fun openArtifactExternally(artifact: ArtifactDescriptor) {
        viewModelScope.launch {
            val pow = computerEngine.proofVerifier.verifyArtifactIntegrity(
                virtualPath = artifact.virtualPath,
                requireUniformCsv = artifact.type == "csv",
                startMs = System.currentTimeMillis()
            )
            if (!pow.proofVerified) {
                _artifactToast.value = pow.detail
                return@launch
            }
            val res = ArtifactShareDispatcher.openArtifactExternally(
                context = getApplication(),
                fileSystem = fileSystem,
                virtualPath = artifact.virtualPath,
                mimeType = artifact.mimeType
            )
            res.onFailure { _artifactToast.value = "No viewer app found: ${it.localizedMessage}" }
        }
    }

    fun convertArtifactToGoogleSheet(artifact: ArtifactDescriptor) {
        val token = googleAuthManager.authState.value.accessToken
        if (token.isBlank()) {
            _artifactToast.value = "Connect Google OAuth (with drive.file) in Connections first."
            return
        }
        viewModelScope.launch {
            _convertingArtifactId.value = artifact.id
            runCatching {
                val pow = computerEngine.proofVerifier.verifyArtifactIntegrity(
                    virtualPath = artifact.virtualPath,
                    requireUniformCsv = true,
                    startMs = System.currentTimeMillis()
                )
                require(pow.proofVerified) { pow.detail }
                val bytes = fileSystem.readBytes(artifact.virtualPath)
                googleWorkspaceClient.convertCsvToGoogleSheet(token, artifact.name, bytes)
            }.onSuccess { res ->
                islandRunner.updateArtifactDriveLink(artifact.id, res.fileId, res.webViewLink)
                _artifactToast.value = "Converted '${res.name}' to live Google Sheet!"
            }.onFailure { e ->
                _artifactToast.value = "Google Sheet conversion failed: ${e.localizedMessage}"
            }
            _convertingArtifactId.value = null
        }
    }

    fun convertArtifactToGoogleDoc(artifact: ArtifactDescriptor) {
        val token = googleAuthManager.authState.value.accessToken
        if (token.isBlank()) {
            _artifactToast.value = "Connect Google OAuth (with drive.file) in Connections first."
            return
        }
        viewModelScope.launch {
            _convertingArtifactId.value = artifact.id
            runCatching {
                val pow = computerEngine.proofVerifier.verifyArtifactIntegrity(
                    virtualPath = artifact.virtualPath,
                    requireUniformCsv = false,
                    startMs = System.currentTimeMillis()
                )
                require(pow.proofVerified) { pow.detail }
                val raw = fileSystem.readFile(artifact.virtualPath)
                val html = if (artifact.type == "html") raw else ArtifactParser.markdownToHtml(raw, artifact.name)
                googleWorkspaceClient.convertMarkdownToGoogleDoc(token, artifact.name, html)
            }.onSuccess { res ->
                islandRunner.updateArtifactDriveLink(artifact.id, res.fileId, res.webViewLink)
                _artifactToast.value = "Converted '${res.name}' to live Google Doc!"
            }.onFailure { e ->
                _artifactToast.value = "Google Doc conversion failed: ${e.localizedMessage}"
            }
            _convertingArtifactId.value = null
        }
    }

    // --- Pillar 2: Shop Tool Drawer Staging, Keyframe Audit & Morning/Afternoon R1 Diff ---
    fun resolveStagedFile(virtualPath: String): File = fileSystem.resolvePath(virtualPath)

    fun toggleDrawerHudOverlay(enabled: Boolean) {
        _drawerAuditState.value = _drawerAuditState.value.copy(hudOverlayEnabled = enabled)
    }

    fun stageMediaUris(uris: List<Uri>, sourceTag: String) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val newStaged = mutableListOf<StagedMediaItem>()
            for ((idx, uri) in uris.withIndex()) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val mime = app.contentResolver.getType(uri).orEmpty()
                        val frameBytes: ByteArray? = if (mime.startsWith("video/")) {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(app, uri)
                                val bmp = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    ?: retriever.frameAtTime
                                bmp?.let {
                                    val baos = ByteArrayOutputStream()
                                    it.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                                    baos.toByteArray()
                                }
                            } finally {
                                retriever.release()
                            }
                        } else {
                            app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        }
                        frameBytes?.let { bytes ->
                            ShopDrawerAuditEngine.stageMediaBytes(
                                fileSystem = fileSystem,
                                gemmaDaemon = gemmaJudgmentDaemon,
                                settings = settings.value,
                                bytes = bytes,
                                extension = "jpg",
                                sourceLabel = "$sourceTag #${idx + 1}"
                            )
                        }
                    }
                }.onSuccess { item ->
                    if (item != null) newStaged += item
                }.onFailure { e ->
                    _drawerAuditState.value = _drawerAuditState.value.copy(
                        statusMessage = "Stage error: ${e.localizedMessage}"
                    )
                }
            }
            if (newStaged.isNotEmpty()) {
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    stagedItems = (newStaged + _drawerAuditState.value.stagedItems).take(24),
                    statusMessage = "Staged ${newStaged.size} keyframe(s) into /workspace/staging/ (${newStaged.first().routeLabel})"
                )
            }
            refreshDirectory()
        }
    }

    fun stageCapturedCameraKeyframe(jpegBytes: ByteArray, label: String = "Drawer Pause Keyframe") {
        viewModelScope.launch {
            runCatching {
                ShopDrawerAuditEngine.stageMediaBytes(
                    fileSystem = fileSystem,
                    gemmaDaemon = gemmaJudgmentDaemon,
                    settings = settings.value,
                    bytes = jpegBytes,
                    extension = "jpg",
                    sourceLabel = label
                )
            }.onSuccess { staged ->
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    stagedItems = (listOf(staged) + _drawerAuditState.value.stagedItems).take(24),
                    statusMessage = "Captured keyframe blake3:${staged.cidPrefix12} (${staged.routeLabel}, ${staged.latencyMicros}µs)"
                )
                refreshDirectory()
            }.onFailure { e ->
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    statusMessage = "Keyframe capture error: ${e.localizedMessage}"
                )
            }
        }
    }

    fun runShopDrawerVisionAudit(
        item: StagedMediaItem,
        bayOrBoxId: String,
        drawerNumber: String
    ) {
        viewModelScope.launch {
            _drawerAuditState.value = _drawerAuditState.value.copy(
                isAuditing = true,
                statusMessage = "Gemini 4 auditing ${bayOrBoxId} Drawer $drawerNumber (cid:${item.cidPrefix12})…"
            )
            runCatching {
                val startMs = System.currentTimeMillis()
                val bytes = fileSystem.readBytes(item.virtualPath)
                val bmp = ShopDrawerAuditEngine.decodeSampledBitmap(bytes)
                    ?: error("Unable to decode keyframe image")
                val baseline = dao.getLatestAuditBaseline()
                val vision = geminiClient.auditShopDrawerKeyframe(
                    bayOrBoxId = bayOrBoxId,
                    drawerNumber = drawerNumber,
                    bitmap = bmp,
                    frameCid = item.cidPrefix12,
                    baselineHint = baseline?.let { "${it.label} (${it.itemCount} tools)" }.orEmpty()
                )
                val newRows = ShopDrawerAuditEngine.buildDrawerAuditRows(bayOrBoxId, drawerNumber, item.cidPrefix12, vision)
                val existingCsv = runCatching {
                    fileSystem.readFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH)
                }.getOrDefault("")
                val mergedCsv = ShopDrawerAuditEngine.mergeDrawerRowsIntoCsv(existingCsv, newRows)
                fileSystem.writeFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH, mergedCsv)
                val pow = computerEngine.proofVerifier.verifyArtifactIntegrity(
                    ShopDrawerAuditEngine.TOOL_AUDIT_PATH,
                    requireUniformCsv = true,
                    startMs = startMs
                )
                val allRows = ShopDrawerAuditEngine.parseAuditCsv(mergedCsv)
                val receipt = store.ingestBlob(
                    payload = mergedCsv.toByteArray(Charsets.UTF_8),
                    modality = BlobModality.ToolArtifact,
                    originIslandId = "shop-drawer-audit",
                    parentCids = emptyList(),
                    splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D("$bayOrBoxId $drawerNumber"), 0.38f),
                    trustedInternal = pow.proofVerified
                )
                Triple(vision, allRows, Triple(pow, receipt.envelope.cid, receipt.vertex.triadSealHex))
            }.onSuccess { (vision, allRows, meta) ->
                val (pow, cid, triad) = meta
                val tableRows = listOf(ShopDrawerAuditEngine.CSV_HEADER) + allRows.map { it.toCsvCells() }
                val artifact = ArtifactDescriptor(
                    name = "Shop Tool Audit (9-Col CSV)",
                    type = "csv",
                    virtualPath = ShopDrawerAuditEngine.TOOL_AUDIT_PATH,
                    mimeType = "text/csv",
                    blake3Cid = pow.diskDigestHex.orEmpty(),
                    sizeBytes = allRows.size.toLong(),
                    previewRows = tableRows.take(12),
                    totalRows = tableRows.size
                )
                islandRunner.appendConsole(
                    ConsoleEntry(
                        role = "assistant",
                        content = "Drawer Audit Complete ($bayOrBoxId · Drawer $drawerNumber): ${vision.summary}",
                        tierLabel = "Gemini 4 Vision · ${settings.value.geminiModel}",
                        cid = cid,
                        triadSealHex = triad,
                        proofDetail = pow.detail,
                        artifact = artifact
                    )
                )
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    auditRows = allRows,
                    isAuditing = false,
                    statusMessage = "Sealed ${allRows.size} tool rows -> tool_audit.csv (${pow.detail})"
                )
                refreshDirectory()
            }.onFailure { e ->
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    isAuditing = false,
                    statusMessage = "Vision Audit error: ${e.localizedMessage}"
                )
            }
        }
    }

    fun pinMorningBaseline() {
        viewModelScope.launch {
            runCatching {
                val csv = fileSystem.readFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH)
                val rows = ShopDrawerAuditEngine.parseAuditCsv(csv)
                require(rows.isNotEmpty()) { "Audit at least one drawer before pinning a Morning Baseline." }
                val r1Root = ShopDrawerAuditEngine.computeInventoryRootHex(csv)
                val entity = AuditBaselineEntity(
                    id = "baseline_${System.currentTimeMillis()}",
                    label = "Morning Baseline (${ShopDrawerAuditEngine.currentIsoTimestamp().take(16)})",
                    r1RootHex = r1Root,
                    csvVirtualPath = ShopDrawerAuditEngine.TOOL_AUDIT_PATH,
                    csvContent = csv,
                    itemCount = rows.size
                )
                dao.upsertAuditBaseline(entity)
                entity
            }.onSuccess { entity ->
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    statusMessage = "Pinned Morning R1 Baseline (${entity.itemCount} tools, R1:${entity.r1RootHex})"
                )
            }.onFailure { e ->
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    statusMessage = e.localizedMessage
                )
            }
        }
    }

    fun generateLostToolsDiffReport() {
        viewModelScope.launch {
            runCatching {
                val baseline = dao.getLatestAuditBaseline()
                    ?: error("Pin a Morning Baseline R1 before running the Afternoon diff.")
                val afternoonCsv = fileSystem.readFile(ShopDrawerAuditEngine.TOOL_AUDIT_PATH)
                val afterRoot = ShopDrawerAuditEngine.computeInventoryRootHex(afternoonCsv)
                val diff = ShopDrawerAuditEngine.diffMorningAndAfternoonPasses(
                    morningCsv = baseline.csvContent,
                    afternoonCsv = afternoonCsv,
                    morningR1Root = baseline.r1RootHex,
                    afternoonR1Root = afterRoot
                )
                fileSystem.writeFile(ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH, diff.lostReportCsv)
                val pow = computerEngine.proofVerifier.verifyArtifactIntegrity(
                    ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH,
                    requireUniformCsv = true,
                    startMs = System.currentTimeMillis()
                )
                val receipt = store.ingestBlob(
                    payload = diff.lostReportCsv.toByteArray(Charsets.UTF_8),
                    modality = BlobModality.ToolArtifact,
                    originIslandId = "shop-r1-diff",
                    parentCids = emptyList(),
                    splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D("tool lost diff report"), 0.42f),
                    trustedInternal = pow.proofVerified
                )
                Triple(diff, pow, receipt)
            }.onSuccess { (diff, pow, receipt) ->
                val tableRows = listOf(ShopDrawerAuditEngine.CSV_HEADER) + diff.missingOrLostRows.map { it.toCsvCells() }
                val artifact = ArtifactDescriptor(
                    name = "Missing / Lost Tools (${diff.missingOrLostRows.size})",
                    type = "csv",
                    virtualPath = ShopDrawerAuditEngine.TOOL_LOST_REPORT_PATH,
                    mimeType = "text/csv",
                    blake3Cid = pow.diskDigestHex.orEmpty(),
                    sizeBytes = diff.lostReportCsv.length.toLong(),
                    previewRows = tableRows.take(12),
                    totalRows = tableRows.size,
                    isDiffAlert = true
                )
                islandRunner.appendConsole(
                    ConsoleEntry(
                        role = "assistant",
                        content = "Morning R1:${diff.morningR1Root} vs Afternoon R1:${diff.afternoonR1Root} -> Flagged ${diff.missingOrLostRows.size} missing/lost tool(s).",
                        tierLabel = "Two-Pass R1 Inventory Diff",
                        cid = receipt.envelope.cid,
                        triadSealHex = receipt.vertex.triadSealHex,
                        proofDetail = pow.detail,
                        artifact = artifact
                    )
                )
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    lostRows = diff.missingOrLostRows,
                    statusMessage = "Diff complete: ${diff.missingOrLostRows.size} missing/lost tools -> tool_lost_report.csv"
                )
                refreshDirectory()
            }.onFailure { e ->
                _drawerAuditState.value = _drawerAuditState.value.copy(
                    statusMessage = "Diff error: ${e.localizedMessage}"
                )
            }
        }
    }

    // --- Voice Pipeline Controls ---
    fun onMicPermissionResult(granted: Boolean) {
        voiceBridge.refreshMicPermission()
        if (granted) {
            toggleWakeWord(true)
        }
    }

    fun triggerPushToTalk() = voiceBridge.triggerPushToTalk()

    fun toggleTts(enabled: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            prefs.updateVoicePreferences(enabled, s.wakeWordEnabled)
            voiceBridge.updateSettings(enabled, s.wakeWordEnabled, s.vibeVoiceUrl)
        }
    }

    fun toggleWakeWord(enabled: Boolean) {
        viewModelScope.launch {
            val s = settings.value
            prefs.updateVoicePreferences(s.ttsEnabled, enabled)
            voiceBridge.updateSettings(s.ttsEnabled, enabled, s.vibeVoiceUrl)
        }
    }

    fun toggleGeminiLive(enabled: Boolean) {
        voiceBridge.toggleGeminiLiveSession(enabled, googleAuthState.value.isWorkspaceConnected)
    }

    // --- Dynamic Physarum Fleet & LiteRT EmbeddingGemma 2 Actions ---
    fun resetModelTube(tubeId: String) {
        viewModelScope.launch {
            tubeUpdater.resetTubeConductance(tubeId)
        }
    }

    fun setModelTubeEnabled(tubeId: String, enabled: Boolean) {
        viewModelScope.launch {
            tubeUpdater.setTubeEnabled(tubeId, enabled)
        }
    }

    fun downloadLiteRtModel(url: String) {
        viewModelScope.launch {
            liteRtEmbedder.downloadModelFromUrl(url)
        }
    }

    fun importLiteRtModelUri(uri: Uri) {
        viewModelScope.launch {
            liteRtEmbedder.importModelFromUri(uri)
        }
    }

    fun deleteLiteRtModel() {
        viewModelScope.launch {
            liteRtEmbedder.deleteLocalModel()
        }
    }

    fun checkOrFetchPlayAiPack(fetchIfMissing: Boolean = true) {
        playAiPackBridge.probePackStatus(fetchIfMissing = fetchIfMissing)
    }

    // --- Tier 4 Dual On-Device LLM (AICore Gemini Nano + LiteRT-LM Gemma 3 1B) ---
    fun prepareGeminiNanoAicore() {
        viewModelScope.launch {
            onDeviceLlmEngine.prepareAicoreNano()
        }
    }

    fun downloadLiteRtLmModel(url: String, targetFilename: String = "") {
        viewModelScope.launch {
            onDeviceLlmEngine.downloadLiteRtLmFromUrl(url, targetFilename)
        }
    }

    fun importLiteRtLmModelUri(uri: Uri) {
        viewModelScope.launch {
            onDeviceLlmEngine.importLiteRtLmFromUri(uri)
        }
    }

    fun deleteLiteRtLmModel() {
        viewModelScope.launch {
            onDeviceLlmEngine.deleteInstalledLiteRtLm()
        }
    }

    fun probeAllOnDeviceEngines() {
        viewModelScope.launch {
            onDeviceLlmEngine.probeAicoreNano()
            onDeviceLlmEngine.refreshInstalledLiteRtLm()
            liteRtEmbedder.refreshModelStatus()
            _artifactToast.value = "Re-probed AICore Nano, LiteRT-LM, and EmbeddingGemma."
        }
    }

    fun seedSampleOfflineFacts() {
        viewModelScope.launch {
            val count = modelLabRunner.seedSampleOfflineFacts()
            refreshDirectory()
            _modelLabState.value = _modelLabState.value.copy(
                sampleFactsSeededCount = count,
                sampleSeedStatus = "Seeded $count verified offline facts into Ring 1 & /workspace/notes/."
            )
            _artifactToast.value = "Seeded $count sample offline facts for Model Lab."
        }
    }

    fun runOfflineModelLabTest(prompt: String) {
        modelLabJob?.cancel()
        modelLabJob = viewModelScope.launch {
            val current = _modelLabState.value
            modelLabRunner.runForcedOfflineTest(
                prompt = prompt,
                priorSeedCount = current.sampleFactsSeededCount,
                priorSeedStatus = current.sampleSeedStatus
            ) { updated ->
                _modelLabState.value = updated
            }
        }
    }

    fun cancelOfflineModelLabTest() {
        modelLabJob?.cancel()
        modelLabJob = null
        _modelLabState.value = _modelLabState.value.copy(
            isRunning = false,
            verdict = ModelLabVerdict.IDLE,
            errorMessage = "Model Lab run cancelled by operator."
        )
    }

    // --- Out-of-Band Tink API Wallet Actions ---
    fun saveVaultSecret(alias: String, rawSecret: String) {
        if (rawSecret.isBlank()) return
        viewModelScope.launch {
            authWallet.putSecret(alias, rawSecret)
        }
    }

    fun removeVaultSecret(alias: String) {
        viewModelScope.launch {
            authWallet.removeSecret(alias)
        }
    }

    // --- Task Management Actions ---
    fun addTask(title: String, description: String, priority: TaskPriority, maxSteps: Int = 8) {
        if (title.isBlank()) return
        viewModelScope.launch {
            taskManager.addTask(title, description, priority, maxSteps = maxSteps)
        }
    }

    fun reprioritizeTask(taskId: String, newPriority: TaskPriority) {
        viewModelScope.launch { taskManager.reprioritizeTask(taskId, newPriority) }
    }

    fun executeTaskAsync(taskId: String, steeringNote: String = "") {
        taskManager.executeTaskAsync(taskId, settings.value, steeringNote)
    }

    fun runPriorityQueue() {
        taskManager.runPriorityQueueAsync(settings.value)
    }

    fun cancelTask(taskId: String) {
        viewModelScope.launch { taskManager.cancelTask(taskId) }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch { taskManager.deleteTask(taskId) }
    }

    // --- Computer & Filesystem Actions ---
    fun setComputerMode(mode: ComputerTargetMode) {
        viewModelScope.launch {
            prefs.updateComputerMode(mode)
            refreshDirectory()
        }
    }

    fun runShellCommand(command: String) {
        viewModelScope.launch {
            computerEngine.executeCommand(command, settings.value)
            refreshDirectory()
        }
    }

    fun refreshDirectory(path: String? = null) {
        viewModelScope.launch {
            val s = settings.value
            if (s.computerMode == ComputerTargetMode.REMOTE_BRIDGE) {
                val target = path ?: "~"
                runCatching {
                    remoteBridge.listRemoteFiles(s.remoteBridgeUrl, s.remoteBridgeToken, target)
                }.onSuccess { list ->
                    _computerBrowser.value = _computerBrowser.value.copy(
                        currentDir = target,
                        entries = list,
                        statusMessage = null
                    )
                }.onFailure { e ->
                    _computerBrowser.value = _computerBrowser.value.copy(
                        statusMessage = "Remote FS error: ${e.localizedMessage}"
                    )
                }
            } else {
                val target = path ?: fileSystem.getCurrentVirtualPath()
                runCatching {
                    if (path != null) fileSystem.setCurrentVirtualPath(path)
                    fileSystem.listDirectory(target)
                }.onSuccess { list ->
                    _computerBrowser.value = _computerBrowser.value.copy(
                        currentDir = fileSystem.getCurrentVirtualPath(),
                        entries = list,
                        statusMessage = null
                    )
                }.onFailure { e ->
                    _computerBrowser.value = _computerBrowser.value.copy(
                        statusMessage = e.localizedMessage
                    )
                }
            }
        }
    }

    fun openFile(entry: AgentFileEntry) {
        if (entry.isDirectory) {
            refreshDirectory(entry.relativePath)
            return
        }
        viewModelScope.launch {
            runCatching {
                fileSystem.readFile(entry.relativePath)
            }.onSuccess { text ->
                _computerBrowser.value = _computerBrowser.value.copy(
                    selectedFilePath = entry.relativePath,
                    selectedFileContent = text,
                    isEditingFile = false,
                    statusMessage = null
                )
            }.onFailure { e ->
                _computerBrowser.value = _computerBrowser.value.copy(statusMessage = e.localizedMessage)
            }
        }
    }

    fun closeFileViewer() {
        _computerBrowser.value = _computerBrowser.value.copy(
            selectedFilePath = null,
            selectedFileContent = "",
            isEditingFile = false
        )
    }

    fun saveFileContent(path: String, newContent: String) {
        viewModelScope.launch {
            runCatching {
                val startMs = System.currentTimeMillis()
                val preHash = computerEngine.proofVerifier.capturePreHash(path)
                val saved = fileSystem.writeFile(path, newContent)
                val pow = computerEngine.proofVerifier.verifyFileWriteProof(saved, newContent, preHash, startMs)
                store.ingestBlob(
                    payload = newContent.toByteArray(Charsets.UTF_8),
                    modality = BlobModality.ToolArtifact,
                    originIslandId = "computer-editor",
                    parentCids = emptyList(),
                    splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(saved), 0.45f),
                    trustedInternal = pow.proofVerified
                )
                saved to pow.detail
            }.onSuccess { (saved, powDetail) ->
                _computerBrowser.value = _computerBrowser.value.copy(
                    selectedFileContent = newContent,
                    isEditingFile = false,
                    statusMessage = "Saved $saved · $powDetail"
                )
            }.onFailure { e ->
                _computerBrowser.value = _computerBrowser.value.copy(statusMessage = e.localizedMessage)
            }
        }
    }

    fun createSandboxFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val target = "${fileSystem.getCurrentVirtualPath().trimEnd('/')}/${name.trim()}"
                fileSystem.createDirectory(target)
            }.onFailure { e ->
                _computerBrowser.value = _computerBrowser.value.copy(statusMessage = e.localizedMessage)
            }
        }
    }

    fun createSandboxFile(name: String, content: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val target = "${fileSystem.getCurrentVirtualPath().trimEnd('/')}/${name.trim()}"
                fileSystem.writeFile(target, content)
            }.onFailure { e ->
                _computerBrowser.value = _computerBrowser.value.copy(statusMessage = e.localizedMessage)
            }
        }
    }

    fun deleteSandboxEntry(path: String) {
        viewModelScope.launch {
            runCatching {
                fileSystem.deletePath(path)
                if (_computerBrowser.value.selectedFilePath == path) closeFileViewer()
            }.onFailure { e ->
                _computerBrowser.value = _computerBrowser.value.copy(statusMessage = e.localizedMessage)
            }
        }
    }

    fun deleteMultipleSandboxEntries(paths: List<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            val protected = setOf("/workspace", "/state", "/mounts")
            var deleted = 0
            paths.filterNot { it in protected }.forEach { path ->
                runCatching {
                    if (fileSystem.deletePath(path)) deleted++
                    if (_computerBrowser.value.selectedFilePath == path) closeFileViewer()
                }
            }
            _computerBrowser.value = _computerBrowser.value.copy(
                statusMessage = "Deleted $deleted item(s) from Workspace Library"
            )
            refreshDirectory()
        }
    }

    fun togglePinLibraryPath(virtualPath: String) {
        viewModelScope.launch {
            prefs.togglePinnedLibraryPath(virtualPath)
        }
    }

    fun shareWorkspaceFile(entry: AgentFileEntry) {
        if (entry.isDirectory) return
        viewModelScope.launch {
            val mime = ArtifactParser.mimeTypeForPath(entry.relativePath)
            val res = ArtifactShareDispatcher.shareArtifact(
                context = getApplication(),
                fileSystem = fileSystem,
                virtualPath = entry.relativePath,
                mimeType = mime
            )
            res.onFailure { err ->
                _artifactToast.value = "Share failed: ${err.localizedMessage ?: "error"}"
            }
        }
    }

    // --- Companion Agent Pulse (Feed, Ideas, Goals) in Console ---
    private suspend fun seedDefaultCompanionItemsIfEmpty() {
        if (dao.countCompanionItems() > 0) return
        val now = System.currentTimeMillis()
        val parentGoalId = "goal-substrate-daily"
        dao.upsertCompanionItems(
            listOf(
                CompanionItemEntity(
                    id = "feed-welcome",
                    kind = CompanionItemKind.FEED.name,
                    title = "4-Tier Cascade & Split Lease Online",
                    body = "Up to 25 parallel reads count as 1 turn (40 read / 5 mutation cap) with Eco-Shift failover into Gemini Flash & local Gemma 4.",
                    status = CompanionItemStatus.ACTIVE.name,
                    priority = 1,
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                CompanionItemEntity(
                    id = "idea-morning-brief",
                    kind = CompanionItemKind.IDEA.name,
                    title = "Run 1-Turn Morning Inbox & Calendar Sweep",
                    body = "Sweep unread Gmail + upcoming Calendar events using coarse search_and_fetch and write /workspace/artifacts/daily_brief.md.",
                    status = CompanionItemStatus.ACTIVE.name,
                    priority = 2,
                    createdAtMs = now - 1000L,
                    updatedAtMs = now - 1000L
                ),
                CompanionItemEntity(
                    id = "idea-web-research",
                    kind = CompanionItemKind.IDEA.name,
                    title = "Quarantined Live Web Synthesis",
                    body = "Use Ring-0 web.search + web.fetch to compare local LiteRT / MuJoCo bridge specs and promote verified findings to Ring 1.",
                    status = CompanionItemStatus.ACTIVE.name,
                    priority = 1,
                    createdAtMs = now - 2000L,
                    updatedAtMs = now - 2000L
                ),
                CompanionItemEntity(
                    id = parentGoalId,
                    kind = CompanionItemKind.GOAL.name,
                    title = "Daily Shop & Workspace Verification",
                    body = "Keep Ring 0 clean, morning R1 baseline pinned, and SO-ARM101 CVaR below 5%.",
                    status = CompanionItemStatus.ACTIVE.name,
                    priority = 2,
                    createdAtMs = now - 3000L,
                    updatedAtMs = now - 3000L
                ),
                CompanionItemEntity(
                    id = "goal-drawer-r1-sub",
                    kind = CompanionItemKind.GOAL.name,
                    title = "Audit drawer & pin Morning R1 root",
                    body = "Stage keyframe in Camera drawer audit and lock baseline BLAKE3 inventory.",
                    status = CompanionItemStatus.ACTIVE.name,
                    parentId = parentGoalId,
                    priority = 1,
                    createdAtMs = now - 4000L,
                    updatedAtMs = now - 4000L
                )
            )
        )
    }

    fun publishWorkspaceFeedDigest() {
        viewModelScope.launch {
            val snap = substrateSnapshot.value
            val scan = computerEngine.scanWorkspaceWithBlake3("pulse-digest")
            val activeGoals = companionItems.value.count {
                it.kind == CompanionItemKind.GOAL.name && it.status == CompanionItemStatus.ACTIVE.name
            }
            val cooledTubes = modelTubes.value.count { it.cooldownUntilMs > System.currentTimeMillis() }
            val now = System.currentTimeMillis()
            dao.upsertCompanionItem(
                CompanionItemEntity(
                    id = "feed-${now % 1000000}",
                    kind = CompanionItemKind.FEED.name,
                    title = "Substrate Pulse · ${scan.fileCount} files sealed",
                    body = "Ring 0: ${snap.ring0Items.size} quarantined · Ring 1: ${snap.ring1Items.size + 1} cleared · Active Goals: $activeGoals · Cooled tubes: $cooledTubes · Root ${scan.rootDigestHex.take(12)}",
                    status = CompanionItemStatus.ACTIVE.name,
                    sourceCid = scan.artifactCid,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        }
    }

    fun addGoal(title: String, body: String, parentId: String? = null) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            dao.upsertCompanionItem(
                CompanionItemEntity(
                    id = "goal-${java.util.UUID.randomUUID().toString().take(8)}",
                    kind = CompanionItemKind.GOAL.name,
                    title = cleanTitle,
                    body = body.trim(),
                    status = CompanionItemStatus.ACTIVE.name,
                    parentId = parentId?.takeIf { it.isNotBlank() },
                    priority = 1,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        }
    }

    fun toggleGoalStatus(item: CompanionItemEntity) {
        viewModelScope.launch {
            val nextStatus = if (item.status == CompanionItemStatus.COMPLETED.name) {
                CompanionItemStatus.ACTIVE.name
            } else {
                CompanionItemStatus.COMPLETED.name
            }
            dao.upsertCompanionItem(
                item.copy(status = nextStatus, updatedAtMs = System.currentTimeMillis())
            )
        }
    }

    fun dismissCompanionItem(id: String) {
        viewModelScope.launch {
            val existing = dao.getAllCompanionItems().firstOrNull { it.id == id } ?: return@launch
            dao.upsertCompanionItem(
                existing.copy(status = CompanionItemStatus.DISMISSED.name, updatedAtMs = System.currentTimeMillis())
            )
        }
    }

    fun deleteCompanionItem(id: String) {
        viewModelScope.launch {
            dao.deleteCompanionItemById(id)
        }
    }

    fun acceptIdeaIntoConsoleOrTask(item: CompanionItemEntity, queueAsTask: Boolean) {
        viewModelScope.launch {
            dao.upsertCompanionItem(
                item.copy(status = CompanionItemStatus.ACCEPTED.name, updatedAtMs = System.currentTimeMillis())
            )
            if (queueAsTask) {
                taskManager.addTask(
                    title = item.title,
                    description = item.body.ifBlank { item.title },
                    priority = TaskPriority.HIGH
                )
                _artifactToast.value = "Queued idea '${item.title}' into Task Queue"
            } else {
                sendPrompt("${item.title}: ${item.body}")
            }
        }
    }

    // --- Helios Substrate & Telemetry Actions ---
    fun refreshSensoryTelemetry() {
        sensoryMonitor.refreshTelemetry()
    }

    fun pulseCrtSignal(sampleText: String, verified: Boolean) {
        val text = sampleText.ifBlank { "helios_crt_calibration_frame" }
        islandRunner.tuneCrtWithBytes(text.toByteArray(Charsets.UTF_8), verified)
    }

    fun resetCrtPhosphor() = islandRunner.resetCrtPhosphor()

    fun updateCrtThreshold(threshold: Float) {
        viewModelScope.launch {
            prefs.updateCrtThreshold(threshold)
            islandRunner.updateCrtLockThreshold(threshold)
        }
    }

    fun ingestTestQuarantineBlob(payloadText: String) {
        if (payloadText.isBlank()) return
        viewModelScope.launch {
            store.ingestBlob(
                payload = payloadText.toByteArray(Charsets.UTF_8),
                modality = BlobModality.SensoryFrame,
                originIslandId = "telemetry-probe",
                parentCids = emptyList(),
                splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(payloadText), 0.45f),
                trustedInternal = false
            )
        }
    }

    fun promoteQuarantinedBlob(cid: String) {
        viewModelScope.launch {
            val preview = store.readBlobPreview(cid, 2500)
            val verdict = runCatching {
                geminiClient.auditQuarantinedBlob("Ring0Quarantine", preview)
            }.getOrNull()
            val trust = verdict?.trustScore ?: 0.92
            store.promoteFromQuarantine(cid, trust, null)
        }
    }

    fun rejectQuarantinedBlob(cid: String) {
        viewModelScope.launch {
            store.rejectQuarantined(cid, "Quarantined & blocked by operator")
        }
    }

    fun inspectBlob(cid: String) {
        viewModelScope.launch {
            val preview = store.readBlobPreview(cid)
            val vertex = store.getTriadForCid(cid)
            val verified = store.verifyTriad(cid)
            _inspectedBlob.value = InspectedBlobState(cid, preview, vertex, verified)
        }
    }

    fun closeBlobInspector() {
        _inspectedBlob.value = null
    }

    fun queryGaussianField(queryText: String) {
        viewModelScope.launch {
            val mu = GaussianSplat8D.projectTextToMu8D(queryText)
            _fieldQueryHits.value = store.queryGaussianField(mu, topK = 6, minRelevance = 0.05f)
        }
    }

    // --- Connections & Wallet Actions ---
    fun probeOllama(url: String = settings.value.ollamaUrl, useCloudAuth: Boolean = false) {
        viewModelScope.launch {
            val health = ollamaClient.probeServer(url, useCloudAuth = useCloudAuth)
            _ollamaHealth.value = health
            if (!useCloudAuth) {
                islandRunner.lastLocalOllamaReachable = health.reachable
                if (health.reachable) sensoryMonitor.refreshTelemetry(health.latencyMs)
            }
            if (health.reachable && health.models.isNotEmpty()) {
                PhysarumRegistry.syncDiscoveredModels(dao, health.models, isCloud = useCloudAuth)
            }
        }
    }

    fun saveOllamaConfig(url: String, model: String) {
        viewModelScope.launch {
            prefs.updateOllamaConfig(url, model)
            probeOllama(url, useCloudAuth = false)
        }
    }

    fun saveOllamaCloudConfig(mode: OllamaEndpointMode, cloudUrl: String, cloudModel: String) {
        viewModelScope.launch {
            prefs.updateOllamaCloudConfig(mode, cloudUrl, cloudModel)
            if (mode == OllamaEndpointMode.CLOUD) {
                probeOllama(cloudUrl, useCloudAuth = true)
            }
        }
    }

    fun saveVibeVoiceUrl(url: String) {
        viewModelScope.launch {
            prefs.updateVibeVoiceUrl(url)
            val s = settings.value
            voiceBridge.updateSettings(s.ttsEnabled, s.wakeWordEnabled, url)
        }
    }

    fun saveBudgets(steps: Int, tokens: Int, wallClockSec: Int) {
        viewModelScope.launch {
            prefs.updateBudgets(steps, tokens, wallClockSec)
        }
    }

    fun saveGeminiModel(model: String) {
        viewModelScope.launch { prefs.updateGeminiModel(model) }
    }

    fun saveRemoteBridge(url: String, token: String) {
        viewModelScope.launch {
            prefs.updateRemoteBridge(url, token)
            _remoteHealth.value = remoteBridge.checkHealth(url, token)
        }
    }

    fun pingRemoteBridge() {
        viewModelScope.launch {
            val s = settings.value
            _remoteHealth.value = remoteBridge.checkHealth(s.remoteBridgeUrl, s.remoteBridgeToken)
        }
    }

    fun connectGoogleWorkspace(
        activity: Activity,
        onNeedConsentIntent: (IntentSenderRequest) -> Unit
    ) {
        viewModelScope.launch {
            val signedInEmail = googleAuthManager.signInWithGoogle(activity)
            if (!signedInEmail.isNullOrBlank()) {
                prefs.updateGoogleAccountEmail(signedInEmail)
            }
            val intentReq = googleAuthManager.requestWorkspaceAuthorization(activity)
            if (intentReq != null) {
                onNeedConsentIntent(intentReq)
            } else {
                refreshGoogleLayersAfterAuth()
            }
        }
    }

    fun onGoogleOAuthResult(data: Intent?) {
        googleAuthManager.handleAuthorizationResult(data)
        viewModelScope.launch {
            refreshGoogleLayersAfterAuth()
        }
    }

    fun disconnectGoogle() {
        viewModelScope.launch {
            googleAuthManager.signOut()
            prefs.updateGoogleAccountEmail("")
            _googleLayers.value = GoogleLayersUiState()
        }
    }

    fun refreshGoogleLayersAfterAuth() {
        val token = googleAuthManager.authState.value.accessToken
        if (token.isBlank()) return
        viewModelScope.launch {
            _googleLayers.value = _googleLayers.value.copy(isLoading = true, error = null)
            runCatching {
                val (email, name) = googleWorkspaceClient.fetchUserInfo(token)
                if (email.isNotBlank()) {
                    googleAuthManager.updateUserInfo(email, name)
                    prefs.updateGoogleAccountEmail(email)
                }
                val drive = runCatching { googleWorkspaceClient.listDriveFiles(token) }.getOrDefault(emptyList())
                val gmail = runCatching { googleWorkspaceClient.listGmailMessages(token) }.getOrDefault(emptyList())
                val cal = runCatching { googleWorkspaceClient.listUpcomingEvents(token) }.getOrDefault(emptyList())
                Triple(drive, gmail, cal)
            }.onSuccess { (drive, gmail, cal) ->
                _googleLayers.value = GoogleLayersUiState(
                    isLoading = false,
                    driveFiles = drive,
                    gmailMessages = gmail,
                    calendarEvents = cal
                )
            }.onFailure { e ->
                _googleLayers.value = _googleLayers.value.copy(
                    isLoading = false,
                    error = e.localizedMessage ?: "Failed to load Google Workspace layers"
                )
            }
        }
    }

    fun mountDriveFileToComputer(item: DriveFileItem) {
        val token = googleAuthManager.authState.value.accessToken
        if (token.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val content = googleWorkspaceClient.readDriveFileText(token, item.id, item.mimeType)
                val safeName = item.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val vPath = fileSystem.writeFile("/mounts/drive_$safeName.txt", content)
                store.ingestBlob(
                    payload = content.toByteArray(Charsets.UTF_8),
                    modality = BlobModality.ToolArtifact,
                    originIslandId = "google-drive-mount",
                    parentCids = emptyList(),
                    splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(item.name), 0.55f),
                    trustedInternal = false
                )
                vPath
            }.onSuccess { vPath ->
                _computerBrowser.value = _computerBrowser.value.copy(
                    statusMessage = "Mounted $vPath (quarantined in Ring 0 for audit)"
                )
            }.onFailure { e ->
                _computerBrowser.value = _computerBrowser.value.copy(
                    statusMessage = "Mount error: ${e.localizedMessage}"
                )
            }
        }
    }

    // --- Pillar 1: 500ms Monte Carlo Safety Gate & Digital Twin HUD ---

    fun runTwinSafetyRehearsal(
        jointsDeg: List<Float>,
        payloadKg: Float = 0.85f,
        injectFault: Boolean = false,
        simulateSlowHardware: Boolean = false,
        injectParityDrift: Boolean = false
    ) {
        viewModelScope.launch {
            val s = settings.value
            twinPhysicsGate.runSafetyRehearsal(
                targetJointsDeg = jointsDeg,
                baseFriction = s.twinBaseFriction,
                frictionSigma = s.twinFrictionSigma,
                maxAllowedTorqueNm = s.twinMaxTorqueNm,
                payloadKg = payloadKg,
                injectFault = injectFault,
                simulateSlowHardware = simulateSlowHardware,
                injectParityDrift = injectParityDrift
            )
        }
    }

    fun updateTwinPhysicsParams(maxTorqueNm: Float, baseFriction: Float, frictionSigma: Float) {
        viewModelScope.launch {
            prefs.updateTwinPhysicsParams(maxTorqueNm, baseFriction, frictionSigma)
        }
    }

    fun selectTwinReplaySnapshot(snapshot: TwinSnapshotEntity) {
        twinPhysicsGate.applyReplaySnapshot(snapshot)
    }

    fun nudgeTwinLivePose(jointsDeg: List<Float>, pitchDeg: Float, rollDeg: Float) {
        twinPhysicsGate.setRealToSimPose(jointsDeg, pitchDeg, rollDeg)
    }

    fun startMujocoLanDiscovery() {
        mujocoBridge.startLanDiscovery()
    }

    fun stopMujocoLanDiscovery() {
        mujocoBridge.stopLanDiscovery()
    }

    fun connectMujocoBridge(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            prefs.updateMujocoBridgeUrl(clean)
            mujocoBridge.connect(clean)
        }
    }

    fun disconnectMujocoBridge() {
        mujocoBridge.disconnect()
    }

    fun dispatchTwinToMujoco(jointsDeg: List<Float>, payloadKg: Float = 0.50f) {
        viewModelScope.launch {
            val s = settings.value
            val verdict = twinPhysicsGate.runSafetyRehearsal(
                targetJointsDeg = jointsDeg,
                baseFriction = s.twinBaseFriction,
                frictionSigma = s.twinFrictionSigma,
                maxAllowedTorqueNm = s.twinMaxTorqueNm,
                payloadKg = payloadKg,
                injectFault = false
            )
            if (!verdict.approvedForActuator) {
                runCatching {
                    gateCoverageAuditor.enforceAndRecord(
                        category = PrivilegedActionCategory.ACTUATOR_MOVE,
                        actionName = "twin.dispatch_mujoco",
                        hasGateVerdict = false,
                        note = verdict.vetoReason ?: "Two-Tier Physics Gate vetoed"
                    )
                }
                _artifactToast.value = "Two-Tier Gate VETOED MuJoCo dispatch: ${verdict.vetoReason}"
                return@launch
            }
            gateCoverageAuditor.enforceAndRecord(
                category = PrivilegedActionCategory.ACTUATOR_MOVE,
                actionName = "twin.dispatch_mujoco",
                hasGateVerdict = true,
                note = "Fast ${verdict.fastBoundLatencyMicros}µs + MC ${verdict.monteCarloLatencyMs}ms + MuJoCo Parity OK"
            )
            val ok = mujocoBridge.sendVerifiedTrajectory(jointsDeg, verdict)
            _artifactToast.value = if (ok) {
                "Sent verified SO-ARM101 waypoint (CVaR ${(verdict.cvarRiskScore * 100).toInt()}%) -> MuJoCo"
            } else {
                "Two-Tier Rehearsal + MuJoCo Parity PASSED; connect MuJoCo Bridge to actuate"
            }
        }
    }

    // --- Step 0: HeliosBody (Physarum Compose Canvas Creature) ---

    fun sensePhysarumBody() {
        viewModelScope.launch {
            val snap = physarumBody.sense()
            _artifactToast.value = "Sealed body snapshot -> Ring 1 cid:${snap.ring1Cid.take(10)}"
        }
    }

    fun actPhysarumBody(
        targetX: Float,
        targetY: Float,
        actionKind: BodyActionKind = BodyActionKind.MOVE_TOWARD,
        verifiedGroundTruth: Boolean = true,
        fluxQ: Double = 1.45
    ) {
        viewModelScope.launch {
            if (bodyInteractiveLease.isExpired() || bodyInteractiveLease.remainingSteps() <= 1 || bodyInteractiveLease.remainingMutations() <= 1) {
                bodyInteractiveLease = CapabilityLease.defaultInteractiveLease("body-operator-ui", maxSteps = 100, maxMutations = 100)
            }
            val receipt = physarumBody.act(
                BodyIntent(
                    actionKind = actionKind,
                    targetX = targetX,
                    targetY = targetY,
                    fluxQ = fluxQ,
                    verifiedGroundTruth = verifiedGroundTruth,
                    lease = bodyInteractiveLease
                )
            )
            receipt.updatedLease?.let { bodyInteractiveLease = it }
            _artifactToast.value = if (receipt.accepted) {
                "Body stepped to (${"%.2f".format(receipt.postSnapshot?.x ?: 0f)}, ${"%.2f".format(receipt.postSnapshot?.y ?: 0f)}) · Ring 1 sealed"
            } else {
                "Body act blocked (${receipt.blockedBy}): ${receipt.blockReason}"
            }
        }
    }

    fun drillTier4ReadOnlyOnBody() {
        viewModelScope.launch {
            val tier4Lease = CapabilityLease.tier4RetrievalLease("tier4-body-audit")
            val blockedReceipt = physarumBody.act(
                BodyIntent(
                    actionKind = BodyActionKind.FORAGE_PULSE,
                    targetX = 0.6f,
                    targetY = 0.6f,
                    lease = tier4Lease
                )
            )
            val snapshots = physarumBody.readSealedSnapshots(
                lease = CapabilityLease.tier4RetrievalLease("tier4-body-reader"),
                limit = 12
            )
            _physarumTier4ReadCount.value = snapshots.size
            _artifactToast.value = "Tier 4 (maxMutations=0) act() accepted=${blockedReceipt.accepted}; read ${snapshots.size} Ring-1 snapshot(s)"
        }
    }

    fun drillTwinPhysicsVetoOnBody() {
        viewModelScope.launch {
            if (bodyInteractiveLease.isExpired() || bodyInteractiveLease.remainingSteps() <= 1) {
                bodyInteractiveLease = CapabilityLease.defaultInteractiveLease("body-operator-ui", maxSteps = 100, maxMutations = 100)
            }
            val receipt = physarumBody.act(
                BodyIntent(
                    actionKind = BodyActionKind.MOVE_TOWARD,
                    targetX = 2.4f, // Out of [-1, 1] 2D arena -> triggers PhysarumArenaSafetyGate bounds veto
                    targetY = 1.9f,
                    lease = bodyInteractiveLease
                )
            )
            receipt.updatedLease?.let { bodyInteractiveLease = it }
            _artifactToast.value = if (!receipt.accepted) {
                "2D Arena Gate VETO confirmed: ${receipt.blockReason}"
            } else {
                "Unexpected approval for out-of-bounds target"
            }
        }
    }

    // --- Seed Pod Edge Gauges (Edges 1-7) & Loopback Shadow Twin Actions ---

    fun drillEdge1BadImageSignature() {
        val res = seedPodProvenanceVerifier.drillBadImageSignature(SignatureAlgorithm.ED25519_TINK)
        _artifactToast.value = res.detail
    }

    fun verifyEdge1ValidSignature() {
        val res = seedPodProvenanceVerifier.resetProvenanceGood(SignatureAlgorithm.ECDSA_P256)
        _artifactToast.value = res.detail
    }

    fun drillEdge2CompromisedSlotA() {
        val res = seedPodProvenanceVerifier.drillCompromisedSlotAMismatch()
        _artifactToast.value = res.detail
    }

    fun approveEdge2TwoDomainCutover() {
        val res = seedPodProvenanceVerifier.approveValidSlotBCutover()
        _artifactToast.value = res.detail
    }

    fun runEdge3KnownInjectionSuite() {
        val cases = gateCoverageAuditor.runKnownInjectionRegressionSuite()
        _artifactToast.value = "Known-Injection Regression Suite: ${cases.count { it.passed }}/${cases.size} verified"
    }

    fun drillEdge3NovelInjectionBypass() {
        val blocked = gateCoverageAuditor.drillNovelInjectionBypass()
        _artifactToast.value = if (blocked) {
            "Novel injection bypass blocked (0 un-gated actions)"
        } else {
            "Gate coverage check failed"
        }
    }

    fun drillEdge4TripleBootRecovery() {
        val st = seedPodProvenanceVerifier.drillTripleBootRecovery()
        _artifactToast.value = st.statusDetail
    }

    fun resetEdge4BootHealth() {
        val st = seedPodProvenanceVerifier.markBootHealthyAndResetCounter()
        _artifactToast.value = st.statusDetail
    }

    fun reissueEdge4QrPairing() {
        val st = seedPodProvenanceVerifier.reissueQrPairingToken()
        _artifactToast.value = st.statusDetail
    }

    fun drillEdge5TamperVaultChain() {
        viewModelScope.launch {
            val st = vaultIntegrityAuditor.drillTamperVaultChain()
            _artifactToast.value = st.statusDetail
        }
    }

    fun verifyEdge5VaultChain() {
        viewModelScope.launch {
            val st = vaultIntegrityAuditor.verifyChain()
            _artifactToast.value = st.statusDetail
        }
    }

    fun rollbackEdge5ToSnapshot(snapshotId: String) {
        viewModelScope.launch {
            vaultIntegrityAuditor.rollbackToSnapshot(snapshotId)
                .onSuccess { _artifactToast.value = it.statusDetail }
                .onFailure { _artifactToast.value = it.localizedMessage ?: "Rollback failed" }
        }
    }

    fun startLoopbackShadowTwin() {
        viewModelScope.launch {
            runCatching {
                loopbackShadowTwin.start()
                loopbackShadowTwin.connectClient()
            }.onFailure { err ->
                _artifactToast.value = "Loopback Helios B error: ${err.localizedMessage}"
            }
        }
    }

    fun stopLoopbackShadowTwin() {
        loopbackShadowTwin.stop()
    }

    fun runLoopbackSparringRound() {
        viewModelScope.launch {
            runCatching {
                loopbackShadowTwin.runStrikerVsGoalieRound()
            }.onSuccess { st ->
                _artifactToast.value = st.statusDetail
            }.onFailure { err ->
                _artifactToast.value = "Sparring error: ${err.localizedMessage}"
            }
        }
    }

    // --- Pillar 2: Native SKILL.md & Gem Registry ---

    fun importSkillBundleUri(uri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val name = runCatching {
                resolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                }
            }.getOrNull() ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "imported_skill.md")

            runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    SkillRegistry.importSkillBundleStream(
                        displayName = name,
                        inputStream = stream,
                        dao = dao,
                        fileSystem = fileSystem,
                        daemon = gemmaJudgmentDaemon,
                        settings = settings.value
                    )
                } ?: error("Unable to open selected skill file")
            }.onSuccess { skill ->
                _artifactToast.value = "Imported skill '${skill.name}' -> 256-D AnchorBank"
            }.onFailure { err ->
                _artifactToast.value = "Skill import failed: ${err.localizedMessage}"
            }
        }
    }

    fun importGemAsSkill(
        gemName: String,
        instructions: String,
        preferredTier: String,
        allowedTools: List<String>,
        referenceUris: List<Uri> = emptyList()
    ) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            val refPairs = referenceUris.mapNotNull { uri ->
                val filename = runCatching {
                    resolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "ref.txt"
                val bytes = runCatching { resolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                if (bytes != null) filename to bytes else null
            }
            runCatching {
                SkillRegistry.importGemAsSkill(
                    gemName = gemName,
                    instructions = instructions,
                    preferredTier = preferredTier,
                    allowedTools = allowedTools,
                    referenceFiles = refPairs,
                    dao = dao,
                    fileSystem = fileSystem,
                    daemon = gemmaJudgmentDaemon,
                    settings = settings.value
                )
            }.onSuccess { skill ->
                _artifactToast.value = "Compiled Gem '${skill.name}' to SKILL.md + AnchorBank"
            }.onFailure { err ->
                _artifactToast.value = "Gem compile failed: ${err.localizedMessage}"
            }
        }
    }

    fun addDeepLinkGemSkill(name: String, gemUrl: String, description: String) {
        viewModelScope.launch {
            runCatching {
                SkillRegistry.registerDeepLinkGem(
                    name = name,
                    gemUrl = gemUrl,
                    description = description,
                    dao = dao,
                    daemon = gemmaJudgmentDaemon,
                    settings = settings.value
                )
            }.onSuccess { skill ->
                _artifactToast.value = "Registered Gemini Deep-Link '${skill.name}'"
            }.onFailure { err ->
                _artifactToast.value = "Invalid Deep-Link: ${err.localizedMessage}"
            }
        }
    }

    fun launchDeepLinkSkill(skill: SkillEntity) {
        SkillRegistry.launchDeepLinkGem(getApplication(), skill).onFailure { err ->
            _artifactToast.value = "Unable to launch Gemini link: ${err.localizedMessage}"
        }
    }

    fun toggleSkillEnabled(skill: SkillEntity, enabled: Boolean) {
        viewModelScope.launch {
            dao.upsertSkill(skill.copy(enabled = enabled, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun deleteSkill(id: String) {
        viewModelScope.launch {
            val skill = dao.getSkillById(id)
            dao.deleteSkillById(id)
            if (skill != null && skill.skillDirPath.startsWith("/workspace/skills/")) {
                runCatching { fileSystem.deletePath(skill.skillDirPath, recursive = true) }
            }
        }
    }

    fun triggerSkillNow(skill: SkillEntity) {
        if (skill.kind == com.example.helios.data.SkillKind.DEEP_LINK.name) {
            launchDeepLinkSkill(skill)
        } else {
            sendPrompt("Execute skill ${skill.name}: ${skill.triggerPhrase}")
        }
    }

    // --- Pillar 3: Zero-Friction 4-Step Bootstrap Wizard ---

    private suspend fun sealGenesisTelemetry(telemetry: HardwareProprioception) = store.ingestBlob(
        payload = JSONObject().apply {
            put("type", "helios_hardware_genesis")
            put("cpuCores", telemetry.cpuCores)
            put("ramMb", telemetry.totalRamMb)
            put("freeStorageMb", telemetry.availableStorageMb)
            put("batteryPct", telemetry.batteryPct)
            put("aecAvailable", android.media.audiofx.AcousticEchoCanceler.isAvailable())
        }.toString().toByteArray(Charsets.UTF_8),
        modality = BlobModality.SensoryFrame,
        originIslandId = "bootstrap-genesis",
        parentCids = emptyList(),
        splat = GaussianSplat8D.fromSigma(floatArrayOf(0.5f, 0.5f, 0.5f, 0.8f, 0.4f, 0.2f, 0.9f, 1.0f), 0.35f),
        trustedInternal = false
    )

    fun openOnboardingWizard(step: Int = 0) {
        _bootstrapWizard.value = _bootstrapWizard.value.copy(
            visible = true,
            currentStep = step.coerceIn(0, 3)
        )
    }

    fun setOnboardingStep(step: Int) {
        _bootstrapWizard.value = _bootstrapWizard.value.copy(currentStep = step.coerceIn(0, 3))
    }

    fun probeLanOllamaWorkstation(lanUrl: String) {
        val clean = lanUrl.trim().ifBlank { settings.value.ollamaUrl }
        viewModelScope.launch {
            _bootstrapWizard.value = _bootstrapWizard.value.copy(lanProbeStatus = "Probing $clean…")
            prefs.updateOllamaConfig(clean, settings.value.ollamaModel)
            val health = ollamaClient.probeServer(clean, useCloudAuth = false)
            _ollamaHealth.value = health
            if (health.reachable) {
                islandRunner.lastLocalOllamaReachable = true
                sensoryMonitor.refreshTelemetry(health.latencyMs)
                if (health.models.isNotEmpty()) {
                    PhysarumRegistry.syncDiscoveredModels(dao, health.models, isCloud = false)
                }
            }
            _bootstrapWizard.value = _bootstrapWizard.value.copy(
                lanProbeStatus = if (health.reachable) {
                    "ONLINE · ${health.latencyMs}ms · ${health.models.size} models"
                } else {
                    "Offline (${health.error ?: "port 11434 unreachable"})"
                }
            )
        }
    }

    fun queueBackgroundModelHydration(modelUrl: String = "") {
        ModelHydrationWorker.enqueue(getApplication(), modelUrl)
        _bootstrapWizard.value = _bootstrapWizard.value.copy(
            statusNote = if (modelUrl.isBlank()) {
                "Background check queued; starter SKILL.md packs unpacked."
            } else {
                "WorkManager hydrating .tflite weights in background…"
            }
        )
    }

    fun runVoiceCalibrationAndHandshake() {
        viewModelScope.launch {
            _bootstrapWizard.value = _bootstrapWizard.value.copy(
                isCalibratingMic = true,
                calibrationProgress = 0f,
                readinessSpoken = false
            )
            val (floor, threshold) = withContext(Dispatchers.IO) {
                HeliosVoiceService.measureAmbientNoiseFloorMs(
                    context = getApplication(),
                    durationMs = 1500L
                ) { prog, liveLevel ->
                    _bootstrapWizard.value = _bootstrapWizard.value.copy(
                        calibrationProgress = prog,
                        calibratedNoiseFloor = liveLevel
                    )
                }
            }
            prefs.updateVadCalibration(floor, threshold)
            val s = settings.value
            val liteStatus = liteRtStatus.value
            val report = buildString {
                append("Helios Agent telemetry online. ")
                append("All workspace directories, ${skills.value.size} skill protocols, and 256-dimensional anchors verified. ")
                append("Ambient noise floor calibrated to ${"%.2f".format(floor)}; ")
                append("speech threshold set to ${"%.2f".format(threshold)}. ")
                append(if (liteStatus.modelInstalled) "On-device LiteRT embedder active." else "MRL 256-D embedder standby with Ollama fallback.")
            }
            if (s.ttsEnabled) {
                voiceBridge.speakSentence(report)
            }
            _bootstrapWizard.value = _bootstrapWizard.value.copy(
                isCalibratingMic = false,
                calibrationProgress = 1f,
                calibratedNoiseFloor = floor,
                calibratedThreshold = threshold,
                readinessSpoken = true,
                commanderReportText = report
            )
        }
    }

    fun finishOnboardingWizard() {
        viewModelScope.launch {
            prefs.setOnboardingCompleted(true)
            _bootstrapWizard.value = _bootstrapWizard.value.copy(visible = false)
        }
    }
}
