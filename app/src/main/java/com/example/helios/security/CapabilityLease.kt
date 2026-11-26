package com.example.helios.security

import com.example.helios.substrate.Blake3
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class CapabilityAction {
    READ,
    WRITE,
    EXEC,
    NETWORK_READ,
    NETWORK_MUTATION,
    VOICE_MOTOR
}

class LeaseViolationException(
    val leaseId: String,
    val reason: String
) : SecurityException("Capability Lease [$leaseId] denied action: $reason")

/**
 * Hardware-bound, time-and-step-limited Capability Lease issued per Island or TaskManager worker.
 * Once expired, exhausted, or frozen via Barge-In revocation, Layer 3 MotorActuator refuses execution.
 */
data class CapabilityLease(
    val leaseId: String = "lease-${UUID.randomUUID().toString().take(8)}",
    val ownerId: String,
    val allowedDirectories: List<String> = listOf("/workspace", "/state", "/mounts"),
    val allowedTools: Set<String> = emptySet(),
    val allowedActions: Set<CapabilityAction> = setOf(
        CapabilityAction.READ,
        CapabilityAction.WRITE,
        CapabilityAction.EXEC,
        CapabilityAction.NETWORK_READ
    ),
    val maxSteps: Int = 12,
    val stepsUsed: Int = 0,
    val maxReadCalls: Int = 40,
    val readCallsUsed: Int = 0,
    val maxParallelReads: Int = 25,
    val maxMutations: Int = 5,
    val mutationsUsed: Int = 0,
    val tokenBudget: Int = 12000,
    val tokensUsed: Int = 0,
    val expiresAtMs: Long = System.currentTimeMillis() + 180_000L,
    val revoked: Boolean = false
) {
    fun remainingSteps(): Int = (maxSteps - stepsUsed).coerceAtLeast(0)
    fun remainingReads(): Int = (maxReadCalls - readCallsUsed).coerceAtLeast(0)
    fun remainingMutations(): Int = (maxMutations - mutationsUsed).coerceAtLeast(0)
    fun remainingTokens(): Int = (tokenBudget - tokensUsed).coerceAtLeast(0)
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs > expiresAtMs

    fun sealHex(): String {
        val canonical = "$leaseId|$ownerId|${allowedDirectories.sorted().joinToString(",")}|" +
            "${allowedTools.sorted().joinToString(",")}|${allowedActions.sorted().joinToString(",")}|" +
            "$maxSteps|$stepsUsed|$maxReadCalls|$readCallsUsed|$maxParallelReads|$maxMutations|$mutationsUsed|" +
            "$tokenBudget|$tokensUsed|$expiresAtMs|$revoked"
        return Blake3.toHex(Blake3.hash(canonical.toByteArray(Charsets.UTF_8))).take(16)
    }

    fun toSummaryLabel(): String =
        "LEASE ${leaseId.take(10)} · ${stepsUsed}/${maxSteps} turns · R ${readCallsUsed}/${maxReadCalls} · M ${mutationsUsed}/${maxMutations}"

    fun toJson(): JSONObject = JSONObject().apply {
        put("leaseId", leaseId)
        put("ownerId", ownerId)
        put("allowedDirectories", JSONArray(allowedDirectories))
        put("allowedTools", JSONArray(allowedTools.toList()))
        put("allowedActions", JSONArray(allowedActions.map { it.name }))
        put("maxSteps", maxSteps)
        put("stepsUsed", stepsUsed)
        put("maxReadCalls", maxReadCalls)
        put("readCallsUsed", readCallsUsed)
        put("maxParallelReads", maxParallelReads)
        put("maxMutations", maxMutations)
        put("mutationsUsed", mutationsUsed)
        put("tokenBudget", tokenBudget)
        put("tokensUsed", tokensUsed)
        put("expiresAtMs", expiresAtMs)
        put("revoked", revoked)
    }

    companion object {
        fun fromJson(json: JSONObject): CapabilityLease {
            val dirsArr = json.optJSONArray("allowedDirectories") ?: JSONArray()
            val toolsArr = json.optJSONArray("allowedTools") ?: JSONArray()
            val actArr = json.optJSONArray("allowedActions") ?: JSONArray()
            return CapabilityLease(
                leaseId = json.optString("leaseId", "lease-restored"),
                ownerId = json.optString("ownerId", "island"),
                allowedDirectories = (0 until dirsArr.length()).map { dirsArr.getString(it) },
                allowedTools = (0 until toolsArr.length()).map { toolsArr.getString(it) }.toSet(),
                allowedActions = (0 until actArr.length()).mapNotNull {
                    runCatching { CapabilityAction.valueOf(actArr.getString(it)) }.getOrNull()
                }.toSet(),
                maxSteps = json.optInt("maxSteps", 12),
                stepsUsed = json.optInt("stepsUsed", 0),
                maxReadCalls = json.optInt("maxReadCalls", 40),
                readCallsUsed = json.optInt("readCallsUsed", 0),
                maxParallelReads = json.optInt("maxParallelReads", 25),
                maxMutations = json.optInt("maxMutations", 5),
                mutationsUsed = json.optInt("mutationsUsed", 0),
                tokenBudget = json.optInt("tokenBudget", 12000),
                tokensUsed = json.optInt("tokensUsed", 0),
                expiresAtMs = json.optLong("expiresAtMs", System.currentTimeMillis() + 180_000L),
                revoked = json.optBoolean("revoked", false)
            )
        }

        fun defaultInteractiveLease(
            ownerId: String,
            maxSteps: Int = 12,
            tokenBudget: Int = 12000,
            ttlMs: Long = 180_000L,
            maxReadCalls: Int = 40,
            maxParallelReads: Int = 25,
            maxMutations: Int = 5
        ): CapabilityLease = CapabilityLease(
            ownerId = ownerId,
            allowedDirectories = listOf("/workspace", "/state", "/mounts"),
            allowedTools = setOf(
                "computer.exec", "computer.read_file", "computer.read_batch",
                "computer.write_file", "computer.mkdir", "computer.list_dir", "computer.search_files",
                "skill.list", "skill.read", "ollama.list_models", "device.telemetry",
                "task.create", "task.list",
                "helios.query_field", "google.drive.search", "google.drive.read",
                "google.drive.convert_sheet", "google.drive.convert_doc", "google.drive.fetch_asset",
                "google.gmail.list", "google.gmail.search_and_fetch", "google.gmail.draft",
                "google.calendar.list", "google.calendar.create", "audit.probe_endpoints",
                "web.search", "web.fetch",
                "artifact.share", "artifact.open",
                "shop.audit_drawer", "shop.diff_lost_report",
                "artcraft_estimate_image_cost", "artcraft_estimate_video_cost",
                "artcraft_list_video_models", "artcraft_generate_image",
                "artcraft_generate_video", "artcraft_studio_gen2",
                "twin.rehearse_trajectory", "twin.get_telemetry", "twin.send_mujoco",
                "body.sense", "body.act"
            ),
            allowedActions = setOf(
                CapabilityAction.READ,
                CapabilityAction.WRITE,
                CapabilityAction.EXEC,
                CapabilityAction.NETWORK_READ,
                CapabilityAction.NETWORK_MUTATION
            ),
            maxSteps = maxSteps,
            maxReadCalls = maxReadCalls,
            maxParallelReads = maxParallelReads,
            maxMutations = maxMutations,
            tokenBudget = tokenBudget,
            expiresAtMs = System.currentTimeMillis() + ttlMs
        )

        fun fiveStepAuditLease(ownerId: String): CapabilityLease = CapabilityLease(
            ownerId = ownerId,
            allowedDirectories = listOf("/workspace", "/state"),
            allowedTools = setOf(
                "computer.list_dir",
                "computer.read_file",
                "computer.read_batch",
                "computer.search_files",
                "computer.write_file",
                "audit.probe_endpoints",
                "task.list",
                "helios.query_field",
                "skill.list",
                "skill.read",
                "ollama.list_models",
                "device.telemetry",
                "twin.rehearse_trajectory",
                "twin.get_telemetry",
                "body.sense",
                "web.search",
                "web.fetch"
            ),
            allowedActions = setOf(
                CapabilityAction.READ,
                CapabilityAction.WRITE,
                CapabilityAction.NETWORK_READ
            ),
            maxSteps = 5,
            maxReadCalls = 40,
            maxParallelReads = 25,
            maxMutations = 5,
            tokenBudget = 4000,
            expiresAtMs = System.currentTimeMillis() + 90_000L
        )

        fun tier4RetrievalLease(ownerId: String): CapabilityLease = CapabilityLease(
            ownerId = ownerId,
            allowedDirectories = listOf("/workspace", "/state"),
            allowedTools = setOf(
                "helios.query_field",
                "computer.read_file",
                "computer.read_batch",
                "computer.search_files",
                "body.sense",
                "skill.list",
                "skill.read"
            ),
            allowedActions = setOf(CapabilityAction.READ),
            maxSteps = 2,
            maxReadCalls = 10,
            maxParallelReads = 10,
            maxMutations = 0,
            tokenBudget = 3000,
            expiresAtMs = System.currentTimeMillis() + 60_000L
        )
    }
}

