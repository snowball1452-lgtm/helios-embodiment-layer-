package com.example.helios.substrate

import java.io.IOException

enum class BlobModality {
    UserUtterance,
    AgentThought,
    ToolArtifact,
    SensoryFrame,
    ImmuneSignature
}

sealed interface ImmuneStatus {
    data object Quarantined : ImmuneStatus
    data class ClearedByHydrogen(val trustScore: Double) : ImmuneStatus
    data class ClearedByCarbon(val trustScore: Double, val auditCid: String?) : ImmuneStatus
    data class RejectedMalicious(val threatLabel: String) : ImmuneStatus
}

data class BlobEnvelope(
    val cid: String,
    val createdUnixMs: Long,
    val modality: BlobModality,
    val originIslandId: String,
    val parentCids: List<String>,
    val byteLen: Long,
    val immuneStatus: ImmuneStatus
)

enum class PhenoDomain {
    CommunicationReflex,
    ArchitecturalBias,
    ImmuneAntibody,
    EmbodimentProfile
}

data class PhenoTrait(
    val traitKey: String,
    val domain: PhenoDomain,
    val expressionStrength: Double,
    val plasticityLambda: Double,
    val evidenceCids: List<String>,
    val updatedUnixMs: Long
)

data class IngestReceipt(
    val envelope: BlobEnvelope,
    val vertex: TriMerkleVertex,
    val splat: GaussianSplat8D
)

data class FieldMatch(
    val cid: String,
    val relevance: Float,
    val vertex: TriMerkleVertex,
    val envelope: BlobEnvelope,
    val previewText: String = ""
)

sealed class HeliosException(message: String) : Exception(message) {
    class InvalidCid(cid: String) : HeliosException("Invalid CID: $cid")
    class QuarantineViolation(reason: String) : HeliosException("Quarantine violation: $reason")
    class IntegrityFailure(cid: String, reason: String) :
        HeliosException("Integrity failure on $cid: $reason")
    class BlobIo(cause: IOException) : HeliosException("Blob I/O error: ${cause.message}")
}
