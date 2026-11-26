package com.example.helios.body

import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliocentricStore
import com.example.helios.security.CapabilityAction
import com.example.helios.security.CapabilityLease
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.security.LeaseViolationException
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.DiffusiveSynapse
import com.example.helios.substrate.GaussianSplat8D
import com.example.helios.substrate.ModelTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Step 0.5 Concrete Embodiment: Jetpack Compose Canvas Physarum Creature
 * driven by Kotlin Lithium-Physarum [DiffusiveSynapse] math with:
 * - Dedicated pluggable 2D [BodySafetyGate] ([PhysarumArenaSafetyGate])
 * - Cold-launch pose + tendril rehydration from the latest verified Ring 1 snapshot
 * - Mandatory Ring 0 -> Ring 1 Tri-Merkle snapshot sealing
 * - Strict [CapabilityLease] enforcement (blocking Tier 4 maxMutations = 0 from act())
 */
class PhysarumCreatureBody(
    private val store: HeliocentricStore,
    private val dao: HeliosDao,
    override val safetyGate: BodySafetyGate = PhysarumArenaSafetyGate(),
    override val bodyId: String = "physarum-canvas-01",
    override val bodyName: String = "Physarum Canvas Creature",
    override val bodyKind: String = "COMPOSE_CANVAS_PHYSARUM"
) : HeliosBody {

    private val stateMutex = Mutex()
    private val coreCidHex = Blake3.toHex(Blake3.hash("helios:body:$bodyId:core".toByteArray(Charsets.UTF_8)))
    private val tendrils: MutableList<DiffusiveSynapse> = MutableList(TENDRIL_COUNT) { idx ->
        val nodeCid = Blake3.toHex(
            Blake3.hash("helios:body:$bodyId:tendril:$idx".toByteArray(Charsets.UTF_8))
        )
        DiffusiveSynapse(
            fromCidHex = coreCidHex,
            toCidHex = nodeCid,
            tier = if (idx % 2 == 0) ModelTier.HydrogenFast else ModelTier.CarbonDeep,
            moldConductivity = 0.72 + (idx % 3) * 0.08,
            liOccupancyTheta = 0.06,
            dendriteImpedance = 0.02,
            liDiffusivity = 0.28,
            viscosityHint = 0.25
        )
    }

    private var posX: Float = 0.0f
    private var posY: Float = 0.0f
    private var velX: Float = 0.0f
    private var velY: Float = 0.0f
    private var attractorX: Float = 0.42f
    private var attractorY: Float = -0.24f
    private var headingRad: Float = atan2(attractorY - posY, attractorX - posX)
    private var lastViscosity: Double = 0.25
    private var stepCounter: Int = 0
    private var lastRing1Cid: String? = null
    private var rehydrated: Boolean = false

    private val _currentSnapshot = MutableStateFlow<BodyStateSnapshot?>(null)
    val currentSnapshot: StateFlow<BodyStateSnapshot?> = _currentSnapshot.asStateFlow()

    private val _lastReceipt = MutableStateFlow<BodyActionReceipt?>(null)
    val lastReceipt: StateFlow<BodyActionReceipt?> = _lastReceipt.asStateFlow()

    private val _sealedHistory = MutableStateFlow<List<BodyStateSnapshot>>(emptyList())
    val sealedHistory: StateFlow<List<BodyStateSnapshot>> = _sealedHistory.asStateFlow()

    companion object {
        const val TENDRIL_COUNT = 6
        const val ARENA_LIMIT = 0.90f
        const val ORIGIN_ISLAND_PREFIX = "body:"
    }

    /**
     * Rehydrate pose, velocity, attractor, step counter, parent CID, and all 6 [DiffusiveSynapse] tendrils
     * from the latest verified Ring 1 snapshot stored on disk / Room.
     */
    suspend fun rehydrateFromRing1(): BodyStateSnapshot? = stateMutex.withLock {
        rehydrateFromRing1Locked()
    }

    override suspend fun sense(): BodyStateSnapshot = stateMutex.withLock {
        if (!rehydrated) {
            rehydrateFromRing1Locked()
        }
        sealSnapshotLocked(eventLabel = "sense")
    }

    override suspend fun act(intent: BodyIntent): BodyActionReceipt = stateMutex.withLock {
        if (!rehydrated) {
            rehydrateFromRing1Locked()
        }
        val preSnapshot = _currentSnapshot.value ?: buildUnsealedViewLocked()

        // 1. CapabilityLease Enforcement (Tier 4 maxMutations = 0 MUST NEVER call act())
        if (intent.lease.maxMutations <= 0 || CapabilityAction.WRITE !in intent.lease.allowedActions) {
            val reason = "Tier 4 / read-only lease (${intent.lease.leaseId}, maxMutations=${intent.lease.maxMutations}) is forbidden from calling body.act()"
            val blocked = BodyActionReceipt(
                intentId = intent.intentId,
                bodyId = bodyId,
                accepted = false,
                blockedBy = "CapabilityLease",
                blockReason = reason,
                leaseId = intent.lease.leaseId,
                leaseSummary = intent.lease.toSummaryLabel(),
                updatedLease = null,
                safetyVerdict = null,
                preSnapshot = preSnapshot,
                postSnapshot = null
            )
            _lastReceipt.value = blocked
            return@withLock blocked
        }

        val updatedLease = try {
            if (intent.leaseAlreadyConsumedForTurn) {
                CapabilityLeaseGuard.assertActive(intent.lease)
                if (intent.lease.allowedTools.isNotEmpty() && "body.act" !in intent.lease.allowedTools) {
                    throw LeaseViolationException(intent.lease.leaseId, "Tool `body.act` not permitted by lease")
                }
                CapabilityLeaseGuard.validatePathAllowed(intent.lease, "/workspace/bodies/$bodyId")
                intent.lease
            } else {
                CapabilityLeaseGuard.validateToolAndConsumeStep(
                    lease = intent.lease,
                    toolName = "body.act",
                    targetPath = "/workspace/bodies/$bodyId"
                )
            }
        } catch (e: LeaseViolationException) {
            val blocked = BodyActionReceipt(
                intentId = intent.intentId,
                bodyId = bodyId,
                accepted = false,
                blockedBy = "CapabilityLease",
                blockReason = e.reason,
                leaseId = intent.lease.leaseId,
                leaseSummary = intent.lease.toSummaryLabel(),
                updatedLease = null,
                safetyVerdict = null,
                preSnapshot = preSnapshot,
                postSnapshot = null
            )
            _lastReceipt.value = blocked
            return@withLock blocked
        }

        // 2. Pluggable Per-Body Safety Gate (2D Arena Gate for PhysarumCreatureBody)
        val verdict = safetyGate.evaluate(intent = intent, currentSnapshot = preSnapshot)

        if (!verdict.approved) {
            val vetoed = BodyActionReceipt(
                intentId = intent.intentId,
                bodyId = bodyId,
                accepted = false,
                blockedBy = safetyGate.gateName,
                blockReason = verdict.vetoReason ?: "${safetyGate.gateName} vetoed body action",
                leaseId = updatedLease.leaseId,
                leaseSummary = updatedLease.toSummaryLabel(),
                updatedLease = updatedLease,
                safetyVerdict = verdict,
                preSnapshot = preSnapshot,
                postSnapshot = null
            )
            _lastReceipt.value = vetoed
            return@withLock vetoed
        }

        // 3. Execute Real Kotlin Lithium-Physarum Tendril Physics
        applyPhysarumStepLocked(intent)

        // 4. Seal post-act observation through Ring 0 -> Ring 1
        val postSnapshot = sealSnapshotLocked(eventLabel = "act:${intent.actionKind.name.lowercase()}")
        val receipt = BodyActionReceipt(
            intentId = intent.intentId,
            bodyId = bodyId,
            accepted = true,
            blockedBy = null,
            blockReason = null,
            leaseId = updatedLease.leaseId,
            leaseSummary = updatedLease.toSummaryLabel(),
            updatedLease = updatedLease,
            safetyVerdict = verdict,
            preSnapshot = preSnapshot,
            postSnapshot = postSnapshot
        )
        _lastReceipt.value = receipt
        receipt
    }

    override suspend fun readSealedSnapshots(
        lease: CapabilityLease,
        limit: Int,
        leaseAlreadyConsumedForTurn: Boolean
    ): List<BodyStateSnapshot> {
        if (leaseAlreadyConsumedForTurn) {
            CapabilityLeaseGuard.assertActive(lease)
            if (lease.allowedTools.isNotEmpty() && "body.sense" !in lease.allowedTools) {
                throw LeaseViolationException(lease.leaseId, "Tool `body.sense` not permitted by lease")
            }
            if (CapabilityAction.READ !in lease.allowedActions) {
                throw LeaseViolationException(lease.leaseId, "Action READ not granted by lease")
            }
            CapabilityLeaseGuard.validatePathAllowed(lease, "/workspace/bodies/$bodyId")
        } else {
            CapabilityLeaseGuard.validateToolAndConsumeStep(
                lease = lease,
                toolName = "body.sense",
                targetPath = "/workspace/bodies/$bodyId"
            )
        }
        return loadSealedSnapshotsFromRing1Locked(limit)
    }

    private suspend fun rehydrateFromRing1Locked(): BodyStateSnapshot? {
        rehydrated = true
        val history = loadSealedSnapshotsFromRing1Locked(limit = 24)
        val latest = history.firstOrNull() ?: return null
        posX = latest.x.coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        posY = latest.y.coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        velX = latest.vx
        velY = latest.vy
        attractorX = latest.attractorX.coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        attractorY = latest.attractorY.coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        headingRad = latest.headingRad
        lastViscosity = latest.meanViscosity.coerceIn(0.0, 1.0)
        stepCounter = latest.stepNumber
        lastRing1Cid = latest.ring1Cid

        if (latest.tendrils.size == TENDRIL_COUNT) {
            latest.tendrils.forEachIndexed { idx, t ->
                tendrils[idx].apply {
                    moldConductivity = t.moldConductivity
                    liOccupancyTheta = t.liOccupancyTheta
                    dendriteImpedance = t.dendriteImpedance
                    viscosityHint = t.viscosityHint
                    lastStepUnixMs = latest.timestampMs
                }
            }
        }

        _currentSnapshot.value = latest
        _sealedHistory.value = history
        return latest
    }

    private suspend fun loadSealedSnapshotsFromRing1Locked(limit: Int): List<BodyStateSnapshot> {
        val originTag = "\"originIslandId\":\"$ORIGIN_ISLAND_PREFIX$bodyId\""
        val manifests = dao.getAllRing1Manifests()
            .asSequence()
            .filter { originTag in it.envelopeJson }
            .take(limit.coerceIn(1, 50))
            .toList()

        val decoded = mutableListOf<BodyStateSnapshot>()
        for (manifest in manifests) {
            if (!store.verifyTriad(manifest.cid)) continue
            val raw = runCatching { store.readBlobBytes(manifest.cid).toString(Charsets.UTF_8) }.getOrNull() ?: continue
            val triad = store.getTriadForCid(manifest.cid)
            decodeSnapshotJson(
                jsonStr = raw,
                ring1Cid = manifest.cid,
                triadSealHex = triad?.triadSealHex ?: "",
                causalRootHex = triad?.causalRootHex ?: "",
                fieldRootHex = triad?.fieldRootHex ?: "",
                triadVerified = true
            )?.let { decoded += it }
        }
        return decoded
    }

    private fun applyPhysarumStepLocked(intent: BodyIntent) {
        val nowMs = System.currentTimeMillis()
        attractorX = intent.targetX.coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        attractorY = intent.targetY.coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        lastViscosity = intent.taskViscosity.coerceIn(0.0, 1.0)

        val dx = (attractorX - posX).toDouble()
        val dy = (attractorY - posY).toDouble()
        val dist = hypot(dx, dy)
        val dirX = if (dist > 1e-4) dx / dist else cos(headingRad.toDouble())
        val dirY = if (dist > 1e-4) dy / dist else sin(headingRad.toDouble())

        val previousThetas = tendrils.map { it.liOccupancyTheta }
        val conductances = DoubleArray(TENDRIL_COUNT)

        var forceX = 0.0
        var forceY = 0.0

        for (i in 0 until TENDRIL_COUNT) {
            val angle = i * (2.0 * PI / TENDRIL_COUNT)
            val ux = cos(angle)
            val uy = sin(angle)
            val alignment = ux * dirX + uy * dirY

            val baseFlux = when (intent.actionKind) {
                BodyActionKind.REST -> 0.25
                BodyActionKind.STRESS_NOISE_PULSE -> intent.fluxQ * (0.75 + 0.35 * ((alignment + 1.0) * 0.5))
                BodyActionKind.FORAGE_PULSE -> intent.fluxQ * (0.40 + 0.90 * ((alignment + 1.0) * 0.5))
                BodyActionKind.MOVE_TOWARD -> intent.fluxQ * (0.25 + 0.85 * ((alignment + 1.0) * 0.5))
            }

            val leftNeighbor = previousThetas[(i + TENDRIL_COUNT - 1) % TENDRIL_COUNT]
            val rightNeighbor = previousThetas[(i + 1) % TENDRIL_COUNT]
            val neighborMeanTheta = (leftNeighbor + rightNeighbor) * 0.5

            tendrils[i].stepLithiumMold(
                fluxQ = baseFlux,
                verifiedGroundTruth = intent.verifiedGroundTruth,
                neighborMeanTheta = neighborMeanTheta,
                dtSecs = intent.dtSecs,
                nowUnixMs = nowMs
            )

            val gEff = tendrils[i].effectiveConductance(
                taskViscosity = lastViscosity,
                queuePressure = dist * 0.6
            )
            conductances[i] = gEff

            forceX += ux * gEff
            forceY += uy * gEff
        }

        val meanConductance = conductances.average()
        val meanImpedance = tendrils.map { it.dendriteImpedance }.average()
        val impedanceDamping = 1.0 / (1.0 + meanImpedance * 0.45)

        if (intent.actionKind == BodyActionKind.REST) {
            velX *= 0.35f
            velY *= 0.35f
        } else {
            val pullStrength = (0.18 + meanConductance * 0.14) * impedanceDamping
            val rawVx = (velX * 0.42 + (forceX * 0.08 + dirX * dist.coerceAtMost(0.55) * pullStrength)).toFloat()
            val rawVy = (velY * 0.42 + (forceY * 0.08 + dirY * dist.coerceAtMost(0.55) * pullStrength)).toFloat()
            velX = rawVx.coerceIn(-0.45f, 0.45f)
            velY = rawVy.coerceIn(-0.45f, 0.45f)
            posX = (posX + velX).coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
            posY = (posY + velY).coerceIn(-ARENA_LIMIT, ARENA_LIMIT)
        }

        if (hypot(velX.toDouble(), velY.toDouble()) > 0.005) {
            headingRad = atan2(velY, velX)
        } else if (dist > 1e-4) {
            headingRad = atan2(dy.toFloat(), dx.toFloat())
        }
        stepCounter += 1
    }

    private fun buildTendrilStatesLocked(): List<TendrilState> = tendrils.mapIndexed { idx, syn ->
        val angle = (idx * (2.0 * PI / TENDRIL_COUNT)).toFloat()
        TendrilState(
            index = idx,
            angleRad = angle,
            fromCidHex = syn.fromCidHex,
            toCidHex = syn.toCidHex,
            moldConductivity = syn.moldConductivity,
            liOccupancyTheta = syn.liOccupancyTheta,
            dendriteImpedance = syn.dendriteImpedance,
            effectiveConductance = syn.effectiveConductance(lastViscosity, 0.0),
            viscosityHint = syn.viscosityHint
        )
    }

    private fun buildUnsealedViewLocked(): BodyStateSnapshot {
        val tendrilStates = buildTendrilStatesLocked()
        val meanG = tendrilStates.map { it.effectiveConductance }.average()
        val meanMold = tendrilStates.map { it.moldConductivity }.average()
        val meanTheta = tendrilStates.map { it.liOccupancyTheta }.average()
        val meanImp = tendrilStates.map { it.dendriteImpedance }.average()
        val meanVisc = tendrilStates.map { it.viscosityHint }.average()
        return BodyStateSnapshot(
            bodyId = bodyId,
            bodyName = bodyName,
            bodyKind = bodyKind,
            stepNumber = stepCounter,
            timestampMs = System.currentTimeMillis(),
            x = posX,
            y = posY,
            vx = velX,
            vy = velY,
            attractorX = attractorX,
            attractorY = attractorY,
            headingRad = headingRad,
            meanConductance = meanG,
            meanMoldConductivity = meanMold,
            meanLiTheta = meanTheta,
            meanDendriteImpedance = meanImp,
            meanViscosity = meanVisc,
            tendrils = tendrilStates,
            ring0Cid = "unsealed",
            ring1Cid = "unsealed",
            triadSealHex = "",
            causalRootHex = "",
            fieldRootHex = "",
            immuneStageLabel = "Unsealed Live View",
            triadVerified = false,
            parentCid = lastRing1Cid,
            summaryText = "$bodyName step=$stepCounter pose=(${"%.2f".format(posX)}, ${"%.2f".format(posY)}) Geff=${"%.2f".format(meanG)}"
        )
    }

    private suspend fun sealSnapshotLocked(eventLabel: String): BodyStateSnapshot {
        val nowMs = System.currentTimeMillis()
        val tendrilStates = buildTendrilStatesLocked()
        val meanG = tendrilStates.map { it.effectiveConductance }.average()
        val meanMold = tendrilStates.map { it.moldConductivity }.average()
        val meanTheta = tendrilStates.map { it.liOccupancyTheta }.average()
        val meanImp = tendrilStates.map { it.dendriteImpedance }.average()
        val meanVisc = tendrilStates.map { it.viscosityHint }.average()

        val summary = "Physarum Canvas Creature ($eventLabel, step $stepCounter): " +
            "pose=(${"%.2f".format(posX)}, ${"%.2f".format(posY)}), target=(${"%.2f".format(attractorX)}, ${"%.2f".format(attractorY)}), " +
            "meanConductance=${"%.3f".format(meanG)}, liTheta=${"%.3f".format(meanTheta)}, dendriteImpedance=${"%.3f".format(meanImp)}"

        val payloadJson = JSONObject().apply {
            put("kind", "helios_body_snapshot")
            put("bodyId", bodyId)
            put("bodyName", bodyName)
            put("bodyKind", bodyKind)
            put("event", eventLabel)
            put("stepNumber", stepCounter)
            put("timestampMs", nowMs)
            put("x", posX.toDouble())
            put("y", posY.toDouble())
            put("vx", velX.toDouble())
            put("vy", velY.toDouble())
            put("attractorX", attractorX.toDouble())
            put("attractorY", attractorY.toDouble())
            put("headingRad", headingRad.toDouble())
            put("meanConductance", meanG)
            put("meanMoldConductivity", meanMold)
            put("meanLiTheta", meanTheta)
            put("meanDendriteImpedance", meanImp)
            put("meanViscosity", meanVisc)
            put("parentCid", lastRing1Cid ?: "")
            put("summaryText", summary)
            put(
                "tendrils",
                JSONArray().apply {
                    tendrilStates.forEach { t ->
                        put(
                            JSONObject().apply {
                                put("index", t.index)
                                put("angleRad", t.angleRad.toDouble())
                                put("fromCidHex", t.fromCidHex)
                                put("toCidHex", t.toCidHex)
                                put("moldConductivity", t.moldConductivity)
                                put("liOccupancyTheta", t.liOccupancyTheta)
                                put("dendriteImpedance", t.dendriteImpedance)
                                put("effectiveConductance", t.effectiveConductance)
                                put("viscosityHint", t.viscosityHint)
                            }
                        )
                    }
                }
            )
        }.toString()

        val splat = GaussianSplat8D.fromSigma(
            mu = floatArrayOf(
                posX,
                posY,
                velX,
                velY,
                meanG.toFloat().coerceIn(-2f, 2f),
                meanTheta.toFloat().coerceIn(0f, 1f),
                meanImp.toFloat().coerceIn(0f, 5f),
                (stepCounter % 64) / 64f
            ),
            sigma = 0.38f,
            weight = 1.0f
        )

        // Mandatory Ring 0 Quarantine ingest first -> followed by Ring 1 promotion
        val ring0Receipt = store.ingestBlob(
            payload = payloadJson.toByteArray(Charsets.UTF_8),
            modality = BlobModality.SensoryFrame,
            originIslandId = "$ORIGIN_ISLAND_PREFIX$bodyId",
            parentCids = lastRing1Cid?.let(::listOf).orEmpty(),
            splat = splat,
            trustedInternal = false
        )

        val ring1Receipt = store.promoteFromQuarantine(
            cid = ring0Receipt.envelope.cid,
            trustScore = 0.97,
            auditCid = null
        ) ?: throw IllegalStateException("Ring 0 -> Ring 1 promotion returned null for ${ring0Receipt.envelope.cid}")

        val verified = store.verifyTriad(ring1Receipt.envelope.cid)
        val snapshot = BodyStateSnapshot(
            bodyId = bodyId,
            bodyName = bodyName,
            bodyKind = bodyKind,
            stepNumber = stepCounter,
            timestampMs = nowMs,
            x = posX,
            y = posY,
            vx = velX,
            vy = velY,
            attractorX = attractorX,
            attractorY = attractorY,
            headingRad = headingRad,
            meanConductance = meanG,
            meanMoldConductivity = meanMold,
            meanLiTheta = meanTheta,
            meanDendriteImpedance = meanImp,
            meanViscosity = meanVisc,
            tendrils = tendrilStates,
            ring0Cid = ring0Receipt.envelope.cid,
            ring1Cid = ring1Receipt.envelope.cid,
            triadSealHex = ring1Receipt.vertex.triadSealHex,
            causalRootHex = ring1Receipt.vertex.causalRootHex,
            fieldRootHex = ring1Receipt.vertex.fieldRootHex,
            immuneStageLabel = if (verified) "Ring 0 -> Ring 1 Cleared" else "Verification Failed",
            triadVerified = verified,
            parentCid = lastRing1Cid,
            summaryText = summary
        )

        lastRing1Cid = ring1Receipt.envelope.cid
        _currentSnapshot.value = snapshot
        _sealedHistory.value = (listOf(snapshot) + _sealedHistory.value).take(24)
        return snapshot
    }

    private fun decodeSnapshotJson(
        jsonStr: String,
        ring1Cid: String,
        triadSealHex: String,
        causalRootHex: String,
        fieldRootHex: String,
        triadVerified: Boolean
    ): BodyStateSnapshot? = runCatching {
        val o = JSONObject(jsonStr)
        if (o.optString("kind") != "helios_body_snapshot") return@runCatching null
        val tArr = o.optJSONArray("tendrils") ?: JSONArray()
        val tList = (0 until tArr.length()).map { i ->
            val t = tArr.getJSONObject(i)
            TendrilState(
                index = t.getInt("index"),
                angleRad = t.getDouble("angleRad").toFloat(),
                fromCidHex = t.getString("fromCidHex"),
                toCidHex = t.getString("toCidHex"),
                moldConductivity = t.getDouble("moldConductivity"),
                liOccupancyTheta = t.getDouble("liOccupancyTheta"),
                dendriteImpedance = t.getDouble("dendriteImpedance"),
                effectiveConductance = t.getDouble("effectiveConductance"),
                viscosityHint = t.getDouble("viscosityHint")
            )
        }
        BodyStateSnapshot(
            bodyId = o.getString("bodyId"),
            bodyName = o.getString("bodyName"),
            bodyKind = o.getString("bodyKind"),
            stepNumber = o.getInt("stepNumber"),
            timestampMs = o.getLong("timestampMs"),
            x = o.getDouble("x").toFloat(),
            y = o.getDouble("y").toFloat(),
            vx = o.getDouble("vx").toFloat(),
            vy = o.getDouble("vy").toFloat(),
            attractorX = o.getDouble("attractorX").toFloat(),
            attractorY = o.getDouble("attractorY").toFloat(),
            headingRad = o.getDouble("headingRad").toFloat(),
            meanConductance = o.getDouble("meanConductance"),
            meanMoldConductivity = o.getDouble("meanMoldConductivity"),
            meanLiTheta = o.getDouble("meanLiTheta"),
            meanDendriteImpedance = o.getDouble("meanDendriteImpedance"),
            meanViscosity = o.getDouble("meanViscosity"),
            tendrils = tList,
            ring0Cid = ring1Cid,
            ring1Cid = ring1Cid,
            triadSealHex = triadSealHex,
            causalRootHex = causalRootHex,
            fieldRootHex = fieldRootHex,
            immuneStageLabel = if (triadVerified) "Ring 1 Verified" else "Unverified",
            triadVerified = triadVerified,
            parentCid = o.optString("parentCid", "").ifBlank { null },
            summaryText = o.optString("summaryText", "")
        )
    }.getOrNull()
}
