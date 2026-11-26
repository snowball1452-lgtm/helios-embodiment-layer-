package com.example.helios.security

import com.example.helios.data.HeliosDao
import com.example.helios.data.VaultChainEntryEntity
import com.example.helios.data.VaultSnapshotEntity
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.GENESIS_HASH
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class CallerTrustDomain {
    HELIOS_A_TRUSTED,
    HELIOS_B_SHADOW,
    LLM_PROMPT
}

data class VaultChainStatus(
    val chainIntact: Boolean = true,
    val quarantined: Boolean = false,
    val entryCount: Int = 0,
    val headHashHex: String = Blake3.toHex(GENESIS_HASH).take(24),
    val lastVerifiedMs: Long = System.currentTimeMillis(),
    val brokenAtIndex: Int? = null,
    val deniedShadowAttempts: Int = 0,
    val statusDetail: String = "Hardware vault chain intact (GENESIS armed)"
)

/**
 * Edge 5 (V1/V2) Hardware Vault Integrity Chain & Copy-on-Write Snapshot Verifier.
 *
 * - Every vault mutation appends a deterministic BLAKE3-chained record (`prevChainHash -> chainHash`)
 *   and seals a copy-on-write snapshot manifest in Room.
 * - Rejects access from [CallerTrustDomain.HELIOS_B_SHADOW] and [CallerTrustDomain.LLM_PROMPT].
 * - Verifies chain linkage on boot/periodic audits and quarantines on any hash break.
 * - Supports one-tap verified rollback to any prior CoW snapshot hash.
 */
