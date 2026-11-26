package com.example.ui.components

import android.media.audiofx.AcousticEchoCanceler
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.helios.ai.AicoreNanoAvailability
import com.example.helios.ai.LiteRtLmModelCatalog
import com.example.helios.ai.OnDeviceLlmStatus
import com.example.helios.data.HeliosSettings
import com.example.helios.google.GoogleAuthState
import com.example.helios.security.VaultAliases
import com.example.helios.security.VaultSlotMeta
import com.example.helios.sensory.EmbeddingGemmaCatalog
import com.example.helios.sensory.HardwareProprioception
import com.example.helios.sensory.LiteRtModelStatus
import com.example.helios.sensory.ModelHydrationProgress
import com.example.helios.sensory.PlayAiPackStatus
import com.example.ui.BootstrapWizardState
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PeachContainer
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg

/**
 * 4-Step Zero-Friction Self-Provisioning Onboarding Wizard with Commander Data
 * live diagnostic checklist.
 */
@Composable
fun HeliosBootstrapWizardDialog(
    state: BootstrapWizardState,
    settings: HeliosSettings,
    telemetry: HardwareProprioception,
    vaultSlots: List<VaultSlotMeta>,
    googleAuthState: GoogleAuthState,
    liteRtStatus: LiteRtModelStatus,
    onDeviceLlmStatus: OnDeviceLlmStatus = OnDeviceLlmStatus(),
    playAiPackStatus: PlayAiPackStatus = PlayAiPackStatus(),
    hydrationProgress: ModelHydrationProgress,
    hasMicPermission: Boolean,
    onStepSelected: (Int) -> Unit,
    onSaveVaultSecret: (alias: String, secret: String) -> Unit,
    onProbeLanOllama: (lanUrl: String) -> Unit,
    onConnectGoogle: () -> Unit,
    onQueueHydrationUrl: (url: String) -> Unit,
    onCheckPlayAiPack: () -> Unit = {},
    onImportTflitePicker: () -> Unit,
    onPrepareGeminiNano: () -> Unit = {},
    onDownloadLiteRtLmPreset: (url: String, filename: String) -> Unit = { _, _ -> },
    onImportLitertLmPicker: () -> Unit = {},
    onRequestMicAndNotifications: () -> Unit,
    onCalibrateAndSpeak: () -> Unit,
    onDismissOrComplete: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissOrComplete,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = SurfaceCard,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Helios Self-Provisioning",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            "Step ${state.currentStep + 1} of 4 · Commander Data Diagnostic",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryTeal
                        )
                    }
                    TextButton(
                        onClick = onDismissOrComplete,
                        modifier = Modifier.testTag("wizard_skip_button")
                    ) {
                        Text("Skip")
                    }
                }

                LinearProgressIndicator(
                    progress = { (state.currentStep + 1) / 4f },
                    color = PrimaryTeal,
                    trackColor = SurfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                )

                when (state.currentStep) {
                    0 -> Step1GenesisChecklist(state, telemetry)
                    1 -> Step2KeyVaultSetup(
                        state = state,
                        settings = settings,
                        vaultSlots = vaultSlots,
                        googleAuthState = googleAuthState,
                        onSaveVaultSecret = onSaveVaultSecret,
                        onProbeLanOllama = onProbeLanOllama,
                        onConnectGoogle = onConnectGoogle
                    )
                    2 -> Step3ModelAndStarters(
                        state = state,
                        liteRtStatus = liteRtStatus,
                        onDeviceLlmStatus = onDeviceLlmStatus,
                        playAiPackStatus = playAiPackStatus,
                        hydrationProgress = hydrationProgress,
                        onQueueHydrationUrl = onQueueHydrationUrl,
                        onCheckPlayAiPack = onCheckPlayAiPack,
                        onImportTflitePicker = onImportTflitePicker,
                        onPrepareGeminiNano = onPrepareGeminiNano,
                        onDownloadLiteRtLmPreset = onDownloadLiteRtLmPreset,
                        onImportLitertLmPicker = onImportLitertLmPicker
                    )
                    else -> Step4VoiceCalibration(
                        state = state,
                        hasMicPermission = hasMicPermission,
                        onRequestMicAndNotifications = onRequestMicAndNotifications,
                        onCalibrateAndSpeak = onCalibrateAndSpeak
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (state.currentStep > 0) {
                        OutlinedButton(onClick = { onStepSelected(state.currentStep - 1) }) {
                            Text("Back")
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (state.currentStep < 3) {
                        Button(
                            onClick = { onStepSelected(state.currentStep + 1) },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            modifier = Modifier.testTag("wizard_next_button")
                        ) {
                            Text("Continue")
                        }
                    } else {
                        Button(
                            onClick = onDismissOrComplete,
                            colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                            modifier = Modifier.testTag("wizard_finish_button")
                        ) {
                            Text("Launch Helios Console")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step1GenesisChecklist(
    state: BootstrapWizardState,
    telemetry: HardwareProprioception
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Step 1 — Hardware & Workspace Genesis", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        DiagnosticCheckRow(
            ok = state.foldersReady,
            title = "/workspace/{inbox,artifacts,models,skills,staging}",
            detail = if (state.foldersReady) "Sandboxed AgentFileSystem ready (<500ms)" else "Initializing..."
        )
        DiagnosticCheckRow(
            ok = state.anchorsSeeded,
            title = "AnchorBank(256d) Reflex Vectors",
            detail = if (state.anchorsSeeded) "Default reflex & hydrogen centroids indexed" else "Seeding..."
        )
        DiagnosticCheckRow(
            ok = true,
            title = "Live Hardware Proprioception",
            detail = "${telemetry.cpuCores} cores · ${telemetry.totalRamMb}MB RAM · bat ${telemetry.batteryPct}% · AEC ${if (AcousticEchoCanceler.isAvailable()) "HW OK" else "SW"} · ${telemetry.availableStorageMb}MB free"
        )
        DiagnosticCheckRow(
            ok = state.genesisCid.isNotBlank(),
            title = "TriMerkle Ring 0 Genesis Seal",
            detail = if (state.genesisCid.isNotBlank()) "cid:${state.genesisCid}" else "Sealing genesis vertex..."
        )
    }
}

@Composable
private fun Step2KeyVaultSetup(
    state: BootstrapWizardState,
    settings: HeliosSettings,
    vaultSlots: List<VaultSlotMeta>,
    googleAuthState: GoogleAuthState,
    onSaveVaultSecret: (String, String) -> Unit,
    onProbeLanOllama: (String) -> Unit,
    onConnectGoogle: () -> Unit
) {
    var geminiOptionalKey by remember { mutableStateOf("") }
    var showGeminiOverride by remember { mutableStateOf(false) }
    var ollamaCloudKey by remember { mutableStateOf("") }
    var lanUrl by remember { mutableStateOf(settings.ollamaUrl) }

    val hasOllamaCloud = vaultSlots.firstOrNull { it.alias == VaultAliases.OLLAMA_CLOUD }?.isConfigured == true
    val hasOptionalGemini = vaultSlots.firstOrNull { it.alias == VaultAliases.GEMINI_CARBON }?.isConfigured == true

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Step 2 — Out-of-Band Key Vault (SecurityVault)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

        // Gemini: Firebase AI Auto-Ready + Optional Override Slot
        Surface(color = VerifiedEmeraldBg, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.4f))) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VerifiedEmerald, modifier = Modifier.size(18.dp))
                    Text("Gemini 4 & Live: Auto-Ready via Firebase AI", style = MaterialTheme.typography.labelLarge, color = VerifiedEmerald)
                }
                Text("App Check active. No API key required for gemini-4-hydrogen, gemini-4-carbon, or Gemini Live.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                TextButton(onClick = { showGeminiOverride = !showGeminiOverride }) {
                    Text(if (hasOptionalGemini) "Optional vault://gemini_carbon sealed (Edit)" else "+ Add optional custom key in SecurityVault")
                }
                if (showGeminiOverride) {
                    OutlinedTextField(
                        value = geminiOptionalKey,
                        onValueChange = { geminiOptionalKey = it },
                        label = { Text("Optional Gemini Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (geminiOptionalKey.isNotBlank()) {
                                onSaveVaultSecret(VaultAliases.GEMINI_CARBON, geminiOptionalKey)
                                geminiOptionalKey = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                    ) { Text("Seal in Tink Vault") }
                }
            }
        }

        // Ollama Cloud + LAN Probe
        Surface(
            color = if (hasOllamaCloud) VerifiedEmeraldBg else PeachContainer,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = if (hasOllamaCloud) VerifiedEmerald else AccentPeach, modifier = Modifier.size(18.dp))
                    Text(
                        if (hasOllamaCloud) "Ollama Cloud Vault Ready" else "Ollama Cloud Key & LAN (:11434)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
                OutlinedTextField(
                    value = ollamaCloudKey,
                    onValueChange = { ollamaCloudKey = it },
                    label = { Text(if (hasOllamaCloud) "Replace vault://ollama_cloud key" else "Ollama Cloud API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (ollamaCloudKey.isNotBlank()) {
                                onSaveVaultSecret(VaultAliases.OLLAMA_CLOUD, ollamaCloudKey)
                                ollamaCloudKey = ""
                            }
                        },
                        enabled = ollamaCloudKey.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                    ) { Text("Seal Key") }
                }
                OutlinedTextField(
                    value = lanUrl,
                    onValueChange = { lanUrl = it },
                    label = { Text("Workstation LAN Ollama (:11434)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onProbeLanOllama(lanUrl) }) {
                        Text("Probe :11434")
                    }
                    Text(state.lanProbeStatus, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
            }
        }

        // Google Workspace OAuth
        Surface(
            color = if (googleAuthState.isWorkspaceConnected) VerifiedEmeraldBg else SurfaceContainer,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (googleAuthState.isWorkspaceConnected) "Google Workspace Authorized" else "Google Workspace OAuth",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Text(
                        googleAuthState.signedInEmail.ifBlank { "Calendar, Drive Sheets/Docs & Gmail scopes" },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Button(
                    onClick = onConnectGoogle,
                    colors = ButtonDefaults.buttonColors(containerColor = SecondaryAzure)
                ) {
                    Text(if (googleAuthState.isWorkspaceConnected) "Connected" else "Sign In")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Step3ModelAndStarters(
    state: BootstrapWizardState,
    liteRtStatus: LiteRtModelStatus,
    onDeviceLlmStatus: OnDeviceLlmStatus,
    playAiPackStatus: PlayAiPackStatus,
    hydrationProgress: ModelHydrationProgress,
    onQueueHydrationUrl: (String) -> Unit,
    onCheckPlayAiPack: () -> Unit,
    onImportTflitePicker: () -> Unit,
    onPrepareGeminiNano: () -> Unit,
    onDownloadLiteRtLmPreset: (String, String) -> Unit,
    onImportLitertLmPicker: () -> Unit
) {
    var modelUrl by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Step 3 — Background Model & Starter Skills", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

        DiagnosticCheckRow(
            ok = state.starterSkillsUnpacked >= 3,
            title = "Starter SKILL.md Packs Unpacked (${state.starterSkillsUnpacked}/3)",
            detail = "Shop Tool Audit · Calendar & Daily Briefing · Artifact & Table Publisher"
        )

        Surface(
            color = SurfaceContainer,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = PrimaryTeal, modifier = Modifier.size(18.dp))
                    Text(
                        if (liteRtStatus.modelInstalled) "EmbeddingGemma 2 TFL3 Ready" else "WorkManager EmbeddingGemma 2 Hydration",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
                Text(
                    if (liteRtStatus.modelInstalled) liteRtStatus.statusDetail else hydrationProgress.stateLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (hydrationProgress.active) {
                    LinearProgressIndicator(
                        progress = { hydrationProgress.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    "HuggingFace LiteRT Presets (sideloaded APK):",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EmbeddingGemmaCatalog.presets.forEach { preset ->
                        FilterChip(
                            selected = modelUrl == preset.url,
                            onClick = { modelUrl = preset.url },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = modelUrl,
                    onValueChange = { modelUrl = it },
                    label = { Text("Optional .tflite Direct URL (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { onQueueHydrationUrl(modelUrl) }) {
                        Text("Queue WorkManager")
                    }
                    OutlinedButton(onClick = onImportTflitePicker) {
                        Text("Pick Local .tflite")
                    }
                    OutlinedButton(onClick = onCheckPlayAiPack) {
                        Text("Check Play Pack")
                    }
                }
                Text(
                    text = "${playAiPackStatus.availability.label}: ${playAiPackStatus.detail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        Surface(
            color = if (onDeviceLlmStatus.isAnyOnDeviceReady) VerifiedEmeraldBg else SurfaceContainer,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tier 4 On-Device Retrieval (Nano -> Gemma 3 1B LiteRT-LM)",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (onDeviceLlmStatus.isAnyOnDeviceReady) VerifiedEmerald else TextPrimary
                )
                Text(
                    text = "AICore: ${onDeviceLlmStatus.aicoreStatus.label} · LiteRT-LM: ${if (onDeviceLlmStatus.litertLmInstalled) onDeviceLlmStatus.litertLmModelName else "Not installed"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                if (onDeviceLlmStatus.isDownloading) {
                    LinearProgressIndicator(
                        progress = { onDeviceLlmStatus.downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = onPrepareGeminiNano) {
                        Text(if (onDeviceLlmStatus.aicoreStatus == AicoreNanoAvailability.AVAILABLE) "Nano Warmup" else "Prepare AICore Nano")
                    }
                    val gemmaPreset = LiteRtLmModelCatalog.presets.first()
                    OutlinedButton(
                        onClick = { onDownloadLiteRtLmPreset(gemmaPreset.url, gemmaPreset.filename) },
                        enabled = !onDeviceLlmStatus.isDownloading
                    ) {
                        Text("Download Gemma 3 1B")
                    }
                    OutlinedButton(
                        onClick = onImportLitertLmPicker,
                        enabled = !onDeviceLlmStatus.isDownloading
                    ) {
                        Text("Pick .litertlm")
                    }
                }
            }
        }
    }
}

@Composable
private fun Step4VoiceCalibration(
    state: BootstrapWizardState,
    hasMicPermission: Boolean,
    onRequestMicAndNotifications: () -> Unit,
    onCalibrateAndSpeak: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Step 4 — Voice Calibration & Live Handshake", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

        DiagnosticCheckRow(
            ok = hasMicPermission,
            title = "Microphone & Notification Permissions",
            detail = if (hasMicPermission) "RECORD_AUDIO granted for foreground AEC/VAD" else "Tap below to grant Mic + Notifications"
        )

        if (!hasMicPermission) {
            OutlinedButton(
                onClick = onRequestMicAndNotifications,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Grant Mic & Notifications")
            }
        }

        Surface(
            color = SurfaceContainer,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = SecondaryAzure, modifier = Modifier.size(18.dp))
                    Text(
                        "Noise Floor: ${"%.2f".format(state.calibratedNoiseFloor)} · VAD Threshold: ${"%.2f".format(state.calibratedThreshold)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
                if (state.isCalibratingMic) {
                    LinearProgressIndicator(
                        progress = { state.calibrationProgress },
                        color = SecondaryAzure,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Button(
                    onClick = onCalibrateAndSpeak,
                    enabled = !state.isCalibratingMic,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.fillMaxWidth().testTag("wizard_calibrate_voice_btn")
                ) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.isCalibratingMic) "Sampling Ambient Noise (1.5s)…" else "Calibrate Mic (1.5s) & Speak Readiness")
                }
            }
        }

        if (state.commanderReportText.isNotBlank()) {
            Surface(
                color = VerifiedEmeraldBg,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    state.commanderReportText,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun DiagnosticCheckRow(
    ok: Boolean,
    title: String,
    detail: String
) {
    Surface(
        color = if (ok) VerifiedEmeraldBg else SurfaceContainer,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, if (ok) VerifiedEmerald.copy(alpha = 0.35f) else HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.HourglassTop,
                contentDescription = null,
                tint = if (ok) VerifiedEmerald else AccentPeach,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Text(detail, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}