/**
 * CapabilityLeaseGuard with instant Barge-In Freeze Registry.
 * Layer 2 Voice Trigger Gate can call [revokeActiveLeases] synchronously (<1ms),
 * blocking any in-flight Layer 3 MotorActuator write before disk/remote mutation executes.
 */
object CapabilityLeaseGuard {
    private val activeLeases = ConcurrentHashMap.newKeySet<String>()
    private val revokedLeases = ConcurrentHashMap<String, String>()

    private val _lastBargeInReason = MutableStateFlow<String?>(null)
    val lastBargeInReason: StateFlow<String?> = _lastBargeInReason.asStateFlow()

    fun registerActiveLease(lease: CapabilityLease) {
        revokedLeases.remove(lease.leaseId)
        activeLeases.add(lease.leaseId)
        _lastBargeInReason.value = null
    }

    fun releaseLease(leaseId: String) {
        activeLeases.remove(leaseId)
    }

    fun revokeLease(leaseId: String, reason: String) {
        revokedLeases[leaseId] = reason
        activeLeases.remove(leaseId)
        _lastBargeInReason.value = reason
    }

    /**
     * Direct Layer 2 -> Layer 4/3 Barge-In Kill-Switch: freezes every live lease immediately.
     */
    fun revokeActiveLeases(reason: String = "Voice Barge-In Kill-Switch"): Int {
        var count = 0
        for (id in activeLeases.toList()) {
            revokedLeases[id] = reason
            activeLeases.remove(id)
            count++
        }
        if (count > 0) {
            _lastBargeInReason.value = reason
        }
        return count
    }

