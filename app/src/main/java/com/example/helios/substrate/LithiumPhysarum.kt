package com.example.helios.substrate

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

enum class ModelTier {
    HydrogenFast,
    CarbonDeep
}

data class QuantizedSynapseField(
    val meanConductanceQ16: Int,
    val meanLiThetaQ16: Int,
    val meanDendriteQ16: Int
)

data class DiffusiveSynapse(
    val fromCidHex: String,
    val toCidHex: String,
    val tier: ModelTier,
    var moldConductivity: Double = 0.5,
    var liOccupancyTheta: Double = 0.05,
    var dendriteImpedance: Double = 0.0,
    var liDiffusivity: Double = 0.25,
    var viscosityHint: Double = 0.3,
    var lastStepUnixMs: Long = System.currentTimeMillis()
) {
    fun effectiveConductance(taskViscosity: Double, queuePressure: Double): Double {
        val visc = if (taskViscosity.isFinite()) taskViscosity.coerceIn(0.0, 1.0) else 0.5
        val press = if (queuePressure.isFinite()) queuePressure.coerceAtLeast(0.0) else 0.0

        val tierMatch = when {
            tier == ModelTier.CarbonDeep && visc >= 0.7 -> 1.5
            tier == ModelTier.HydrogenFast && visc < 0.7 -> 1.4
            else -> 0.7
        }

        val vacancy = (1.0 - liOccupancyTheta).coerceIn(0.02, 1.0)
        return (moldConductivity * tierMatch * vacancy) / (1.0 + dendriteImpedance + press * visc)
    }

    fun stepLithiumMold(
        fluxQ: Double,
        verifiedGroundTruth: Boolean,
        neighborMeanTheta: Double,
        dtSecs: Double,
        nowUnixMs: Long
    ) {
        val dt = if (dtSecs.isFinite() && dtSecs > 0.0) dtSecs.coerceAtMost(3600.0) else 0.0
        if (dt == 0.0) {
            lastStepUnixMs = nowUnixMs
            return
        }

        val q = if (fluxQ.isFinite()) abs(fluxQ) else 0.0
        val neighbor = if (neighborMeanTheta.isFinite()) {
            neighborMeanTheta.coerceIn(0.0, 0.99)
        } else {
            liOccupancyTheta
        }

        val laplacianTheta = neighbor - liOccupancyTheta
        val inflow = 0.15 * q
        liOccupancyTheta = (liOccupancyTheta + (liDiffusivity * laplacianTheta + inflow) * dt)
            .coerceIn(0.0, 0.99)

        if (verifiedGroundTruth) {
            dendriteImpedance = (dendriteImpedance - 0.35 * dt).coerceAtLeast(0.0)
        } else if (q > 0.1) {
            dendriteImpedance = (dendriteImpedance + (q.pow(1.5) * 0.4) * dt).coerceAtMost(100.0)
        }

        val liBreakdown = 0.06 + 0.25 * liOccupancyTheta * dendriteImpedance
        val growth = if (verifiedGroundTruth) q.pow(1.15) else 0.15 * q

        moldConductivity = (moldConductivity + (growth - liBreakdown * moldConductivity) * dt)
            .coerceIn(0.02, 10.0)

        viscosityHint = (0.85 * viscosityHint + 0.15 * (dendriteImpedance / (1.0 + dendriteImpedance)))
            .coerceIn(0.0, 1.0)
        lastStepUnixMs = nowUnixMs
    }

    companion object {
        fun edgeKey(fromHex: String, toHex: String): String = "$fromHex:$toHex"

        fun quantizeField(synapses: List<DiffusiveSynapse>): QuantizedSynapseField {
            if (synapses.isEmpty()) {
                return QuantizedSynapseField(0, 0, 0)
            }
            var condAcc = 0L
            var thetaAcc = 0L
            var dendAcc = 0L
            for (s in synapses) {
                val c = if (s.moldConductivity.isFinite()) {
                    (s.moldConductivity.coerceIn(0.0, 10.0) * 6553.5).roundToLong()
                } else 0L
                val t = if (s.liOccupancyTheta.isFinite()) {
                    (s.liOccupancyTheta.coerceIn(0.0, 1.0) * 65535.0).roundToLong()
                } else 0L
                val d = if (s.dendriteImpedance.isFinite()) {
                    (s.dendriteImpedance.coerceIn(0.0, 100.0) * 655.35).roundToLong()
                } else 0L
                condAcc += c
                thetaAcc += t
                dendAcc += d
            }
            val n = synapses.size.toLong()
            return QuantizedSynapseField(
                meanConductanceQ16 = (condAcc / n).coerceAtMost(65535L).toInt(),
                meanLiThetaQ16 = (thetaAcc / n).coerceAtMost(65535L).toInt(),
                meanDendriteQ16 = (dendAcc / n).coerceAtMost(65535L).toInt()
            )
        }
    }
}
