package com.example.helios.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ring0_quarantine")
data class Ring0QuarantineEntity(
    @PrimaryKey val cid: String,
    val envelopeJson: String,
    val createdAtMs: Long
)

@Entity(tableName = "ring1_manifests")
data class Ring1ManifestEntity(
    @PrimaryKey val cid: String,
    val envelopeJson: String,
    val createdAtMs: Long
)

@Entity(tableName = "ring1_splats")
data class Ring1SplatEntity(
    @PrimaryKey val cid: String,
    val splatBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Ring1SplatEntity) return false
        return cid == other.cid && splatBytes.contentEquals(other.splatBytes)
    }

    override fun hashCode(): Int = 31 * cid.hashCode() + splatBytes.contentHashCode()
}

@Entity(tableName = "ring1_triads")
data class Ring1TriadEntity(
    @PrimaryKey val cid: String,
    val triadBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Ring1TriadEntity) return false
        return cid == other.cid && triadBytes.contentEquals(other.triadBytes)
    }

    override fun hashCode(): Int = 31 * cid.hashCode() + triadBytes.contentHashCode()
}

@Entity(tableName = "ring2_synapses")
data class Ring2SynapseEntity(
    @PrimaryKey val edgeKey: String,
    val synapseJson: String,
    val updatedAtMs: Long
)

@Entity(tableName = "ring3_phenotype")
data class Ring3PhenotypeEntity(
    @PrimaryKey val traitKey: String,
    val traitJson: String,
    val updatedAtMs: Long
)

@Entity(tableName = "meta_roots")
data class MetaRootEntity(
    @PrimaryKey val key: String,
    val hashBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MetaRootEntity) return false
        return key == other.key && hashBytes.contentEquals(other.hashBytes)
    }

    override fun hashCode(): Int = 31 * key.hashCode() + hashBytes.contentHashCode()
}

enum class TaskPriority(val weight: Int, val label: String) {
    CRITICAL(4, "CRITICAL"),
    HIGH(3, "HIGH"),
    NORMAL(2, "NORMAL"),
    LOW(1, "LOW")
}

enum class TaskStatus(val label: String) {
    QUEUED("QUEUED"),
    RUNNING("RUNNING"),
    AWAITING_APPROVAL("AWAITING APPROVAL"),
    PAUSED_STEERING("PAUSED · STEER"),
    COMPLETED("COMPLETED"),
    FAILED("FAILED"),
    CANCELLED("CANCELLED")
}

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val priority: String = TaskPriority.NORMAL.name,
    val status: String = TaskStatus.QUEUED.name,
    val preferredRoute: String = "AUTO",
    val assignedIslandId: String? = null,
    val progress: Float = 0f,
    val checkpointStage: String = "PRE_LLM",
    val resultSummary: String? = null,
    val errorMessage: String? = null,
    val artifactCid: String? = null,
    val maxSteps: Int = 8,
    val tokenBudget: Int = 8000,
    val tokensUsed: Int = 0,
    val leaseJson: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "execution_checkpoints")
data class ExecutionCheckpointEntity(
    @PrimaryKey val checkpointKey: String, // taskId if task, else islandId
    val taskId: String?,
    val islandId: String,
    val stepIndex: Int,
    val stage: String,
    val userPrompt: String,
    val workingMemoryJson: String,
    val leaseJson: String,
    val consecutiveErrorKey: String = "",
    val consecutiveErrorCount: Int = 0,
    val lastArtifactCid: String? = null,
    val stateHashHex: String,
    val isPausedForSteering: Boolean = false,
    val steeringNotes: String? = null,
    val stopReason: String? = null,
    val tokensUsed: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "routing_audits")
data class RoutingAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val islandId: String,
    val stepIndex: Int,
    val tier: String,
    val modelName: String,
    val endpointKind: String, // LOCAL_OLLAMA, OLLAMA_CLOUD, GEMINI_CARBON, REFLEX_ARC
    val viscosity: Double,
    val latencyMs: Long,
    val estimatedTokens: Int,
    val escalatedFrom: String? = null,
    val reason: String,
    val artifactCid: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "computer_logs")
data class ComputerLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetMode: String,
    val command: String,
    val output: String,
    val exitCode: Int,
    val cwd: String,
    val timestampMs: Long,
    val artifactCid: String? = null,
    val proofHashHex: String? = null,
    val verifiedOnDisk: Boolean = false
)

enum class AnchorKind {
    POSITIVE_REFLEX,
    POSITIVE_HYDROGEN,
    AMBIENT_NOISE
}