    fun clearRevocation(leaseId: String) {
        revokedLeases.remove(leaseId)
        _lastBargeInReason.value = null
    }

    fun isLeaseFrozen(lease: CapabilityLease): Boolean =
        lease.revoked || revokedLeases.containsKey(lease.leaseId)

    fun freezeReason(leaseId: String): String? = revokedLeases[leaseId]

    fun assertActive(lease: CapabilityLease) {
        val now = System.currentTimeMillis()
        val liveRevokeReason = revokedLeases[lease.leaseId]
        if (liveRevokeReason != null) {
            throw LeaseViolationException(lease.leaseId, "Frozen by kill-switch: $liveRevokeReason")
        }
        if (lease.revoked) throw LeaseViolationException(lease.leaseId, "Lease has been revoked")
        if (lease.isExpired(now)) throw LeaseViolationException(lease.leaseId, "Lease TTL expired")
    }

    fun isReadAction(action: CapabilityAction): Boolean =
        action == CapabilityAction.READ || action == CapabilityAction.NETWORK_READ

    fun actionForTool(toolName: String): CapabilityAction = when (toolName) {
        "computer.read_file", "computer.read_batch", "computer.list_dir", "computer.search_files",
        "task.list", "helios.query_field", "skill.list", "skill.read", "device.telemetry",
        "artifact.open", "shop.diff_lost_report",
        "twin.get_telemetry", "twin.rehearse_trajectory", "body.sense",
        "artcraft_estimate_image_cost", "artcraft_estimate_video_cost", "artcraft_list_video_models" ->
            CapabilityAction.READ
        "computer.write_file", "computer.mkdir", "shop.audit_drawer", "artifact.share", "body.act" ->
            CapabilityAction.WRITE
        "computer.exec" -> CapabilityAction.EXEC
        "google.drive.search", "google.drive.read", "google.drive.fetch_asset",
        "google.gmail.list", "google.gmail.search_and_fetch", "google.calendar.list",
        "audit.probe_endpoints", "ollama.list_models", "web.search", "web.fetch" ->
            CapabilityAction.NETWORK_READ
        "google.gmail.draft", "google.calendar.create", "task.create",
        "google.drive.convert_sheet", "google.drive.convert_doc",
        "artcraft_generate_image", "artcraft_generate_video", "artcraft_studio_gen2",
        "twin.send_mujoco" ->
            CapabilityAction.NETWORK_MUTATION
        else -> CapabilityAction.EXEC
    }

