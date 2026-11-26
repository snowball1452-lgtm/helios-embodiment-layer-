package com.example.helios.security

import com.example.helios.computer.TwinSafetyVerdict

enum class EdgeGaugeStatus {
    ARMED,
    DEGRADED,
    TRIPPED
}

data class EdgeGaugeSnapshot(
    val edgeNumber: Int,
    val title: String,
    val domainTag: String, // "V1" or "V2"
    val status: EdgeGaugeStatus,
    val currentMetric: String,
    val threshold: String,
    val tripActionSummary: String,
    val lastDetail: String
)

object SeedPodGaugeRegistry {
    fun buildAllGauges(
        provenance: ProvenanceVerificationResult,
        cutover: CutoverDomainAttestation,
        gateCoverage: GateCoverageState,
        bootHealth: BootHealthState,
        vaultChain: VaultChainStatus,
        latestTwinVerdict: TwinSafetyVerdict?
    ): List<EdgeGaugeSnapshot> {
        val edge1 = EdgeGaugeSnapshot(
            edgeNumber = 1,
            title = "Edge 1 · Provenance Check",
            domainTag = "V1",
            status = if (provenance.passed) EdgeGaugeStatus.ARMED else EdgeGaugeStatus.TRIPPED,
            currentMetric = if (provenance.passed) "3/3 Verified" else "REFUSED PULL",
            threshold = "3/3 (Sig + SLSA + Rekor, pinned digest)",
            tripActionSummary = "Refuses pull & stays on pinned ${provenance.activePinnedDigest.take(15)}…",
            lastDetail = provenance.detail
        )

        val edge2 = EdgeGaugeSnapshot(
            edgeNumber = 2,
            title = "Edge 2 · Two-Domain Cutover",
            domainTag = "V1",
            status = if (cutover.cutoverApproved) EdgeGaugeStatus.ARMED else EdgeGaugeStatus.TRIPPED,
            currentMetric = if (cutover.cutoverApproved) "Slot ${bootHealth.activeSlot} Quorum OK" else "HELD Slot ${bootHealth.activeSlot}",
            threshold = "Slot A canary PASS AND Phone key verified",
            tripActionSummary = "Rejects cutover on domain disagreement",
            lastDetail = cutover.detail
        )

        val edge3 = EdgeGaugeSnapshot(
            edgeNumber = 3,
            title = "Edge 3 · Gate Coverage",
            domainTag = "V1/V2",
            status = if (gateCoverage.coveragePercent >= 99.9f) EdgeGaugeStatus.ARMED else EdgeGaugeStatus.TRIPPED,
            currentMetric = "${"%.0f".format(gateCoverage.coveragePercent)}% (${gateCoverage.bypassAttemptsRefused} refused)",
            threshold = "100% gated (0 bypasses) + Regression ${gateCoverage.regressionSuitePassed}/${gateCoverage.regressionSuiteTotal}",
            tripActionSummary = "Hard block privileged move without gate verdict",
            lastDetail = gateCoverage.statusDetail
        )

        val edge4 = EdgeGaugeSnapshot(
            edgeNumber = 4,
            title = "Edge 4 · Boot Health & Recovery",
            domainTag = "V1/V2",
            status = when {
                bootHealth.recoveryFallbackActive -> EdgeGaugeStatus.TRIPPED
                bootHealth.consecutiveBootFailures > 0 -> EdgeGaugeStatus.DEGRADED
                else -> EdgeGaugeStatus.ARMED
            },
            currentMetric = "Slot ${bootHealth.activeSlot} · ${bootHealth.consecutiveBootFailures}/${bootHealth.failureThreshold} fails" +
                if (bootHealth.lastTimeToRecoveryMs > 0L) " · TTR ${bootHealth.lastTimeToRecoveryMs}ms" else "",
            threshold = "Auto-rollback at 3 failed boots / ${bootHealth.watchdogTimeoutSec}s WDT",
            tripActionSummary = "Boots signed Recovery image; QR gen #${bootHealth.qrPairingGeneration} keeps vault",
            lastDetail = bootHealth.statusDetail
        )

        val edge5 = EdgeGaugeSnapshot(
            edgeNumber = 5,
            title = "Edge 5 · Vault Chain & CoW",
            domainTag = "V1/V2",
            status = if (vaultChain.chainIntact && !vaultChain.quarantined) EdgeGaugeStatus.ARMED else EdgeGaugeStatus.TRIPPED,
            currentMetric = "${vaultChain.entryCount} links · Head ${vaultChain.headHashHex.take(10)}",
            threshold = "0 broken BLAKE3 links + Helios B isolated",
            tripActionSummary = "Quarantines chain break; one-tap CoW snapshot rollback",
            lastDetail = vaultChain.statusDetail
        )

        val edge6 = EdgeGaugeSnapshot(
            edgeNumber = 6,
            title = "Edge 6 · Sim Parity (MuJoCo)",
            domainTag = "V2",
            status = when {
                latestTwinVerdict == null -> EdgeGaugeStatus.ARMED
                !latestTwinVerdict.parityPassed -> EdgeGaugeStatus.TRIPPED
                else -> EdgeGaugeStatus.ARMED
            },
            currentMetric = if (latestTwinVerdict == null) {
                "MuJoCo Locked · rapier3d PARKED"
            } else {
                "Δ${"%.1f".format(latestTwinVerdict.parityErrorMm)}mm / ${"%.1f".format(latestTwinVerdict.parityErrorDeg)}°"
            },
            threshold = "MuJoCo <= 4.0mm & <= 1.5° (rapier3d PARKED)",
            tripActionSummary = "Flags parity drift before hardware cutover",
            lastDetail = if (latestTwinVerdict == null) {
                "Source of truth locked to so101-tabletop-mujoco"
            } else {
                "${latestTwinVerdict.simEngineLocked} · ${latestTwinVerdict.parkedSimEngine}"
            }
        )

        val edge7 = EdgeGaugeSnapshot(
            edgeNumber = 7,
            title = "Edge 7 · Two-Tier Veto Budgets",
            domainTag = "V2",
            status = when {
                latestTwinVerdict == null -> EdgeGaugeStatus.ARMED
                !latestTwinVerdict.approvedForActuator -> EdgeGaugeStatus.TRIPPED
                latestTwinVerdict.degradedMode -> EdgeGaugeStatus.DEGRADED
                else -> EdgeGaugeStatus.ARMED
            },
            currentMetric = if (latestTwinVerdict == null) {
                "<5ms Fast / 500ms MC Ready"
            } else {
                val fastMs = latestTwinVerdict.fastBoundLatencyMicros / 1000f
                "${"%.2f".format(fastMs)}ms / ${latestTwinVerdict.monteCarloLatencyMs}ms" +
                    if (latestTwinVerdict.degradedMode) " (ADAPTIVE ${latestTwinVerdict.rolloutsRun})" else ""
            },
            threshold = "Fast <= 5ms | Monte Carlo <= 500ms (fail closed)",
            tripActionSummary = "Adapts rollouts + raises safety margin on slow HW; vetoes overrun",
            lastDetail = latestTwinVerdict?.vetoReason
                ?: "Dual latency gates armed for SO-ARM101 trajectories"
        )

        return listOf(edge1, edge2, edge3, edge4, edge5, edge6, edge7)
    }
}
