package com.example.helios.body

import com.example.helios.security.CapabilityLease
import java.util.UUID

enum class BodyActionKind(val label: String) {
    MOVE_TOWARD("Move Toward"),
    FORAGE_PULSE("Forage Pulse"),
    STRESS_NOISE_PULSE("Noisy Stress"),
    REST("Rest / Anneal")
}

data class TendrilState(
    val index: Int,
    val angleRad: Float,
    val fromCidHex: String,
    val toCidHex: String,
    val moldConductivity: Double,
    val liOccupancyTheta: Double,
    val dendriteImpedance: Double,
    val effectiveConductance: Double,
    val viscosityHint: Double
)

data class BodyIntent(
    val intentId: String = "intent-${UUID.randomUUID().toString().take(8)}",
    val actionKind: BodyActionKind = BodyActionKind.MOVE_TOWARD,
    val targetX: Float = 0.0f,
    val targetY: Float = 0.0f,
    val fluxQ: Double = 1.45,
    val taskViscosity: Double = 0.25,
    val verifiedGroundTruth: Boolean = true,
    val dtSecs: Double = 0.45,
    val injectFault: Boolean = false,
    val lease: CapabilityLease = CapabilityLease.defaultInteractiveLease("body-operator"),
    val leaseAlreadyConsumedForTurn: Boolean = false
)

data class BodyStateSnapshot(
    val bodyId: String,
    val bodyName: String,
    val bodyKind: String,
    val stepNumber: Int,
    val timestampMs: Long,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val attractorX: Float,
    val attractorY: Float,
    val headingRad: Float,
    val meanConductance: Double,
    val meanMoldConductivity: Double,
    val meanLiTheta: Double,
    val meanDendriteImpedance: Double,
    val meanViscosity: Double,
    val tendrils: List<TendrilState>,
    val ring0Cid: String,
    val ring1Cid: String,
    val triadSealHex: String,
    val causalRootHex: String,
    val fieldRootHex: String,
    val immuneStageLabel: String,
    val triadVerified: Boolean,
    val parentCid: String?,
    val summaryText: String
)

data class BodyActionReceipt(
    val intentId: String,
    val bodyId: String,
    val accepted: Boolean,
    val blockedBy: String? = null,
    val blockReason: String? = null,
    val leaseId: String,
    val leaseSummary: String,
    val updatedLease: CapabilityLease? = null,
    val safetyVerdict: BodySafetyVerdict? = null,
    val preSnapshot: BodyStateSnapshot,
    val postSnapshot: BodyStateSnapshot? = null,
    val executedAtMs: Long = System.currentTimeMillis()
)

/**
 * Step 0 / 0.5 Embodied Body Contract.
 * Every concrete Helios embodiment plugs into this uniform sense -> Ring 0->1 seal -> gated act interface
 * backed by its own pluggable [BodySafetyGate].
 */
interface HeliosBody {
    val bodyId: String
    val bodyName: String
    val bodyKind: String
    val safetyGate: BodySafetyGate

    /**
     * Observe live body kinematics/physiology and seal a snapshot into HeliocentricStore (Ring 0 -> Ring 1).
     */
    suspend fun sense(): BodyStateSnapshot

    /**
     * Attempt an embodied action gated by [CapabilityLease] and [safetyGate].
     * Tier 4 leases (maxMutations = 0) are never permitted to execute act().
     */
    suspend fun act(intent: BodyIntent): BodyActionReceipt

    /**
     * Read-only access to Ring 1 sealed snapshots (explicitly permitted for Tier 4 maxMutations = 0).
     */
    suspend fun readSealedSnapshots(
        lease: CapabilityLease = CapabilityLease.tier4RetrievalLease("tier4-body-reader"),
        limit: Int = 12,
        leaseAlreadyConsumedForTurn: Boolean = false
    ): List<BodyStateSnapshot>
}
