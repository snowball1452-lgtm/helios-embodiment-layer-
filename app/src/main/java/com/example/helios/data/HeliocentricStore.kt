package com.example.helios.data

import android.content.Context
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.BlobEnvelope
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.DiffusiveSynapse
import com.example.helios.substrate.FieldMatch
import com.example.helios.substrate.GENESIS_HASH
import com.example.helios.substrate.GaussianSplat8D
import com.example.helios.substrate.HeliosException
import com.example.helios.substrate.ImmuneStatus
import com.example.helios.substrate.IngestReceipt
import com.example.helios.substrate.ModelTier
import com.example.helios.substrate.PhenoDomain
import com.example.helios.substrate.PhenoTrait
import com.example.helios.substrate.QuantizedPhenoField
import com.example.helios.substrate.TriMerkleVertex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Native Kotlin HeliocentricStore implementing the 4-Ring Antivirus Perimeter,
 * immutable sharded BLAKE3 blob storage, 68B Gaussian splats, 128B Tri-Merkle witness chains,
 * Ring 2 Lithium-Physarum synapses, and Ring 3 Phenotype expression.
 */
class HeliocentricStore(
    context: Context,
    private val dao: HeliosDao
) {
    private val blobDir: File = File(context.filesDir, "helios_substrate/blobs").apply { mkdirs() }
    private val writeMutex = Mutex()

    companion object {
        private const val KEY_HEAD_CAUSAL = "head_causal_root"
        private const val KEY_HEAD_FIELD = "head_field_root"
    }

    val ring0Flow: Flow<List<BlobEnvelope>> = dao.observeRing0Quarantine().map { list ->
        list.mapNotNull { runCatching { decodeEnvelope(it.envelopeJson) }.getOrNull() }
    }

    val ring1Flow: Flow<List<BlobEnvelope>> = dao.observeRing1Manifests().map { list ->
        list.mapNotNull { runCatching { decodeEnvelope(it.envelopeJson) }.getOrNull() }
    }

    val ring2Flow: Flow<List<DiffusiveSynapse>> = dao.observeRing2Synapses().map { list ->
        list.mapNotNull { runCatching { decodeSynapse(it.synapseJson) }.getOrNull() }
    }

    val ring3Flow: Flow<List<PhenoTrait>> = dao.observeRing3Phenotypes().map { list ->
        list.mapNotNull { runCatching { decodePheno(it.traitJson) }.getOrNull() }
    }

    val headRootsFlow: Flow<Pair<String, String>> = dao.observeMetaRoots().map { roots ->
        val causal = roots.firstOrNull { it.key == KEY_HEAD_CAUSAL }?.hashBytes ?: GENESIS_HASH
        val field = roots.firstOrNull { it.key == KEY_HEAD_FIELD }?.hashBytes ?: GENESIS_HASH
        Blake3.toHex(causal) to Blake3.toHex(field)
    }

    val substrateSummaryFlow: Flow<SubstrateSnapshot> = combine(
        ring0Flow,
        ring1Flow,
        ring2Flow,
        ring3Flow,
        headRootsFlow
    ) { r0, r1, r2, r3, heads ->
        SubstrateSnapshot(
            ring0Items = r0,
            ring1Items = r1,
            synapses = r2,
            phenotypes = r3,
            headCausalHex = heads.first,
            headFieldHex = heads.second
        )
    }

    suspend fun currentHeadRoots(): Pair<ByteArray, ByteArray> {
        val causal = dao.getMetaRoot(KEY_HEAD_CAUSAL)?.hashBytes?.takeIf { it.size == 32 } ?: GENESIS_HASH
        val field = dao.getMetaRoot(KEY_HEAD_FIELD)?.hashBytes?.takeIf { it.size == 32 } ?: GENESIS_HASH
        return causal to field
    }

    suspend fun snapshotQuantizedField(splat: GaussianSplat8D): QuantizedPhenoField {
        val synapses = dao.getAllRing2Synapses().mapNotNull {
            runCatching { decodeSynapse(it.synapseJson) }.getOrNull()
        }
        val synapseField = DiffusiveSynapse.quantizeField(synapses)

        val phenoHasher = Blake3.Hasher().update("HELIOS_RING3_PHENO_V1")
        for (row in dao.getAllRing3PhenotypesSorted()) {
            val trait = runCatching { decodePheno(row.traitJson) }.getOrNull() ?: continue
            val quantizedStrength = if (trait.expressionStrength.isFinite()) {
                (trait.expressionStrength.coerceIn(-1.0, 1.0) * 10_000.0).roundToInt()
            } else 0
            val keyBytes = row.traitKey.toByteArray(Charsets.UTF_8)
            phenoHasher.updateIntLE(keyBytes.size)
            phenoHasher.update(keyBytes)
            phenoHasher.updateIntLE(quantizedStrength)
        }
        val ring3Digest = phenoHasher.finalizeBytes()
        return QuantizedPhenoField.fromComponents(splat, synapseField, ring3Digest)
    }

    /**
     * Ingest raw bytes into Ring 0 (Quarantine) or Ring 1 (Sun Core if trustedInternal).
     * Quarantined blobs get a provisional vertex but DO NOT advance Ring 1 head roots.
     */
    suspend fun ingestBlob(
        payload: ByteArray,
        modality: BlobModality,
        originIslandId: String,
        parentCids: List<String>,
        splat: GaussianSplat8D,
        trustedInternal: Boolean
    ): IngestReceipt = writeMutex.withLock {
        val contentHash = Blake3.hash(payload)
        val cid = Blake3.toHex(contentHash)

        withContext(Dispatchers.IO) {
            val shardDir = File(blobDir, cid.substring(0, 2)).apply { mkdirs() }
            val blobFile = File(shardDir, cid)
            if (!blobFile.exists()) {
                blobFile.writeBytes(payload)
            }
        }

        val nowMs = System.currentTimeMillis()
        val envelope = BlobEnvelope(
            cid = cid,
            createdUnixMs = nowMs,
            modality = modality,
            originIslandId = originIslandId,
            parentCids = parentCids,
            byteLen = payload.size.toLong(),
            immuneStatus = if (trustedInternal) {
                ImmuneStatus.ClearedByHydrogen(trustScore = 0.9)
            } else {
                ImmuneStatus.Quarantined
            }
        )

        val quantizedField = snapshotQuantizedField(splat)
        val (prevCausal, prevField) = currentHeadRoots()
        val vertex = TriMerkleVertex.forgeThreeAtOnce(
            payload = payload,
            prevCausalRoot = prevCausal,
            createdUnixMs = nowMs,
            originIslandId = originIslandId,
            prevFieldRoot = prevField,
            quantizedField = quantizedField
        )

        val envJson = encodeEnvelope(envelope)
        if (trustedInternal) {
            dao.insertRing1Manifest(Ring1ManifestEntity(cid, envJson, nowMs))
            dao.upsertMetaRoot(MetaRootEntity(KEY_HEAD_CAUSAL, vertex.causalRoot))
            dao.upsertMetaRoot(MetaRootEntity(KEY_HEAD_FIELD, vertex.fieldRoot))
        } else {
            dao.insertRing0(Ring0QuarantineEntity(cid, envJson, nowMs))
        }
        dao.insertSplat(Ring1SplatEntity(cid, splat.toBytes()))
        dao.insertTriad(Ring1TriadEntity(cid, vertex.toBytes()))

        IngestReceipt(envelope, vertex, splat)
    }

    /**
     * Carbon Antivirus Promotion: verifies raw blob bytes on disk against BLAKE3 CID,
     * promotes Ring 0 -> Ring 1, re-forges Tri-Merkle witness anchored to current Ring 1 head roots,
     * and advances the Sun Core.
     */
    suspend fun promoteFromQuarantine(
        cid: String,
        trustScore: Double,
        auditCid: String? = null
    ): IngestReceipt? = writeMutex.withLock {
        val rawPayload = readBlobBytes(cid)
        val actualCid = Blake3.toHex(Blake3.hash(rawPayload))
        if (actualCid != cid) {
            throw HeliosException.IntegrityFailure(cid, "Blob bytes on disk failed BLAKE3 verification")
        }

        val existing = dao.getRing0ByCid(cid) ?: return@withLock null
        dao.deleteRing0ByCid(cid)

        val env = decodeEnvelope(existing.envelopeJson).copy(
            immuneStatus = ImmuneStatus.ClearedByCarbon(
                trustScore = trustScore.coerceIn(0.0, 1.0),
                auditCid = auditCid
            )
        )

        val splat = dao.getSplatByCid(cid)?.let { GaussianSplat8D.fromBytes(it.splatBytes) }
            ?: GaussianSplat8D()

        val quantizedField = snapshotQuantizedField(splat)
        val (prevCausal, prevField) = currentHeadRoots()
        val vertex = TriMerkleVertex.forgeThreeAtOnce(
            payload = rawPayload,
            prevCausalRoot = prevCausal,
            createdUnixMs = env.createdUnixMs,
            originIslandId = env.originIslandId,
            prevFieldRoot = prevField,
            quantizedField = quantizedField
        )

        dao.insertRing1Manifest(Ring1ManifestEntity(cid, encodeEnvelope(env), env.createdUnixMs))
        dao.insertTriad(Ring1TriadEntity(cid, vertex.toBytes()))
        dao.upsertMetaRoot(MetaRootEntity(KEY_HEAD_CAUSAL, vertex.causalRoot))
        dao.upsertMetaRoot(MetaRootEntity(KEY_HEAD_FIELD, vertex.fieldRoot))

        IngestReceipt(env, vertex, splat)
    }

    suspend fun rejectQuarantined(cid: String, threatLabel: String): BlobEnvelope? = writeMutex.withLock {
        val existing = dao.getRing0ByCid(cid) ?: return@withLock null
        val updated = decodeEnvelope(existing.envelopeJson).copy(
            immuneStatus = ImmuneStatus.RejectedMalicious(threatLabel)
        )
        dao.insertRing0(Ring0QuarantineEntity(cid, encodeEnvelope(updated), existing.createdAtMs))
        updated
    }

    /** Ring 2: Step or create a Lithium-Diffused Physarum synapse between two CIDs. */
    suspend fun stepSynapse(
        fromCidHex: String,
        toCidHex: String,
        tier: ModelTier,
        fluxQ: Double,
        verifiedGroundTruth: Boolean,
        neighborMeanTheta: Double,
        dtSecs: Double
    ): DiffusiveSynapse = writeMutex.withLock {
        Blake3.fromHex(fromCidHex) ?: throw HeliosException.InvalidCid(fromCidHex)
        Blake3.fromHex(toCidHex) ?: throw HeliosException.InvalidCid(toCidHex)
        val edgeKey = DiffusiveSynapse.edgeKey(fromCidHex, toCidHex)
        val nowMs = System.currentTimeMillis()

        val existing = dao.getSynapseByKey(edgeKey)?.let { decodeSynapse(it.synapseJson) }
        val syn = existing ?: DiffusiveSynapse(fromCidHex, toCidHex, tier, lastStepUnixMs = nowMs)
        syn.stepLithiumMold(fluxQ, verifiedGroundTruth, neighborMeanTheta, dtSecs, nowMs)
        dao.insertSynapse(Ring2SynapseEntity(edgeKey, encodeSynapse(syn), nowMs))
        syn
    }

    /** Ring 3: Express a Phenotype Trait. Enforces Antivirus Perimeter: evidenceCid MUST be in Ring 1. */
    suspend fun expressPhenoTrait(
        traitKey: String,
        domain: PhenoDomain,
        signalDelta: Double,
        evidenceCid: String,
        plasticityLambda: Double
    ): PhenoTrait = writeMutex.withLock {
        if (dao.getRing1ByCid(evidenceCid) == null) {
            throw HeliosException.QuarantineViolation(
                "Evidence CID $evidenceCid is not cleared in Ring 1"
            )
        }
        val nowMs = System.currentTimeMillis()
        val existing = dao.getPhenotypeByKey(traitKey)?.let { decodePheno(it.traitJson) }
        val base = existing ?: PhenoTrait(
            traitKey = traitKey,
            domain = domain,
            expressionStrength = 0.0,
            plasticityLambda = plasticityLambda.coerceAtLeast(0.0),
            evidenceCids = emptyList(),
            updatedUnixMs = nowMs
        )

        val dtHours = ((nowMs - base.updatedUnixMs).coerceAtLeast(0L)).toDouble() / 3_600_000.0
        val decayed = base.expressionStrength * exp(-base.plasticityLambda * dtHours)
        val delta = if (signalDelta.isFinite()) signalDelta else 0.0
        val newStrength = tanh(decayed + delta)
        val newEvidence = if (evidenceCid in base.evidenceCids) base.evidenceCids else base.evidenceCids + evidenceCid

        val updated = base.copy(
            expressionStrength = newStrength,
            evidenceCids = newEvidence,
            updatedUnixMs = nowMs
        )
        dao.insertPhenotype(Ring3PhenotypeEntity(traitKey, encodePheno(updated), nowMs))
        updated
    }

    /** Omni-directional Gaussian field query across cleared Ring 1 manifests ONLY. */
    suspend fun queryGaussianField(
        query: FloatArray,
        topK: Int,
        minRelevance: Float
    ): List<FieldMatch> {
        if (topK <= 0) return emptyList()
        val manifests = dao.getAllRing1Manifests()
        val matches = mutableListOf<FieldMatch>()
        for (m in manifests) {
            val splatRow = dao.getSplatByCid(m.cid) ?: continue
            val splat = GaussianSplat8D.fromBytes(splatRow.splatBytes)
            val relevance = splat.fieldInfluence(query)
            if (relevance < minRelevance) continue
            val triadRow = dao.getTriadByCid(m.cid) ?: continue
            val vertex = TriMerkleVertex.fromBytes(triadRow.triadBytes)
            val envelope = decodeEnvelope(m.envelopeJson)
            val preview = runCatching {
                readBlobBytes(m.cid).toString(Charsets.UTF_8).take(180)
            }.getOrDefault("")
            matches += FieldMatch(m.cid, relevance, vertex, envelope, preview)
        }
        return matches.sortedByDescending { it.relevance }.take(topK)
    }

    /** Cryptographic witness audit: verifies Ring 1 membership, Tri-Merkle seal, and disk blob bytes. */
    suspend fun verifyTriad(cid: String): Boolean {
        if (dao.getRing1ByCid(cid) == null) return false
        val triadRow = dao.getTriadByCid(cid) ?: return false
        val vertex = TriMerkleVertex.fromBytes(triadRow.triadBytes)
        if (!vertex.verifySeal()) return false
        val bytes = runCatching { readBlobBytes(cid) }.getOrNull() ?: return false
        val diskRoot = Blake3.hash(bytes)
        return diskRoot.contentEquals(vertex.contentRoot) && Blake3.toHex(diskRoot) == cid
    }

    suspend fun getTriadForCid(cid: String): TriMerkleVertex? {
        val row = dao.getTriadByCid(cid) ?: return null
        return runCatching { TriMerkleVertex.fromBytes(row.triadBytes) }.getOrNull()
    }

    suspend fun readBlobPreview(cid: String, maxChars: Int = 2000): String = withContext(Dispatchers.IO) {
        runCatching {
            val raw = readBlobBytes(cid).toString(Charsets.UTF_8)
            if (raw.length > maxChars) raw.take(maxChars) + "\n…[truncated]" else raw
        }.getOrElse { "(unable to read blob: ${it.message})" }
    }

    suspend fun readBlobBytes(cid: String): ByteArray = withContext(Dispatchers.IO) {
        if (cid.length < 2 || !cid.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            throw HeliosException.InvalidCid(cid)
        }
        val file = File(File(blobDir, cid.substring(0, 2)), cid)
        try {
            file.readBytes()
        } catch (e: IOException) {
            throw HeliosException.BlobIo(e)
        }
    }

    // --- JSON Codecs ---
    private fun encodeEnvelope(e: BlobEnvelope): String = JSONObject().apply {
        put("cid", e.cid)
        put("createdUnixMs", e.createdUnixMs)
        put("modality", e.modality.name)
        put("originIslandId", e.originIslandId)
        put("parentCids", JSONArray(e.parentCids))
        put("byteLen", e.byteLen)
        val statusObj = JSONObject()
        when (val s = e.immuneStatus) {
            is ImmuneStatus.Quarantined -> statusObj.put("type", "Quarantined")
            is ImmuneStatus.ClearedByHydrogen -> {
                statusObj.put("type", "ClearedByHydrogen")
                statusObj.put("trustScore", s.trustScore)
            }
            is ImmuneStatus.ClearedByCarbon -> {
                statusObj.put("type", "ClearedByCarbon")
                statusObj.put("trustScore", s.trustScore)
                if (s.auditCid != null) statusObj.put("auditCid", s.auditCid)
            }
            is ImmuneStatus.RejectedMalicious -> {
                statusObj.put("type", "RejectedMalicious")
                statusObj.put("threatLabel", s.threatLabel)
            }
        }
        put("immuneStatus", statusObj)
    }.toString()

    private fun decodeEnvelope(json: String): BlobEnvelope {
        val o = JSONObject(json)
        val parents = mutableListOf<String>()
        val arr = o.optJSONArray("parentCids") ?: JSONArray()
        for (i in 0 until arr.length()) parents += arr.getString(i)

        val statusObj = o.getJSONObject("immuneStatus")
        val status = when (statusObj.getString("type")) {
            "ClearedByHydrogen" -> ImmuneStatus.ClearedByHydrogen(statusObj.optDouble("trustScore", 0.9))
            "ClearedByCarbon" -> ImmuneStatus.ClearedByCarbon(
                statusObj.optDouble("trustScore", 0.95),
                statusObj.optString("auditCid", "").ifBlank { null }
            )
            "RejectedMalicious" -> ImmuneStatus.RejectedMalicious(
                statusObj.optString("threatLabel", "Malicious")
            )
            else -> ImmuneStatus.Quarantined
        }

        return BlobEnvelope(
            cid = o.getString("cid"),
            createdUnixMs = o.getLong("createdUnixMs"),
            modality = BlobModality.valueOf(o.getString("modality")),
            originIslandId = o.getString("originIslandId"),
            parentCids = parents,
            byteLen = o.getLong("byteLen"),
            immuneStatus = status
        )
    }

    private fun encodeSynapse(s: DiffusiveSynapse): String = JSONObject().apply {
        put("fromCidHex", s.fromCidHex)
        put("toCidHex", s.toCidHex)
        put("tier", s.tier.name)
        put("moldConductivity", s.moldConductivity)
        put("liOccupancyTheta", s.liOccupancyTheta)
        put("dendriteImpedance", s.dendriteImpedance)
        put("liDiffusivity", s.liDiffusivity)
        put("viscosityHint", s.viscosityHint)
        put("lastStepUnixMs", s.lastStepUnixMs)
    }.toString()

    private fun decodeSynapse(json: String): DiffusiveSynapse {
        val o = JSONObject(json)
        return DiffusiveSynapse(
            fromCidHex = o.getString("fromCidHex"),
            toCidHex = o.getString("toCidHex"),
            tier = ModelTier.valueOf(o.getString("tier")),
            moldConductivity = o.getDouble("moldConductivity"),
            liOccupancyTheta = o.getDouble("liOccupancyTheta"),
            dendriteImpedance = o.getDouble("dendriteImpedance"),
            liDiffusivity = o.getDouble("liDiffusivity"),
            viscosityHint = o.getDouble("viscosityHint"),
            lastStepUnixMs = o.getLong("lastStepUnixMs")
        )
    }

    private fun encodePheno(t: PhenoTrait): String = JSONObject().apply {
        put("traitKey", t.traitKey)
        put("domain", t.domain.name)
        put("expressionStrength", t.expressionStrength)
        put("plasticityLambda", t.plasticityLambda)
        put("evidenceCids", JSONArray(t.evidenceCids))
        put("updatedUnixMs", t.updatedUnixMs)
    }.toString()

    private fun decodePheno(json: String): PhenoTrait {
        val o = JSONObject(json)
        val arr = o.optJSONArray("evidenceCids") ?: JSONArray()
        val ev = (0 until arr.length()).map { arr.getString(it) }
        return PhenoTrait(
            traitKey = o.getString("traitKey"),
            domain = PhenoDomain.valueOf(o.getString("domain")),
            expressionStrength = o.getDouble("expressionStrength"),
            plasticityLambda = o.getDouble("plasticityLambda"),
            evidenceCids = ev,
            updatedUnixMs = o.getLong("updatedUnixMs")
        )
    }
}

data class SubstrateSnapshot(
    val ring0Items: List<BlobEnvelope> = emptyList(),
    val ring1Items: List<BlobEnvelope> = emptyList(),
    val synapses: List<DiffusiveSynapse> = emptyList(),
    val phenotypes: List<PhenoTrait> = emptyList(),
    val headCausalHex: String = "0".repeat(64),
    val headFieldHex: String = "0".repeat(64)
)
