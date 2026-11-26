package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.helios.computer.MujocoBridgeStatus
import com.example.helios.computer.TwinKinematicsState
import com.example.helios.computer.TwinSafetyVerdict
import com.example.helios.data.HeliosSettings
import com.example.helios.data.TwinSnapshotEntity
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.QuarantineCrimsonBg
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 120fps Compose Canvas Digital Twin Viewport + 500ms Monte Carlo Safety Gate HUD
 * embedded directly inside the middle Computer / Twin tab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DigitalTwinViewport(
    settings: HeliosSettings,
    kinematics: TwinKinematicsState,
    safetyVerdict: TwinSafetyVerdict?,
    snapshots: List<TwinSnapshotEntity>,
    mujocoStatus: MujocoBridgeStatus = MujocoBridgeStatus(),
    onRunSafetyRehearsal: (jointsDeg: List<Float>, payloadKg: Float, injectFault: Boolean) -> Unit,
    onSelectReplaySnapshot: (TwinSnapshotEntity) -> Unit,
    onNudgeLivePose: (jointsDeg: List<Float>, pitchDeg: Float, rollDeg: Float) -> Unit,
    onUpdatePhysicsParams: (maxTorqueNm: Float, baseFriction: Float, frictionSigma: Float) -> Unit,
    onStartMujocoDiscovery: () -> Unit = {},
    onConnectMujoco: (String) -> Unit = {},
    onDisconnectMujoco: () -> Unit = {},
    onDispatchToMujoco: (jointsDeg: List<Float>, payloadKg: Float) -> Unit = { _, _ -> },
    onRunTwoTierDrill: (jointsDeg: List<Float>, payloadKg: Float, simulateSlowHardware: Boolean, injectParityDrift: Boolean) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var twinMode by remember { mutableIntStateOf(0) } // 0 = Real-to-Sim, 1 = Sim-to-Real Replay
    var shoulderAngle by remember { mutableFloatStateOf(kinematics.jointAnglesDeg.getOrElse(1) { 32f }) }
    var baseYaw by remember { mutableFloatStateOf(kinematics.jointAnglesDeg.getOrElse(0) { -65f }) }
    var elbowAngle by remember { mutableFloatStateOf(kinematics.jointAnglesDeg.getOrElse(2) { -40f }) }
    var payloadKg by remember { mutableFloatStateOf(0.85f) }
    var frictionSlider by remember { mutableFloatStateOf(settings.twinBaseFriction) }
    var replayIndex by remember { mutableFloatStateOf(0f) }
    var mujocoUrlDraft by remember(settings.mujocoBridgeUrl) { mutableStateOf(settings.mujocoBridgeUrl) }

    val pulseTransition = rememberInfiniteTransition(label = "twinPulse")
    val radarPhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "radarPhase"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = twinMode == 0,
                onClick = { twinMode = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier.testTag("twin_mode_real_to_sim")
            ) {
                Text("Real-to-Sim Live")
            }
            SegmentedButton(
                selected = twinMode == 1,
                onClick = { twinMode = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("twin_mode_sim_replay")
            ) {
                Text("Sim Replay (${snapshots.size})")
            }
        }

        // Safety Verdict Banner
        val approved = safetyVerdict?.approvedForActuator ?: true
        Surface(
            color = if (approved) VerifiedEmeraldBg else QuarantineCrimsonBg,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, if (approved) VerifiedEmerald else QuarantineCrimson),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (approved) Icons.Rounded.Shield else Icons.Rounded.Warning,
                    contentDescription = "Safety verdict status",
                    tint = if (approved) VerifiedEmerald else QuarantineCrimson,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (safetyVerdict == null) {
                            "500ms Monte Carlo Safety Gate · Armed"
                        } else if (safetyVerdict.approvedForActuator) {
                            "ACTUATOR APPROVED · CVaR ${(safetyVerdict.cvarRiskScore * 100).roundToInt()}% (${safetyVerdict.rolloutsRun} rollouts)"
                        } else {
                            "LAYER 1 VETO -> RING 0 · CVaR ${(safetyVerdict.cvarRiskScore * 100).roundToInt()}%"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (approved) VerifiedEmerald else QuarantineCrimson
                    )
                    Text(
                        text = safetyVerdict?.vetoReason
                            ?: "Torque ${"%.1f".format(kinematics.peakTorqueNm)}/${"%.0f".format(settings.twinMaxTorqueNm)} Nm · μ=${"%.2f".format(frictionSlider)} · ${kinematics.modeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Edge 7 Two-Tier Veto Budget Strip (<5ms Fast Bounds vs 500ms Monte Carlo) & Edge 6 MuJoCo Parity
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val fastMs = (safetyVerdict?.fastBoundLatencyMicros ?: 0L) / 1000f
            val fastOk = safetyVerdict?.fastBoundPassed ?: true
            Surface(
                color = if (fastOk) TealContainer else QuarantineCrimsonBg,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("Tier-1 Fast (<5ms)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        text = if (safetyVerdict == null) "ARMED" else "${"%.2f".format(fastMs)}ms ${if (fastOk) "PASS" else "VETO"}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (fastOk) PrimaryTeal else QuarantineCrimson
                    )
                }
            }
            val mcMs = safetyVerdict?.monteCarloLatencyMs ?: 0L
            val degraded = safetyVerdict?.degradedMode == true
            Surface(
                color = if (degraded) Color(0xFFFFF3E0) else TealContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("Tier-2 MC (<=500ms)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        text = if (safetyVerdict == null) "64 rollouts" else "${mcMs}ms · ${safetyVerdict.rolloutsRun}r (${"%.2f".format(safetyVerdict.safetyMarginMultiplier)}x)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (degraded) AccentPeach else PrimaryTeal
                    )
                }
            }
            val parityOk = safetyVerdict?.parityPassed ?: true
            Surface(
                color = if (parityOk) VerifiedEmeraldBg else QuarantineCrimsonBg,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("Edge 6 · MuJoCo", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        text = if (safetyVerdict == null) "Locked" else "Δ${"%.1f".format(safetyVerdict.parityErrorMm)}mm/${"%.1f".format(safetyVerdict.parityErrorDeg)}°",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (parityOk) VerifiedEmerald else QuarantineCrimson
                    )
                }
            }
        }

        // 120fps Hardware-Accelerated Compose Isometric Kinematics & GPR Slice Canvas
        Surface(
            color = Color(0xFF0E1B20),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .testTag("digital_twin_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val origin = Offset(w * 0.46f, h * 0.72f)
                val scale = minOf(w, h) * 0.68f

                fun iso(x: Float, y: Float, z: Float): Offset {
                    val sx = origin.x + (x - y) * 0.866f * scale
                    val sy = origin.y + (x + y) * 0.44f * scale - z * scale
                    return Offset(sx, sy)
                }

                // Background gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF0D1B22), Color(0xFF13262E))
                    )
                )

                // 16x16 GPR Subsurface Anomaly Heatmap Slice on floor plane
                val cellSpan = 0.075f
                val gpr = kinematics.gprSliceGrid
                for (r in 0 until 16) {
                    for (c in 0 until 16) {
                        val intensity = gpr.getOrElse(r * 16 + c) { 0f }
                        if (intensity > 0.14f) {
                            val gx = (c - 8) * cellSpan
                            val gy = (r - 8) * cellSpan
                            val p = iso(gx, gy, 0f)
                            drawCircle(
                                color = AccentPeach.copy(alpha = (intensity * 0.42f).coerceIn(0.05f, 0.45f)),
                                radius = 7f * intensity + 2f,
                                center = p
                            )
                        }
                    }
                }

                // Isometric Bay Grid Lines
                for (i in -4..4) {
                    val v = i * 0.14f
                    drawLine(
                        color = PrimaryTeal.copy(alpha = 0.25f),
                        start = iso(v, -0.56f, 0f),
                        end = iso(v, 0.56f, 0f),
                        strokeWidth = 1.2f
                    )
                    drawLine(
                        color = PrimaryTeal.copy(alpha = 0.25f),
                        start = iso(-0.56f, v, 0f),
                        end = iso(0.56f, v, 0f),
                        strokeWidth = 1.2f
                    )
                }

                // LiDAR Voxel Obstacles
                kinematics.obstacles.forEach { obs ->
                    val baseCenter = iso(obs.xMeters, obs.yMeters, 0f)
                    val topCenter = iso(obs.xMeters, obs.yMeters, obs.heightMeters)
                    val rx = obs.radiusMeters * scale * 0.9f
                    drawOval(
                        color = AccentPeach.copy(alpha = 0.24f),
                        topLeft = Offset(baseCenter.x - rx, baseCenter.y - rx * 0.45f),
                        size = Size(rx * 2, rx * 0.9f)
                    )
                    drawLine(
                        color = AccentPeach.copy(alpha = 0.75f),
                        start = baseCenter,
                        end = topCenter,
                        strokeWidth = 2.5f
                    )
                    drawOval(
                        color = AccentPeach,
                        topLeft = Offset(topCenter.x - rx, topCenter.y - rx * 0.45f),
                        size = Size(rx * 2, rx * 0.9f),
                        style = Stroke(width = 2f)
                    )
                }

                // Articulated 5-DOF Arm Forward Kinematics
                val j0 = Math.toRadians(baseYaw.toDouble()).toFloat()
                val j1 = Math.toRadians(shoulderAngle.toDouble()).toFloat()
                val j2 = Math.toRadians(elbowAngle.toDouble()).toFloat()

                val pBase = iso(0f, 0f, 0f)
                val pShoulder = iso(0f, 0f, 0.16f)

                val l1 = 0.22f
                val r1 = l1 * cos(j1)
                val z1 = 0.16f + l1 * sin(j1)
                val pElbow = iso(r1 * cos(j0), r1 * sin(j0), z1)

                val l2 = 0.20f
                val r2 = r1 + l2 * cos(j1 + j2)
                val z2 = (z1 + l2 * sin(j1 + j2)).coerceAtLeast(0.02f)
                val pWrist = iso(r2 * cos(j0), r2 * sin(j0), z2)

                val l3 = 0.10f
                val r3 = r2 + l3 * cos(j1 + j2 - 0.3f)
                val z3 = (z2 + l3 * sin(j1 + j2 - 0.3f)).coerceAtLeast(0.02f)
                val pTool = iso(r3 * cos(j0), r3 * sin(j0), z3)

                // Link Segments
                val armColor = if (approved) Color(0xFF4BE2C0) else QuarantineCrimson
                drawLine(Color(0xFF8FB8C6), pBase, pShoulder, strokeWidth = 10f, cap = StrokeCap.Round)
                drawLine(armColor, pShoulder, pElbow, strokeWidth = 8f, cap = StrokeCap.Round)
                drawLine(SecondaryAzure, pElbow, pWrist, strokeWidth = 6.5f, cap = StrokeCap.Round)
                drawLine(AccentPeach, pWrist, pTool, strokeWidth = 4.5f, cap = StrokeCap.Round)

                // Force / Torque Vector Arrow from End Effector
                val fEnd = Offset(
                    pTool.x + kinematics.forceVectorX * 4.5f,
                    pTool.y + kinematics.forceVectorZ * 1.4f
                )
                drawLine(Color(0xFFFFD166), pTool, fEnd, strokeWidth = 3f, cap = StrokeCap.Round)

                // Joint Nodes
                listOf(pBase, pShoulder, pElbow, pWrist, pTool).forEachIndexed { idx, pt ->
                    drawCircle(
                        color = if (idx == 4) Color(0xFFFFD166) else Color.White,
                        radius = if (idx == 4) 6.5f else 5f,
                        center = pt
                    )
                }

                // Live 500ms Rehearsal Radar Sweep Ring around Tool Tip
                val pulseR = 14f + 8f * sin(radarPhase)
                drawCircle(
                    color = armColor.copy(alpha = 0.45f),
                    radius = pulseR,
                    center = pTool,
                    style = Stroke(width = 2f)
                )
            }
        }

        // Action Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val joints = listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f)
                    onRunSafetyRehearsal(joints, payloadKg, false)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier
                    .weight(1f)
                    .testTag("twin_run_rehearsal_btn")
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("500ms Rehearsal")
            }
            OutlinedButton(
                onClick = {
                    val joints = listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f)
                    onRunSafetyRehearsal(joints, payloadKg, true)
                },
                border = BorderStroke(1.dp, QuarantineCrimson),
                modifier = Modifier
                    .weight(1f)
                    .testTag("twin_inject_fault_btn")
            ) {
                Icon(Icons.Rounded.Science, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Inject NaN Fault", color = QuarantineCrimson)
            }
        }
        Button(
            onClick = {
                val joints = listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f)
                onDispatchToMujoco(joints, payloadKg)
            },
            colors = ButtonDefaults.buttonColors(containerColor = SecondaryAzure),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("twin_dispatch_mujoco_btn")
        ) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Dispatch Gated SO-ARM101 Trajectory -> MuJoCo")
        }

        // Edge 6 & Edge 7 Fault Drills + Engine Baseline Lock Status
        Surface(
            color = SurfaceContainer,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Edge 6 Sim Baseline: ${safetyVerdict?.simEngineLocked ?: "MuJoCo (so101-tabletop-mujoco)"} · ${safetyVerdict?.parkedSimEngine ?: "rapier3d (PARKED)"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val joints = listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f)
                            onRunTwoTierDrill(joints, payloadKg, true, false)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("twin_slow_hw_drill_btn")
                    ) {
                        Text("Slow HW Drill (Edge 7)", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val joints = listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f)
                            onRunTwoTierDrill(joints, payloadKg, false, true)
                        },
                        border = BorderStroke(1.dp, AccentPeach),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("twin_parity_drift_drill_btn")
                    ) {
                        Text("Parity Drift Drill (Edge 6)", color = AccentPeach, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }

        if (twinMode == 0) {
            // Real-to-Sim Pose & Environment Controls
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Real-to-Sim Trajectory & Friction Envelope", style = MaterialTheme.typography.titleSmall, color = TextPrimary)

                    Text("Base Yaw: ${baseYaw.roundToInt()}° · Shoulder: ${shoulderAngle.roundToInt()}° · Elbow: ${elbowAngle.roundToInt()}°", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Slider(
                        value = baseYaw,
                        onValueChange = {
                            baseYaw = it
                            onNudgeLivePose(listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f), 1.8f, -0.9f)
                        },
                        valueRange = -90f..90f,
                        colors = SliderDefaults.colors(thumbColor = PrimaryTeal, activeTrackColor = PrimaryTeal)
                    )
                    Slider(
                        value = shoulderAngle,
                        onValueChange = {
                            shoulderAngle = it
                            onNudgeLivePose(listOf(baseYaw, shoulderAngle, elbowAngle, -18f, 12f), 1.8f, -0.9f)
                        },
                        valueRange = -75f..45f,
                        colors = SliderDefaults.colors(thumbColor = SecondaryAzure, activeTrackColor = SecondaryAzure)
                    )

                    Text(
                        "Halton Floor Friction μ=${"%.2f".format(frictionSlider)} · Payload ${"%.2f".format(payloadKg)} kg",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Slider(
                        value = frictionSlider,
                        onValueChange = { frictionSlider = it },
                        onValueChangeFinished = {
                            onUpdatePhysicsParams(settings.twinMaxTorqueNm, frictionSlider, settings.twinFrictionSigma)
                        },
                        valueRange = 0.15f..1.05f,
                        colors = SliderDefaults.colors(thumbColor = AccentPeach, activeTrackColor = AccentPeach)
                    )
                }
            }
        } else {
            // Sim-to-Real Replay Scrubber tied to TriMerkle Ring 0 / Ring 1 Witness Receipts
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("TriMerkle Sim-to-Real Receipt Scrubber", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    if (snapshots.isEmpty()) {
                        Text(
                            "No replay frames recorded yet. Tap '500ms Rehearsal' or 'Inject NaN Fault' to seal witness snapshots.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextTertiary
                        )
                    } else {
                        val maxIdx = (snapshots.size - 1).coerceAtLeast(1)
                        val clamped = replayIndex.roundToInt().coerceIn(0, snapshots.size - 1)
                        val activeSnap = snapshots[clamped]
                        Slider(
                            value = replayIndex.coerceIn(0f, maxIdx.toFloat()),
                            onValueChange = {
                                replayIndex = it
                                val idx = it.roundToInt().coerceIn(0, snapshots.size - 1)
                                val snap = snapshots[idx]
                                val parsed = snap.jointAnglesCsv.split(",").mapNotNull { v -> v.trim().toFloatOrNull() }
                                if (parsed.size >= 3) {
                                    baseYaw = parsed[0]
                                    shoulderAngle = parsed[1]
                                    elbowAngle = parsed[2]
                                }
                                onSelectReplaySnapshot(snap)
                            },
                            valueRange = 0f..maxIdx.toFloat(),
                            modifier = Modifier.testTag("twin_replay_scrubber")
                        )
                        Surface(
                            color = SurfaceContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Receipt cid:${activeSnap.receiptCid.take(16)} · ${activeSnap.mode}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (activeSnap.approvedForActuator) VerifiedEmerald else QuarantineCrimson
                                )
                                Text(activeSnap.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Zero-Tunnel SO-ARM101 MuJoCo Bridge Card (Cloud wss:// or LAN mDNS)
        Surface(
            color = SurfaceCard,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(
                1.dp,
                if (mujocoStatus.connected) VerifiedEmerald.copy(alpha = 0.65f) else HairlineBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SO-ARM101 MuJoCo Bridge",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = if (mujocoStatus.connected) "CONNECTED" else "STANDBY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (mujocoStatus.connected) VerifiedEmerald else TextSecondary
                    )
                }
                Text(
                    text = mujocoStatus.lastMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                if (mujocoStatus.discoveredEndpoints.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        mujocoStatus.discoveredEndpoints.forEach { ep ->
                            FilterChip(
                                selected = mujocoStatus.activeUrl == ep.wsUrl,
                                onClick = {
                                    mujocoUrlDraft = ep.wsUrl
                                    onConnectMujoco(ep.wsUrl)
                                },
                                label = { Text("${ep.serviceName} (${ep.host}:${ep.port})", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = mujocoUrlDraft,
                    onValueChange = { mujocoUrlDraft = it },
                    label = { Text("Cloud wss:// or mDNS ws:// endpoint") },
                    placeholder = { Text("wss://mujoco.example.com/ws") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("twin_mujoco_url_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onStartMujocoDiscovery,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("twin_mujoco_scan_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (mujocoStatus.discovering) "Scanning…" else "Scan mDNS", maxLines = 1)
                    }
                    if (mujocoStatus.connected) {
                        OutlinedButton(
                            onClick = onDisconnectMujoco,
                            border = BorderStroke(1.dp, QuarantineCrimson),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Disconnect", color = QuarantineCrimson, maxLines = 1)
                        }
                    } else {
                        Button(
                            onClick = { onConnectMujoco(mujocoUrlDraft) },
                            enabled = mujocoUrlDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("twin_mujoco_connect_btn")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Connect", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
