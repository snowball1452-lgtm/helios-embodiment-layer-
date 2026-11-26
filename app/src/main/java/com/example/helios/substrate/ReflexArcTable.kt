package com.example.helios.substrate

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ReflexAction {
    NONE,
    PAUSE_AND_STEER,
    READ_STATUS,
    ACTIVATE_STT_WINDOW,
    ESCALATE_MODEL,
    JIT_VAULT_PROMPT,
    BACKOFF_RETRY,
    BLOCK_SCOPE_VIOLATION,
    TWIN_SAFETY_VETO
}

data class ReflexHitRecord(
    val ruleId: String,
    val triggerLabel: String,
    val triggerHashHex: String,
    val action: ReflexAction,
    val latencyMicros: Long,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Layer 1 Zero-LLM Reflex Arc Table.
 * Pattern-matches known voice triggers, UI/error hashes, capability bounds, and Digital Twin
 * collision/torque vetoes in <15ms without consuming LLM tokens.
 */
class ReflexArcTable {
    private val _recentHits = MutableStateFlow<List<ReflexHitRecord>>(emptyList())
    val recentHits: StateFlow<List<ReflexHitRecord>> = _recentHits.asStateFlow()

    private val _totalZeroLlmHits = MutableStateFlow(0)
    val totalZeroLlmHits: StateFlow<Int> = _totalZeroLlmHits.asStateFlow()

    fun evaluateVoiceTrigger(transcript: String): ReflexAction {
        val startNs = System.nanoTime()
        val norm = transcript.trim().lowercase()
        val (ruleId, action) = when {
            "helios pause" in norm || "hold up" in norm || "pause agent" in norm || "stop helios" in norm ->
                "RFX_VOICE_PAUSE" to ReflexAction.PAUSE_AND_STEER
            "helios status" in norm || "status report" in norm ->
                "RFX_VOICE_STATUS" to ReflexAction.READ_STATUS
            "hey helios" in norm || "ok helios" in norm || "wake helios" in norm ->
                "RFX_VOICE_WAKE" to ReflexAction.ACTIVATE_STT_WINDOW
            else -> return ReflexAction.NONE
        }
        recordHit(ruleId, norm.take(36), action, startNs)
        return action
    }

    fun evaluateErrorSignature(errorText: String): ReflexAction {
        val startNs = System.nanoTime()
        val norm = errorText.lowercase()
        val (ruleId, action) = when {
            "vault key required" in norm || "missingvaultkey" in norm ->
                "RFX_ERR_VAULT_JIT" to ReflexAction.JIT_VAULT_PROMPT
            "connection refused" in norm || "failed to connect" in norm || "timeout" in norm || "unreachable" in norm ->
                "RFX_ERR_NET_ESCALATE" to ReflexAction.ESCALATE_MODEL
            "http 429" in norm || "http 503" in norm || "rate limit" in norm ->
                "RFX_ERR_BACKOFF" to ReflexAction.BACKOFF_RETRY
            "securityexception" in norm || "lease" in norm || "access denied" in norm ->
                "RFX_ERR_LEASE_BLOCK" to ReflexAction.BLOCK_SCOPE_VIOLATION
            else -> return ReflexAction.NONE
        }
        recordHit(ruleId, norm.take(40), action, startNs)
        return action
    }

    fun recordTwinSafetyVeto(summary: String, startNs: Long = System.nanoTime()) {
        recordHit("RFX_TWIN_VETO", summary.take(44), ReflexAction.TWIN_SAFETY_VETO, startNs)
    }

    private fun recordHit(
        ruleId: String,
        label: String,
        action: ReflexAction,
        startNs: Long
    ) {
        val elapsedMicros = ((System.nanoTime() - startNs) / 1_000L).coerceAtLeast(1L)
        val hashHex = Blake3.toHex(Blake3.hash("$ruleId:$label".toByteArray(Charsets.UTF_8))).take(16)
        val hit = ReflexHitRecord(
            ruleId = ruleId,
            triggerLabel = label,
            triggerHashHex = hashHex,
            action = action,
            latencyMicros = elapsedMicros
        )
        _totalZeroLlmHits.value += 1
        _recentHits.value = (listOf(hit) + _recentHits.value).take(25)
    }
}
