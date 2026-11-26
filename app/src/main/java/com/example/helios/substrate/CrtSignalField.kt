package com.example.helios.substrate

import kotlin.math.abs
import kotlin.math.sqrt

const val CRT_LANES = 256

data class CrtTuneStatus(
    val syncCoherence: Float,
    val locked: Boolean,
    val meanBurnIn: Float,
    val frameCount: Long,
    val phosphorSnapshot: FloatArray = FloatArray(0),
    val burnInSnapshot: FloatArray = FloatArray(0)
)

/**
 * Fixed 256-lane CRT Static-to-Picture Tuner with Fickian Li+ anti-burn-in diffusion.
 * Allocates fixed-size arrays once and updates in-place with deterministic math.
 */
class CrtSignalField(lockThreshold: Float = 0.70f) {
    val phosphor = FloatArray(CRT_LANES)
    val liBurnIn = FloatArray(CRT_LANES)
    var syncCoherence: Float = 0f
        private set
    var lockThreshold: Float = lockThreshold.coerceIn(0.1f, 0.99f)
        set(value) {
            field = value.coerceIn(0.1f, 0.99f)
        }
    var frameCount: Long = 0L
        private set

    @Synchronized
    fun tuneFrame(incomingWave: FloatArray, verified: Boolean): CrtTuneStatus {
        var dotSignal = 0f
        var normA = 0f
        var normB = 0f
        var burnSum = 0f

        for (i in 0 until CRT_LANES) {
            val raw = if (i < incomingWave.size) incomingWave[i] else 0f
            val sample = if (raw.isFinite()) raw.coerceIn(-10f, 10f) else 0f

            val left = liBurnIn[(i + CRT_LANES - 1) and (CRT_LANES - 1)]
            val right = liBurnIn[(i + 1) and (CRT_LANES - 1)]
            val laplacian = 0.5f * (left + right) - liBurnIn[i]

            val strip = if (verified) 0.12f else 0f
            liBurnIn[i] = (liBurnIn[i] + 0.08f * laplacian + 0.05f * abs(sample) - strip)
                .coerceIn(0f, 0.95f)

            val headroom = 1f - liBurnIn[i]
            phosphor[i] = 0.88f * phosphor[i] + (0.12f * headroom) * sample

            dotSignal += phosphor[i] * sample
            normA += phosphor[i] * phosphor[i]
            normB += sample * sample
            burnSum += liBurnIn[i]
        }

        val denom = (sqrt(normA) * sqrt(normB)).coerceAtLeast(1e-6f)
        syncCoherence = (dotSignal / denom).coerceIn(0f, 1f)
        frameCount += 1L

        return CrtTuneStatus(
            syncCoherence = syncCoherence,
            locked = syncCoherence >= lockThreshold,
            meanBurnIn = burnSum / CRT_LANES.toFloat(),
            frameCount = frameCount,
            phosphorSnapshot = phosphor.copyOf(),
            burnInSnapshot = liBurnIn.copyOf()
        )
    }

    @Synchronized
    fun currentStatus(): CrtTuneStatus {
        var burnSum = 0f
        for (i in 0 until CRT_LANES) burnSum += liBurnIn[i]
        return CrtTuneStatus(
            syncCoherence = syncCoherence,
            locked = syncCoherence >= lockThreshold,
            meanBurnIn = burnSum / CRT_LANES.toFloat(),
            frameCount = frameCount,
            phosphorSnapshot = phosphor.copyOf(),
            burnInSnapshot = liBurnIn.copyOf()
        )
    }

    @Synchronized
    fun resetPhosphor() {
        phosphor.fill(0f)
        syncCoherence = 0f
    }

    companion object {
        private val WAVE_DOMAIN = "HELIOS_CRT_WAVE_V1".toByteArray(Charsets.UTF_8)

        fun projectBytesToWave(bytes: ByteArray): FloatArray {
            val wave = FloatArray(CRT_LANES)
            if (bytes.isEmpty()) return wave

            val xof = Blake3.Hasher()
                .update(WAVE_DOMAIN)
                .update(bytes)
                .finalizeBytes(CRT_LANES)

            for (i in 0 until CRT_LANES) {
                val signedXof = ((xof[i].toInt() and 0xFF) / 127.5f) - 1f
                val rawB = (bytes[i % bytes.size].toInt() and 0xFF) / 255f
                wave[i] = (0.75f * signedXof) + (0.25f * (rawB * 2f - 1f))
            }
            return wave
        }
    }
}