    /**
     * Evaluates an entire batch of tool calls emitted in ONE LLM turn:
     * - Counts the whole turn as 1 logical step (`stepsUsed + 1`)
     * - Caps parallel read fan-out per turn at `maxParallelReads` (25)
     * - Tracks independent `readCallsUsed / maxReadCalls` (40) vs `mutationsUsed / maxMutations` (5)
     */
    fun validateBatchAndConsumeTurn(
        lease: CapabilityLease,
        calls: List<Pair<String, String?>>,
        estimatedTokensDelta: Int = 0
    ): CapabilityLease {
        assertActive(lease)
        if (lease.stepsUsed >= lease.maxSteps) {
            throw LeaseViolationException(lease.leaseId, "Turn cap reached (${lease.stepsUsed}/${lease.maxSteps})")
        }
        if (lease.tokensUsed + estimatedTokensDelta > lease.tokenBudget) {
            throw LeaseViolationException(lease.leaseId, "Token budget exceeded (${lease.tokensUsed}/${lease.tokenBudget})")
        }

        var turnReads = 0
        var turnMutations = 0
        for ((toolName, targetPath) in calls) {
            if (lease.allowedTools.isNotEmpty() && toolName !in lease.allowedTools) {
                throw LeaseViolationException(lease.leaseId, "Tool `$toolName` not permitted by lease")
            }
            val requiredAction = actionForTool(toolName)
            if (requiredAction !in lease.allowedActions) {
                throw LeaseViolationException(lease.leaseId, "Action $requiredAction not granted by lease")
            }
            if (!targetPath.isNullOrBlank()) {
                validatePathAllowed(lease, targetPath)
            }
            if (isReadAction(requiredAction)) {
                turnReads++
            } else {
                turnMutations++
            }
        }

        if (turnReads > lease.maxParallelReads) {
            throw LeaseViolationException(
                lease.leaseId,
                "Parallel read fan-out cap exceeded ($turnReads/${lease.maxParallelReads} in 1 turn)"
            )
        }
        if (lease.readCallsUsed + turnReads > lease.maxReadCalls) {
            throw LeaseViolationException(
                lease.leaseId,
                "Read call budget reached (${lease.readCallsUsed + turnReads}/${lease.maxReadCalls})"
            )
        }
        if (lease.mutationsUsed + turnMutations > lease.maxMutations) {
            throw LeaseViolationException(
                lease.leaseId,
                "Mutation budget reached (${lease.mutationsUsed + turnMutations}/${lease.maxMutations})"
            )
        }

        return lease.copy(
            stepsUsed = lease.stepsUsed + 1,
            readCallsUsed = lease.readCallsUsed + turnReads,
            mutationsUsed = lease.mutationsUsed + turnMutations,
            tokensUsed = lease.tokensUsed + estimatedTokensDelta.coerceAtLeast(0)
        )
    }

