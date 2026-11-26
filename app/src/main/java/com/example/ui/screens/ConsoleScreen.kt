package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.helios.agent.CheckpointStage
import com.example.helios.agent.ConsoleEntry
import com.example.helios.agent.EndpointKind
import com.example.helios.agent.IslandRuntimeState
import com.example.helios.agent.PendingToolApproval
import com.example.helios.ai.OllamaHealthStatus
import com.example.helios.ai.OnDeviceReadinessSummary
import com.example.helios.computer.ArtifactDescriptor
import com.example.ui.components.OnDeviceReadinessBadgeStrip
import com.example.helios.data.AgentTaskEntity
import com.example.helios.data.CompanionItemEntity
import com.example.helios.data.CompanionItemKind
import com.example.helios.data.CompanionItemStatus
import com.example.helios.data.HeliosSettings
import com.example.helios.data.ModelTubeEntity
import com.example.helios.data.OllamaEndpointMode
import com.example.helios.data.RoutingOverride
import com.example.helios.data.TaskPriority
import com.example.helios.data.TaskStatus
import com.example.helios.google.CalendarEventItem
import com.example.helios.google.GoogleAuthState
import com.example.helios.sensory.GemmaJudgmentRecord
import com.example.helios.sensory.VoiceBridgeUiState
import com.example.helios.sensory.VoicePipelineMode
import com.example.helios.substrate.CrtTuneStatus
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PeachContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.QuarantineCrimsonBg
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultIndigo
import com.example.ui.theme.VaultIndigoBg
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConsoleScreen(
    settings: HeliosSettings,
    ollamaHealth: OllamaHealthStatus,
    googleAuthState: GoogleAuthState,
    crtStatus: CrtTuneStatus,
    islandState: IslandRuntimeState,
    voiceState: VoiceBridgeUiState,
    consoleFeed: List<ConsoleEntry>,
    tasks: List<AgentTaskEntity>,
    isQueueRunning: Boolean,
    latestJudgment: GemmaJudgmentRecord? = null,
    driftScore: Double = 0.0,
    bargeInFreezeReason: String? = null,
    stagedMediaCount: Int = 0,
    convertingArtifactId: String? = null,
    artifactToast: String? = null,
    embeddingBackendLabel: String = "MRL Deterministic 768→256",
    skillsCount: Int = 0,
    modelTubes: List<ModelTubeEntity> = emptyList(),
    companionItems: List<CompanionItemEntity> = emptyList(),
    onOpenSkillsSheet: () -> Unit = {},
    onClearArtifactToast: () -> Unit = {},
    onOpenDrawerAudit: () -> Unit = {},
    onShareArtifact: (ArtifactDescriptor) -> Unit = {},
    onOpenArtifactExternal: (ArtifactDescriptor) -> Unit = {},
    onConvertArtifactToSheet: (ArtifactDescriptor) -> Unit = {},
    onConvertArtifactToDoc: (ArtifactDescriptor) -> Unit = {},
    onOpenDriveLink: (String) -> Unit = {},
    onSendPrompt: (String) -> Unit,
    onPauseForSteering: () -> Unit,
    onResumeWithSteering: (String, String) -> Unit,
    onInterruptIsland: () -> Unit,
    onResolveApproval: (Boolean) -> Unit,
    onSetRoutingOverride: (RoutingOverride) -> Unit,
    onPinModel: (String, String, String) -> Unit = { _, _, _ -> },
    onInspectWorkspace: () -> Unit,
    onScheduleAuditTask: () -> Unit,
    onTriggerPushToTalk: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onToggleGeminiLive: (Boolean) -> Unit = {},
    onAddTask: (String, String, TaskPriority) -> Unit,
    onReprioritizeTask: (String, TaskPriority) -> Unit,
    onExecuteTask: (String, String) -> Unit,
    onRunPriorityQueue: () -> Unit,
    onCancelTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onOpenConnections: () -> Unit,
    onDeviceReadiness: OnDeviceReadinessSummary = OnDeviceReadinessSummary(),
    onOpenModelLab: () -> Unit = {},
    onPublishFeedDigest: () -> Unit = {},
    onAddGoal: (String, String, String?) -> Unit = { _, _, _ -> },
    onToggleGoal: (CompanionItemEntity) -> Unit = {},
    onDismissCompanionItem: (String) -> Unit = {},
    onDeleteCompanionItem: (String) -> Unit = {},
    onAcceptIdea: (CompanionItemEntity, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableStateOf(0) } // 0 = Island Stream, 1 = Task Queue, 2 = Agent Pulse
    var promptText by remember { mutableStateOf("") }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var addGoalParentId by remember { mutableStateOf<String?>(null) }
    var showAddGoalDialog by remember { mutableStateOf(false) }
    var telemetryExpanded by remember { mutableStateOf(false) }
    var showModelSwitcher by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(6.dp))

        // Collapsible Substrate Status Pill + Quick Drawer Audit Pill
        val isFrozen = !bargeInFreezeReason.isNullOrBlank() || driftScore > 0.94
        val isEcoShift = islandState.isEcoShiftActive
        val isEscalated = islandState.activeCostLabel == "$$$$" || driftScore > 0.45
        val statusColor = when {
            isFrozen -> QuarantineCrimson
            isEcoShift -> SecondaryAzure
            isEscalated -> AccentPeach
            else -> VerifiedEmerald
        }
        val statusText = when {
            isFrozen -> "Substrate: Frozen"
            isEcoShift -> "Substrate: Eco-Shift"
            isEscalated -> "Substrate: Escalated"
            else -> "Substrate: Nominal"
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { telemetryExpanded = !telemetryExpanded },
                color = SurfaceCard,
                shape = CircleShape,
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(min = 40.dp)
                    .testTag("substrate_status_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(statusColor, CircleShape)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    val activeHintText = when {
                        islandState.activeModel.isNotBlank() ->
                            "· ${islandState.activeModel} (${islandState.activeCostLabel})"
                        settings.routingOverride == RoutingOverride.PIN_SPECIALIST && settings.pinnedModelId.isNotBlank() ->
                            "· PINNED: ${settings.pinnedModelId}"
                        islandState.activeSpecialistRole.isNotBlank() ->
                            "· ${islandState.activeSpecialistRole} (${islandState.activeCostLabel})"
                        else -> "· PHYSARUM AUTO"
                    }
                    Text(
                        text = activeHintText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.routingOverride == RoutingOverride.PIN_SPECIALIST) VaultIndigo else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = if (telemetryExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (telemetryExpanded) "Collapse substrate telemetry" else "Expand substrate telemetry",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadgeChip(
                    label = if (skillsCount > 0) "Skills ($skillsCount)" else "Skills",
                    color = VaultIndigo,
                    onClick = onOpenSkillsSheet,
                    modifier = Modifier.testTag("console_skills_chip")
                )
                StatusBadgeChip(
                    label = if (stagedMediaCount > 0) "Audit ($stagedMediaCount)" else "Audit",
                    color = PrimaryTeal,
                    onClick = onOpenDrawerAudit
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        OnDeviceReadinessBadgeStrip(
            readiness = onDeviceReadiness,
            onChipClick = onOpenModelLab
        )

        AnimatedVisibility(visible = telemetryExpanded) {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "CRT: ${"%.0f".format(crtStatus.syncCoherence * 100)}% ${if (crtStatus.locked) "(Locked)" else "(Unlocked)"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (crtStatus.locked) VerifiedEmerald else VaultIndigo
                        )
                        Text(
                            text = "Drift: ${"%.2f".format(driftScore)} / 0.94",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                    Text(
                        text = "Embedder: $embeddingBackendLabel" +
                            (latestJudgment?.let { " · 256-D ${it.latencyMicros}µs (${it.route.label()})" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val routeBadge = when (settings.routingOverride) {
                            RoutingOverride.PIN_SPECIALIST -> "PINNED: ${settings.pinnedModelId}"
                            RoutingOverride.FORCE_CARBON_GEMINI -> "MANUAL: ${settings.geminiModel}"
                            RoutingOverride.FORCE_HYDROGEN_OLLAMA -> "MANUAL: ${if (settings.ollamaEndpointMode == OllamaEndpointMode.CLOUD) settings.ollamaCloudModel else settings.ollamaModel}"
                            RoutingOverride.AUTO_PHYSARUM -> "PHYSARUM AUTO (${modelTubes.count { it.enabled }} tubes)"
                        }
                        val endpointText = if (settings.ollamaEndpointMode == OllamaEndpointMode.CLOUD) {
                            "Ollama Cloud · ${settings.ollamaCloudModel}"
                        } else if (ollamaHealth.reachable) {
                            "Local Ollama (${ollamaHealth.latencyMs}ms)"
                        } else {
                            "Gemini (${settings.geminiModel})"
                        }
                        Text(
                            text = "$routeBadge · $endpointText · Google: ${if (googleAuthState.isWorkspaceConnected) "Connected" else "Standby"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryTeal,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenConnections) {
                            Text("Connections", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text(
                        text = "Tier T${islandState.activeCascadeTier} · " +
                            (islandState.activeLease?.toSummaryLabel() ?: "Split Lease: 40R / 5M · 12 turns"),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (islandState.isEcoShiftActive) SecondaryAzure else TextSecondary
                    )
                    if (!bargeInFreezeReason.isNullOrBlank()) {
                        Text(
                            text = "Barge-In Hold: $bargeInFreezeReason",
                            style = MaterialTheme.typography.labelSmall,
                            color = QuarantineCrimson
                        )
                    }
                }
            }
        }

        if (!artifactToast.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Surface(
                color = TealContainer,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, PrimaryTeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = artifactToast,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearArtifactToast) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification", tint = PrimaryTeal)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Hands-Free Full-Duplex Voice + Gemini Live Dock Strip
        VoiceDockStrip(
            voiceState = voiceState,
            onPushToTalk = onTriggerPushToTalk,
            onToggleWakeWord = { onToggleWakeWord(!voiceState.wakeWordEnabled) },
            onToggleTts = { onToggleTts(!voiceState.ttsEnabled) },
            onToggleGeminiLive = { onToggleGeminiLive(!voiceState.geminiLiveEnabled) }
        )

        Spacer(Modifier.height(8.dp))

        // Mode Switcher: Island Console vs Priority Task Queue vs Agent Pulse (Feed/Ideas/Goals)
        val queuedCount = tasks.count {
            it.status == TaskStatus.QUEUED.name ||
                it.status == TaskStatus.RUNNING.name ||
                it.status == TaskStatus.PAUSED_STEERING.name
        }
        val activePulseCount = companionItems.count { it.status == CompanionItemStatus.ACTIVE.name }
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 3),
                modifier = Modifier.testTag("console_subtab_stream")
            ) { Text("Console", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            SegmentedButton(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 3),
                modifier = Modifier.testTag("console_subtab_tasks")
            ) { Text(if (queuedCount > 0) "Queue ($queuedCount)" else "Queue", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            SegmentedButton(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                shape = SegmentedButtonDefaults.itemShape(2, 3),
                modifier = Modifier.testTag("console_subtab_pulse")
            ) { Text(if (activePulseCount > 0) "Pulse ($activePulseCount)" else "Pulse", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }

        Spacer(Modifier.height(8.dp))

        // Active SubagentIsland Banner / Pause & Steer Drawer / Pre-Tool Gate
        AnimatedVisibility(
            visible = islandState.activeIslandId != null ||
                islandState.pendingApproval != null ||
                islandState.stage == CheckpointStage.PAUSED_STEERING
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 252.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (islandState.activeIslandId != null) {
                    ActiveIslandCheckpointBanner(
                        islandState = islandState,
                        onPauseForSteering = onPauseForSteering,
                        onInterrupt = onInterruptIsland
                    )
                }
                if (islandState.stage == CheckpointStage.PAUSED_STEERING && islandState.activeCheckpointKey != null) {
                    HitlSteeringCard(
                        islandState = islandState,
                        onResumeWithSteering = { note ->
                            onResumeWithSteering(islandState.activeCheckpointKey, note)
                        }
                    )
                }
                islandState.pendingApproval?.let { approval ->
                    PreToolApprovalCard(
                        approval = approval,
                        onApprove = { onResolveApproval(true) },
                        onDeny = { onResolveApproval(false) }
                    )
                }
            }
        }

        when (selectedSubTab) {
            0 -> {
                val listState = rememberLazyListState()
            LaunchedEffect(consoleFeed.size, islandState.streamingText.length) {
                if (consoleFeed.isNotEmpty()) {
                    listState.animateScrollToItem(consoleFeed.lastIndex)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                if (consoleFeed.isEmpty() && islandState.streamingText.isBlank()) {
                    item {
                        EmptyConsoleHero(
                            onInspectWorkspace = onInspectWorkspace,
                            onScheduleAuditTask = onScheduleAuditTask,
                            onOpenDrawerAudit = onOpenDrawerAudit,
                            onQuickPrompt = { promptText = it },
                            googleConnected = googleAuthState.isWorkspaceConnected
                        )
                    }
                }
                items(consoleFeed, key = { it.id }) { entry ->
                    ConsoleEntryCard(
                        entry = entry,
                        convertingArtifactId = convertingArtifactId,
                        onShareArtifact = onShareArtifact,
                        onOpenArtifactExternal = onOpenArtifactExternal,
                        onConvertArtifactToSheet = onConvertArtifactToSheet,
                        onConvertArtifactToDoc = onConvertArtifactToDoc,
                        onOpenDriveLink = onOpenDriveLink
                    )
                }
                if (islandState.streamingText.isNotBlank()) {
                    item(key = "streaming_live") {
                        StreamingResponseCard(
                            text = islandState.streamingText,
                            endpointKind = islandState.activeEndpointKind,
                            modelName = islandState.activeModel,
                            reason = islandState.routeReason
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = settings.routingOverride == RoutingOverride.AUTO_PHYSARUM,
                    onClick = { onSetRoutingOverride(RoutingOverride.AUTO_PHYSARUM) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TealContainer,
                        selectedLabelColor = PrimaryTeal
                    ),
                    label = { Text("Auto Physarum", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("route_chip_auto")
                )

                val switchLabel = when (settings.routingOverride) {
                    RoutingOverride.PIN_SPECIALIST -> "Pinned: ${settings.pinnedModelId.ifBlank { "Model" }}"
                    RoutingOverride.FORCE_HYDROGEN_OLLAMA -> "Ollama: ${if (settings.ollamaEndpointMode == OllamaEndpointMode.CLOUD) settings.ollamaCloudModel else settings.ollamaModel}"
                    RoutingOverride.FORCE_CARBON_GEMINI -> "Pinned: ${settings.geminiModel}"
                    RoutingOverride.AUTO_PHYSARUM -> "Switch Model"
                }
                AssistChip(
                    onClick = { showModelSwitcher = true },
                    leadingIcon = {
                        Icon(
                            imageVector = if (settings.routingOverride == RoutingOverride.PIN_SPECIALIST) Icons.Rounded.PushPin else Icons.Rounded.Tune,
                            contentDescription = "Switch or pin active model",
                            modifier = Modifier.size(15.dp),
                            tint = if (settings.routingOverride == RoutingOverride.PIN_SPECIALIST) VaultIndigo else PrimaryTeal
                        )
                    },
                    label = {
                        Text(
                            text = switchLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    },
                    modifier = Modifier.testTag("console_switch_model_chip")
                )

                val quickCloudTubes = modelTubes
                    .filter { it.enabled && it.costTier < 4 && it.providerKind == "OLLAMA_CLOUD" }
                    .sortedByDescending { it.conductance }
                    .take(3)
                quickCloudTubes.forEach { tube ->
                    val isPinned = settings.routingOverride == RoutingOverride.PIN_SPECIALIST &&
                        (settings.pinnedTubeId == tube.id || settings.pinnedModelId.equals(tube.modelId, ignoreCase = true))
                    FilterChip(
                        selected = isPinned,
                        onClick = { onPinModel(tube.id, tube.providerKind, tube.modelId) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = VaultIndigoBg,
                            selectedLabelColor = VaultIndigo
                        ),
                        label = {
                            Text(
                                text = "${tube.modelId} (${tube.costLabel})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        modifier = Modifier.testTag("quick_model_chip_${tube.modelId}")
                    )
                }

                FilterChip(
                    selected = settings.routingOverride == RoutingOverride.FORCE_CARBON_GEMINI,
                    onClick = { onSetRoutingOverride(RoutingOverride.FORCE_CARBON_GEMINI) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = PeachContainer,
                        selectedLabelColor = AccentPeach
                    ),
                    label = { Text("Carbon · Gemini", style = MaterialTheme.typography.labelSmall) }
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text("Instruct Helios, or say \"Hey Helios\"…") },
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("console_prompt_input")
                )
                Button(
                    onClick = {
                        val trimmed = promptText.trim()
                        if (trimmed.isNotEmpty()) {
                            promptText = ""
                            onSendPrompt(trimmed)
                        }
                    },
                    enabled = promptText.isNotBlank() && islandState.activeIslandId == null,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.testTag("console_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send prompt")
                }
            }
            }
            1 -> {
                TaskQueuePanel(
                    tasks = tasks,
                    isQueueRunning = isQueueRunning,
                    onOpenAddTask = { showAddTaskDialog = true },
                    onRunPriorityQueue = onRunPriorityQueue,
                    onExecuteTask = { id -> onExecuteTask(id, "") },
                    onReprioritizeTask = onReprioritizeTask,
                    onCancelTask = onCancelTask,
                    onDeleteTask = onDeleteTask,
                    modifier = Modifier.weight(1f)
                )
            }
            else -> {
                CompanionPulsePanel(
                    items = companionItems,
                    onPublishFeedDigest = onPublishFeedDigest,
                    onOpenAddGoal = { parentId ->
                        addGoalParentId = parentId
                        showAddGoalDialog = true
                    },
                    onToggleGoal = onToggleGoal,
                    onDismissItem = onDismissCompanionItem,
                    onDeleteItem = onDeleteCompanionItem,
                    onRunIdeaInConsole = { idea ->
                        onAcceptIdea(idea, false)
                        selectedSubTab = 0
                    },
                    onQueueIdeaAsTask = { idea ->
                        onAcceptIdea(idea, true)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onConfirm = { title, desc, prio ->
                onAddTask(title, desc, prio)
                showAddTaskDialog = false
            }
        )
    }

    if (showAddGoalDialog) {
        val parentTitle = addGoalParentId?.let { pid ->
            companionItems.firstOrNull { it.id == pid }?.title
        }
        AddGoalDialog(
            parentTitle = parentTitle,
            onDismiss = {
                showAddGoalDialog = false
                addGoalParentId = null
            },
            onConfirm = { title, body ->
                onAddGoal(title, body, addGoalParentId)
                showAddGoalDialog = false
                addGoalParentId = null
            }
        )
    }

    if (showModelSwitcher) {
        ModelSwitcherBottomSheet(
            settings = settings,
            modelTubes = modelTubes,
            ollamaHealth = ollamaHealth,
            onDismiss = { showModelSwitcher = false },
            onSelectAuto = {
                onSetRoutingOverride(RoutingOverride.AUTO_PHYSARUM)
                showModelSwitcher = false
            },
            onPinTube = { tubeId, providerKind, modelId ->
                onPinModel(tubeId, providerKind, modelId)
                showModelSwitcher = false
            },
            onOpenConnections = {
                showModelSwitcher = false
                onOpenConnections()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelSwitcherBottomSheet(
    settings: HeliosSettings,
    modelTubes: List<ModelTubeEntity>,
    ollamaHealth: OllamaHealthStatus,
    onDismiss: () -> Unit,
    onSelectAuto: () -> Unit,
    onPinTube: (String, String, String) -> Unit,
    onOpenConnections: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Switch Active Cognitive Model",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Pin any Cloud, Local, or Gemini model directly or let Physarum route dynamically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                TextButton(onClick = onOpenConnections) {
                    Text("Probe /api/tags")
                }
            }

            Surface(
                onClick = onSelectAuto,
                color = if (settings.routingOverride == RoutingOverride.AUTO_PHYSARUM) TealContainer else SurfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    1.dp,
                    if (settings.routingOverride == RoutingOverride.AUTO_PHYSARUM) PrimaryTeal else HairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("switcher_auto_physarum")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, tint = PrimaryTeal)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto Physarum Dynamic Fleet",
                            style = MaterialTheme.typography.titleSmall,
                            color = PrimaryTeal
                        )
                        Text(
                            text = "Routes $/$ specialist tubes first; Tier-4 Goalkeepers unlock only at viscosity >= 0.80 or 2x fail.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    if (settings.routingOverride == RoutingOverride.AUTO_PHYSARUM) {
                        Icon(Icons.Rounded.Check, contentDescription = "Active", tint = PrimaryTeal)
                    }
                }
            }

            HorizontalDivider(color = HairlineBorder)

            val grouped = listOf(
                "Ollama Cloud Specialists" to modelTubes.filter { it.providerKind == "OLLAMA_CLOUD" },
                "Local / LAN Ollama" to modelTubes.filter { it.providerKind == "LOCAL_OLLAMA" },
                "Tier 4 · On-Device Offline Retrieval" to modelTubes.filter {
                    it.providerKind == "ON_DEVICE_NANO" || it.providerKind == "ON_DEVICE_LITERT_LM"
                },
                "Gemini AI Logic" to buildList {
                    add(
                        ModelTubeEntity(
                            id = "gemini:gemini-4-hydrogen",
                            modelId = "gemini-4-hydrogen",
                            providerKind = "GEMINI_CARBON",
                            costTier = 1,
                            costLabel = "$",
                            capabilitiesCsv = "audio,vision,tools",
                            specialistRole = "Gemini Hydrogen Fast",
                            roleDescription = "Firebase AI Logic fast multimodal & tool execution tier.",
                            conductance = 1.40f
                        )
                    )
                    addAll(modelTubes.filter { it.providerKind == "GEMINI_CARBON" })
                }.distinctBy { it.modelId }
            )

            grouped.forEach { (sectionTitle, list) ->
                if (list.isNotEmpty()) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    list.forEach { tube ->
                        val isPinned = settings.routingOverride == RoutingOverride.PIN_SPECIALIST &&
                            (settings.pinnedTubeId == tube.id || settings.pinnedModelId.equals(tube.modelId, ignoreCase = true))
                        val isLive = tube.roleDescription.contains("[Live /api/tags]") ||
                            ollamaHealth.models.any { it.name.equals(tube.modelId, ignoreCase = true) }
                        val tierColor = when {
                            tube.costTier >= 4 -> AccentPeach
                            tube.costTier == 2 -> VaultIndigo
                            else -> PrimaryTeal
                        }
                        Surface(
                            onClick = { onPinTube(tube.id, tube.providerKind, tube.modelId) },
                            color = if (isPinned) VaultIndigoBg else SurfaceCard,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, if (isPinned) VaultIndigo else HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("switcher_tube_${tube.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = when (tube.providerKind) {
                                        "OLLAMA_CLOUD" -> Icons.Rounded.Cloud
                                        "LOCAL_OLLAMA", "ON_DEVICE_NANO", "ON_DEVICE_LITERT_LM" -> Icons.Rounded.Memory
                                        else -> Icons.Rounded.Bolt
                                    },
                                    contentDescription = null,
                                    tint = tierColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = tube.modelId,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = tube.costLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tierColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (isLive) {
                                            Text(
                                                text = "LIVE",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VerifiedEmerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (!tube.enabled) {
                                            Text(
                                                text = "(Disabled in Auto)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${tube.specialistRole} · cond=${"%.2f".format(tube.conductance)} · ${tube.capabilitiesCsv}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isPinned) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = VaultIndigo)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun VoiceDockStrip(
    voiceState: VoiceBridgeUiState,
    onPushToTalk: () -> Unit,
    onToggleWakeWord: () -> Unit,
    onToggleTts: () -> Unit,
    onToggleGeminiLive: () -> Unit
) {
    val activeColor = when (voiceState.mode) {
        VoicePipelineMode.LIVE_AUDIO -> AccentPeach
        VoicePipelineMode.ACTIVE_STT, VoicePipelineMode.SPEAKING -> SecondaryAzure
        VoicePipelineMode.WAKE_ARMED -> PrimaryTeal
        VoicePipelineMode.MUTED -> TextSecondary
        VoicePipelineMode.IDLE -> TextSecondary
    }
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val pulseScale = (0.5f + voiceState.vadLevel * 0.7f).coerceIn(0.5f, 1.2f)
                    Box(
                        modifier = Modifier
                            .size((8 * pulseScale).dp)
                            .background(
                                color = if (voiceState.isSpeechActive) VerifiedEmerald else activeColor,
                                shape = CircleShape
                            )
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = buildString {
                                append(voiceState.mode.label)
                                if (voiceState.echoGateActive && voiceState.mode == VoicePipelineMode.SPEAKING) {
                                    append(" · Echo-Gated")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = activeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when {
                            voiceState.partialTranscript.isNotBlank() -> "\"${voiceState.partialTranscript}\""
                            voiceState.echoGateActive && voiceState.mode == VoicePipelineMode.SPEAKING ->
                                "Tap Mic or Mute to interrupt"
                            voiceState.lastTriggerLabel.isNotBlank() -> voiceState.lastTriggerLabel
                            else -> buildString {
                                append(voiceState.engineLabel)
                                if (voiceState.aecAttached) append(" · AEC")
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (voiceState.partialTranscript.isNotBlank()) PrimaryTeal else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onToggleGeminiLive,
                        modifier = Modifier.testTag("toggle_gemini_live_button")
                    ) {
                        Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = "Toggle Gemini Live Audio",
                            tint = if (voiceState.geminiLiveEnabled) AccentPeach else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onToggleWakeWord,
                        modifier = Modifier.testTag("toggle_wake_word_button")
                    ) {
                        Icon(
                            Icons.Rounded.Hearing,
                            contentDescription = "Toggle Full-Duplex Wake Gate",
                            tint = if (voiceState.wakeWordEnabled) PrimaryTeal else TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onPushToTalk,
                        modifier = Modifier.testTag("push_to_talk_button")
                    ) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = "Push to Talk",
                            tint = SecondaryAzure
                        )
                    }
                    IconButton(
                        onClick = onToggleTts,
                        modifier = Modifier.testTag("toggle_tts_button")
                    ) {
                        Icon(
                            imageVector = if (voiceState.ttsEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                            contentDescription = if (voiceState.ttsEnabled) "Mute TTS" else "Unmute TTS",
                            tint = if (voiceState.ttsEnabled) PrimaryTeal else QuarantineCrimson
                        )
                    }
                }
            }
            if (voiceState.foregroundServiceActive || voiceState.vadLevel > 0.02f) {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { voiceState.vadLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = if (voiceState.isSpeechActive) VerifiedEmerald else PrimaryTeal.copy(alpha = 0.6f),
                    trackColor = SurfaceContainer
                )
            }
            if (!voiceState.error.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = voiceState.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = QuarantineCrimson
                )
            }
        }
    }
}

@Composable
private fun StatusBadgeChip(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = SurfaceCard,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, shape = MaterialTheme.shapes.extraSmall)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun ActiveIslandCheckpointBanner(
    islandState: IslandRuntimeState,
    onPauseForSteering: () -> Unit,
    onInterrupt: () -> Unit
) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SecondaryAzure),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val tubeLabel = islandState.activeSpecialistRole.ifBlank {
                        islandState.activeEndpointKind?.label ?: "Subagent"
                    }
                    Text(
                        text = "$tubeLabel (${islandState.activeCostLabel}) · ${islandState.stage.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SecondaryAzure
                    )
                    if (islandState.routeReason.isNotBlank()) {
                        Text(
                            text = islandState.routeReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    islandState.activeLease?.let { lease ->
                        Text(
                            text = lease.toSummaryLabel(),
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentPeach
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onPauseForSteering,
                        border = BorderStroke(1.dp, AccentPeach),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentPeach),
                        modifier = Modifier.testTag("pause_steer_button")
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Steer")
                    }
                    IconButton(
                        onClick = onInterrupt,
                        modifier = Modifier.testTag("interrupt_island_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Interrupt Island", tint = QuarantineCrimson)
                    }
                }
            }
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = when (islandState.activeEndpointKind) {
                    EndpointKind.GEMINI_CARBON -> AccentPeach
                    EndpointKind.ON_DEVICE_NANO, EndpointKind.ON_DEVICE_LITERT_LM -> VerifiedEmerald
                    else -> SecondaryAzure
                }
            )
        }
    }
}

@Composable
private fun HitlSteeringCard(
    islandState: IslandRuntimeState,
    onResumeWithSteering: (String) -> Unit
) {
    var steeringNote by remember(islandState.activeCheckpointKey) { mutableStateOf("") }
    Surface(
        color = PeachContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, AccentPeach),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Paused at Checkpoint · Inject HITL Steering",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary
            )
            if (!islandState.stopReason.isNullOrBlank()) {
                Text(
                    text = islandState.stopReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = QuarantineCrimson,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (islandState.pausedWorkingMemoryPreview.isNotEmpty()) {
                Surface(
                    color = SurfaceCard,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Working Memory Snapshot:", style = MaterialTheme.typography.labelSmall, color = PrimaryTeal)
                        islandState.pausedWorkingMemoryPreview.takeLast(2).forEach { line ->
                            Text(line, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = steeringNote,
                onValueChange = { steeringNote = it },
                label = { Text("Steering directive (optional)") },
                placeholder = { Text("e.g. Check /workspace/notes first instead…") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hitl_steering_input")
            )
            Button(
                onClick = { onResumeWithSteering(steeringNote) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.testTag("resume_checkpoint_button")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Resume from Checkpoint")
            }
        }
    }
}

@Composable
private fun PreToolApprovalCard(
    approval: PendingToolApproval,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    Surface(
        color = PeachContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, AccentPeach),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = AccentPeach)
                Text(
                    text = "PRE_TOOL Lease Gate · ${approval.toolName}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            Text(approval.summary, style = MaterialTheme.typography.bodyMedium)
            Text(approval.argsPretty, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                    modifier = Modifier.testTag("approve_tool_button")
                ) { Text("Approve") }
                OutlinedButton(
                    onClick = onDeny,
                    modifier = Modifier.testTag("deny_tool_button")
                ) { Text("Deny") }
            }
        }
    }
}

@Composable
private fun EmptyConsoleHero(
    onInspectWorkspace: () -> Unit,
    onScheduleAuditTask: () -> Unit,
    onOpenDrawerAudit: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    googleConnected: Boolean
) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Helios Agent Ready", style = MaterialTheme.typography.headlineMedium, color = PrimaryTeal)
            Text(
                text = "Embodied 4-layer substrate with Tink out-of-band API wallet, BLAKE3 Proof-of-Work verification, zero-LLM voice reflexes, and hybrid Ollama/Gemini routing.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = onOpenDrawerAudit,
                    label = { Text("Shop Drawer Audit") },
                    leadingIcon = { Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = SecondaryAzure) },
                    modifier = Modifier.testTag("drawer_audit_chip")
                )
                AssistChip(
                    onClick = onInspectWorkspace,
                    label = { Text("Inspect Workspace") },
                    leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryTeal) },
                    modifier = Modifier.testTag("inspect_workspace_chip")
                )
                AssistChip(
                    onClick = onScheduleAuditTask,
                    label = { Text("Schedule Audit Task") },
                    leadingIcon = { Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentPeach) },
                    modifier = Modifier.testTag("schedule_audit_chip")
                )
                if (googleConnected) {
                    AssistChip(
                        onClick = { onQuickPrompt("Check upcoming Google Calendar events and recent unread Gmail messages, then save a brief to /workspace/artifacts/daily_brief.md") },
                        label = { Text("Daily Brief (Google)") }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsoleEntryCard(
    entry: ConsoleEntry,
    convertingArtifactId: String?,
    onShareArtifact: (ArtifactDescriptor) -> Unit,
    onOpenArtifactExternal: (ArtifactDescriptor) -> Unit,
    onConvertArtifactToSheet: (ArtifactDescriptor) -> Unit,
    onConvertArtifactToDoc: (ArtifactDescriptor) -> Unit,
    onOpenDriveLink: (String) -> Unit
) {
    val isUser = entry.role == "user"
    val isTool = entry.role == "tool"
    val isSystem = entry.role == "system"

    val bg = when {
        isUser -> SurfaceContainer
        isTool && entry.quarantined -> QuarantineCrimsonBg
        isSystem -> PeachContainer
        else -> SurfaceCard
    }
    val borderColor = when {
        isTool && entry.quarantined -> QuarantineCrimson
        isSystem -> AccentPeach
        else -> HairlineBorder
    }

    Surface(
        color = bg,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isUser -> "YOU"
                        isTool -> if (entry.quarantined) "RING 0 QUARANTINE" else "VERIFIED ACTION"
                        isSystem -> "ISLAND KERNEL"
                        else -> entry.tierLabel ?: "HELIOS"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isUser -> TextSecondary
                        isTool && entry.quarantined -> QuarantineCrimson
                        isTool -> SecondaryAzure
                        isSystem -> AccentPeach
                        else -> PrimaryTeal
                    }
                )
                if (isTool && entry.quarantined && !entry.cid.isNullOrBlank()) {
                    Text(
                        text = "Q:${entry.cid.take(8)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = QuarantineCrimson
                    )
                }
            }
            Text(text = entry.content, style = MaterialTheme.typography.bodyMedium)
            if (isTool && !entry.proofDetail.isNullOrBlank()) {
                Surface(
                    color = VerifiedEmeraldBg,
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(14.dp))
                        Text(entry.proofDetail, style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                    }
                }
            }
            if (entry.calendarEvents.isNotEmpty()) {
                CalendarEventsCardList(events = entry.calendarEvents)
            }
            entry.artifact?.let { artifact ->
                ArtifactPreviewCard(
                    artifact = artifact,
                    isConverting = convertingArtifactId == artifact.id,
                    onShare = { onShareArtifact(artifact) },
                    onOpenExternal = { onOpenArtifactExternal(artifact) },
                    onConvertToSheet = { onConvertArtifactToSheet(artifact) },
                    onConvertToDoc = { onConvertArtifactToDoc(artifact) },
                    onOpenDriveLink = onOpenDriveLink
                )
            }
        }
    }
}

@Composable
private fun CalendarEventsCardList(events: List<CalendarEventItem>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        events.take(8).forEach { ev ->
            Surface(
                color = TealContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = PrimaryTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = ev.summary,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = SecondaryAzure, modifier = Modifier.size(13.dp))
                            Text(
                                text = ev.startTime,
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryAzure
                            )
                        }
                        if (ev.location.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                                Text(
                                    text = ev.location,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtifactPreviewCard(
    artifact: ArtifactDescriptor,
    isConverting: Boolean,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onConvertToSheet: () -> Unit,
    onConvertToDoc: () -> Unit,
    onOpenDriveLink: (String) -> Unit
) {
    val accent = if (artifact.isDiffAlert) AccentPeach else PrimaryTeal
    val headerBg = if (artifact.isDiffAlert) PeachContainer else TealContainer.copy(alpha = 0.55f)
    val isCsv = artifact.type.equals("csv", ignoreCase = true)
    val isDocConvertible = artifact.type.lowercase() in setOf("md", "markdown", "html", "txt")

    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accent),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .testTag("artifact_card_${artifact.id}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isCsv) Icons.Rounded.TableChart else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = artifact.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${artifact.type.uppercase()} · ${artifact.virtualPath}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (artifact.blake3Cid.isNotBlank()) {
                    Text(
                        text = "b3:${artifact.blake3Cid.take(10)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedEmerald
                    )
                }
            }

            // Structured Table Preview for CSV or Markdown Tables
            if (artifact.previewRows.isNotEmpty()) {
                val headers = artifact.previewRows.first()
                val bodyRows = artifact.previewRows.drop(1)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .horizontalScroll(rememberScrollState())
                ) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .background(SurfaceContainer)
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        headers.forEach { cell ->
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryTeal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(108.dp)
                            )
                        }
                    }
                    // Body rows
                    bodyRows.forEachIndexed { idx, row ->
                        val rowBg = if (idx % 2 == 1) SurfaceContainer.copy(alpha = 0.45f) else SurfaceCard
                        Row(
                            modifier = Modifier
                                .background(rowBg)
                                .padding(vertical = 5.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            row.forEach { cell ->
                                val upper = cell.uppercase()
                                val cellColor = when {
                                    upper == "MISSING" || upper == "LOANED_OR_LOST" -> QuarantineCrimson
                                    upper == "PRESENT" -> VerifiedEmerald
                                    else -> TextPrimary
                                }
                                Text(
                                    text = cell,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cellColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.width(108.dp)
                                )
                            }
                        }
                    }
                }
                if (artifact.totalRows > artifact.previewRows.size) {
                    Text(
                        text = "Showing ${artifact.previewRows.size - 1} of ${artifact.totalRows - 1} data rows",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }

            // Action Buttons (min 48dp touch height)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenExternal,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("artifact_open_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open")
                }

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("artifact_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }

                if (isCsv) {
                    Button(
                        onClick = onConvertToSheet,
                        enabled = !isConverting,
                        colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("artifact_sheet_button")
                    ) {
                        if (isConverting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("To Sheet")
                    }
                } else if (isDocConvertible) {
                    Button(
                        onClick = onConvertToDoc,
                        enabled = !isConverting,
                        colors = ButtonDefaults.buttonColors(containerColor = SecondaryAzure),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("artifact_doc_button")
                    ) {
                        if (isConverting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("To Doc")
                    }
                }

                if (!artifact.driveWebViewLink.isNullOrBlank()) {
                    Button(
                        onClick = { onOpenDriveLink(artifact.driveWebViewLink) },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("artifact_drive_link_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Drive Link")
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingResponseCard(
    text: String,
    endpointKind: EndpointKind?,
    modelName: String,
    reason: String
) {
    val accent = when (endpointKind) {
        EndpointKind.GEMINI_CARBON -> AccentPeach
        EndpointKind.ON_DEVICE_NANO, EndpointKind.ON_DEVICE_LITERT_LM -> VerifiedEmerald
        else -> SecondaryAzure
    }
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "STREAMING · ${endpointKind?.label ?: ""} ($modelName) · $reason",
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TaskQueuePanel(
    tasks: List<AgentTaskEntity>,
    isQueueRunning: Boolean,
    onOpenAddTask: () -> Unit,
    onRunPriorityQueue: () -> Unit,
    onExecuteTask: (String) -> Unit,
    onReprioritizeTask: (String, TaskPriority) -> Unit,
    onCancelTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onOpenAddTask,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_task_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Task")
            }
            Button(
                onClick = onRunPriorityQueue,
                enabled = !isQueueRunning && tasks.any { it.status == TaskStatus.QUEUED.name },
                colors = ButtonDefaults.buttonColors(containerColor = SecondaryAzure),
                modifier = Modifier
                    .weight(1f)
                    .testTag("run_priority_queue_button")
            ) {
                Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isQueueRunning) "Running Queue…" else "Run Queue")
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (tasks.isEmpty()) {
                item {
                    Surface(
                        color = SurfaceCard,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No Scheduled Tasks", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Add capability-leased tasks or tap Schedule Audit Task on Console. Checkpoints persist every step for live Pause & Resume.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
            items(tasks, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    onExecute = { onExecuteTask(task.id) },
                    onReprioritize = { prio -> onReprioritizeTask(task.id, prio) },
                    onCancel = { onCancelTask(task.id) },
                    onDelete = { onDeleteTask(task.id) }
                )
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: AgentTaskEntity,
    onExecute: () -> Unit,
    onReprioritize: (TaskPriority) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val prio = runCatching { TaskPriority.valueOf(task.priority) }.getOrDefault(TaskPriority.NORMAL)
    val prioColor = when (prio) {
        TaskPriority.CRITICAL -> QuarantineCrimson
        TaskPriority.HIGH -> AccentPeach
        TaskPriority.NORMAL -> SecondaryAzure
        TaskPriority.LOW -> TextSecondary
    }
    val statusColor = when (task.status) {
        TaskStatus.COMPLETED.name -> VerifiedEmerald
        TaskStatus.RUNNING.name -> SecondaryAzure
        TaskStatus.PAUSED_STEERING.name -> AccentPeach
        TaskStatus.FAILED.name -> QuarantineCrimson
        TaskStatus.CANCELLED.name -> TextSecondary
        else -> PrimaryTeal
    }

    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = prioColor.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = prio.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = prioColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    Text(task.status, style = MaterialTheme.typography.labelSmall, color = statusColor)
                    Text(
                        text = "${task.maxSteps}stp/${task.tokenBudget}tok",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Row {
                    if (task.status == TaskStatus.QUEUED.name ||
                        task.status == TaskStatus.FAILED.name ||
                        task.status == TaskStatus.PAUSED_STEERING.name
                    ) {
                        IconButton(onClick = onExecute) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Execute or Resume task", tint = VerifiedEmerald)
                        }
                    }
                    if (task.status == TaskStatus.RUNNING.name) {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Cancel, contentDescription = "Cancel task", tint = QuarantineCrimson)
                        }
                    } else {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete task")
                        }
                    }
                }
            }

            Text(task.title, style = MaterialTheme.typography.titleMedium)
            if (task.description.isNotBlank() && task.description != task.title) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (task.status == TaskStatus.RUNNING.name) {
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = SecondaryAzure
                )
                Text(
                    text = "Stage: ${task.checkpointStage} (${(task.progress * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryAzure
                )
            }

            if (!task.resultSummary.isNullOrBlank()) {
                Surface(
                    color = VerifiedEmeraldBg,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(14.dp))
                            Text("Result", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                            if (!task.artifactCid.isNullOrBlank()) {
                                Text("cid:${task.artifactCid.take(10)}", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                            }
                        }
                        Text(task.resultSummary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (!task.errorMessage.isNullOrBlank()) {
                Text("Status: ${task.errorMessage}", style = MaterialTheme.typography.bodySmall, color = QuarantineCrimson)
            }

            if (task.status == TaskStatus.QUEUED.name) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = prio == p,
                            onClick = { onReprioritize(p) },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, TaskPriority) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.HIGH) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        title = { Text("Schedule Capability-Leased Task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_task_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Instructions / Goals") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_task_desc_input")
                )
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, description, priority) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.testTag("confirm_add_task_button")
            ) { Text("Enqueue Task") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CompanionPulsePanel(
    items: List<CompanionItemEntity>,
    onPublishFeedDigest: () -> Unit,
    onOpenAddGoal: (parentId: String?) -> Unit,
    onToggleGoal: (CompanionItemEntity) -> Unit,
    onDismissItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onRunIdeaInConsole: (CompanionItemEntity) -> Unit,
    onQueueIdeaAsTask: (CompanionItemEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var filterKind by remember { mutableStateOf("ALL") } // ALL, FEED, IDEA, GOAL

    val visibleItems = remember(items, filterKind) {
        items.filter { item ->
            item.status != CompanionItemStatus.DISMISSED.name &&
                (filterKind == "ALL" || item.kind == filterKind)
        }
    }
    val feedsAndIdeas = remember(visibleItems) {
        visibleItems.filter { it.kind == CompanionItemKind.FEED.name || it.kind == CompanionItemKind.IDEA.name }
    }
    val topGoals = remember(visibleItems) {
        visibleItems.filter { it.kind == CompanionItemKind.GOAL.name && it.parentId.isNullOrBlank() }
    }
    val subGoalsByParent = remember(items) {
        items.filter { it.kind == CompanionItemKind.GOAL.name && !it.parentId.isNullOrBlank() && it.status != CompanionItemStatus.DISMISSED.name }
            .groupBy { it.parentId!! }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onPublishFeedDigest,
                modifier = Modifier
                    .weight(1f)
                    .testTag("pulse_refresh_digest_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Digest")
            }
            Button(
                onClick = { onOpenAddGoal(null) },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("pulse_add_goal_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Goal")
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "ALL" to "All",
                CompanionItemKind.FEED.name to "Feed",
                CompanionItemKind.IDEA.name to "Ideas",
                CompanionItemKind.GOAL.name to "Goals"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = filterKind == key,
                    onClick = { filterKind = key },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("pulse_filter_${key.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            if (feedsAndIdeas.isEmpty() && topGoals.isEmpty()) {
                item {
                    Surface(
                        color = SurfaceCard,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Agent Pulse Clean", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Tap Digest to seal a workspace BLAKE3 pulse summary, or add Goals and subgoals to track ongoing objectives right beside your Console.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            items(feedsAndIdeas, key = { it.id }) { item ->
                val isIdea = item.kind == CompanionItemKind.IDEA.name
                val accent = if (isIdea) VaultIndigo else PrimaryTeal
                Surface(
                    color = SurfaceCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pulse_card_${item.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isIdea) Icons.Rounded.AutoAwesome else Icons.Rounded.Bolt,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isIdea) "IDEA" else "FEED",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accent
                                )
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDismissItem(item.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss ${item.title}", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (item.body.isNotBlank()) {
                            Text(
                                text = item.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        if (!item.sourceCid.isNullOrBlank()) {
                            Text(
                                text = "cid:${item.sourceCid.take(14)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = VerifiedEmerald
                            )
                        }
                        if (isIdea) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onRunIdeaInConsole(item) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Run in Console", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onQueueIdeaAsTask(item) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Queue Task", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            items(topGoals, key = { "goal_${it.id}" }) { goal ->
                val children = subGoalsByParent[goal.id].orEmpty()
                val isDone = goal.status == CompanionItemStatus.COMPLETED.name
                Surface(
                    color = SurfaceCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, if (isDone) VerifiedEmerald.copy(alpha = 0.5f) else HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pulse_goal_${goal.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(onClick = { onToggleGoal(goal) }) {
                                    Icon(
                                        imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (isDone) "Mark goal active" else "Complete goal",
                                        tint = if (isDone) VerifiedEmerald else PrimaryTeal
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Flag, contentDescription = null, tint = AccentPeach, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = goal.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isDone) VerifiedEmerald else TextPrimary
                                        )
                                    }
                                    if (goal.body.isNotBlank()) {
                                        Text(
                                            text = goal.body,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                            Row {
                                IconButton(onClick = { onOpenAddGoal(goal.id) }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Add subgoal", tint = SecondaryAzure, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeleteItem(goal.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete goal", tint = QuarantineCrimson, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        if (children.isNotEmpty()) {
                            HorizontalDivider(color = HairlineBorder)
                            children.forEach { child ->
                                val childDone = child.status == CompanionItemStatus.COMPLETED.name
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        IconButton(onClick = { onToggleGoal(child) }) {
                                            Icon(
                                                imageVector = if (childDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = if (childDone) "Mark subgoal active" else "Complete subgoal",
                                                tint = if (childDone) VerifiedEmerald else SecondaryAzure,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = child.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = if (childDone) VerifiedEmerald else TextPrimary
                                            )
                                            if (child.body.isNotBlank()) {
                                                Text(
                                                    text = child.body,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onDeleteItem(child.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete subgoal", tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddGoalDialog(
    parentTitle: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        title = {
            Text(
                text = if (parentTitle.isNullOrBlank()) "Add Persistent Goal" else "Add Subgoal under \"$parentTitle\""
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal Title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_goal_title_input")
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Success Criteria / Notes") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_goal_body_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, body) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier.testTag("confirm_add_goal_button")
            ) { Text("Save Goal") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
