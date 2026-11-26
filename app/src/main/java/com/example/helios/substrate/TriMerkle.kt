package com.example.helios.substrate

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.roundToInt

const val SPLAT_BYTE_LEN = 68
const val TRIAD_BYTE_LEN = 128
val GENESIS_HASH = ByteArray(32)

data class GaussianSplat8D(
    val mu: FloatArray = FloatArray(8),
    val invDiagVar: FloatArray = FloatArray(8) { 1f },
    val weight: Float = 1f
) {
    fun fieldInfluence(x: FloatArray): Float {
        var mahalanobisSq = 0f
        for (d in 0 until 8) {
            val xd = if (d < x.size && x[d].isFinite()) x[d] else 0f
            val md = if (mu[d].isFinite()) mu[d] else 0f
            val iv = if (invDiagVar[d].isFinite()) invDiagVar[d].coerceAtLeast(0f) else 1f
            val diff = xd - md
            mahalanobisSq += diff * diff * iv
        }
        val w = if (weight.isFinite()) weight else 0f
        return w * exp(-0.5f * mahalanobisSq)
    }

    fun quantizedFieldCell(): ByteArray {
        val cell = ByteArray(8)
        for (d in 0 until 8) {
            val v = if (mu[d].isFinite()) mu[d] else 0f
            cell[d] = ((v.coerceIn(-4f, 4f) + 4f) * 31.875f).roundToInt().coerceIn(0, 255).toByte()
        }
        return cell
    }

    fun quantizedPrecisionQ16(): IntArray {
        return IntArray(8) { d ->
            val v = if (invDiagVar[d].isFinite()) invDiagVar[d] else 1f
            (v.coerceIn(0f, 655.35f) * 100f).roundToInt().coerceIn(0, 65535)
        }
    }

    fun toBytes(): ByteArray {
        val buf = ByteBuffer.allocate(SPLAT_BYTE_LEN).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 8) buf.putFloat(mu[i])
        for (i in 0 until 8) buf.putFloat(invDiagVar[i])
        buf.putFloat(weight)
        return buf.array()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GaussianSplat8D) return false
        return mu.contentEquals(other.mu) &&
            invDiagVar.contentEquals(other.invDiagVar) &&
            weight == other.weight
    }

    override fun hashCode(): Int {
        var result = mu.contentHashCode()
        result = 31 * result + invDiagVar.contentHashCode()
        result = 31 * result + weight.hashCode()
        return result
    }

    companion object {
        fun fromSigma(mu: FloatArray, sigma: Float, weight: Float = 1f): GaussianSplat8D {
            val s = if (sigma.isFinite()) sigma.coerceIn(0.05f, 10f) else 1f
            val precision = 1f / (s * s)
            val cleanMu = FloatArray(8) { i ->
                val v = if (i < mu.size) mu[i] else 0f
                if (v.isFinite()) v.coerceIn(-4f, 4f) else 0f
            }
            val cleanW = if (weight.isFinite()) weight.coerceIn(0f, 10f) else 1f
            return GaussianSplat8D(cleanMu, FloatArray(8) { precision }, cleanW)
        }

        fun fromBytes(bytes: ByteArray): GaussianSplat8D {
            require(bytes.size == SPLAT_BYTE_LEN) {
                "Expected $SPLAT_BYTE_LEN bytes for GaussianSplat8D, got ${bytes.size}"
            }
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val mu = FloatArray(8) { buf.float }
            val invDiag = FloatArray(8) { buf.float }
            val weight = buf.float
            return GaussianSplat8D(mu, invDiag, weight)
        }

        /** Deterministic 8D semantic coordinate projection from arbitrary payload bytes. */
        fun projectTextToMu8D(text: String): FloatArray {
            val digest = Blake3.Hasher()
                .update("HELIOS_MU_8D_V1")
                .update(text)
                .finalizeBytes(32)
            val out = FloatArray(8)
            for (d in 0 until 8) {
                val b0 = digest[d * 2].toInt() and 0xFF
                val b1 = digest[d * 2 + 1].toInt() and 0xFF
                val unit = ((b0 shl 8) or b1) / 65535f
                out[d] = (unit * 4f) - 2f
            }
            return out
        }
    }
}

