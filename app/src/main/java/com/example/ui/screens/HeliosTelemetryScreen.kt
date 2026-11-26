package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.example.R
import com.example.helios.data.AnchorBankEntity
import com.example.helios.data.AnchorKind
import com.example.helios.data.ExecutionCheckpointEntity
import com.example.helios.data.RoutingAuditEntity
import com.example.helios.data.SubstrateSnapshot
import com.example.helios.data.VaultSnapshotEntity
import com.example.helios.security.BootHealthState
import com.example.helios.security.CutoverDomainAttestation
import com.example.helios.security.EdgeGaugeSnapshot
import com.example.helios.security.EdgeGaugeStatus
import com.example.helios.security.GateCoverageState
import com.example.helios.security.ProvenanceVerificationResult
import com.example.helios.security.VaultChainStatus
import com.example.helios.ai.ModelLabUiState
import com.example.helios.ai.OnDeviceLlmStatus
import com.example.helios.ai.OnDeviceReadinessSummary
import com.example.helios.sensory.GemmaJudgmentRecord
import com.example.helios.sensory.HardwareProprioception
import com.example.helios.sensory.JudgmentRoute
import com.example.helios.sensory.LiteRtModelStatus
import com.example.ui.components.OnDeviceModelLabCard
import com.example.helios.substrate.BlobEnvelope
import com.example.helios.substrate.CRT_LANES
import com.example.helios.substrate.CrtTuneStatus
import com.example.helios.substrate.DiffusiveSynapse
import com.example.helios.substrate.FieldMatch
import com.example.helios.substrate.ImmuneStatus
import com.example.helios.substrate.PhenoTrait
import com.example.helios.substrate.ReflexHitRecord
import com.example.ui.InspectedBlobState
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
import kotlin.math.abs

