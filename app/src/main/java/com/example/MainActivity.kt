package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.helios.ai.configureAppCheck
import com.example.ui.HeliosViewModel
import com.example.ui.components.ConnectionsSheet
import com.example.ui.components.HeliosBootstrapWizardDialog
import com.example.ui.components.JitVaultKeyDialog
import com.example.ui.components.ShopDrawerAuditSheet
import com.example.ui.components.SkillsSheet
import com.example.ui.screens.ComputerScreen
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.HeliosTelemetryScreen
import com.example.ui.theme.BackgroundCanvas
import com.example.ui.theme.HeliosTheme
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard

class MainActivity : ComponentActivity() {
    private val latestIntentState = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        latestIntentState.value = intent

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                BackgroundCanvas.toArgb(),
                BackgroundCanvas.toArgb()
            ),
            navigationBarStyle = SystemBarStyle.light(
                SurfaceCard.toArgb(),
                SurfaceCard.toArgb()
            )
        )
        setContent {
            HeliosTheme {
                HeliosApp(
                    incomingIntent = latestIntentState.value,
                    onConsumeIntent = { latestIntentState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestIntentState.value = intent
    }
}

private data class NavDestination(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeliosApp(
    incomingIntent: Intent? = null,
    onConsumeIntent: () -> Unit = {},
    viewModel: HeliosViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val substrate by viewModel.substrateSnapshot.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val checkpoints by viewModel.checkpoints.collectAsStateWithLifecycle()
    val routingAudits by viewModel.routingAudits.collectAsStateWithLifecycle()
    val vaultSlots by viewModel.vaultSlots.collectAsStateWithLifecycle()
    val isQueueRunning by viewModel.isQueueRunning.collectAsStateWithLifecycle()
    val islandState by viewModel.islandState.collectAsStateWithLifecycle()
    val crtStatus by viewModel.crtStatus.collectAsStateWithLifecycle()
    val consoleFeed by viewModel.consoleFeed.collectAsStateWithLifecycle()
    val computerBrowser by viewModel.computerBrowser.collectAsStateWithLifecycle()
    val computerLogs by viewModel.computerLogs.collectAsStateWithLifecycle()
    val ollamaHealth by viewModel.ollamaHealth.collectAsStateWithLifecycle()
    val remoteHealth by viewModel.remoteHealth.collectAsStateWithLifecycle()
    val googleAuthState by viewModel.googleAuthState.collectAsStateWithLifecycle()
    val googleLayers by viewModel.googleLayers.collectAsStateWithLifecycle()
    val hardwareTelemetry by viewModel.hardwareTelemetry.collectAsStateWithLifecycle()
    val reflexHits by viewModel.reflexHits.collectAsStateWithLifecycle()
    val zeroLlmHits by viewModel.zeroLlmHits.collectAsStateWithLifecycle()
    val voiceUiState by viewModel.voiceUiState.collectAsStateWithLifecycle()
    val anchors by viewModel.anchors.collectAsStateWithLifecycle()
    val recentJudgments by viewModel.recentJudgments.collectAsStateWithLifecycle()
    val latestJudgment by viewModel.latestJudgment.collectAsStateWithLifecycle()
    val driftScore by viewModel.driftScore.collectAsStateWithLifecycle()
    val bargeInFreezeReason by viewModel.bargeInFreezeReason.collectAsStateWithLifecycle()
    val inspectedBlob by viewModel.inspectedBlob.collectAsStateWithLifecycle()
    val fieldHits by viewModel.fieldQueryHits.collectAsStateWithLifecycle()
    val drawerAuditState by viewModel.drawerAuditState.collectAsStateWithLifecycle()
    val latestAuditBaseline by viewModel.latestAuditBaseline.collectAsStateWithLifecycle()
    val convertingArtifactId by viewModel.convertingArtifactId.collectAsStateWithLifecycle()
    val artifactToast by viewModel.artifactToast.collectAsStateWithLifecycle()
    val modelTubes by viewModel.modelTubes.collectAsStateWithLifecycle()
    val liteRtStatus by viewModel.liteRtStatus.collectAsStateWithLifecycle()
    val onDeviceLlmStatus by viewModel.onDeviceLlmStatus.collectAsStateWithLifecycle()
    val onDeviceReadiness by viewModel.onDeviceReadiness.collectAsStateWithLifecycle()
    val modelLabState by viewModel.modelLabState.collectAsStateWithLifecycle()
    val playAiPackStatus by viewModel.playAiPackStatus.collectAsStateWithLifecycle()
    val embeddingBackend by viewModel.embeddingBackend.collectAsStateWithLifecycle()
    val skills by viewModel.skills.collectAsStateWithLifecycle()
    val twinKinematics by viewModel.twinKinematics.collectAsStateWithLifecycle()
    val twinSafetyVerdict by viewModel.twinSafetyVerdict.collectAsStateWithLifecycle()
    val twinSnapshots by viewModel.twinSnapshots.collectAsStateWithLifecycle()
    val companionItems by viewModel.companionItems.collectAsStateWithLifecycle()
    val mujocoStatus by viewModel.mujocoStatus.collectAsStateWithLifecycle()
    val bootstrapWizard by viewModel.bootstrapWizard.collectAsStateWithLifecycle()
    val modelHydrationProgress by viewModel.modelHydrationProgress.collectAsStateWithLifecycle()
    val seedPodGauges by viewModel.seedPodGauges.collectAsStateWithLifecycle()
    val provenanceState by viewModel.provenanceState.collectAsStateWithLifecycle()
    val cutoverState by viewModel.cutoverState.collectAsStateWithLifecycle()
    val bootHealth by viewModel.bootHealth.collectAsStateWithLifecycle()
    val vaultChainStatus by viewModel.vaultChainStatus.collectAsStateWithLifecycle()
    val vaultSnapshots by viewModel.vaultSnapshots.collectAsStateWithLifecycle()
    val gateCoverageState by viewModel.gateCoverageState.collectAsStateWithLifecycle()
    val loopbackTwinStatus by viewModel.loopbackTwinStatus.collectAsStateWithLifecycle()
    val physarumSnapshot by viewModel.physarumSnapshot.collectAsStateWithLifecycle()
    val physarumLastReceipt by viewModel.physarumLastReceipt.collectAsStateWithLifecycle()
    val physarumHistory by viewModel.physarumHistory.collectAsStateWithLifecycle()
    val physarumTier4ReadCount by viewModel.physarumTier4ReadCount.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showConnections by remember { mutableStateOf(false) }
    var showDrawerAudit by remember { mutableStateOf(false) }
    var showSkillsSheet by remember { mutableStateOf(false) }
    var pendingVoiceAction by remember { mutableStateOf<String?>(null) }
    var pendingGemRefCallback by remember { mutableStateOf<((List<Uri>) -> Unit)?>(null) }
    var micGrantedState by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val action = intent.action
        if (action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE) {
            val uris = when (action) {
                Intent.ACTION_SEND -> listOfNotNull(
                    IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                )
                Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                ).orEmpty()
                else -> emptyList()
            }
            if (uris.isNotEmpty()) {
                viewModel.stageMediaUris(uris, "Android Share")
                selectedTab = 0
                showDrawerAudit = true
            }
            onConsumeIntent()
        }
    }

    BackHandler(enabled = selectedTab != 0 && !showConnections && !showDrawerAudit) {
        selectedTab = 0
    }

    val oauthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onGoogleOAuthResult(result.data)
    }

    val liteRtFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLiteRtModelUri(uri)
        }
    }

    val liteRtLmFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importLiteRtLmModelUri(uri)
        }
    }

    val skillBundlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSkillBundleUri(uri)
        }
    }

    val gemRefPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingGemRefCallback?.invoke(uris)
        }
        pendingGemRefCallback = null
    }

    val voicePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        micGrantedState = micGranted
        viewModel.onMicPermissionResult(micGranted)
        if (micGranted) {
            when (pendingVoiceAction) {
                "PTT" -> viewModel.triggerPushToTalk()
                "LIVE" -> viewModel.toggleGeminiLive(true)
                "WAKE" -> viewModel.toggleWakeWord(true)
            }
        }
        pendingVoiceAction = null
    }

    fun ensureMicPermissionThen(action: String, includeNotifications: Boolean = false, onGranted: () -> Unit) {
        val micGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notifNeeded = includeNotifications &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

        if (micGranted && !notifNeeded) {
            onGranted()
        } else {
            pendingVoiceAction = action
            val perms = buildList {
                if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
                if (notifNeeded && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            voicePermissionsLauncher.launch(perms)
        }
    }

    val destinations = remember {
        listOf(
            NavDestination("Console", Icons.Rounded.AutoAwesome, "nav_console"),
            NavDestination("Computer", Icons.Rounded.Computer, "nav_computer"),
            NavDestination("Helios", Icons.Rounded.TrackChanges, "nav_helios")
        )
    }

    Surface(color = BackgroundCanvas, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 600.dp

            Scaffold(
                containerColor = BackgroundCanvas,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = BackgroundCanvas
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("HELIOS", style = MaterialTheme.typography.titleLarge, color = PrimaryTeal)
                                val topSubtitle = if (islandState.activeSpecialistRole.isNotBlank()) {
                                    "${islandState.activeSpecialistRole} · ${islandState.activeCostLabel}"
                                } else {
                                    "Embodied Agent"
                                }
                                Text(
                                    text = topSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryAzure
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showDrawerAudit = true },
                                modifier = Modifier.testTag("drawer_audit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Open Shop Drawer Audit",
                                    tint = SecondaryAzure
                                )
                            }
                            IconButton(
                                onClick = { showConnections = true },
                                modifier = Modifier.testTag("open_connections_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = "Connections, Tink Wallet & Endpoints",
                                    tint = PrimaryTeal
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(containerColor = SurfaceCard) {
                            destinations.forEachIndexed { index, dest ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isExpanded) {
                        NavigationRail(
                            containerColor = SurfaceCard,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(Modifier.width(4.dp))
                            destinations.forEachIndexed { index, dest ->
                                NavigationRailItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val contentModifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 920.dp)

                        when (selectedTab) {
                            0 -> ConsoleScreen(
                                settings = settings,
                                ollamaHealth = ollamaHealth,
                                googleAuthState = googleAuthState,
                                crtStatus = crtStatus,
                                islandState = islandState,
                                voiceState = voiceUiState,
                                consoleFeed = consoleFeed,
                                tasks = tasks,
                                isQueueRunning = isQueueRunning,
                                latestJudgment = latestJudgment,
                                driftScore = driftScore,
                                bargeInFreezeReason = bargeInFreezeReason,
                                stagedMediaCount = drawerAuditState.stagedItems.size,
                                convertingArtifactId = convertingArtifactId,
                                artifactToast = artifactToast,
                                embeddingBackendLabel = embeddingBackend.label,
                                skillsCount = skills.count { it.enabled },
                                modelTubes = modelTubes,
                                companionItems = companionItems,
                                onOpenSkillsSheet = { showSkillsSheet = true },
                                onClearArtifactToast = viewModel::clearArtifactToast,
                                onOpenDrawerAudit = { showDrawerAudit = true },
                                onShareArtifact = viewModel::shareArtifact,
                                onOpenArtifactExternal = viewModel::openArtifactExternally,
                                onConvertArtifactToSheet = viewModel::convertArtifactToGoogleSheet,
                                onConvertArtifactToDoc = viewModel::convertArtifactToGoogleDoc,
                                onOpenDriveLink = { url ->
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                onSendPrompt = viewModel::sendPrompt,
                                onPauseForSteering = viewModel::pauseForSteering,
                                onResumeWithSteering = viewModel::resumePausedWithSteering,
                                onInterruptIsland = viewModel::interruptIsland,
                                onResolveApproval = viewModel::resolveToolApproval,
                                onSetRoutingOverride = viewModel::setRoutingOverride,
                                onPinModel = viewModel::pinSpecialistModel,
                                onInspectWorkspace = viewModel::inspectWorkspaceProof,
                                onScheduleAuditTask = viewModel::scheduleAuditTask,
                                onTriggerPushToTalk = {
                                    ensureMicPermissionThen("PTT") {
                                        viewModel.triggerPushToTalk()
                                    }
                                },
                                onToggleWakeWord = { enabled ->
                                    if (enabled) {
                                        ensureMicPermissionThen("WAKE", includeNotifications = true) {
                                            viewModel.toggleWakeWord(true)
                                        }
                                    } else {
                                        viewModel.toggleWakeWord(false)
                                    }
                                },
                                onToggleTts = viewModel::toggleTts,
                                onToggleGeminiLive = { enabled ->
                                    if (enabled) {
                                        ensureMicPermissionThen("LIVE") {
                                            viewModel.toggleGeminiLive(true)
                                        }
                                    } else {
                                        viewModel.toggleGeminiLive(false)
                                    }
                                },
                                onAddTask = { title, desc, prio -> viewModel.addTask(title, desc, prio) },
                                onReprioritizeTask = viewModel::reprioritizeTask,
                                onExecuteTask = viewModel::executeTaskAsync,
                                onRunPriorityQueue = viewModel::runPriorityQueue,
                                onCancelTask = viewModel::cancelTask,
                                onDeleteTask = viewModel::deleteTask,
                                onOpenConnections = { showConnections = true },
                                onDeviceReadiness = onDeviceReadiness,
                                onOpenModelLab = { selectedTab = 2 },
                                onPublishFeedDigest = viewModel::publishWorkspaceFeedDigest,
                                onAddGoal = viewModel::addGoal,
                                onToggleGoal = viewModel::toggleGoalStatus,
                                onDismissCompanionItem = viewModel::dismissCompanionItem,
                                onDeleteCompanionItem = viewModel::deleteCompanionItem,
                                onAcceptIdea = viewModel::acceptIdeaIntoConsoleOrTask,
                                modifier = contentModifier
                            )
                            1 -> ComputerScreen(
                                settings = settings,
                                remoteHealth = remoteHealth,
                                browserState = computerBrowser,
                                computerLogs = computerLogs,
                                googleAuthState = googleAuthState,
                                googleLayers = googleLayers,
                                twinKinematics = twinKinematics,
                                twinSafetyVerdict = twinSafetyVerdict,
                                twinSnapshots = twinSnapshots,
                                mujocoStatus = mujocoStatus,
                                loopbackStatus = loopbackTwinStatus,
                                physarumSnapshot = physarumSnapshot,
                                physarumLastReceipt = physarumLastReceipt,
                                physarumHistory = physarumHistory,
                                physarumTier4ReadCount = physarumTier4ReadCount,
                                onSetComputerMode = viewModel::setComputerMode,
                                onRunCommand = viewModel::runShellCommand,
                                onRefreshDir = viewModel::refreshDirectory,
                                onOpenEntry = viewModel::openFile,
                                onCloseFileViewer = viewModel::closeFileViewer,
                                onSaveFileContent = viewModel::saveFileContent,
                                onCreateFolder = viewModel::createSandboxFolder,
                                onCreateFile = viewModel::createSandboxFile,
                                onDeleteEntry = viewModel::deleteSandboxEntry,
                                onDeleteMultiple = viewModel::deleteMultipleSandboxEntries,
                                onTogglePinPath = viewModel::togglePinLibraryPath,
                                onShareFile = viewModel::shareWorkspaceFile,
                                onRefreshGoogleLayers = viewModel::refreshGoogleLayersAfterAuth,
                                onMountDriveFile = viewModel::mountDriveFileToComputer,
                                onOpenConnections = { showConnections = true },
                                onRunTwinSafetyRehearsal = { joints, payload, fault ->
                                    viewModel.runTwinSafetyRehearsal(joints, payload, fault)
                                },
                                onRunTwinTwoTierDrill = { joints, payload, slowHw, drift ->
                                    viewModel.runTwinSafetyRehearsal(
                                        jointsDeg = joints,
                                        payloadKg = payload,
                                        injectFault = false,
                                        simulateSlowHardware = slowHw,
                                        injectParityDrift = drift
                                    )
                                },
                                onSelectTwinReplaySnapshot = viewModel::selectTwinReplaySnapshot,
                                onNudgeTwinLivePose = viewModel::nudgeTwinLivePose,
                                onUpdateTwinPhysicsParams = viewModel::updateTwinPhysicsParams,
                                onStartMujocoDiscovery = viewModel::startMujocoLanDiscovery,
                                onConnectMujocoBridge = viewModel::connectMujocoBridge,
                                onDisconnectMujocoBridge = viewModel::disconnectMujocoBridge,
                                onDispatchTwinToMujoco = viewModel::dispatchTwinToMujoco,
                                onStartLoopbackTwin = viewModel::startLoopbackShadowTwin,
                                onStopLoopbackTwin = viewModel::stopLoopbackShadowTwin,
                                onRunLoopbackSparring = viewModel::runLoopbackSparringRound,
                                onSensePhysarumBody = viewModel::sensePhysarumBody,
                                onActPhysarumBody = viewModel::actPhysarumBody,
                                onTestTier4BodyBlock = viewModel::drillTier4ReadOnlyOnBody,
                                onTestPhysicsVetoOnBody = viewModel::drillTwinPhysicsVetoOnBody,
                                modifier = contentModifier
                            )
                            else -> HeliosTelemetryScreen(
                                snapshot = substrate,
                                crtStatus = crtStatus,
                                crtThreshold = settings.crtLockThreshold,
                                telemetry = hardwareTelemetry,
                                reflexHits = reflexHits,
                                zeroLlmHits = zeroLlmHits,
                                routingAudits = routingAudits,
                                checkpoints = checkpoints,
                                inspectedBlob = inspectedBlob,
                                fieldHits = fieldHits,
                                anchors = anchors,
                                recentJudgments = recentJudgments,
                                driftScore = driftScore,
                                bargeInFreezeReason = bargeInFreezeReason,
                                seedPodGauges = seedPodGauges,
                                provenanceState = provenanceState,
                                cutoverState = cutoverState,
                                bootHealth = bootHealth,
                                vaultChainStatus = vaultChainStatus,
                                vaultSnapshots = vaultSnapshots,
                                gateCoverageState = gateCoverageState,
                                onRefreshTelemetry = viewModel::refreshSensoryTelemetry,
                                onResumeCheckpoint = { key ->
                                    viewModel.resumePausedWithSteering(key, "")
                                    selectedTab = 0
                                },
                                onPulseCrt = viewModel::pulseCrtSignal,
                                onResetCrt = viewModel::resetCrtPhosphor,
                                onUpdateCrtThreshold = viewModel::updateCrtThreshold,
                                onInjectQuarantine = viewModel::ingestTestQuarantineBlob,
                                onPromoteBlob = viewModel::promoteQuarantinedBlob,
                                onRejectBlob = viewModel::rejectQuarantinedBlob,
                                onInspectBlob = viewModel::inspectBlob,
                                onCloseInspector = viewModel::closeBlobInspector,
                                onQueryGaussianField = viewModel::queryGaussianField,
                                onAddAnchor = viewModel::addAnchor,
                                onDeleteAnchor = viewModel::deleteAnchor,
                                onDrillEdge1BadSig = viewModel::drillEdge1BadImageSignature,
                                onVerifyEdge1GoodSig = viewModel::verifyEdge1ValidSignature,
                                onDrillEdge2CompromisedSlotA = viewModel::drillEdge2CompromisedSlotA,
                                onApproveEdge2Cutover = viewModel::approveEdge2TwoDomainCutover,
                                onRunEdge3RegressionSuite = viewModel::runEdge3KnownInjectionSuite,
                                onDrillEdge3NovelBypass = viewModel::drillEdge3NovelInjectionBypass,
                                onDrillEdge4BootFail = viewModel::drillEdge4TripleBootRecovery,
                                onResetEdge4Boot = viewModel::resetEdge4BootHealth,
                                onReissueEdge4Qr = viewModel::reissueEdge4QrPairing,
                                onDrillEdge5Tamper = viewModel::drillEdge5TamperVaultChain,
                                onVerifyEdge5Chain = viewModel::verifyEdge5VaultChain,
                                onRollbackEdge5Snapshot = viewModel::rollbackEdge5ToSnapshot,
                                onDeviceReadiness = onDeviceReadiness,
                                onDeviceLlmStatus = onDeviceLlmStatus,
                                liteRtStatus = liteRtStatus,
                                modelLabState = modelLabState,
                                onReprobeAllModels = viewModel::probeAllOnDeviceEngines,
                                onPrepareGeminiNano = viewModel::prepareGeminiNanoAicore,
                                onDownloadLiteRtLmModel = viewModel::downloadLiteRtLmModel,
                                onPickLiteRtLmFile = {
                                    liteRtLmFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                },
                                onPickEmbeddingFile = {
                                    liteRtFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                },
                                onOpenConnections = { showConnections = true },
                                onSeedSampleFacts = viewModel::seedSampleOfflineFacts,
                                onRunOfflineLabTest = viewModel::runOfflineModelLabTest,
                                onStopOfflineLabTest = viewModel::cancelOfflineModelLabTest,
                                modifier = contentModifier
                            )
                        }
                    }
                }
            }
        }
    }

    islandState.pendingVaultPrompt?.let { vaultPrompt ->
        JitVaultKeyDialog(
            prompt = vaultPrompt,
            onSaveAndResume = { rawSecret ->
                viewModel.saveVaultKeyAndResume(
                    alias = vaultPrompt.vaultAlias,
                    rawSecret = rawSecret,
                    checkpointKey = vaultPrompt.checkpointKey
                )
            },
            onDismiss = viewModel::dismissVaultPrompt
        )
    }

    if (showConnections) {
        ConnectionsSheet(
            settings = settings,
            ollamaHealth = ollamaHealth,
            remoteHealth = remoteHealth,
            googleAuthState = googleAuthState,
            vaultSlots = vaultSlots,
            modelTubes = modelTubes,
            liteRtStatus = liteRtStatus,
            onDeviceLlmStatus = onDeviceLlmStatus,
            playAiPackStatus = playAiPackStatus,
            mujocoStatus = mujocoStatus,
            onDismiss = { showConnections = false },
            onSaveOllama = viewModel::saveOllamaConfig,
            onSaveOllamaCloud = viewModel::saveOllamaCloudConfig,
            onProbeOllama = viewModel::probeOllama,
            onSelectGeminiModel = viewModel::saveGeminiModel,
            onSaveVaultSecret = viewModel::saveVaultSecret,
            onRemoveVaultSecret = viewModel::removeVaultSecret,
            onSaveVibeVoiceUrl = viewModel::saveVibeVoiceUrl,
            onSaveBudgets = viewModel::saveBudgets,
            onSaveRemoteBridge = viewModel::saveRemoteBridge,
            onPingRemoteBridge = viewModel::pingRemoteBridge,
            onConnectGoogle = {
                if (activity != null) {
                    viewModel.connectGoogleWorkspace(activity) { intentReq ->
                        oauthLauncher.launch(intentReq)
                    }
                }
            },
            onDisconnectGoogle = viewModel::disconnectGoogle,
            onResetModelTube = viewModel::resetModelTube,
            onToggleModelTube = viewModel::setModelTubeEnabled,
            onPinModelTube = viewModel::pinModelTube,
            onDownloadLiteRtModel = viewModel::downloadLiteRtModel,
            onPickLiteRtModelFile = {
                liteRtFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            },
            onDeleteLiteRtModel = viewModel::deleteLiteRtModel,
            onPrepareGeminiNano = viewModel::prepareGeminiNanoAicore,
            onDownloadLiteRtLmModel = viewModel::downloadLiteRtLmModel,
            onPickLiteRtLmModelFile = {
                liteRtLmFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            },
            onDeleteLiteRtLmModel = viewModel::deleteLiteRtLmModel,
            onCheckPlayAiPack = { viewModel.checkOrFetchPlayAiPack(fetchIfMissing = true) },
            onStartMujocoDiscovery = viewModel::startMujocoLanDiscovery,
            onConnectMujocoBridge = viewModel::connectMujocoBridge,
            onDisconnectMujocoBridge = viewModel::disconnectMujocoBridge,
            onOpenOnboardingWizard = {
                showConnections = false
                viewModel.openOnboardingWizard(0)
            }
        )
    }

    if (showDrawerAudit) {
        ShopDrawerAuditSheet(
            auditState = drawerAuditState,
            latestBaseline = latestAuditBaseline,
            ring0Count = substrate.ring0Items.size,
            ring1Count = substrate.ring1Items.size,
            resolveFile = viewModel::resolveStagedFile,
            onDismiss = { showDrawerAudit = false },
            onStageUris = viewModel::stageMediaUris,
            onStageCameraBytes = viewModel::stageCapturedCameraKeyframe,
            onToggleHudOverlay = viewModel::toggleDrawerHudOverlay,
            onRunAudit = viewModel::runShopDrawerVisionAudit,
            onPinMorningBaseline = viewModel::pinMorningBaseline,
            onGenerateLostToolsReport = viewModel::generateLostToolsDiffReport
        )
    }

    if (showSkillsSheet) {
        SkillsSheet(
            skills = skills,
            onDismiss = { showSkillsSheet = false },
            onImportSkillFile = {
                skillBundlePickerLauncher.launch(
                    arrayOf("text/markdown", "text/plain", "application/zip", "application/octet-stream", "*/*")
                )
            },
            onImportGemAsSkill = { name, instructions, preferredTier, allowedTools, refUris ->
                viewModel.importGemAsSkill(name, instructions, preferredTier, allowedTools, refUris)
            },
            onAddDeepLinkGem = viewModel::addDeepLinkGemSkill,
            onPickGemReferenceFiles = { cb ->
                pendingGemRefCallback = cb
                gemRefPickerLauncher.launch(arrayOf("application/pdf", "text/csv", "text/markdown", "text/plain", "application/json", "*/*"))
            },
            onToggleSkill = viewModel::toggleSkillEnabled,
            onRunSkill = { skill ->
                showSkillsSheet = false
                viewModel.triggerSkillNow(skill)
            },
            onDeleteSkill = viewModel::deleteSkill
        )
    }

    if (bootstrapWizard.visible) {
        HeliosBootstrapWizardDialog(
            state = bootstrapWizard,
            settings = settings,
            telemetry = hardwareTelemetry,
            vaultSlots = vaultSlots,
            googleAuthState = googleAuthState,
            liteRtStatus = liteRtStatus,
            onDeviceLlmStatus = onDeviceLlmStatus,
            playAiPackStatus = playAiPackStatus,
            hydrationProgress = modelHydrationProgress,
            hasMicPermission = micGrantedState,
            onStepSelected = viewModel::setOnboardingStep,
            onSaveVaultSecret = viewModel::saveVaultSecret,
            onProbeLanOllama = viewModel::probeLanOllamaWorkstation,
            onConnectGoogle = {
                if (activity != null) {
                    viewModel.connectGoogleWorkspace(activity) { intentReq ->
                        oauthLauncher.launch(intentReq)
                    }
                }
            },
            onQueueHydrationUrl = viewModel::queueBackgroundModelHydration,
            onCheckPlayAiPack = { viewModel.checkOrFetchPlayAiPack(fetchIfMissing = true) },
            onImportTflitePicker = {
                liteRtFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            },
            onPrepareGeminiNano = viewModel::prepareGeminiNanoAicore,
            onDownloadLiteRtLmPreset = viewModel::downloadLiteRtLmModel,
            onImportLitertLmPicker = {
                liteRtLmFilePickerLauncher.launch(arrayOf("application/octet-stream", "*/*"))
            },
            onRequestMicAndNotifications = {
                ensureMicPermissionThen("WIZARD_CAL", includeNotifications = true) {
                    micGrantedState = true
                }
            },
            onCalibrateAndSpeak = viewModel::runVoiceCalibrationAndHandshake,
            onDismissOrComplete = viewModel::finishOnboardingWizard
        )
    }
}
