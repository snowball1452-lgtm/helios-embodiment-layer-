package com.example.helios.computer

import com.example.helios.substrate.Blake3
import com.example.helios.substrate.DiffusiveSynapse
import org.json.JSONObject

/**
 * Typed compact inter-agent primitives ("Caveman Protocol") for token-efficient execution.
 * Natural language stays at the user boundary; inner loops operate on strict primitives.
 */
sealed class CavemanPrimitive {
    data class Read(val path: String) : CavemanPrimitive()
    data class Write(val path: String, val content: String) : CavemanPrimitive()
    data class Mkdir(val path: String) : CavemanPrimitive()
    data class Exec(val command: String) : CavemanPrimitive()
    data class AssertHash(val path: String, val expectedBlake3Prefix: String) : CavemanPrimitive()
    data class Escalate(val reason: String) : CavemanPrimitive()
    data class ArtifactEmit(val type: String, val name: String, val path: String) : CavemanPrimitive()
    data class ShareArtifact(val path: String, val target: String) : CavemanPrimitive()

    fun formatCompact(): String = when (this) {
        is Read -> "READ(path=\"$path\")"
        is Write -> "WRITE(path=\"$path\",len=${content.length})"
        is Mkdir -> "MKDIR(path=\"$path\")"
        is Exec -> "EXEC(cmd=\"$command\")"
        is AssertHash -> "ASSERT_HASH(path=\"$path\",prefix=$expectedBlake3Prefix)"
        is Escalate -> "ESCALATE(reason=\"$reason\")"
        is ArtifactEmit -> "ARTIFACT(type=$type,name=\"$name\",path=\"$path\")"
        is ShareArtifact -> "SHARE_ARTIFACT(path=\"$path\",target=$target)"
    }

    companion object {
        fun tryParseToolAsPrimitive(toolName: String, args: JSONObject): CavemanPrimitive? = when (toolName) {
            "computer.read_file" -> Read(args.optString("path"))
            "computer.write_file" -> Write(args.optString("path"), args.optString("content"))
            "computer.mkdir" -> Mkdir(args.optString("path"))
            "computer.exec" -> Exec(args.optString("command"))
            "artifact.share" -> ShareArtifact(args.optString("path"), "sharesheet")
            "google.drive.convert_sheet" -> ShareArtifact(args.optString("path"), "google_sheet")
            "google.drive.convert_doc" -> ShareArtifact(args.optString("path"), "google_doc")
            else -> null
        }
    }
}

enum class DeltaAssertVerdict {
    PASS,
    NO_CHANGE,
    MISMATCH
}

data class VerifiedMotorReceipt(
    val toolName: String,
    val primitiveSummary: String,
    val preStateHashHex: String,
    val postStateHashHex: String,
    val diskDigestHex: String?,
    val proofVerified: Boolean,
    val deltaVerdict: DeltaAssertVerdict,
    val detail: String,
    val latencyMs: Long
)

/**
 * Computes closed-loop DriftWatchdog health against the 0.94 ceiling by combining:
 * - Dendrite impedance from Layer 2 Lithium-Physarum synapses
 * - CRT Li+ anti-burn-in saturation
 * - Consecutive NO_CHANGE / identical failure counter
 */
object DriftWatchdog {
    const val DRIFT_HARD_STOP_THRESHOLD = 0.94

    fun computeDriftScore(
        synapses: List<DiffusiveSynapse>,
        meanCrtBurnIn: Float,
        consecutiveNoChangeCount: Int
    ): Double {
        val meanImpedanceNorm = if (synapses.isEmpty()) {
            0.0
        } else {
            synapses.map { it.dendriteImpedance / (1.0 + it.dendriteImpedance) }.average()
        }
        val burnComponent = meanCrtBurnIn.toDouble().coerceIn(0.0, 1.0)
        val stallComponent = (consecutiveNoChangeCount.coerceAtLeast(0) / 3.0).coerceIn(0.0, 1.0)
        return (0.40 * meanImpedanceNorm + 0.25 * burnComponent + 0.55 * stallComponent)
            .coerceIn(0.0, 1.0)
    }
}