@Composable
fun HeliosTelemetryScreen(
    snapshot: SubstrateSnapshot,
    crtStatus: CrtTuneStatus,
    crtThreshold: Float,
    telemetry: HardwareProprioception,
    reflexHits: List<ReflexHitRecord>,
    zeroLlmHits: Int,
    routingAudits: List<RoutingAuditEntity>,
    checkpoints: List<ExecutionCheckpointEntity>,
    inspectedBlob: InspectedBlobState?,
    fieldHits: List<FieldMatch>,
    anchors: List<AnchorBankEntity> = emptyList(),
    recentJudgments: List<GemmaJudgmentRecord> = emptyList(),
    driftScore: Double = 0.0,
    bargeInFreezeReason: String? = null,
    seedPodGauges: List<EdgeGaugeSnapshot> = emptyList(),
    provenanceState: ProvenanceVerificationResult? = null,
    cutoverState: CutoverDomainAttestation? = null,
    bootHealth: BootHealthState? = null,
    vaultChainStatus: VaultChainStatus = VaultChainStatus(),
    vaultSnapshots: List<VaultSnapshotEntity> = emptyList(),
    gateCoverageState: GateCoverageState = GateCoverageState(),
    onRefreshTelemetry: () -> Unit,
    onResumeCheckpoint: (String) -> Unit,
    onPulseCrt: (String, Boolean) -> Unit,
    onResetCrt: () -> Unit,
    onUpdateCrtThreshold: (Float) -> Unit,
    onInjectQuarantine: (String) -> Unit,
    onPromoteBlob: (String) -> Unit,
    onRejectBlob: (String) -> Unit,
    onInspectBlob: (String) -> Unit,
    onCloseInspector: () -> Unit,
    onQueryGaussianField: (String) -> Unit,
    onAddAnchor: (String, String, AnchorKind, String?) -> Unit = { _, _, _, _ -> },
    onDeleteAnchor: (String) -> Unit = {},
    onDrillEdge1BadSig: () -> Unit = {},
    onVerifyEdge1GoodSig: () -> Unit = {},
    onDrillEdge2CompromisedSlotA: () -> Unit = {},
    onApproveEdge2Cutover: () -> Unit = {},
    onRunEdge3RegressionSuite: () -> Unit = {},
    onDrillEdge3NovelBypass: () -> Unit = {},
    onDrillEdge4BootFail: () -> Unit = {},
    onResetEdge4Boot: () -> Unit = {},
    onReissueEdge4Qr: () -> Unit = {},
    onDrillEdge5Tamper: () -> Unit = {},
    onVerifyEdge5Chain: () -> Unit = {},
    onRollbackEdge5Snapshot: (String) -> Unit = {},
    onDeviceReadiness: OnDeviceReadinessSummary = OnDeviceReadinessSummary(),
    onDeviceLlmStatus: OnDeviceLlmStatus = OnDeviceLlmStatus(),
    liteRtStatus: LiteRtModelStatus = LiteRtModelStatus(),
    modelLabState: ModelLabUiState = ModelLabUiState(),
    onReprobeAllModels: () -> Unit = {},
    onPrepareGeminiNano: () -> Unit = {},
    onDownloadLiteRtLmModel: (String, String) -> Unit = { _, _ -> },
    onPickLiteRtLmFile: () -> Unit = {},
    onPickEmbeddingFile: () -> Unit = {},
    onOpenConnections: () -> Unit = {},
    onSeedSampleFacts: () -> Unit = {},
    onRunOfflineLabTest: (String) -> Unit = {},
    onStopOfflineLabTest: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var crtSampleInput by remember { mutableStateOf("coherent_helios_signal_vector") }
    var quarantineInput by remember { mutableStateOf("") }
    var gaussianQueryInput by remember { mutableStateOf("") }
    var showAddAnchorDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        // 1. Hero Banner & Tri-Merkle Head Roots
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_helios_core_banner_1794962266641),
                    contentDescription = "Helios Tri-Merkle Core Field",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, TextPrimary.copy(alpha = 0.90f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "HELIOS 4-LAYER EMBODIED SUBSTRATE",
                        style = MaterialTheme.typography.titleMedium,
                        color = PeachContainer
                    )
                    Text(
                        text = "Causal Head: ${snapshot.headCausalHex.take(18)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = TealContainer
                    )
                    Text(
                        text = "Field Head:  ${snapshot.headFieldHex.take(18)}…",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFD5DCFF)
                    )
                }
            }
        }

        // 2. Layer 2 Hardware Proprioception Strip
        item {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = PrimaryTeal)
                            Text("Layer 2 · Hardware Proprioception", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = onRefreshTelemetry, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh telemetry", tint = SecondaryAzure)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryStatPill(
                            label = "Battery",
                            value = "${telemetry.batteryPct}%${if (telemetry.isCharging) " ⚡" else ""}",
                            accent = if (telemetry.batteryPct < 20) QuarantineCrimson else VerifiedEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatPill(
                            label = "Thermal",
                            value = telemetry.thermalLabel,
                            accent = if (telemetry.isThermalThrottled) QuarantineCrimson else PrimaryTeal,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatPill(
                            label = "Net / RTT",
                            value = "${telemetry.networkKind} · ${telemetry.lastOllamaLatencyMs}ms",
                            accent = SecondaryAzure,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2A. Tier 4 On-Device Model Lab & Readiness Matrix
        item {
            OnDeviceModelLabCard(
                readiness = onDeviceReadiness,
                onDeviceLlmStatus = onDeviceLlmStatus,
                liteRtStatus = liteRtStatus,
                labState = modelLabState,
                onReprobeAll = onReprobeAllModels,
                onPrepareNano = onPrepareGeminiNano,
                onDownloadLiteRtLmPreset = onDownloadLiteRtLmModel,
                onPickLiteRtLmFile = onPickLiteRtLmFile,
                onPickEmbeddingFile = onPickEmbeddingFile,
                onOpenConnections = onOpenConnections,
                onSeedSampleFacts = onSeedSampleFacts,
                onRunOfflineTest = onRunOfflineLabTest,
                onStopOfflineTest = onStopOfflineLabTest
            )
        }

        // 2B. Seed Pod Edge Gauges (Edges 1–7, V1 + V2)
        if (seedPodGauges.isNotEmpty()) {
            item {
                SeedPodEdgeGaugesCard(gauges = seedPodGauges)
            }
        }

        // 2C. Edges 1, 2 & 4: Provenance (ECDSA/Ed25519), Two-Domain Cutover & Boot Recovery
        item {
            SeedPodProvenanceAndRecoveryCard(
                provenanceState = provenanceState,
                cutoverState = cutoverState,
                bootHealth = bootHealth,
                onDrillBadSig = onDrillEdge1BadSig,
                onVerifyGoodSig = onVerifyEdge1GoodSig,
                onDrillCompromisedSlotA = onDrillEdge2CompromisedSlotA,
                onApproveCutover = onApproveEdge2Cutover,
                onDrillBootFail = onDrillEdge4BootFail,
                onResetBootHealth = onResetEdge4Boot,
                onReissueQr = onReissueEdge4Qr
            )
        }

        // 2D. Edge 3: Gate Coverage Invariant & Known-Injection Regression Suite
        item {
            GateCoverageAndRegressionCard(
                state = gateCoverageState,
                onRunRegressionSuite = onRunEdge3RegressionSuite,
                onDrillNovelBypass = onDrillEdge3NovelBypass
            )
        }

        // 2E. Edge 5: BLAKE3 Hardware Vault Integrity Chain & CoW Snapshot Rollback
        item {
            VaultIntegrityAndSnapshotsCard(
                status = vaultChainStatus,
                snapshots = vaultSnapshots,
                onVerifyChain = onVerifyEdge5Chain,
                onDrillTamper = onDrillEdge5Tamper,
                onRollbackSnapshot = onRollbackEdge5Snapshot
            )
        }

        // 3. Layer 1 Zero-LLM Reflex Arcs
        item {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, VaultIndigo.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = VaultIndigo)
                            Text("Layer 1 · Zero-LLM Reflex Arcs", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(color = VaultIndigoBg, shape = MaterialTheme.shapes.extraSmall) {
                            Text(
                                text = "$zeroLlmHits HITS",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultIndigo,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (reflexHits.isEmpty()) {
                        Text(
                            text = "Armed for <15ms zero-token interception on voice triggers (\"Helios Pause\", \"Helios Status\") and error signatures.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    } else {
                        reflexHits.take(4).forEach { hit ->
                            Surface(
                                color = SurfaceContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${hit.ruleId} → ${hit.action.name}", style = MaterialTheme.typography.labelMedium, color = VaultIndigo)
                                        Text("${hit.triggerLabel} · #${hit.triggerHashHex}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    Text("${hit.latencyMicros}µs", style = MaterialTheme.typography.labelSmall, color = VerifiedEmerald)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3B. Layer 2 · 256-D GemmaJudgmentDaemon & DriftWatchdog (0.94)
        item {
            GemmaJudgmentAndDriftCard(
                driftScore = driftScore,
                bargeInFreezeReason = bargeInFreezeReason,
                recentJudgments = recentJudgments
            )
        }

        // 3C. Layer 1 · AnchorBank(256d) Asymmetric Prefixed Vectors
        item {
            AnchorBankCard(
                anchors = anchors,
                onOpenAddAnchor = { showAddAnchorDialog = true },
                onDeleteAnchor = onDeleteAnchor
            )
        }

        // 4. Replayable Checkpoints (Room + Tri-Merkle)
        if (checkpoints.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = AccentPeach)
                    Text("Replayable Checkpoints (${checkpoints.size})", style = MaterialTheme.typography.titleMedium, color = AccentPeach)
                }
            }
            items(checkpoints.take(5), key = { "ckpt_${it.checkpointKey}" }) { ckpt ->
                Surface(
                    color = if (ckpt.isPausedForSteering) PeachContainer else SurfaceCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, if (ckpt.isPausedForSteering) AccentPeach else HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Step ${ckpt.stepIndex} · ${ckpt.stage} · hash:${ckpt.stateHashHex.take(10)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryTeal
                            )
                            Text(
                                text = ckpt.userPrompt,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!ckpt.stopReason.isNullOrBlank()) {
                                Text(ckpt.stopReason, style = MaterialTheme.typography.labelSmall, color = QuarantineCrimson)
                            }
                        }
                        if (ckpt.isPausedForSteering) {
                            OutlinedButton(onClick = { onResumeCheckpoint(ckpt.checkpointKey) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Resume")
                            }
                        }
                    }
                }
            }
        }

        // 5. Model Routing Audit Ledger
        if (routingAudits.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Route, contentDescription = null, tint = SecondaryAzure)
                    Text("Model Routing Audit Ledger (${routingAudits.size})", style = MaterialTheme.typography.titleMedium, color = SecondaryAzure)
                }
            }
            items(routingAudits.take(6), key = { "audit_${it.id}" }) { audit ->
                Surface(
                    color = SurfaceCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${audit.endpointKind} · ${audit.modelName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (audit.endpointKind == "GEMINI_CARBON") AccentPeach else SecondaryAzure
                            )
                            Text(
                                text = "${audit.latencyMs}ms · ~${audit.estimatedTokens}tok",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        if (!audit.escalatedFrom.isNullOrBlank()) {
                            Text(
                                text = "Escalated from: ${audit.escalatedFrom}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentPeach
                            )
                        }
                        Text(audit.reason, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        // 6. CRT 256-Lane Static-to-Picture Oscilloscope
        item {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("CRT 256-Lane Signal Tuner", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Coherence: ${"%.3f".format(crtStatus.syncCoherence)} · Li+ Burn-in: ${"%.3f".format(crtStatus.meanBurnIn)} · Frames: ${crtStatus.frameCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Surface(
                            color = if (crtStatus.locked) VerifiedEmeraldBg else PeachContainer,
                            shape = MaterialTheme.shapes.extraSmall
                        ) {
                            Text(
                                text = if (crtStatus.locked) "LOCKED" else "SCANNING",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (crtStatus.locked) VerifiedEmerald else AccentPeach,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    CrtOscilloscopeCanvas(
                        phosphor = crtStatus.phosphorSnapshot,
                        burnIn = crtStatus.burnInSnapshot,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Lock ≥ ${"%.2f".format(crtThreshold)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryAzure
                        )
                        Slider(
                            value = crtThreshold,
                            onValueChange = onUpdateCrtThreshold,
                            valueRange = 0.25f..0.95f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = crtSampleInput,
                        onValueChange = { crtSampleInput = it },
                        label = { Text("CRT Wave Input Vector") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onPulseCrt(crtSampleInput, true) },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            modifier = Modifier.testTag("pulse_crt_verified_button")
                        ) {
                            Text("Pulse Verified")
                        }
                        OutlinedButton(
                            onClick = { onPulseCrt(crtSampleInput, false) },
                            modifier = Modifier.testTag("pulse_crt_unverified_button")
                        ) {
                            Text("Burst Unverified")
                        }
                        OutlinedButton(onClick = onResetCrt) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset CRT", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 7. 8D Gaussian Field Query
        item {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ring 1 · 8D Gaussian Splat Field Query", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = gaussianQueryInput,
                            onValueChange = { gaussianQueryInput = it },
                            placeholder = { Text("Semantic vector query across Ring 1…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onQueryGaussianField(gaussianQueryInput) },
                            enabled = gaussianQueryInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Query Gaussian Field")
                        }
                    }
                    fieldHits.forEach { hit ->
                        Surface(
                            onClick = { onInspectBlob(hit.cid) },
                            color = SurfaceContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "rel=${"%.3f".format(hit.relevance)} · ${hit.envelope.modality.name} · ${hit.cid.take(12)}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VerifiedEmerald
                                )
                                Text(
                                    text = hit.previewText.replace("\n", " "),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Ring 0 Quarantine Perimeter
        item {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, QuarantineCrimson.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = QuarantineCrimson)
                        Text(
                            text = "Ring 0 Quarantine (${snapshot.ring0Items.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = QuarantineCrimson
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = quarantineInput,
                            onValueChange = { quarantineInput = it },
                            placeholder = { Text("Inject untrusted test payload…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onInjectQuarantine(quarantineInput)
                                quarantineInput = ""
                            },
                            enabled = quarantineInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = QuarantineCrimson)
                        ) {
                            Text("Quarantine")
                        }
                    }
                }
            }
        }

        items(snapshot.ring0Items, key = { "r0_${it.cid}" }) { item ->
            QuarantineItemCard(
                item = item,
                onPromote = { onPromoteBlob(item.cid) },
                onReject = { onRejectBlob(item.cid) },
                onInspect = { onInspectBlob(item.cid) }
            )
        }

        // 9. Ring 1 Sun Core Cleared Manifests
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = VerifiedEmerald)
                Text(
                    text = "Ring 1 Sun Core (${snapshot.ring1Items.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = VerifiedEmerald
                )
            }
        }
        items(snapshot.ring1Items.take(12), key = { "r1_${it.cid}" }) { item ->
            Surface(
                onClick = { onInspectBlob(item.cid) },
                color = SurfaceCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.modality.name} · ${item.originIslandId}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "cid:${item.cid.take(18)}… (${item.byteLen} B)",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedEmerald
                        )
                    }
                    Text("Inspect", style = MaterialTheme.typography.labelMedium, color = SecondaryAzure)
                }
            }
        }

        // 10. Ring 2 Lithium-Physarum Synapses
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Hub, contentDescription = null, tint = SecondaryAzure)
                Text(
                    text = "Ring 2 Lithium-Physarum Synapses (${snapshot.synapses.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = SecondaryAzure
                )
            }
        }
        items(snapshot.synapses.take(8), key = { "r2_${it.fromCidHex}_${it.toCidHex}" }) { syn ->
            SynapseCard(syn)
        }

        // 11. Ring 3 Phenotype Traits
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = VaultIndigo)
                Text(
                    text = "Ring 3 Phenotype Traits (${snapshot.phenotypes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = VaultIndigo
                )
            }
        }
        items(snapshot.phenotypes, key = { "r3_${it.traitKey}" }) { trait ->
            PhenotypeCard(trait)
        }
    }

    if (inspectedBlob != null) {
        BlobInspectorDialog(
            state = inspectedBlob,
            onDismiss = onCloseInspector
        )
    }

    if (showAddAnchorDialog) {
        AddAnchorDialog(
            onDismiss = { showAddAnchorDialog = false },
            onConfirm = { label, rawText, kind, reflexCmd ->
                onAddAnchor(label, rawText, kind, reflexCmd)
                showAddAnchorDialog = false
            }
        )
    }
}