    fun validateToolAndConsumeStep(
        lease: CapabilityLease,
        toolName: String,
        targetPath: String? = null,
        estimatedTokensDelta: Int = 0
    ): CapabilityLease {
        assertActive(lease)
        if (lease.stepsUsed >= lease.maxSteps) {
            throw LeaseViolationException(lease.leaseId, "Step cap reached (${lease.stepsUsed}/${lease.maxSteps})")
        }
        if (lease.tokensUsed + estimatedTokensDelta > lease.tokenBudget) {
            throw LeaseViolationException(lease.leaseId, "Token budget exceeded (${lease.tokensUsed}/${lease.tokenBudget})")
        }
        if (lease.allowedTools.isNotEmpty() && toolName !in lease.allowedTools) {
            throw LeaseViolationException(lease.leaseId, "Tool `$toolName` not permitted by lease")
        }
        val requiredAction = actionForTool(toolName)
        if (requiredAction !in lease.allowedActions) {
            throw LeaseViolationException(lease.leaseId, "Action $requiredAction not granted by lease")
        }
        if (!targetPath.isNullOrBlank()) {
            validatePathAllowed(lease, targetPath)
        }
        val isRead = isReadAction(requiredAction)
        if (isRead && lease.readCallsUsed >= lease.maxReadCalls) {
            throw LeaseViolationException(lease.leaseId, "Read call budget reached (${lease.readCallsUsed}/${lease.maxReadCalls})")
        }
        if (!isRead && lease.mutationsUsed >= lease.maxMutations) {
            throw LeaseViolationException(lease.leaseId, "Mutation budget reached (${lease.mutationsUsed}/${lease.maxMutations})")
        }
        return lease.copy(
            stepsUsed = lease.stepsUsed + 1,
            readCallsUsed = if (isRead) lease.readCallsUsed + 1 else lease.readCallsUsed,
            mutationsUsed = if (!isRead) lease.mutationsUsed + 1 else lease.mutationsUsed,
            tokensUsed = lease.tokensUsed + estimatedTokensDelta.coerceAtLeast(0)
        )
    }

    fun validatePathAllowed(lease: CapabilityLease, virtualPath: String) {
        val normalized = if (virtualPath.startsWith("~/")) {
            "/workspace/" + virtualPath.removePrefix("~/")
        } else if (virtualPath == "~") {
            "/workspace"
        } else if (virtualPath.startsWith("/")) {
            virtualPath
        } else {
            "/workspace/$virtualPath"
        }
        val clean = normalized.replace(Regex("/+"), "/")
        val allowed = lease.allowedDirectories.any { prefix ->
            clean == prefix || clean.startsWith("$prefix/")
        }
        if (!allowed) {
            throw LeaseViolationException(lease.leaseId, "Path `$clean` outside leased directories ${lease.allowedDirectories}")
        }
    }

    fun recordTokenUsage(lease: CapabilityLease, tokensDelta: Int): CapabilityLease {
        assertActive(lease)
        val nextTokens = lease.tokensUsed + tokensDelta.coerceAtLeast(0)
        if (nextTokens > lease.tokenBudget) {
            throw LeaseViolationException(lease.leaseId, "Token budget exceeded ($nextTokens/${lease.tokenBudget})")
        }
        return lease.copy(tokensUsed = nextTokens)
    }
}