/**
 * Layer 3 Closed-Loop Proof-of-Work & Disk/UI Delta Oracle.
 * Never accepts LLM self-reporting: captures pre-hash and asserts on-disk existence,
 * BLAKE3 digest, and state delta (`PASS` vs `NO_CHANGE` vs `MISMATCH`) so Layer 2 Lithium physics
 * receive real `verifiedGroundTruth: Boolean`.
 */
class MotorProofVerifier(
    private val fileSystem: AgentFileSystem
) {
    suspend fun capturePreHash(targetVirtualPath: String?): String {
        if (!targetVirtualPath.isNullOrBlank()) {
            val resolved = runCatching { fileSystem.resolvePath(targetVirtualPath) }.getOrNull()
            if (resolved != null && resolved.exists() && resolved.isFile) {
                return Blake3.toHex(Blake3.hash(resolved.readBytes())).take(16)
            }
        }
        val stateObj = fileSystem.loadAgentState().toString()
        return Blake3.toHex(Blake3.hash(stateObj.toByteArray(Charsets.UTF_8))).take(16)
    }

    suspend fun verifyFileWriteProof(
        virtualPath: String,
        expectedContent: String,
        preHashHex: String,
        startMs: Long
    ): VerifiedMotorReceipt {
        val resolved = fileSystem.resolvePath(virtualPath)
        val exists = resolved.exists() && resolved.isFile
        val actualDigest = if (exists) Blake3.toHex(Blake3.hash(resolved.readBytes())) else null
        val expectedDigest = Blake3.toHex(Blake3.hash(expectedContent.toByteArray(Charsets.UTF_8)))
        val postPrefix = actualDigest?.take(16) ?: "MISSING"
        val digestMatches = exists && actualDigest == expectedDigest
        val verdict = when {
            !digestMatches -> DeltaAssertVerdict.MISMATCH
            postPrefix == preHashHex -> DeltaAssertVerdict.NO_CHANGE
            else -> DeltaAssertVerdict.PASS
        }
        val verified = verdict == DeltaAssertVerdict.PASS
        return VerifiedMotorReceipt(
            toolName = "computer.write_file",
            primitiveSummary = CavemanPrimitive.Write(virtualPath, expectedContent).formatCompact(),
            preStateHashHex = preHashHex,
            postStateHashHex = postPrefix,
            diskDigestHex = actualDigest,
            proofVerified = verified,
            deltaVerdict = verdict,
            detail = when (verdict) {
                DeltaAssertVerdict.PASS -> "Delta Assert PASS (PoW PASSED): $virtualPath verified (blake3:${actualDigest?.take(12)})"
                DeltaAssertVerdict.NO_CHANGE -> "Delta Assert NO_CHANGE: $virtualPath identical to pre-state ($preHashHex)"
                DeltaAssertVerdict.MISMATCH -> "Delta Assert MISMATCH (PoW FAIL): $virtualPath missing or digest mismatch"
            },
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        )
    }

    suspend fun verifyDirectoryProof(
        virtualPath: String,
        preHashHex: String,
        startMs: Long
    ): VerifiedMotorReceipt {
        val resolved = fileSystem.resolvePath(virtualPath)
        val exists = resolved.exists() && resolved.isDirectory
        val postHash = Blake3.toHex(Blake3.hash("DIR:${resolved.canonicalPath}:$exists".toByteArray(Charsets.UTF_8))).take(16)
        val verdict = if (!exists) DeltaAssertVerdict.MISMATCH else if (postHash == preHashHex) DeltaAssertVerdict.NO_CHANGE else DeltaAssertVerdict.PASS
        return VerifiedMotorReceipt(
            toolName = "computer.mkdir",
            primitiveSummary = CavemanPrimitive.Mkdir(virtualPath).formatCompact(),
            preStateHashHex = preHashHex,
            postStateHashHex = postHash,
            diskDigestHex = postHash,
            proofVerified = exists,
            deltaVerdict = verdict,
            detail = if (exists) "Delta Assert PASS: directory $virtualPath verified on disk" else "Delta Assert MISMATCH: $virtualPath missing",
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        )
    }

    suspend fun verifyGenericMotorOutput(
        toolName: String,
        primitiveSummary: String,
        preHashHex: String,
        outputText: String,
        succeeded: Boolean,
        startMs: Long,
        targetPathForDelta: String? = null
    ): VerifiedMotorReceipt {
        val postDigest = Blake3.toHex(Blake3.hash(outputText.toByteArray(Charsets.UTF_8)))
        val postPrefix = if (!targetPathForDelta.isNullOrBlank()) {
            capturePreHash(targetPathForDelta)
        } else {
            postDigest.take(16)
        }
        val verdict = when {
            !succeeded -> DeltaAssertVerdict.MISMATCH
            postPrefix == preHashHex && toolName == "computer.exec" && isMutatingShellCommand(primitiveSummary) ->
                DeltaAssertVerdict.NO_CHANGE
            else -> DeltaAssertVerdict.PASS
        }
        return VerifiedMotorReceipt(
            toolName = toolName,
            primitiveSummary = primitiveSummary,
            preStateHashHex = preHashHex,
            postStateHashHex = postDigest.take(16),
            diskDigestHex = postDigest,
            proofVerified = verdict == DeltaAssertVerdict.PASS,
            deltaVerdict = verdict,
            detail = when (verdict) {
                DeltaAssertVerdict.PASS -> "Delta Assert PASS: output sealed (blake3:${postDigest.take(12)})"
                DeltaAssertVerdict.NO_CHANGE -> "Delta Assert NO_CHANGE: target hash unchanged ($preHashHex)"
                DeltaAssertVerdict.MISMATCH -> "Delta Assert MISMATCH: execution/verification failed"
            },
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        )
    }

    suspend fun verifyArtifactIntegrity(
        virtualPath: String,
        requireUniformCsv: Boolean,
        startMs: Long
    ): VerifiedMotorReceipt {
        val resolved = fileSystem.resolvePath(virtualPath)
        val exists = resolved.exists() && resolved.isFile
        if (!exists || resolved.length() == 0L) {
            return VerifiedMotorReceipt(
                toolName = "artifact.verify",
                primitiveSummary = CavemanPrimitive.AssertHash(virtualPath, "NON_EMPTY").formatCompact(),
                preStateHashHex = "MISSING",
                postStateHashHex = "MISSING",
                diskDigestHex = null,
                proofVerified = false,
                deltaVerdict = DeltaAssertVerdict.MISMATCH,
                detail = "Artifact PoW FAIL: $virtualPath is missing or empty",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            )
        }
        val bytes = resolved.readBytes()
        val digestHex = Blake3.toHex(Blake3.hash(bytes))
        if (requireUniformCsv) {
            val rows = ArtifactParser.parseCsv(bytes.toString(Charsets.UTF_8))
            val headerCols = rows.firstOrNull()?.size ?: 0
            val malformedIdx = rows.indexOfFirst { it.size != headerCols }
            if (rows.isEmpty() || headerCols < 1 || malformedIdx >= 0) {
                return VerifiedMotorReceipt(
                    toolName = "artifact.verify",
                    primitiveSummary = CavemanPrimitive.AssertHash(virtualPath, digestHex.take(12)).formatCompact(),
                    preStateHashHex = digestHex.take(16),
                    postStateHashHex = digestHex.take(16),
                    diskDigestHex = digestHex,
                    proofVerified = false,
                    deltaVerdict = DeltaAssertVerdict.MISMATCH,
                    detail = "Artifact PoW FAIL: CSV column mismatch at row ${malformedIdx + 1} (expected $headerCols cols)",
                    latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                )
            }
        }
        return VerifiedMotorReceipt(
            toolName = "artifact.verify",
            primitiveSummary = CavemanPrimitive.AssertHash(virtualPath, digestHex.take(12)).formatCompact(),
            preStateHashHex = digestHex.take(16),
            postStateHashHex = digestHex.take(16),
            diskDigestHex = digestHex,
            proofVerified = true,
            deltaVerdict = DeltaAssertVerdict.PASS,
            detail = "Artifact PoW PASSED: ${resolved.name} (${bytes.size}B, blake3:${digestHex.take(12)})",
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        )
    }

    private fun isMutatingShellCommand(primitiveSummary: String): Boolean {
        val lower = primitiveSummary.lowercase()
        return "write" in lower || "append" in lower || "rm " in lower || "mv " in lower || "mkdir" in lower
    }
}
