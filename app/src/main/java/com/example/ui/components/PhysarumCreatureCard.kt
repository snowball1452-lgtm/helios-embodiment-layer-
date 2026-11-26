package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.helios.body.BodyActionKind
import com.example.helios.body.BodyActionReceipt
import com.example.helios.body.BodyStateSnapshot
import com.example.ui.theme.AccentPeach
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.PrimaryTeal
import com.example.ui.theme.QuarantineCrimson
import com.example.ui.theme.QuarantineCrimsonBg
import com.example.ui.theme.SecondaryAzure
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TealContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VaultIndigo
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhysarumCreatureCard(
    snapshot: BodyStateSnapshot?,
    lastReceipt: BodyActionReceipt?,
    history: List<BodyStateSnapshot>,
    tier4ReadCount: Int?,
    onSense: () -> Unit,
    onActToward: (targetX: Float, targetY: Float, kind: BodyActionKind, verified: Boolean, fluxQ: Double) -> Unit,
    onTestTier4Block: () -> Unit,
    onTestPhysicsVeto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "physarumPulse")
    val wavePhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283185f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Status Card
        Surface(
            color = SurfaceCard,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Biotech,
                            contentDescription = "Physarum Body",
                            tint = PrimaryTeal,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Step 0 · HeliosBody (Physarum Canvas)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "DiffusiveSynapse · Ring 0 -> Ring 1 · Lease + 2D Arena Gate",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Surface(
                        color = if (snapshot?.triadVerified == true) VerifiedEmeraldBg else TealContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (snapshot != null) "Step ${snapshot.stepNumber}" else "Standby",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (snapshot?.triadVerified == true) VerifiedEmerald else PrimaryTeal,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (snapshot != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = VerifiedEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${snapshot.immuneStageLabel} · cid:${snapshot.ring1Cid.take(14)} · triad:${snapshot.triadSealHex.take(10)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = VerifiedEmerald
                        )
                    }
                }
            }
        }

        // Interactive Compose Canvas Creature Arena
        Surface(
            color = Color(0xFF0E1B20),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, PrimaryTeal.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("physarum_creature_canvas")
                    .pointerInput(snapshot?.stepNumber) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val radius = min(w, h) * 0.42f
                            val cx = w * 0.5f
                            val cy = h * 0.5f
                            val nx = ((offset.x - cx) / radius).coerceIn(-0.90f, 0.90f)
                            val ny = ((offset.y - cy) / radius).coerceIn(-0.90f, 0.90f)
                            onActToward(nx, ny, BodyActionKind.MOVE_TOWARD, true, 1.55)
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val arenaRadius = min(w, h) * 0.42f

                // Subtle telemetry grid
                val gridStep = arenaRadius / 2f
                for (g in -2..2) {
                    val gx = cx + g * gridStep
                    val gy = cy + g * gridStep
                    drawLine(
                        color = Color(0xFF1A353D),
                        start = Offset(gx, cy - arenaRadius),
                        end = Offset(gx, cy + arenaRadius),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color(0xFF1A353D),
                        start = Offset(cx - arenaRadius, gy),
                        end = Offset(cx + arenaRadius, gy),
                        strokeWidth = 1f
                    )
                }

                // Safe arena ring
                drawCircle(
                    color = PrimaryTeal.copy(alpha = 0.35f),
                    radius = arenaRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2f)
                )

                val posX = snapshot?.x ?: 0f
                val posY = snapshot?.y ?: 0f
                val attrX = snapshot?.attractorX ?: 0.42f
                val attrY = snapshot?.attractorY ?: -0.24f
                val heading = snapshot?.headingRad ?: 0f

                val bodyCenter = Offset(cx + posX * arenaRadius, cy + posY * arenaRadius)
                val targetCenter = Offset(cx + attrX * arenaRadius, cy + attrY * arenaRadius)

                // Attractor beacon + cytoplasmic gradient line
                val beaconPulse = 10f + 5f * (0.5f + 0.5f * sin(wavePhase))
                drawCircle(
                    color = AccentPeach.copy(alpha = 0.25f),
                    radius = beaconPulse * 1.6f,
                    center = targetCenter
                )
                drawCircle(
                    color = AccentPeach,
                    radius = 7f,
                    center = targetCenter
                )
                drawLine(
                    color = AccentPeach.copy(alpha = 0.28f),
                    start = bodyCenter,
                    end = targetCenter,
                    strokeWidth = 2f
                )

                // 6 Physarum DiffusiveSynapse tendrils
                val tendrilList = snapshot?.tendrils.orEmpty()
                val baseReach = arenaRadius * 0.20f
                for (idx in 0 until 6) {
                    val t = tendrilList.getOrNull(idx)
                    val angle = t?.angleRad ?: (idx * 1.0471976f)
                    val cond = (t?.effectiveConductance ?: 0.72).toFloat()
                    val mold = (t?.moldConductivity ?: 0.75).toFloat()
                    val theta = (t?.liOccupancyTheta ?: 0.06).toFloat().coerceIn(0f, 1f)
                    val impedance = (t?.dendriteImpedance ?: 0.02).toFloat().coerceIn(0f, 5f)

                    val wobble = sin(wavePhase + idx * 1.15f) * 0.14f
                    val reach = (baseReach * (0.72f + cond * 0.42f)).coerceIn(arenaRadius * 0.12f, arenaRadius * 0.46f)
                    val tip = Offset(
                        x = bodyCenter.x + cos(angle + wobble * 0.4f) * reach,
                        y = bodyCenter.y + sin(angle + wobble * 0.4f) * reach
                    )
                    val ctrl = Offset(
                        x = bodyCenter.x + cos(angle + wobble) * (reach * 0.55f),
                        y = bodyCenter.y + sin(angle + wobble) * (reach * 0.55f)
                    )

                    val stressFactor = ((theta * 0.75f) + (impedance * 0.28f)).coerceIn(0f, 1f)
                    val healthyColor = Color(0xFF39D9B8)
                    val stressedColor = if (impedance > 0.6f) QuarantineCrimson else AccentPeach
                    val tubeColor = lerp(healthyColor, stressedColor, stressFactor)
                    val strokeW = (3.5f + mold * 4.5f).coerceIn(3f, 16f)

                    val path = Path().apply {
                        moveTo(bodyCenter.x, bodyCenter.y)
                        quadraticBezierTo(ctrl.x, ctrl.y, tip.x, tip.y)
                    }
                    drawPath(
                        path = path,
                        color = tubeColor.copy(alpha = 0.30f),
                        style = Stroke(width = strokeW * 1.8f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = path,
                        color = tubeColor,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = tubeColor,
                        radius = (strokeW * 0.68f).coerceAtLeast(4.5f),
                        center = tip
                    )
                }

                // Creature nucleus plasmodium
                val somaRadius = (16f + 2.5f * sin(wavePhase * 1.5f)).coerceAtLeast(12f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7DF9DC), PrimaryTeal, Color(0xFF0A4954)),
                        center = bodyCenter,
                        radius = somaRadius * 1.7f
                    ),
                    radius = somaRadius * 1.4f,
                    center = bodyCenter
                )
                drawCircle(
                    color = Color(0xFFDCFFF6),
                    radius = somaRadius * 0.68f,
                    center = bodyCenter
                )
                // Heading arrow
                val arrowTip = Offset(
                    x = bodyCenter.x + cos(heading) * (somaRadius * 1.9f),
                    y = bodyCenter.y + sin(heading) * (somaRadius * 1.9f)
                )
                drawLine(
                    color = Color(0xFFDCFFF6),
                    start = bodyCenter,
                    end = arrowTip,
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Live Physarum Math Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MetricTile(
                label = "Pose (x, y)",
                value = snapshot?.let { "(${"%.2f".format(it.x)}, ${"%.2f".format(it.y)})" } ?: "(0.00, 0.00)",
                accent = PrimaryTeal,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Mean G_eff",
                value = snapshot?.let { "${"%.3f".format(it.meanConductance)}" } ?: "0.850",
                accent = VerifiedEmerald,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "θ_Li / Z_dend",
                value = snapshot?.let { "${"%.2f".format(it.meanLiTheta)} / ${"%.2f".format(it.meanDendriteImpedance)}" } ?: "0.06 / 0.02",
                accent = if ((snapshot?.meanDendriteImpedance ?: 0.0) > 0.35) QuarantineCrimson else SecondaryAzure,
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "Tap anywhere inside the arena above to move the creature (CapabilityLease + Physarum2DArenaGate + Ring 0->1 seal).",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )

        // Action Controls (all >= 48dp min height)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSense,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("body_sense_btn")
            ) {
                Icon(Icons.Rounded.Sensors, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Sense (Ring 0->1)", style = MaterialTheme.typography.labelMedium)
            }

            Button(
                onClick = {
                    val curX = snapshot?.attractorX ?: 0.42f
                    val curY = snapshot?.attractorY ?: -0.24f
                    onActToward(curX, curY, BodyActionKind.FORAGE_PULSE, true, 1.65)
                },
                colors = ButtonDefaults.buttonColors(containerColor = VerifiedEmerald),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("body_forage_btn")
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Verified Pulse", style = MaterialTheme.typography.labelMedium)
            }

            OutlinedButton(
                onClick = {
                    val curX = snapshot?.attractorX ?: 0.42f
                    val curY = snapshot?.attractorY ?: -0.24f
                    onActToward(curX, curY, BodyActionKind.STRESS_NOISE_PULSE, false, 2.4)
                },
                border = BorderStroke(1.dp, AccentPeach),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("body_stress_btn")
            ) {
                Text("Noisy Flux (Dendrite)", color = AccentPeach, style = MaterialTheme.typography.labelMedium)
            }

            OutlinedButton(
                onClick = {
                    val curX = snapshot?.x ?: 0f
                    val curY = snapshot?.y ?: 0f
                    onActToward(curX, curY, BodyActionKind.REST, true, 0.25)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("body_rest_btn")
            ) {
                Text("Anneal / Rest", style = MaterialTheme.typography.labelMedium)
            }

            OutlinedButton(
                onClick = onTestTier4Block,
                border = BorderStroke(1.dp, VaultIndigo),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("body_tier4_block_btn")
            ) {
                Icon(Icons.Rounded.Block, contentDescription = null, tint = VaultIndigo, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Tier 4 Guard (M=0)", color = VaultIndigo, style = MaterialTheme.typography.labelMedium)
            }

            OutlinedButton(
                onClick = onTestPhysicsVeto,
                border = BorderStroke(1.dp, QuarantineCrimson),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("body_physics_veto_btn")
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = QuarantineCrimson, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Bounds Veto Drill", color = QuarantineCrimson, style = MaterialTheme.typography.labelMedium)
            }
        }

        // Last BodyActionReceipt Banner
        if (lastReceipt != null) {
            val accepted = lastReceipt.accepted
            Surface(
                color = if (accepted) VerifiedEmeraldBg else QuarantineCrimsonBg,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, if (accepted) VerifiedEmerald else QuarantineCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("body_receipt_banner")
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (accepted) Icons.Rounded.Verified else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (accepted) VerifiedEmerald else QuarantineCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (accepted) {
                                "ACT ACCEPTED · Lease + ${lastReceipt.safetyVerdict?.gateKind ?: "BodySafetyGate"} Passed"
                            } else {
                                "ACT BLOCKED by ${lastReceipt.blockedBy ?: "Gate"}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (accepted) VerifiedEmerald else QuarantineCrimson
                        )
                    }
                    Text(
                        text = lastReceipt.blockReason ?: (lastReceipt.postSnapshot?.summaryText ?: lastReceipt.leaseSummary),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                    val verdict = lastReceipt.safetyVerdict
                    Text(
                        text = buildString {
                            append(lastReceipt.leaseSummary)
                            if (verdict != null) {
                                append(" · ${verdict.gateKind} ${verdict.latencyMicros}µs")
                                if (verdict.detail.isNotBlank()) {
                                    append(" (${verdict.detail})")
                                }
                            }
                            if (tier4ReadCount != null) {
                                append(" · Tier 4 Read Snapshots: $tier4ReadCount")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Sealed Ring 1 Snapshot Ledger
        if (history.isNotEmpty()) {
            Surface(
                color = SurfaceCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sealed Ring-1 Snapshots (${history.size}) · Tier 4 Readable",
                        style = MaterialTheme.typography.labelLarge,
                        color = SecondaryAzure
                    )
                    history.take(5).forEach { snap ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${snap.stepNumber} (${"%.2f".format(snap.x)}, ${"%.2f".format(snap.y)}) G=${"%.2f".format(snap.meanConductance)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "cid:${snap.ring1Cid.take(10)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = VerifiedEmerald
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SurfaceCard,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
    }
}