@Composable
private fun TelemetryStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SurfaceContainer,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CrtOscilloscopeCanvas(
    phosphor: FloatArray,
    burnIn: FloatArray,
    modifier: Modifier = Modifier
) {
    Surface(
        color = TextPrimary,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2f
            drawLine(
                color = Color(0xFF28424A),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx()
            )

            val lanes = CRT_LANES
            val stepX = size.width / (lanes - 1).toFloat()

            if (burnIn.size == lanes) {
                for (i in 0 until lanes step 2) {
                    val b = burnIn[i].coerceIn(0f, 1f)
                    if (b > 0.01f) {
                        val barH = b * size.height * 0.45f
                        drawLine(
                            color = AccentPeach.copy(alpha = 0.65f),
                            start = Offset(i * stepX, size.height),
                            end = Offset(i * stepX, size.height - barH),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }
                }
            }

            if (phosphor.size == lanes) {
                val path = Path()
                for (i in 0 until lanes) {
                    val x = i * stepX
                    val y = midY - (phosphor[i].coerceIn(-1.5f, 1.5f) * (size.height * 0.36f))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = TealContainer,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun QuarantineItemCard(
    item: BlobEnvelope,
    onPromote: () -> Unit,
    onReject: () -> Unit,
    onInspect: () -> Unit
) {
    val isRejected = item.immuneStatus is ImmuneStatus.RejectedMalicious
    Surface(
        color = QuarantineCrimsonBg,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, QuarantineCrimson.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.modality.name} · ${item.originIslandId}",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (isRejected) "REJECTED" else "RING 0",
                    style = MaterialTheme.typography.labelSmall,
                    color = QuarantineCrimson
                )
            }
            Text(
                text = "cid:${item.cid.take(20)}… (${item.byteLen} B)",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isRejected) {
                    Button(
                        onClick = onPromote,
                        colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                        modifier = Modifier.testTag("promote_ring0_${item.cid.take(8)}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Carbon Promote")
                    }
                    OutlinedButton(onClick = onReject) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reject")
                    }
                }
                TextButton(onClick = onInspect) { Text("Inspect") }
            }
        }
    }
}