data class QuantizedPhenoField(
    val splatCell: ByteArray,
    val splatPrecisionQ16: IntArray,
    val synapseField: QuantizedSynapseField,
    val ring3PhenoDigest: ByteArray
) {
    fun feedHasher(hasher: Blake3.Hasher) {
        hasher.update(splatCell)
        for (p in splatPrecisionQ16) hasher.updateUInt16LE(p)
        hasher.updateUInt16LE(synapseField.meanConductanceQ16)
        hasher.updateUInt16LE(synapseField.meanLiThetaQ16)
        hasher.updateUInt16LE(synapseField.meanDendriteQ16)
        hasher.update(ring3PhenoDigest)
    }

    companion object {
        fun fromComponents(
            splat: GaussianSplat8D,
            synapseField: QuantizedSynapseField,
            ring3PhenoDigest: ByteArray
        ): QuantizedPhenoField = QuantizedPhenoField(
            splatCell = splat.quantizedFieldCell(),
            splatPrecisionQ16 = splat.quantizedPrecisionQ16(),
            synapseField = synapseField,
            ring3PhenoDigest = ring3PhenoDigest
        )
    }
}

data class TriMerkleVertex(
    val contentRoot: ByteArray,
    val causalRoot: ByteArray,
    val fieldRoot: ByteArray,
    val triadSeal: ByteArray
) {
    val contentRootHex: String get() = Blake3.toHex(contentRoot)
    val causalRootHex: String get() = Blake3.toHex(causalRoot)
    val fieldRootHex: String get() = Blake3.toHex(fieldRoot)
    val triadSealHex: String get() = Blake3.toHex(triadSeal)

    fun verifySeal(): Boolean = triadSeal.contentEquals(computeSeal(contentRoot, causalRoot, fieldRoot))

    fun toBytes(): ByteArray {
        val out = ByteArray(TRIAD_BYTE_LEN)
        System.arraycopy(contentRoot, 0, out, 0, 32)
        System.arraycopy(causalRoot, 0, out, 32, 32)
        System.arraycopy(fieldRoot, 0, out, 64, 32)
        System.arraycopy(triadSeal, 0, out, 96, 32)
        return out
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TriMerkleVertex) return false
        return contentRoot.contentEquals(other.contentRoot) &&
            causalRoot.contentEquals(other.causalRoot) &&
            fieldRoot.contentEquals(other.fieldRoot) &&
            triadSeal.contentEquals(other.triadSeal)
    }

    override fun hashCode(): Int {
        var result = contentRoot.contentHashCode()
        result = 31 * result + causalRoot.contentHashCode()
        result = 31 * result + fieldRoot.contentHashCode()
        result = 31 * result + triadSeal.contentHashCode()
        return result
    }

    companion object {
        fun forgeThreeAtOnce(
            payload: ByteArray,
            prevCausalRoot: ByteArray,
            createdUnixMs: Long,
            originIslandId: String,
            prevFieldRoot: ByteArray,
            quantizedField: QuantizedPhenoField
        ): TriMerkleVertex {
            val contentRoot = Blake3.hash(payload)

            val originBytes = originIslandId.toByteArray(Charsets.UTF_8)
            val causalRoot = Blake3.Hasher()
                .update("HELIOS_AXIS2_CAUSAL_V1")
                .update(prevCausalRoot)
                .updateLongLE(createdUnixMs)
                .updateLongLE(originBytes.size.toLong())
                .update(originBytes)
                .update(contentRoot)
                .finalizeBytes()

            val fieldHasher = Blake3.Hasher()
                .update("HELIOS_AXIS3_FIELD_V1")
                .update(prevFieldRoot)
            quantizedField.feedHasher(fieldHasher)
            fieldHasher.update(contentRoot)
            val fieldRoot = fieldHasher.finalizeBytes()

            val triadSeal = computeSeal(contentRoot, causalRoot, fieldRoot)
            return TriMerkleVertex(contentRoot, causalRoot, fieldRoot, triadSeal)
        }

        fun computeSeal(contentRoot: ByteArray, causalRoot: ByteArray, fieldRoot: ByteArray): ByteArray =
            Blake3.Hasher()
                .update("HELIOS_TRIAD_SEAL_V1")
                .update(contentRoot)
                .update(causalRoot)
                .update(fieldRoot)
                .finalizeBytes()

        fun fromBytes(bytes: ByteArray): TriMerkleVertex {
            require(bytes.size == TRIAD_BYTE_LEN) {
                "Expected $TRIAD_BYTE_LEN bytes for TriMerkleVertex, got ${bytes.size}"
            }
            return TriMerkleVertex(
                contentRoot = bytes.copyOfRange(0, 32),
                causalRoot = bytes.copyOfRange(32, 64),
                fieldRoot = bytes.copyOfRange(64, 96),
                triadSeal = bytes.copyOfRange(96, 128)
            )
        }
    }
}
