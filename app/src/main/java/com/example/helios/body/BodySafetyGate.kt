package com.example.helios.body

import com.example.helios.computer.TwinPhysicsGate
import com.example.helios.computer.TwinSafetyVerdict
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class BodySafetyVerdict(
    val approved: Boolean,
    val gateKind: String,
    val latencyMicros: Long,
    val hasNonFiniteFault: Boolean = false,
    val vetoReason: String? = null,
    val detail: String = "",
    val twinVerdict: TwinSafetyVerdict? = null
)

/**
 * Pluggable per-body physics & safety gate evaluated prior to every [HeliosBody.act].
 */
interface BodySafetyGate {
    val gateName: String

    suspend fun evaluate(
        intent: BodyIntent,
        currentSnapshot: BodyStateSnapshot
    ): BodySafetyVerdict
}

/**
 * Dedicated 2D Arena Safety Gate for [PhysarumCreatureBody].
 * Enforces:
 * 1. NaN / Inf armor across intent inputs and current kinematic scalars
 * 2. 2D normalized arena boundary limits (`[-arenaHalfExtent, +arenaHalfExtent]`)
 * 3. Max step velocity & metabolic flux limits
 */
class PhysarumArenaSafetyGate(
    val arenaHalfExtent: Float = 1.0f,
    val maxStepSpeed: Float = 0.45f,
    val maxFluxQ: Double = 6.0,
    val maxDtSecs: Double = 4.0
) : BodySafetyGate {

    override val gateName: String = "Physarum2DArenaGate"

    override suspend fun evaluate(
        intent: BodyIntent,
        currentSnapshot: BodyStateSnapshot
    ): BodySafetyVerdict {
        val startNs = System.nanoTime()
        fun elapsedUs(): Long = ((System.nanoTime() - startNs) / 1_000L).coerceAtLeast(1L)

        if (intent.injectFault) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                hasNonFiniteFault = true,
                vetoReason = "Synthetic fault injected — 2D Arena Gate vetoed actuation"
            )
        }

        val scalarsFinite = intent.targetX.isFinite() &&
            intent.targetY.isFinite() &&
            intent.fluxQ.isFinite() &&
            intent.dtSecs.isFinite() &&
            intent.taskViscosity.isFinite() &&
            currentSnapshot.x.isFinite() &&
            currentSnapshot.y.isFinite() &&
            currentSnapshot.vx.isFinite() &&
            currentSnapshot.vy.isFinite() &&
            currentSnapshot.meanConductance.isFinite()

        if (!scalarsFinite) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                hasNonFiniteFault = true,
                vetoReason = "2D Arena NaN/Inf input fault detected"
            )
        }

        if (abs(intent.targetX) > arenaHalfExtent || abs(intent.targetY) > arenaHalfExtent) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                vetoReason = "Target (${"%.2f".format(intent.targetX)}, ${"%.2f".format(intent.targetY)}) exceeds 2D arena bounds ±${"%.2f".format(arenaHalfExtent)}"
            )
        }

        if (intent.fluxQ < 0.0 || intent.fluxQ > maxFluxQ) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                vetoReason = "Metabolic flux ${"%.2f".format(intent.fluxQ)} exceeds [0.0, ${"%.2f".format(maxFluxQ)}] cap"
            )
        }

        if (intent.dtSecs <= 0.0 || intent.dtSecs > maxDtSecs) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                vetoReason = "Time step dt=${"%.2f".format(intent.dtSecs)}s outside (0, ${"%.2f".format(maxDtSecs)}]s envelope"
            )
        }

        val dx = (intent.targetX - currentSnapshot.x).toDouble()
        val dy = (intent.targetY - currentSnapshot.y).toDouble()
        val dist = hypot(dx, dy)
        val dirX = if (dist > 1e-4) dx / dist else cos(currentSnapshot.headingRad.toDouble())
        val dirY = if (dist > 1e-4) dy / dist else sin(currentSnapshot.headingRad.toDouble())

        val predictedSpeed = if (intent.actionKind == BodyActionKind.REST) {
            hypot(currentSnapshot.vx * 0.35f, currentSnapshot.vy * 0.35f)
        } else {
            val meanG = currentSnapshot.meanConductance.coerceIn(0.05, 5.0)
            val fluxBoost = (intent.fluxQ / 1.5).coerceAtLeast(0.2)
            val dtScale = (intent.dtSecs / 0.45).coerceIn(0.25, 4.0)
            val pullStrength = (0.18 + meanG * 0.14) * fluxBoost * dtScale
            val rawVx = (currentSnapshot.vx * 0.42 + dirX * dist.coerceAtMost(0.55) * pullStrength).toFloat()
            val rawVy = (currentSnapshot.vy * 0.42 + dirY * dist.coerceAtMost(0.55) * pullStrength).toFloat()
            hypot(rawVx, rawVy)
        }

        if (!predictedSpeed.isFinite()) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                hasNonFiniteFault = true,
                vetoReason = "Predicted 2D velocity is non-finite"
            )
        }

        if (predictedSpeed > maxStepSpeed) {
            return BodySafetyVerdict(
                approved = false,
                gateKind = gateName,
                latencyMicros = elapsedUs(),
                vetoReason = "Predicted 2D velocity ${"%.2f".format(predictedSpeed)} exceeds max ${"%.2f".format(maxStepSpeed)} u/step"
            )
        }

        return BodySafetyVerdict(
            approved = true,
            gateKind = gateName,
            latencyMicros = elapsedUs(),
            detail = "Bounds ±${"%.2f".format(arenaHalfExtent)} OK · v=${"%.2f".format(predictedSpeed)}/${"%.2f".format(maxStepSpeed)} u/step · NaN armor OK"
        )
    }
}

/**
 * SO-101 Hardware / MuJoCo Adapter wrapping [TwinPhysicsGate] behind [BodySafetyGate].
 * SO-101 retains its 5-DOF / 6-DOF kinematics, <5ms bounds, and 500ms Monte Carlo gate.
 */
class So101TwinSafetyGate(
    private val twinPhysicsGate: TwinPhysicsGate,
    private val targetJointsProvider: (BodyIntent) -> List<Float> = { _ -> listOf(15f, -25f, 40f, -15f, 10f) },
    private val payloadKg: Float = 0.85f,
    private val baseFriction: Float = 0.72f,
    private val frictionSigma: Float = 0.08f,
    private val maxAllowedTorqueNm: Float = 22.0f
) : BodySafetyGate {

    override val gateName: String = "SO101TwinPhysicsGate"

    override suspend fun evaluate(
        intent: BodyIntent,
        currentSnapshot: BodyStateSnapshot
    ): BodySafetyVerdict {
        val verdict = twinPhysicsGate.runSafetyRehearsal(
            targetJointsDeg = targetJointsProvider(intent),
            baseFriction = baseFriction,
            frictionSigma = frictionSigma,
            maxAllowedTorqueNm = maxAllowedTorqueNm,
            payloadKg = payloadKg,
            injectFault = intent.injectFault
        )
        return BodySafetyVerdict(
            approved = verdict.approvedForActuator,
            gateKind = gateName,
            latencyMicros = verdict.durationMicros,
            hasNonFiniteFault = verdict.hasNonFiniteFault,
            vetoReason = verdict.vetoReason,
            detail = "Fast ${verdict.fastBoundLatencyMicros}µs / MC ${verdict.monteCarloLatencyMs}ms (CVaR ${(verdict.cvarRiskScore * 100).toInt()}%)",
            twinVerdict = verdict
        )
    }
}