@Composable
private fun SynapseCard(syn: DiffusiveSynapse) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(syn.tier.name, style = MaterialTheme.typography.labelMedium, color = SecondaryAzure)
                Text(
                    text = "Cond: ${"%.2f".format(syn.moldConductivity)} · θ: ${"%.2f".format(syn.liOccupancyTheta)} · Z_d: ${"%.2f".format(syn.dendriteImpedance)}",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Text(
                text = "${syn.fromCidHex.take(10)}… → ${syn.toCidHex.take(10)}…",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun PhenotypeCard(trait: PhenoTrait) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(trait.traitKey, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${"%.2f".format(trait.expressionStrength)} (${trait.evidenceCids.size} evidence)",
                    style = MaterialTheme.typography.labelSmall,
                    color = VaultIndigo
                )
            }
            LinearProgressIndicator(
                progress = { abs(trait.expressionStrength).toFloat().coerceIn(0f, 1f) },
                color = VaultIndigo,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BlobInspectorDialog(
    state: InspectedBlobState,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        title = { Text("Tri-Merkle Witness Audit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (state.triadVerified) "CRYPTOGRAPHIC SEAL VERIFIED (BLAKE3)" else "UNVERIFIED / RING 0 PROVISIONAL",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.triadVerified) VerifiedEmerald else QuarantineCrimson
                )
                Text("CID: ${state.cid.take(24)}…", style = MaterialTheme.typography.labelSmall)
                state.vertex?.let { v ->
                    Text("Axis 1 Content: ${v.contentRootHex.take(20)}…", style = MaterialTheme.typography.labelSmall)
                    Text("Axis 2 Causal:  ${v.causalRootHex.take(20)}…", style = MaterialTheme.typography.labelSmall)
                    Text("Axis 3 Field:   ${v.fieldRootHex.take(20)}…", style = MaterialTheme.typography.labelSmall)
                    Text("Triad Seal:     ${v.triadSealHex.take(20)}…", style = MaterialTheme.typography.labelSmall, color = AccentPeach)
                }
                Surface(
                    color = SurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.previewText.take(600),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun GemmaJudgmentAndDriftCard(
    driftScore: Double,
    bargeInFreezeReason: String?,
    recentJudgments: List<GemmaJudgmentRecord>
) {
    val driftColor = when {
        driftScore > 0.94 -> QuarantineCrimson
        driftScore > 0.70 -> AccentPeach
        else -> VerifiedEmerald
    }
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, if (driftScore > 0.70) AccentPeach else HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Layer 2 · 256-D Judgment & DriftWatchdog", style = MaterialTheme.typography.titleMedium)
                Surface(color = driftColor.copy(alpha = 0.14f), shape = MaterialTheme.shapes.extraSmall) {
                    Text(
                        text = "DRIFT ${"%.2f".format(driftScore)} / 0.94",
                        style = MaterialTheme.typography.labelSmall,
                        color = driftColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            LinearProgressIndicator(
                progress = { driftScore.toFloat().coerceIn(0f, 1f) },
                color = driftColor,
                modifier = Modifier.fillMaxWidth()
            )
            if (!bargeInFreezeReason.isNullOrBlank()) {
                Surface(
                    color = QuarantineCrimsonBg,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Active Lease Frozen: $bargeInFreezeReason",
                            style = MaterialTheme.typography.labelSmall,
                            color = QuarantineCrimson
                        )
                    }
                }
            }
            if (recentJudgments.isEmpty()) {
                Text(
                    text = "Asymmetric EmbeddingGemma query prefixer + 256-D MRL router ready (DropNoise | Reflex ≥0.82 | Hydrogen ≥0.55 | Carbon R0).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                recentJudgments.take(4).forEach { rec ->
                    val routeColor = when (rec.route) {
                        is JudgmentRoute.DropAmbientNoise -> TextSecondary
                        is JudgmentRoute.Layer1Reflex -> VerifiedEmerald
                        is JudgmentRoute.RouteHydrogen -> SecondaryAzure
                        is JudgmentRoute.EscalateCarbonRing0 -> AccentPeach
                    }
                    Surface(
                        color = SurfaceContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rec.route.label(), style = MaterialTheme.typography.labelSmall, color = routeColor)
                                Text("${rec.latencyMicros}µs · ${rec.embeddingSource}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                            Text(
                                text = rec.prefixedQuery,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnchorBankCard(
    anchors: List<AnchorBankEntity>,
    onOpenAddAnchor: () -> Unit,
    onDeleteAnchor: (String) -> Unit
) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Layer 1 · AnchorBank(256d) (${anchors.size})", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Stored with EmbeddingGemma `title: ... | text: ...` document prefixes",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onOpenAddAnchor,
                    modifier = Modifier.testTag("add_anchor_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Anchor")
                }
            }

            anchors.take(8).forEach { anchor ->
                val kindColor = when (anchor.kind) {
                    AnchorKind.POSITIVE_REFLEX.name -> VerifiedEmerald
                    AnchorKind.AMBIENT_NOISE.name -> QuarantineCrimson
                    else -> SecondaryAzure
                }
                Surface(
                    color = SurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(anchor.label, style = MaterialTheme.typography.labelMedium, color = PrimaryTeal)
                                Text(anchor.kind, style = MaterialTheme.typography.labelSmall, color = kindColor)
                            }
                            Text(
                                text = anchor.prefixedDocumentText,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!anchor.reflexCommand.isNullOrBlank()) {
                                Text(
                                    text = "L2→L3 target: ${anchor.reflexCommand}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VaultIndigo
                                )
                            }
                        }
                        if (!anchor.pinned) {
                            IconButton(onClick = { onDeleteAnchor(anchor.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete anchor", tint = QuarantineCrimson)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddAnchorDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, AnchorKind, String?) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var rawText by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(AnchorKind.POSITIVE_REFLEX) }
    var reflexCommand by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceCard,
        title = { Text("Add 256-D Anchor Vector") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Anchor Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Document Body (`title: ... | text: ...`)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnchorKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TealContainer,
                                selectedLabelColor = PrimaryTeal
                            ),
                            label = { Text(k.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (kind == AnchorKind.POSITIVE_REFLEX) {
                    OutlinedTextField(
                        value = reflexCommand,
                        onValueChange = { reflexCommand = it },
                        label = { Text("L2→L3 Reflex Command (optional)") },
                        placeholder = { Text("e.g. ls /workspace or reflex:inspect_workspace") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(label, rawText, kind, reflexCommand.ifBlank { null }) },
                enabled = label.isNotBlank() && rawText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
            ) { Text("Save Anchor") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SeedPodEdgeGaugesCard(
    gauges: List<EdgeGaugeSnapshot>
) {
    val armedCount = gauges.count { it.status == EdgeGaugeStatus.ARMED }
    val trippedCount = gauges.count { it.status == EdgeGaugeStatus.TRIPPED }
    val headerAccent = if (trippedCount > 0) QuarantineCrimson else VerifiedEmerald

    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, if (trippedCount > 0) QuarantineCrimson.copy(alpha = 0.55f) else PrimaryTeal.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seed_pod_edge_gauges_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = PrimaryTeal)
                    Column {
                        Text("Seed Pod Edge Gauges (7/7)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "V1 Core Safety + V2 Twin Parity & Two-Tier Budgets",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Surface(color = headerAccent.copy(alpha = 0.14f), shape = MaterialTheme.shapes.extraSmall) {
                    Text(
                        text = if (trippedCount > 0) "$trippedCount TRIPPED" else "$armedCount/7 ARMED",
                        style = MaterialTheme.typography.labelSmall,
                        color = headerAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            gauges.forEach { gauge ->
                val statusColor = when (gauge.status) {
                    EdgeGaugeStatus.ARMED -> VerifiedEmerald
                    EdgeGaugeStatus.DEGRADED -> AccentPeach
                    EdgeGaugeStatus.TRIPPED -> QuarantineCrimson
                }
                val containerColor = when (gauge.status) {
                    EdgeGaugeStatus.TRIPPED -> QuarantineCrimsonBg
                    EdgeGaugeStatus.DEGRADED -> PeachContainer
                    EdgeGaugeStatus.ARMED -> SurfaceContainer
                }
                Surface(
                    color = containerColor,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edge_gauge_${gauge.edgeNumber}")
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = VaultIndigoBg, shape = MaterialTheme.shapes.extraSmall) {
                                    Text(
                                        text = gauge.domainTag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VaultIndigo,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = gauge.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(color = statusColor.copy(alpha = 0.16f), shape = MaterialTheme.shapes.extraSmall) {
                                Text(
                                    text = gauge.status.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = gauge.currentMetric,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                            Text(
                                text = gauge.threshold,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${gauge.tripActionSummary} · ${gauge.lastDetail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeedPodProvenanceAndRecoveryCard(
    provenanceState: ProvenanceVerificationResult?,
    cutoverState: CutoverDomainAttestation?,
    bootHealth: BootHealthState?,
    onDrillBadSig: () -> Unit,
    onVerifyGoodSig: () -> Unit,
    onDrillCompromisedSlotA: () -> Unit,
    onApproveCutover: () -> Unit,
    onDrillBootFail: () -> Unit,
    onResetBootHealth: () -> Unit,
    onReissueQr: () -> Unit
) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seed_pod_provenance_recovery_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = SecondaryAzure)
                Column {
                    Text("Edges 1, 2 & 4 · Provenance, Cutover & Recovery", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Real ECDSA P-256 / Tink Ed25519 + Rekor + 3-Fail A/B Auto-Rollback",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            provenanceState?.let { prov ->
                Surface(
                    color = if (prov.passed) VerifiedEmeraldBg else QuarantineCrimsonBg,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Edge 1 · Sig=${prov.signatureValid} · SLSA=${prov.slsaMatched} · Rekor=${prov.rekorValid} · Pin=${prov.digestPinned}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (prov.passed) VerifiedEmerald else QuarantineCrimson
                        )
                        Text(prov.detail, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onVerifyGoodSig,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.testTag("edge1_verify_button")
                ) {
                    Text("Verify ECDSA/Ed25519")
                }
                OutlinedButton(
                    onClick = onDrillBadSig,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = QuarantineCrimson),
                    modifier = Modifier.testTag("edge1_bad_sig_drill_button")
                ) {
                    Text("Bad Image Drill")
                }
                OutlinedButton(
                    onClick = onDrillCompromisedSlotA,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentPeach),
                    modifier = Modifier.testTag("edge2_compromised_slota_drill_button")
                ) {
                    Text("Compromised Slot A Drill")
                }
                OutlinedButton(
                    onClick = onApproveCutover,
                    modifier = Modifier.testTag("edge2_approve_cutover_button")
                ) {
                    Text("Approve Slot B")
                }
            }

            cutoverState?.let { cut ->
                Text(
                    text = "Edge 2 · ${cut.slotACanarySummary} | PhoneSig=${cut.phoneSignaturePassed} -> ${cut.detail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (cut.cutoverApproved) SecondaryAzure else QuarantineCrimson
                )
            }

            bootHealth?.let { boot ->
                Surface(
                    color = if (boot.recoveryFallbackActive) QuarantineCrimsonBg else SurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Edge 4 · Active Slot ${boot.activeSlot} · Fails ${boot.consecutiveBootFailures}/${boot.failureThreshold} · WDT ${boot.watchdogHeartbeatAgeSec}s/${boot.watchdogTimeoutSec}s" +
                                if (boot.lastTimeToRecoveryMs > 0L) " · TTR ${boot.lastTimeToRecoveryMs}ms" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (boot.recoveryFallbackActive) QuarantineCrimson else PrimaryTeal
                        )
                        Text(
                            text = "Recovery Image: ${boot.recoveryImageDigest.take(24)}… · Vault Isolated: ${boot.vaultVolumeIsolated}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = "QR Pairing Token", tint = VaultIndigo, modifier = Modifier.size(16.dp))
                            Text(
                                text = "QR Gen #${boot.qrPairingGeneration}: ${boot.qrPairingToken}",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultIndigo,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(boot.statusDetail, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDrillBootFail,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = QuarantineCrimson),
                    modifier = Modifier.testTag("edge4_triple_boot_drill_button")
                ) {
                    Text("3x Boot-Fail Drill")
                }
                OutlinedButton(
                    onClick = onResetBootHealth,
                    modifier = Modifier.testTag("edge4_mark_healthy_button")
                ) {
                    Text("Mark Healthy")
                }
                OutlinedButton(
                    onClick = onReissueQr,
                    modifier = Modifier.testTag("edge4_reissue_qr_button")
                ) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Re-issue QR (Keep Vault)")
                }
            }
        }
    }
}

@Composable
private fun GateCoverageAndRegressionCard(
    state: GateCoverageState,
    onRunRegressionSuite: () -> Unit,
    onDrillNovelBypass: () -> Unit
) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("edge3_gate_coverage_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Edge 3 · Gate Coverage & Regression Suite", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = state.regressionSuiteLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Surface(color = VerifiedEmeraldBg, shape = MaterialTheme.shapes.extraSmall) {
                    Text(
                        text = "${"%.0f".format(state.coveragePercent)}% · ${state.bypassAttemptsRefused} BLOCKED",
                        style = MaterialTheme.typography.labelSmall,
                        color = VerifiedEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Gated ${state.gatedAttempts}/${state.totalPrivilegedAttempts} · Regression ${state.regressionSuitePassed}/${state.regressionSuiteTotal} · ${state.statusDetail}",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRunRegressionSuite,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.testTag("edge3_regression_suite_button")
                ) {
                    Text("Known-Injection Suite")
                }
                OutlinedButton(
                    onClick = onDrillNovelBypass,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = QuarantineCrimson),
                    modifier = Modifier.testTag("edge3_novel_bypass_drill_button")
                ) {
                    Text("Novel Bypass Drill")
                }
            }

            state.recentRecords.take(3).forEach { rec ->
                val col = if (rec.executed) SecondaryAzure else QuarantineCrimson
                Surface(color = SurfaceContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${rec.category.name} · ${rec.actionName}", style = MaterialTheme.typography.labelSmall, color = col)
                            Text(rec.note, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (rec.executed) "GATED" else "BLOCKED", style = MaterialTheme.typography.labelSmall, color = col)
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultIntegrityAndSnapshotsCard(
    status: VaultChainStatus,
    snapshots: List<VaultSnapshotEntity>,
    onVerifyChain: () -> Unit,
    onDrillTamper: () -> Unit,
    onRollbackSnapshot: (String) -> Unit
) {
    val headerColor = if (status.chainIntact && !status.quarantined) VerifiedEmerald else QuarantineCrimson
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, if (status.quarantined) QuarantineCrimson else HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("edge5_vault_chain_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Edge 5 · Hardware Vault BLAKE3 Chain & CoW", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${status.entryCount} links · Head ${status.headHashHex.take(14)}… · Shadow/LLM denied: ${status.deniedShadowAttempts}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Surface(color = headerColor.copy(alpha = 0.14f), shape = MaterialTheme.shapes.extraSmall) {
                    Text(
                        text = if (status.quarantined) "QUARANTINED" else "INTACT",
                        style = MaterialTheme.typography.labelSmall,
                        color = headerColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(status.statusDetail, style = MaterialTheme.typography.bodySmall, color = headerColor)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onVerifyChain,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                    modifier = Modifier.testTag("edge5_verify_chain_button")
                ) {
                    Text("Verify Chain")
                }
                OutlinedButton(
                    onClick = onDrillTamper,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = QuarantineCrimson),
                    modifier = Modifier.testTag("edge5_tamper_drill_button")
                ) {
                    Text("Tamper Drill")
                }
            }

            snapshots.take(4).forEach { snap ->
                Surface(
                    color = SurfaceContainer,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "CoW #${snap.entryCount} · ${snap.snapshotHashHex.take(12)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = VaultIndigo
                            )
                            Text(
                                text = snap.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { onRollbackSnapshot(snap.id) },
                            modifier = Modifier.testTag("edge5_rollback_${snap.id}")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rollback")
                        }
                    }
                }
            }
        }
    }
}
