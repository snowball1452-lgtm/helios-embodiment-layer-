package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.helios.agent.PendingVaultKeyPrompt
import com.example.helios.agent.PhysarumRegistry
import com.example.helios.ai.AicoreNanoAvailability
import com.example.helios.ai.LiteRtLmModelCatalog
import com.example.helios.ai.OllamaHealthStatus
import com.example.helios.ai.OnDeviceLlmStatus
import com.example.helios.computer.MujocoBridgeStatus
import com.example.helios.computer.RemoteHealthStatus
import com.example.helios.data.HeliosSettings
import com.example.helios.data.ModelTubeEntity
import com.example.helios.data.OllamaEndpointMode
import com.example.helios.data.RoutingOverride
import com.example.helios.google.GoogleAuthState
import com.example.helios.security.VaultAliases
import com.example.helios.security.VaultSlotMeta
import com.example.helios.sensory.EmbeddingGemmaCatalog
import com.example.helios.sensory.LiteRtModelStatus
import com.example.helios.sensory.PlayAiPackAvailability
import com.example.helios.sensory.PlayAiPackStatus
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PeachContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultIndigo
import com.example.ui.theme.VaultIndigoBg
import com.example.ui.theme.VerifiedEmerald

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConnectionsSheet(
    settings: HeliosSettings,
    ollamaHealth: OllamaHealthStatus,
    remoteHealth: RemoteHealthStatus,
    googleAuthState: GoogleAuthState,
    vaultSlots: List<VaultSlotMeta>,
    modelTubes: List<ModelTubeEntity> = emptyList(),
    liteRtStatus: LiteRtModelStatus = LiteRtModelStatus(),
    onDeviceLlmStatus: OnDeviceLlmStatus = OnDeviceLlmStatus(),
    playAiPackStatus: PlayAiPackStatus = PlayAiPackStatus(),
    mujocoStatus: MujocoBridgeStatus = MujocoBridgeStatus(),
    onDismiss: () -> Unit,
    onSaveOllama: (String, String) -> Unit,
    onSaveOllamaCloud: (OllamaEndpointMode, String, String) -> Unit,
    onProbeOllama: (String, Boolean) -> Unit,
    onSelectGeminiModel: (String) -> Unit,
    onSaveVaultSecret: (String, String) -> Unit,
    onRemoveVaultSecret: (String) -> Unit,
    onSaveVibeVoiceUrl: (String) -> Unit,
    onSaveBudgets: (Int, Int, Int) -> Unit,
    onSaveRemoteBridge: (String, String) -> Unit,
    onPingRemoteBridge: () -> Unit,
    onConnectGoogle: () -> Unit,
    onDisconnectGoogle: () -> Unit,
    onResetModelTube: (String) -> Unit = {},
    onToggleModelTube: (String, Boolean) -> Unit = { _, _ -> },
    onPinModelTube: (ModelTubeEntity) -> Unit = {},
    onDownloadLiteRtModel: (String) -> Unit = {},
    onPickLiteRtModelFile: () -> Unit = {},
    onDeleteLiteRtModel: () -> Unit = {},
    onPrepareGeminiNano: () -> Unit = {},
    onDownloadLiteRtLmModel: (String, String) -> Unit = { _, _ -> },
    onPickLiteRtLmModelFile: () -> Unit = {},
    onDeleteLiteRtLmModel: () -> Unit = {},
    onCheckPlayAiPack: () -> Unit = {},
    onStartMujocoDiscovery: () -> Unit = {},
    onConnectMujocoBridge: (String) -> Unit = {},
    onDisconnectMujocoBridge: () -> Unit = {},
    onOpenOnboardingWizard: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var ollamaUrl by remember(settings.ollamaUrl) { mutableStateOf(settings.ollamaUrl) }
    var ollamaModel by remember(settings.ollamaModel) { mutableStateOf(settings.ollamaModel) }
    var ollamaMode by remember(settings.ollamaEndpointMode) { mutableStateOf(settings.ollamaEndpointMode) }
    var ollamaCloudUrl by remember(settings.ollamaCloudUrl) { mutableStateOf(settings.ollamaCloudUrl) }
    var ollamaCloudModel by remember(settings.ollamaCloudModel) { mutableStateOf(settings.ollamaCloudModel) }
    var vibeVoiceUrl by remember(settings.vibeVoiceUrl) { mutableStateOf(settings.vibeVoiceUrl) }
    var bridgeUrl by remember(settings.remoteBridgeUrl) { mutableStateOf(settings.remoteBridgeUrl) }
    var bridgeToken by remember(settings.remoteBridgeToken) { mutableStateOf(settings.remoteBridgeToken) }
    var stepBudgetText by remember(settings.defaultStepBudget) { mutableStateOf(settings.defaultStepBudget.toString()) }
    var tokenBudgetText by remember(settings.defaultTokenBudget) { mutableStateOf(settings.defaultTokenBudget.toString()) }
    var ttlSecText by remember(settings.defaultWallClockSec) { mutableStateOf(settings.defaultWallClockSec.toString()) }
    var liteRtUrlDraft by remember { mutableStateOf("") }
    var liteRtLmUrlDraft by remember { mutableStateOf(LiteRtLmModelCatalog.presets.first().url) }
    var liteRtLmFilenameDraft by remember { mutableStateOf(LiteRtLmModelCatalog.presets.first().filename) }
    var mujocoUrlDraft by remember(settings.mujocoBridgeUrl) { mutableStateOf(settings.mujocoBridgeUrl) }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Helios Connections & Out-of-Band Wallet",
                style = MaterialTheme.typography.headlineMedium
            )

            // 1. Out-of-Band Tink API Wallet
            ConnectionSectionCard(
                title = "Tink Hardware API Wallet",
                statusLabel = "${vaultSlots.count { it.isConfigured }}/${vaultSlots.size} SEALED",
                statusColor = VaultIndigo,
                icon = Icons.Rounded.Key
            ) {
                Text(
                    text = "Keys encrypt into Tink + Android Keystore DataStore. LLM prompts only see `vault://...` handles; AuthWalletInterceptor injects Bearer tokens at the HTTP edge.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                vaultSlots.forEach { slot ->
                    var keyDraft by remember(slot.alias) { mutableStateOf("") }
                    Surface(
                        color = if (slot.isConfigured) VaultIndigoBg else SurfaceCard,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(slot.label, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (slot.isConfigured) "${slot.alias} (${slot.maskedSuffix})" else "${slot.alias} · Empty",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (slot.isConfigured) VerifiedEmerald else TextSecondary
                                    )
                                }
                                if (slot.isConfigured) {
                                    IconButton(onClick = { onRemoveVaultSecret(slot.alias) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${slot.label}",
                                            tint = QuarantineCrimson
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = keyDraft,
                                    onValueChange = { keyDraft = it },
                                    placeholder = { Text("Paste secret (never logged)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("vault_input_${slot.alias}")
                                )
                                Button(
                                    onClick = {
                                        onSaveVaultSecret(slot.alias, keyDraft)
                                        keyDraft = ""
                                    },
                                    enabled = keyDraft.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = VaultIndigo),
                                    modifier = Modifier.testTag("vault_save_${slot.alias}")
                                ) {
                                    Text("Seal")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Ollama Local & Cloud
            ConnectionSectionCard(
                title = "Hydrogen · Ollama Local & Cloud",
                statusLabel = if (ollamaHealth.reachable) {
                    "ONLINE ${ollamaHealth.latencyMs}ms"
                } else {
                    ollamaMode.name
                },
                statusColor = if (ollamaHealth.reachable) VerifiedEmerald else SecondaryAzure,
                icon = Icons.Rounded.Memory
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = ollamaMode == OllamaEndpointMode.LOCAL,
                        onClick = { ollamaMode = OllamaEndpointMode.LOCAL },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Local / LAN") }
                    SegmentedButton(
                        selected = ollamaMode == OllamaEndpointMode.CLOUD,
                        onClick = { ollamaMode = OllamaEndpointMode.CLOUD },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Ollama Cloud") }
                }

                Spacer(Modifier.height(10.dp))
                if (ollamaMode == OllamaEndpointMode.LOCAL) {
                    OutlinedTextField(
                        value = ollamaUrl,
                        onValueChange = { ollamaUrl = it },
                        label = { Text("Local Ollama Host (No Auth)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ollama_url_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ollamaModel,
                        onValueChange = { ollamaModel = it },
                        label = { Text("Local Model Tag") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ollama_model_input")
                    )
                    if (ollamaHealth.models.isNotEmpty() && !ollamaHealth.isCloud) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ollamaHealth.models.take(8).forEach { m ->
                                FilterChip(
                                    selected = ollamaModel == m.name,
                                    onClick = { ollamaModel = m.name },
                                    label = { Text(m.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onProbeOllama(ollamaUrl, false) },
                            modifier = Modifier.testTag("probe_ollama_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Discover")
                        }
                        Button(
                            onClick = {
                                onSaveOllamaCloud(OllamaEndpointMode.LOCAL, ollamaCloudUrl, ollamaCloudModel)
                                onSaveOllama(ollamaUrl, ollamaModel)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            modifier = Modifier.testTag("save_ollama_button")
                        ) {
                            Text("Save Local")
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = ollamaCloudUrl,
                        onValueChange = { ollamaCloudUrl = it },
                        label = { Text("Ollama Cloud API URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ollamaCloudModel,
                        onValueChange = { ollamaCloudModel = it },
                        label = { Text("Cloud Model (e.g. gemma4:31b)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    val liveCloudTags = if (ollamaHealth.isCloud) ollamaHealth.models.map { it.name } else emptyList()
                    val cloudCandidates = (liveCloudTags + PhysarumRegistry.nov2026CloudPresets).distinct()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        cloudCandidates.forEach { tag ->
                            FilterChip(
                                selected = ollamaCloudModel == tag,
                                onClick = { ollamaCloudModel = tag },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onProbeOllama(ollamaCloudUrl, true) }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Probe Cloud")
                        }
                        Button(
                            onClick = { onSaveOllamaCloud(OllamaEndpointMode.CLOUD, ollamaCloudUrl, ollamaCloudModel) },
                            colors = ButtonDefaults.buttonColors(containerColor = SecondaryAzure)
                        ) {
                            Text("Save Cloud Mode")
                        }
                    }
                }
                if (!ollamaHealth.error.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(ollamaHealth.error, style = MaterialTheme.typography.bodySmall, color = QuarantineCrimson)
                }
            }

            // 3. Gemini CarbonDeep (Firebase AI Logic)
            ConnectionSectionCard(
                title = "Carbon · Gemini AI Logic",
                statusLabel = "APP CHECK ACTIVE",
                statusColor = AccentPeach,
                icon = Icons.Rounded.Cloud
            ) {
                Text(
                    text = "Escalation tier powered by Firebase AI Logic with App Check attestation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("gemini-4-hydrogen", "gemini-4-carbon").forEach { modelId ->
                        FilterChip(
                            selected = settings.geminiModel == modelId,
                            onClick = { onSelectGeminiModel(modelId) },
                            label = { Text(modelId) }
                        )
                    }
                }
            }

            // 4. Voice & Budgets
            ConnectionSectionCard(
                title = "Voice LAN Endpoint & Lease Budgets",
                statusLabel = "${settings.defaultStepBudget} STEPS · ${settings.defaultWallClockSec}s",
                statusColor = PrimaryTeal,
                icon = Icons.Rounded.RecordVoiceOver
            ) {
                OutlinedTextField(
                    value = vibeVoiceUrl,
                    onValueChange = { vibeVoiceUrl = it },
                    label = { Text("VibeVoice-Realtime LAN URL (Optional)") },
                    placeholder = { Text("http://192.168.1.50:8080/tts") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onSaveVibeVoiceUrl(vibeVoiceUrl) },
                    colors = ButtonDefaults.buttonColors(containerColor = SecondaryAzure)
                ) {
                    Text("Save Voice Endpoint")
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stepBudgetText,
                        onValueChange = { stepBudgetText = it.filter(Char::isDigit) },
                        label = { Text("Max Steps") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tokenBudgetText,
                        onValueChange = { tokenBudgetText = it.filter(Char::isDigit) },
                        label = { Text("Token Cap") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ttlSecText,
                        onValueChange = { ttlSecText = it.filter(Char::isDigit) },
                        label = { Text("TTL (sec)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = {
                    onSaveBudgets(
                        stepBudgetText.toIntOrNull() ?: 8,
                        tokenBudgetText.toIntOrNull() ?: 8000,
                        ttlSecText.toIntOrNull() ?: 120
                    )
                }) {
                    Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Hard Budgets")
                }
            }

            // 5. Remote Companion Computer Bridge
            ConnectionSectionCard(
                title = "Remote Companion Bridge",
                statusLabel = if (remoteHealth.online) "ONLINE · ${remoteHealth.hostname}" else "STANDBY",
                statusColor = if (remoteHealth.online) VerifiedEmerald else TextSecondary,
                icon = Icons.Rounded.Computer
            ) {
                OutlinedTextField(
                    value = bridgeUrl,
                    onValueChange = { bridgeUrl = it },
                    label = { Text("Bridge HTTP Endpoint") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_url_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = bridgeToken,
                    onValueChange = { bridgeToken = it },
                    label = { Text("Bearer Token (Optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bridge_token_input")
                )
                if (!remoteHealth.error.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(remoteHealth.error, style = MaterialTheme.typography.bodySmall, color = QuarantineCrimson)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPingRemoteBridge) { Text("Ping Health") }
                    Button(
                        onClick = { onSaveRemoteBridge(bridgeUrl, bridgeToken) },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        modifier = Modifier.testTag("save_bridge_button")
                    ) { Text("Save Bridge") }
                }
            }

            // 6. Google OAuth Workspace Layers
            ConnectionSectionCard(
                title = "Google OAuth · Drive, Gmail & Calendar",
                statusLabel = if (googleAuthState.isWorkspaceConnected) "AUTHORIZED" else "DISCONNECTED",
                statusColor = if (googleAuthState.isWorkspaceConnected) VerifiedEmerald else VaultIndigo,
                icon = Icons.Rounded.AccountCircle
            ) {
                if (googleAuthState.signedInEmail.isNotBlank()) {
                    Text(
                        text = "Account: ${googleAuthState.signedInEmail}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VerifiedEmerald
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = "Scopes: Drive (Read & File Convert), Gmail (Read & Draft), Calendar (Read & Events), Profile",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (!googleAuthState.lastError.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(googleAuthState.lastError, style = MaterialTheme.typography.bodySmall, color = QuarantineCrimson)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onConnectGoogle,
                        enabled = !googleAuthState.isAuthorizing,
                        colors = ButtonDefaults.buttonColors(containerColor = VaultIndigo),
                        modifier = Modifier.testTag("connect_google_oauth_button")
                    ) {
                        if (googleAuthState.isAuthorizing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                        } else if (googleAuthState.isWorkspaceConnected) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (googleAuthState.isWorkspaceConnected) "Re-Authorize Layers" else "Connect Google OAuth")
                    }
                    if (googleAuthState.isWorkspaceConnected || googleAuthState.signedInEmail.isNotBlank()) {
                        TextButton(onClick = onDisconnectGoogle) { Text("Disconnect") }
                    }
                }
            }

            // 7. Dynamic Physarum Specialist Fleet
            ConnectionSectionCard(
                title = "Physarum Specialist Fleet",
                statusLabel = "${modelTubes.count { it.enabled }}/${modelTubes.size} TUBES",
                statusColor = PrimaryTeal,
                icon = Icons.Rounded.Hub
            ) {
                Text(
                    text = "Conductance adapts automatically after every BLAKE3 Delta Assert PASS/FAIL. Ring-0 Goalkeepers ($$$$) stay locked until viscosity >= 0.80 or 2 consecutive lower-tier failures.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                modelTubes.forEach { tube ->
                    val isPinned = settings.routingOverride == RoutingOverride.PIN_SPECIALIST &&
                        (settings.pinnedTubeId == tube.id || settings.pinnedModelId.equals(tube.modelId, ignoreCase = true))
                    val tierColor = when {
                        tube.costTier >= 4 -> AccentPeach
                        tube.costTier == 2 -> VaultIndigo
                        else -> PrimaryTeal
                    }
                    Surface(
                        color = if (isPinned) TealContainer.copy(alpha = 0.35f) else SurfaceCard,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, if (isPinned) PrimaryTeal else HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("physarum_tube_${tube.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${tube.specialistRole} [${tube.costLabel}]",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tierColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${tube.modelId} · ${tube.providerKind} · ${tube.avgLatencyMs}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = isPinned,
                                        onClick = { onPinModelTube(tube) },
                                        label = {
                                            Text(
                                                text = if (isPinned) "Pinned" else "Pin",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.testTag("pin_tube_${tube.id}")
                                    )
                                    IconButton(onClick = { onResetModelTube(tube.id) }) {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = "Reset conductance for ${tube.modelId}",
                                            tint = SecondaryAzure,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Switch(
                                        checked = tube.enabled,
                                        onCheckedChange = { onToggleModelTube(tube.id, it) }
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (tube.conductance / 2.2f).coerceIn(0.05f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp),
                                color = if (tube.consecutiveFailures >= 2) QuarantineCrimson else tierColor,
                                trackColor = SurfaceContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Cond: ${"%.2f".format(tube.conductance)} · Caps: ${tube.capabilitiesCsv}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "PASS ${tube.passCount} / FAIL ${tube.failureCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (tube.failureCount > 0) AccentPeach else VerifiedEmerald
                                )
                            }
                        }
                    }
                }
            }

            // 8. EmbeddingGemma 2 (LiteRT On-Device Weights)
            ConnectionSectionCard(
                title = "EmbeddingGemma 2 · LiteRT (256-D MRL)",
                statusLabel = if (liteRtStatus.modelInstalled) "LOCAL .TFLITE" else "FALLBACK ACTIVE",
                statusColor = if (liteRtStatus.modelInstalled) VerifiedEmerald else SecondaryAzure,
                icon = Icons.Rounded.AutoGraph
            ) {
                Text(
                    text = liteRtStatus.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (liteRtStatus.modelInstalled) VerifiedEmerald else TextSecondary
                )
                if (liteRtStatus.isDownloading) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { liteRtStatus.downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = PrimaryTeal
                    )
                }
                if (!liteRtStatus.error.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = liteRtStatus.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = QuarantineCrimson
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "HuggingFace LiteRT Presets (select to fill or download):",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmbeddingGemmaCatalog.presets.forEach { preset ->
                        FilterChip(
                            selected = liteRtUrlDraft == preset.url,
                            onClick = { liteRtUrlDraft = preset.url },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                val hasHfToken = vaultSlots.any { it.alias == VaultAliases.HUGGINGFACE_TOKEN && it.isConfigured }
                if (!hasHfToken) {
                    var hfTokenDraft by remember { mutableStateOf("") }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = hfTokenDraft,
                            onValueChange = { hfTokenDraft = it },
                            label = { Text("HuggingFace Token (for gated Gemma terms)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onSaveVaultSecret(VaultAliases.HUGGINGFACE_TOKEN, hfTokenDraft)
                                hfTokenDraft = ""
                            },
                            enabled = hfTokenDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = VaultIndigo)
                        ) {
                            Text("Seal HF")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = liteRtUrlDraft,
                    onValueChange = { liteRtUrlDraft = it },
                    label = { Text("EmbeddingGemma 2 .tflite HTTPS URL") },
                    placeholder = { Text("https://.../EmbeddingGemma-300M_seq256.tflite") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("litert_url_input")
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onDownloadLiteRtModel(liteRtUrlDraft)
                        },
                        enabled = liteRtUrlDraft.isNotBlank() && !liteRtStatus.isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        modifier = Modifier.testTag("litert_download_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download .tflite")
                    }
                    OutlinedButton(
                        onClick = onPickLiteRtModelFile,
                        enabled = !liteRtStatus.isDownloading,
                        modifier = Modifier.testTag("litert_import_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import File")
                    }
                    if (liteRtStatus.modelInstalled) {
                        OutlinedButton(onClick = onDeleteLiteRtModel) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove", color = QuarantineCrimson)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = SurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Play AI Delivery · ${playAiPackStatus.availability.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (playAiPackStatus.availability == PlayAiPackAvailability.INSTALLED) VerifiedEmerald else PrimaryTeal
                            )
                            OutlinedButton(
                                onClick = onCheckPlayAiPack,
                                modifier = Modifier.testTag("check_play_ai_pack_button")
                            ) {
                                Text("Check Play Pack")
                            }
                        }
                        if (playAiPackStatus.availability == PlayAiPackAvailability.DOWNLOADING) {
                            LinearProgressIndicator(
                                progress = { playAiPackStatus.progressFraction },
                                modifier = Modifier.fillMaxWidth(),
                                color = PrimaryTeal
                            )
                        }
                        Text(
                            text = playAiPackStatus.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = EmbeddingGemmaCatalog.AICORE_CLARIFICATION,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // 8B. Tier 4 On-Device Text LLM (AICore Gemini Nano + LiteRT-LM Gemma 3 1B Fallback)
            ConnectionSectionCard(
                title = "Tier 4 · On-Device Text LLM (Offline Retrieval)",
                statusLabel = when {
                    onDeviceLlmStatus.aicoreStatus == AicoreNanoAvailability.AVAILABLE -> "AICORE NANO READY"
                    onDeviceLlmStatus.litertLmInstalled -> "LITERT-LM READY"
                    else -> "NEEDS MODEL"
                },
                statusColor = if (onDeviceLlmStatus.isAnyOnDeviceReady) VerifiedEmerald else AccentPeach,
                icon = Icons.Rounded.Memory
            ) {
                Text(
                    text = "Offline Atomic Fact Retriever & low-viscosity summarizer (maxMutations = 0). Queries Ring-1, Anchors, Skills & /workspace first — refuses frozen-weight answers when 0 facts match.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = SurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Primary · ${onDeviceLlmStatus.aicoreStatus.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (onDeviceLlmStatus.aicoreStatus == AicoreNanoAvailability.AVAILABLE) VerifiedEmerald else SecondaryAzure
                                )
                                Text(
                                    text = onDeviceLlmStatus.aicoreDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = onPrepareGeminiNano,
                                modifier = Modifier.testTag("prepare_gemini_nano_button")
                            ) {
                                Text(
                                    if (onDeviceLlmStatus.aicoreStatus == AicoreNanoAvailability.AVAILABLE) "Warmup" else "Prepare Nano"
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Fallback · LiteRT-LM (Gemma 3 1B 4-bit ~555 MB, NOT MediaPipe):",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = onDeviceLlmStatus.statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (onDeviceLlmStatus.litertLmInstalled) VerifiedEmerald else TextSecondary
                )
                if (onDeviceLlmStatus.isDownloading) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { onDeviceLlmStatus.downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = PrimaryTeal
                    )
                }
                if (!onDeviceLlmStatus.error.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = onDeviceLlmStatus.error,
                        style = MaterialTheme.typography.labelSmall,
                        color = QuarantineCrimson
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiteRtLmModelCatalog.presets.forEach { preset ->
                        FilterChip(
                            selected = liteRtLmUrlDraft == preset.url,
                            onClick = {
                                liteRtLmUrlDraft = preset.url
                                liteRtLmFilenameDraft = preset.filename
                            },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = liteRtLmUrlDraft,
                    onValueChange = { liteRtLmUrlDraft = it },
                    label = { Text("LiteRT-LM .litertlm HTTPS URL") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("litertlm_url_input")
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onDownloadLiteRtLmModel(liteRtLmUrlDraft, liteRtLmFilenameDraft) },
                        enabled = liteRtLmUrlDraft.isNotBlank() && !onDeviceLlmStatus.isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                        modifier = Modifier.testTag("litertlm_download_button")
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download .litertlm")
                    }
                    OutlinedButton(
                        onClick = onPickLiteRtLmModelFile,
                        enabled = !onDeviceLlmStatus.isDownloading,
                        modifier = Modifier.testTag("litertlm_import_button")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import .litertlm")
                    }
                    if (onDeviceLlmStatus.litertLmInstalled) {
                        OutlinedButton(onClick = onDeleteLiteRtLmModel) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove", color = QuarantineCrimson)
                        }
                    }
                }
            }

            // 9. Zero-Tunnel SO-ARM101 MuJoCo Bridge (Cloud wss:// or LAN mDNS)
            ConnectionSectionCard(
                title = "SO-ARM101 MuJoCo Bridge",
                statusLabel = if (mujocoStatus.connected) "CONNECTED" else "CLOUD / mDNS",
                statusColor = if (mujocoStatus.connected) VerifiedEmerald else SecondaryAzure,
                icon = Icons.Rounded.Hub
            ) {
                Text(
                    text = "Works without localhost tunnels: auto-discovers LAN MuJoCo servers via mDNS (_helios-mujoco._tcp) or connects over cloud wss:// behind the 500ms Monte Carlo safety gate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = mujocoStatus.lastMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (mujocoStatus.connected) VerifiedEmerald else TextSecondary
                )
                if (mujocoStatus.discoveredEndpoints.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        mujocoStatus.discoveredEndpoints.forEach { ep ->
                            FilterChip(
                                selected = mujocoStatus.activeUrl == ep.wsUrl,
                                onClick = {
                                    mujocoUrlDraft = ep.wsUrl
                                    onConnectMujocoBridge(ep.wsUrl)
                                },
                                label = { Text("${ep.serviceName} (${ep.host}:${ep.port})", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mujocoUrlDraft,
                    onValueChange = { mujocoUrlDraft = it },
                    label = { Text("Cloud wss:// or LAN ws:// URL") },
                    placeholder = { Text("wss://mujoco-sim.example.com/ws") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connections_mujoco_url_input")
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onStartMujocoDiscovery,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connections_mujoco_scan_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (mujocoStatus.discovering) "Scanning…" else "Scan mDNS", maxLines = 1)
                    }
                    if (mujocoStatus.connected) {
                        OutlinedButton(
                            onClick = onDisconnectMujocoBridge,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Disconnect", color = QuarantineCrimson, maxLines = 1)
                        }
                    } else {
                        Button(
                            onClick = { onConnectMujocoBridge(mujocoUrlDraft) },
                            enabled = mujocoUrlDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connections_mujoco_connect_btn")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Connect", maxLines = 1)
                        }
                    }
                }
            }

            HorizontalDivider(color = HairlineBorder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenOnboardingWizard,
                    modifier = Modifier.testTag("replay_wizard_button")
                ) {
                    Text("Replay Provisioning Wizard")
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun JitVaultKeyDialog(
    prompt: PendingVaultKeyPrompt,
    onSaveAndResume: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var secretDraft by remember(prompt.vaultAlias) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        title = { Text("Vault Key Required: ${prompt.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = PeachContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Helios paused cleanly at its checkpoint before firing an authenticated request for `${prompt.vaultAlias}`. Paste your key below to seal it in Tink Keystore DataStore and resume without exposing it to LLM chat history.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = secretDraft,
                    onValueChange = { secretDraft = it },
                    label = { Text("API Key (${prompt.vaultAlias})") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveAndResume(secretDraft) },
                enabled = secretDraft.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
            ) {
                Text("Seal Key & Resume")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Stay Paused") }
        }
    )
}

@Composable
private fun ConnectionSectionCard(
    title: String,
    statusLabel: String,
    statusColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        color = SurfaceContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                Surface(
                    color = TealContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.extraSmall
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