@Entity(tableName = "anchor_bank")
data class AnchorBankEntity(
    @PrimaryKey val id: String,
    val label: String,
    val kind: String, // AnchorKind.name
    val rawText: String,
    val prefixedDocumentText: String,
    val vector256Bytes: ByteArray, // 256 Float32 LE = 1024 bytes
    val reflexCommand: String? = null,
    val pinned: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AnchorBankEntity) return false
        return id == other.id &&
            label == other.label &&
            kind == other.kind &&
            vector256Bytes.contentEquals(other.vector256Bytes)
    }

    override fun hashCode(): Int =
        31 * id.hashCode() + vector256Bytes.contentHashCode()
}

@Entity(tableName = "audit_baselines")
data class AuditBaselineEntity(
    @PrimaryKey val id: String,
    val label: String,
    val r1RootHex: String,
    val csvVirtualPath: String,
    val csvContent: String,
    val itemCount: Int,
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class TaskSignature(val label: String) {
    DECISION("Decision"),
    TOOL_USE("ToolUse"),
    MULTIMODAL("Multimodal"),
    LONG_CONTEXT("LongContext"),
    VOICE_EDGE("VoiceEdge"),
    GENERAL("General")
}

@Entity(tableName = "model_tubes")
data class ModelTubeEntity(
    @PrimaryKey val id: String, // e.g. "local:gemma4:e4b", "cloud:clef", "gemini:gemini-4-carbon"
    val modelId: String,
    val providerKind: String, // LOCAL_OLLAMA, OLLAMA_CLOUD, GEMINI_CARBON
    val costTier: Int, // 1 = $, 2 = $$, 4 = $$$$ (Ring-0 Goalkeeper)
    val costLabel: String, // "$", "$$", "$$$$"
    val capabilitiesCsv: String, // e.g. "audio,vision,tools,thinking"
    val specialistRole: String,
    val roleDescription: String,
    val conductance: Float = 1.0f,
    val decisionConductance: Float = 1.0f,
    val toolUseConductance: Float = 1.0f,
    val multimodalConductance: Float = 1.0f,
    val longContextConductance: Float = 1.0f,
    val avgLatencyMs: Long = 800L,
    val passCount: Int = 0,
    val failureCount: Int = 0,
    val consecutiveFailures: Int = 0,
    val enabled: Boolean = true,
    val cascadeTier: Int = 2, // 1=Heavy Artillery, 2=Workhorse, 3=High-Quota Flash/Clef, 4=Air-Gapped Local
    val cooldownUntilMs: Long = 0L,
    val dailyRequestCount: Int = 0,
    val dailyRequestLimit: Int = 200,
    val dailyTokensUsed: Int = 0,
    val quotaResetEpochDay: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class SkillKind(val label: String) {
    LOCAL_SKILL("SKILL.md"),
    GEM_IMPORT("Gem Import"),
    DEEP_LINK("Gemini Deep-Link")
}

@Entity(tableName = "skills")
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val triggerPhrase: String,
    val preferredTier: String = "clef",
    val allowedToolsCsv: String = "",
    val kind: String = SkillKind.LOCAL_SKILL.name,
    val skillDirPath: String = "/workspace/skills/",
    val markdownBody: String = "",
    val referenceFilesCsv: String = "",
    val deepLinkUrl: String? = null,
    val anchorId: String? = null,
    val enabled: Boolean = true,
    val lastUsedMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "twin_snapshots")
data class TwinSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val receiptCid: String,
    val mode: String, // REHEARSAL_PASS, REHEARSAL_VETO, REAL_TO_SIM
    val imuPitchDeg: Float,
    val imuRollDeg: Float,
    val jointAnglesCsv: String,
    val peakTorqueNm: Float,
    val cvarRiskScore: Float,
    val approvedForActuator: Boolean,
    val frictionUsed: Float,
    val summary: String,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class CompanionItemKind {
    FEED,
    IDEA,
    GOAL
}

enum class CompanionItemStatus {
    ACTIVE,
    COMPLETED,
    ACCEPTED,
    DISMISSED
}

@Entity(tableName = "companion_items")
data class CompanionItemEntity(
    @PrimaryKey val id: String,
    val kind: String, // CompanionItemKind.name
    val title: String,
    val body: String,
    val status: String = CompanionItemStatus.ACTIVE.name,
    val parentId: String? = null,
    val priority: Int = 1,
    val sourceCid: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_chain_entries")
data class VaultChainEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entryIndex: Int,
    val vaultAlias: String,
    val opType: String, // PUT_SECRET, REMOVE_SECRET, VERIFY, ROLLBACK, TAMPER_DRILL
    val callerDomain: String,
    val payloadHashHex: String,
    val prevChainHashHex: String,
    val chainHashHex: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_snapshots")
data class VaultSnapshotEntity(
    @PrimaryKey val id: String,
    val snapshotHashHex: String,
    val chainHeadHex: String,
    val entryCount: Int,
    val summary: String,
    val snapshotJson: String,
    val verified: Boolean = true,
    val timestampMs: Long = System.currentTimeMillis()
)