class VaultIntegrityAuditor(
    private val dao: HeliosDao
) {
    private val _status = MutableStateFlow(VaultChainStatus())
    val status: StateFlow<VaultChainStatus> = _status.asStateFlow()

    val chainEntriesFlow: Flow<List<VaultChainEntryEntity>> = dao.observeVaultChain()
    val snapshotsFlow: Flow<List<VaultSnapshotEntity>> = dao.observeVaultSnapshots()

    companion object {
        val GENESIS_CHAIN_HEX: String = Blake3.toHex(GENESIS_HASH)

        fun computeEntryChainHash(
            prevChainHashHex: String,
            entryIndex: Int,
            opType: String,
            vaultAlias: String,
            callerDomain: String,
            payloadHashHex: String,
            timestampMs: Long
        ): String {
            val canonical = "$prevChainHashHex|$entryIndex|$opType|$vaultAlias|$callerDomain|$payloadHashHex|$timestampMs"
            return Blake3.toHex(Blake3.hash(canonical.toByteArray(Charsets.UTF_8)))
        }
    }

    fun assertVaultScopeAllowed(domain: CallerTrustDomain, operation: String) {
        if (domain != CallerTrustDomain.HELIOS_A_TRUSTED) {
            val cur = _status.value
            _status.value = cur.copy(
                deniedShadowAttempts = cur.deniedShadowAttempts + 1,
                statusDetail = "Denied vault $operation for isolated caller domain $domain"
            )
            throw SecurityException("Edge 5 Vault Scope Violation: $domain cannot invoke $operation")
        }
    }

    suspend fun recordVaultMutation(
        vaultAlias: String,
        opType: String,
        payloadCommitmentBytes: ByteArray,
        callerDomain: CallerTrustDomain = CallerTrustDomain.HELIOS_A_TRUSTED,
        snapshotSummary: String? = null
    ): VaultChainEntryEntity {
        assertVaultScopeAllowed(callerDomain, opType)

        val currentEntries = dao.getAllVaultChain()
        val prevHash = currentEntries.lastOrNull()?.chainHashHex ?: GENESIS_CHAIN_HEX
        val nextIndex = (currentEntries.lastOrNull()?.entryIndex ?: 0) + 1
        val payloadHash = Blake3.toHex(Blake3.hash(payloadCommitmentBytes))
        val ts = System.currentTimeMillis()
        val nextChainHash = computeEntryChainHash(
            prevChainHashHex = prevHash,
            entryIndex = nextIndex,
            opType = opType,
            vaultAlias = vaultAlias,
            callerDomain = callerDomain.name,
            payloadHashHex = payloadHash,
            timestampMs = ts
        )

        val entry = VaultChainEntryEntity(
            entryIndex = nextIndex,
            vaultAlias = vaultAlias,
            opType = opType,
            callerDomain = callerDomain.name,
            payloadHashHex = payloadHash,
            prevChainHashHex = prevHash,
            chainHashHex = nextChainHash,
            timestampMs = ts
        )
        dao.insertVaultChainEntry(entry)

        val updatedChain = currentEntries + entry
        createCowSnapshot(
            entries = updatedChain,
            summary = snapshotSummary ?: "$opType $vaultAlias (#$nextIndex)"
        )
        verifyChain()
        return entry
    }

    suspend fun ensureGenesisSnapshot() {
        val entries = dao.getAllVaultChain()
        if (entries.isEmpty()) {
            recordVaultMutation(
                vaultAlias = "vault://genesis",
                opType = "GENESIS_SEAL",
                payloadCommitmentBytes = "HELIOS_TINK_KEYSTORE_GENESIS_V1".toByteArray(Charsets.UTF_8),
                snapshotSummary = "Initial Tink Hardware Vault Genesis CoW Snapshot"
            )
        } else {
            verifyChain()
        }
    }

    suspend fun verifyChain(): VaultChainStatus {
        val entries = dao.getAllVaultChain()
        if (entries.isEmpty()) {
            val status = VaultChainStatus(
                chainIntact = true,
                quarantined = false,
                entryCount = 0,
                headHashHex = GENESIS_CHAIN_HEX.take(24),
                deniedShadowAttempts = _status.value.deniedShadowAttempts,
                statusDetail = "Vault chain ready (0 entries)"
            )
            _status.value = status
            return status
        }

        var expectedPrev = GENESIS_CHAIN_HEX
        for ((idx, entry) in entries.withIndex()) {
            val expectedIndex = idx + 1
            val recomputed = computeEntryChainHash(
                prevChainHashHex = entry.prevChainHashHex,
                entryIndex = entry.entryIndex,
                opType = entry.opType,
                vaultAlias = entry.vaultAlias,
                callerDomain = entry.callerDomain,
                payloadHashHex = entry.payloadHashHex,
                timestampMs = entry.timestampMs
            )
            if (entry.entryIndex != expectedIndex ||
                entry.prevChainHashHex != expectedPrev ||
                entry.chainHashHex != recomputed
            ) {
                val tripped = VaultChainStatus(
                    chainIntact = false,
                    quarantined = true,
                    entryCount = entries.size,
                    headHashHex = entry.chainHashHex.take(24),
                    lastVerifiedMs = System.currentTimeMillis(),
                    brokenAtIndex = entry.entryIndex,
                    deniedShadowAttempts = _status.value.deniedShadowAttempts,
                    statusDetail = "TRIPPED & QUARANTINED: BLAKE3 chain mismatch at entry #${entry.entryIndex} (${entry.opType})"
                )
                _status.value = tripped
                return tripped
            }
            expectedPrev = entry.chainHashHex
        }

        val intact = VaultChainStatus(
            chainIntact = true,
            quarantined = false,
            entryCount = entries.size,
            headHashHex = expectedPrev.take(24),
            lastVerifiedMs = System.currentTimeMillis(),
            brokenAtIndex = null,
            deniedShadowAttempts = _status.value.deniedShadowAttempts,
            statusDetail = "Verified ${entries.size} BLAKE3 vault link(s) · Head ${expectedPrev.take(16)}…"
        )
        _status.value = intact
        return intact
    }

    suspend fun drillTamperVaultChain(): VaultChainStatus {
        ensureGenesisSnapshot()
        val entries = dao.getAllVaultChain()
        val prevHash = entries.lastOrNull()?.chainHashHex ?: GENESIS_CHAIN_HEX
        val nextIndex = (entries.lastOrNull()?.entryIndex ?: 0) + 1
        // Insert an entry whose chainHashHex is forged rather than computed from BLAKE3 linkage
        val forgedEntry = VaultChainEntryEntity(
            entryIndex = nextIndex,
            vaultAlias = VaultAliases.OLLAMA_CLOUD,
            opType = "TAMPER_DRILL",
            callerDomain = CallerTrustDomain.HELIOS_A_TRUSTED.name,
            payloadHashHex = "deadbeef".repeat(8),
            prevChainHashHex = prevHash,
            chainHashHex = "forged_hash_break_00000000000000000000000000000000000000000000",
            timestampMs = System.currentTimeMillis()
        )
        dao.insertVaultChainEntry(forgedEntry)
        return verifyChain()
    }

    suspend fun rollbackToSnapshot(snapshotId: String): Result<VaultChainStatus> {
        val snap = dao.getVaultSnapshotById(snapshotId)
            ?: return Result.failure(IllegalArgumentException("Snapshot $snapshotId not found"))

        val recomputedSnapHash = Blake3.toHex(
            Blake3.hash("${snap.chainHeadHex}|${snap.entryCount}|${snap.snapshotJson}".toByteArray(Charsets.UTF_8))
        )
        if (recomputedSnapHash != snap.snapshotHashHex) {
            return Result.failure(SecurityException("Snapshot digest verification failed"))
        }

        dao.deleteVaultChainAfter(snap.entryCount)
        val status = verifyChain()
        return if (status.chainIntact) {
            _status.value = status.copy(
                statusDetail = "Rolled back cleanly to CoW snapshot ${snap.snapshotHashHex.take(14)}… (#${snap.entryCount})"
            )
            Result.success(_status.value)
        } else {
            Result.failure(IllegalStateException("Restored chain still failed verification"))
        }
    }

    private suspend fun createCowSnapshot(
        entries: List<VaultChainEntryEntity>,
        summary: String
    ): VaultSnapshotEntity {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("i", e.entryIndex)
                put("alias", e.vaultAlias)
                put("op", e.opType)
                put("hash", e.chainHashHex.take(16))
            })
        }
        val json = arr.toString()
        val headHex = entries.lastOrNull()?.chainHashHex ?: GENESIS_CHAIN_HEX
        val snapHash = Blake3.toHex(
            Blake3.hash("$headHex|${entries.size}|$json".toByteArray(Charsets.UTF_8))
        )
        val snap = VaultSnapshotEntity(
            id = "snap-${UUID.randomUUID().toString().take(8)}",
            snapshotHashHex = snapHash,
            chainHeadHex = headHex,
            entryCount = entries.size,
            summary = summary,
            snapshotJson = json,
            verified = true,
            timestampMs = System.currentTimeMillis()
        )
        dao.insertVaultSnapshot(snap)
        return snap
    }
}
