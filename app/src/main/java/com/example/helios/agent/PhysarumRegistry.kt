package com.example.helios.agent

import com.example.helios.ai.OllamaModelInfo
import com.example.helios.data.HeliosDao
import com.example.helios.data.ModelTubeEntity
import com.example.helios.data.TaskSignature
import com.example.helios.sensory.JudgmentRoute
import kotlinx.coroutines.flow.Flow
import kotlin.math.max

data class TubeSelectionResult(
    val tube: ModelTubeEntity,
    val taskSignature: TaskSignature,
    val score: Double,
    val goalkeeperUnlocked: Boolean,
    val rationale: String,
    val isEcoShift: Boolean = false
)

/**
 * Dynamic Physarum Specialist Registry + Ground-Truth Tube Updater.
 *
 * Replaces static model selection strings with a live Room-persisted specialist roster
 * whose slime-mold conductance reinforces on BLAKE3 Delta Assert PASS and throttles
 * via Lithium impedance on failures / NO_CHANGE verdicts.
 *
 * Implements 4-Tier Zero-Downtime Failover Cascade:
 * - Tier 1 (Heavy Artillery): `gemini-4-carbon`, `kimi-k3.1-pro`
 * - Tier 2 (Fast Cloud Workhorse): `gemma4:31b-cloud`, `qwen3.5`, `gpt-oss:120b-cloud`, `kimi-k3:cloud`
 * - Tier 3 (High-Quota Eco-Shift): `gemini-2.5-flash`, `gemini-2.5-flash-lite`, `clef`, `beam`
 * - Tier 4 (Air-Gapped Local / Offline): `local:gemma4:e2b`, `local:gemma4:e4b`
 */
object PhysarumRegistry {
    const val GOALKEEPER_VISCOSITY_UNLOCK = 0.80
    const val GOALKEEPER_FAILURE_UNLOCK = 2
    const val SOFT_QUOTA_DOWNSHIFT_RATIO = 0.80
    const val DEFAULT_COOLDOWN_MS = 60_000L

    fun currentEpochDay(nowMs: Long = System.currentTimeMillis()): Long = nowMs / 86_400_000L

    val nov2026CloudPresets: List<String> = listOf(
        "gemma4:31b-cloud",
        "qwen3.5",
        "gpt-oss:120b-cloud",
        "kimi-k3:cloud",
        "kimi-k3.1-pro",
        "gemma4:31b",
        "clef",
        "beam",
        "inkling-2-small"
    )

    fun defaultRoster(): List<ModelTubeEntity> = listOf(
        ModelTubeEntity(
            id = "local:gemma4:e2b",
            modelId = "gemma4:e2b",
            providerKind = "LOCAL_OLLAMA",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "audio,vision,tools",
            specialistRole = "Edge Reflex Worker",
            roleDescription = "Ultra-fast local LAN/on-device voice & quick visual checks.",
            conductance = 1.15f,
            decisionConductance = 1.05f,
            toolUseConductance = 1.10f,
            multimodalConductance = 1.20f,
            longContextConductance = 0.70f,
            avgLatencyMs = 420L,
            cascadeTier = 4,
            dailyRequestLimit = 5000
        ),
        ModelTubeEntity(
            id = "local:gemma4:e4b",
            modelId = "gemma4:e4b",
            providerKind = "LOCAL_OLLAMA",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "audio,vision,tools",
            specialistRole = "Shop Edge Specialist",
            roleDescription = "Local/LAN Ollama multimodal & native tool loop without leaving the shop.",
            conductance = 1.25f,
            decisionConductance = 1.15f,
            toolUseConductance = 1.20f,
            multimodalConductance = 1.25f,
            longContextConductance = 0.80f,
            avgLatencyMs = 620L,
            cascadeTier = 4,
            dailyRequestLimit = 5000
        ),
        ModelTubeEntity(
            id = "cloud:gemma4:31b-cloud",
            modelId = "gemma4:31b-cloud",
            providerKind = "OLLAMA_CLOUD",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "audio,vision,tools,thinking",
            specialistRole = "Gemma 4 31B Cloud Workhorse",
            roleDescription = "Nov 2026 Ollama Cloud multimodal reasoning, native audio, and parallel tool calls.",
            conductance = 1.48f,
            decisionConductance = 1.38f,
            toolUseConductance = 1.52f,
            multimodalConductance = 1.62f,
            longContextConductance = 1.25f,
            avgLatencyMs = 920L,
            cascadeTier = 2,
            dailyRequestLimit = 250
        ),
        ModelTubeEntity(
            id = "cloud:qwen3.5",
            modelId = "qwen3.5",
            providerKind = "OLLAMA_CLOUD",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "vision,tools,thinking",
            specialistRole = "Qwen 3.5 Agentic Specialist",
            roleDescription = "Nov 2026 fast tool-calling, coding, and structured JSON cloud specialist.",
            conductance = 1.44f,
            decisionConductance = 1.40f,
            toolUseConductance = 1.66f,
            multimodalConductance = 1.42f,
            longContextConductance = 1.30f,
            avgLatencyMs = 860L,
            cascadeTier = 2,
            dailyRequestLimit = 250
        ),
        ModelTubeEntity(
            id = "cloud:gpt-oss:120b-cloud",
            modelId = "gpt-oss:120b-cloud",
            providerKind = "OLLAMA_CLOUD",
            costTier = 2,
            costLabel = "$$",
            capabilitiesCsv = "tools,thinking,long_context",
            specialistRole = "GPT-OSS 120B Cloud Strategist",
            roleDescription = "Nov 2026 open-weight 120B cloud planning and multi-document tool synthesis.",
            conductance = 1.36f,
            decisionConductance = 1.35f,
            toolUseConductance = 1.45f,
            multimodalConductance = 1.00f,
            longContextConductance = 1.65f,
            avgLatencyMs = 1150L,
            cascadeTier = 2,
            dailyRequestLimit = 200
        ),
        ModelTubeEntity(
            id = "cloud:kimi-k3:cloud",
            modelId = "kimi-k3:cloud",
            providerKind = "OLLAMA_CLOUD",
            costTier = 2,
            costLabel = "$$",
            capabilitiesCsv = "vision,tools,thinking,long_context",
            specialistRole = "Kimi K3 Cloud Long-Context",
            roleDescription = "Nov 2026 balanced cloud long-context synthesis without Tier-4 goalkeeper cost.",
            conductance = 1.34f,
            decisionConductance = 1.28f,
            toolUseConductance = 1.40f,
            multimodalConductance = 1.45f,
            longContextConductance = 1.78f,
            avgLatencyMs = 1180L,
            cascadeTier = 2,
            dailyRequestLimit = 200
        ),
        ModelTubeEntity(
            id = "cloud:clef",
            modelId = "clef",
            providerKind = "OLLAMA_CLOUD",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "vision,decision",
            specialistRole = "Caveman Decision Engine",
            roleDescription = "Custom specialist alias: PRESENT | MISSING | DAMAGED / JSON structured verdicts.",
            conductance = 1.32f,
            decisionConductance = 1.65f,
            toolUseConductance = 0.90f,
            multimodalConductance = 1.35f,
            longContextConductance = 0.75f,
            avgLatencyMs = 540L,
            cascadeTier = 3,
            dailyRequestLimit = 500
        ),
        ModelTubeEntity(
            id = "cloud:beam",
            modelId = "beam",
            providerKind = "OLLAMA_CLOUD",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "tools,thinking",
            specialistRole = "Lean Tool Executor",
            roleDescription = "Custom specialist alias: token-efficient multi-step Workspace & Drive execution.",
            conductance = 1.35f,
            decisionConductance = 1.10f,
            toolUseConductance = 1.70f,
            multimodalConductance = 0.85f,
            longContextConductance = 0.95f,
            avgLatencyMs = 680L,
            cascadeTier = 3,
            dailyRequestLimit = 500
        ),
        ModelTubeEntity(
            id = "cloud:gemma4:31b",
            modelId = "gemma4:31b",
            providerKind = "OLLAMA_CLOUD",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "audio,vision,tools,thinking",
            specialistRole = "Gemma 4 31B Alias",
            roleDescription = "Standard Gemma 4 31B tag for custom/self-hosted Ollama Cloud relays.",
            conductance = 1.38f,
            decisionConductance = 1.28f,
            toolUseConductance = 1.42f,
            multimodalConductance = 1.52f,
            longContextConductance = 1.15f,
            avgLatencyMs = 980L,
            cascadeTier = 2,
            dailyRequestLimit = 250
        ),
        ModelTubeEntity(
            id = "cloud:inkling-2-small",
            modelId = "inkling-2-small",
            providerKind = "OLLAMA_CLOUD",
            costTier = 2,
            costLabel = "$$",
            capabilitiesCsv = "vision,tools,thinking,long_context",
            specialistRole = "1M Context Synthesis Island",
            roleDescription = "Custom specialist alias: 594B MoE (17B active) for massive log audits & synthesis.",
            conductance = 1.28f,
            decisionConductance = 1.15f,
            toolUseConductance = 1.30f,
            multimodalConductance = 1.25f,
            longContextConductance = 1.85f,
            avgLatencyMs = 1350L,
            cascadeTier = 2,
            dailyRequestLimit = 180
        ),
        ModelTubeEntity(
            id = "gemini:gemini-2.5-flash",
            modelId = "gemini-2.5-flash",
            providerKind = "GEMINI_CARBON",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "audio,vision,tools,thinking,long_context",
            specialistRole = "Eco-Shift High-Quota Flash",
            roleDescription = "Tier-3 high-quota Firebase AI Logic workhorse for 429 failover & grounded web sweeps.",
            conductance = 1.36f,
            decisionConductance = 1.35f,
            toolUseConductance = 1.44f,
            multimodalConductance = 1.42f,
            longContextConductance = 1.45f,
            avgLatencyMs = 640L,
            cascadeTier = 3,
            dailyRequestLimit = 1000
        ),
        ModelTubeEntity(
            id = "gemini:gemini-2.5-flash-lite",
            modelId = "gemini-2.5-flash-lite",
            providerKind = "GEMINI_CARBON",
            costTier = 1,
            costLabel = "$",
            capabilitiesCsv = "vision,tools",
            specialistRole = "Eco-Shift Flash-Lite Worker",
            roleDescription = "Ultra-high-quota Tier-3 Firebase AI Logic rescue engine for classifications & summaries.",
            conductance = 1.26f,
            decisionConductance = 1.38f,
            toolUseConductance = 1.30f,
            multimodalConductance = 1.25f,
            longContextConductance = 1.15f,
            avgLatencyMs = 420L,
            cascadeTier = 3,
            dailyRequestLimit = 1500
        ),
        ModelTubeEntity(
            id = "gemini:gemini-4-carbon",
            modelId = "gemini-4-carbon",
            providerKind = "GEMINI_CARBON",
            costTier = 4,
            costLabel = "$$$$",
            capabilitiesCsv = "vision,tools,thinking",
            specialistRole = "Ring-0 Boss-Fight Goalkeeper",
            roleDescription = "Deep verification & arbitration when viscosity >= 0.80 or 2x Delta Assert fail.",
            conductance = 1.55f,
            decisionConductance = 1.50f,
            toolUseConductance = 1.55f,
            multimodalConductance = 1.65f,
            longContextConductance = 1.55f,
            avgLatencyMs = 1400L,
            cascadeTier = 1,
            dailyRequestLimit = 60
        ),
        ModelTubeEntity(
            id = "cloud:kimi-k3.1-pro",
            modelId = "kimi-k3.1-pro",
            providerKind = "OLLAMA_CLOUD",
            costTier = 4,
            costLabel = "$$$$",
            capabilitiesCsv = "vision,tools,thinking",
            specialistRole = "Cloud Boss-Fight Goalkeeper",
            roleDescription = "Deep reasoning specialist unlocked strictly under Ring-0 escalation.",
            conductance = 1.42f,
            decisionConductance = 1.45f,
            toolUseConductance = 1.48f,
            multimodalConductance = 1.50f,
            longContextConductance = 1.60f,
            avgLatencyMs = 1600L,
            cascadeTier = 1,
            dailyRequestLimit = 80
        ),
        ModelTubeEntity(
            id = "device:gemini-nano-aicore",
            modelId = "gemini-nano-aicore",
            providerKind = "ON_DEVICE_NANO",
            costTier = 1,
            costLabel = "$0",
            capabilitiesCsv = "retrieval,offline,summarization",
            specialistRole = "AICore Gemini Nano (Tier 4)",
            roleDescription = "Primary offline grounded Atomic Fact summarizer via Android AICore & ML Kit Prompt API (maxMutations=0).",
            conductance = 1.46f,
            decisionConductance = 1.40f,
            toolUseConductance = 0.70f,
            multimodalConductance = 1.10f,
            longContextConductance = 0.85f,
            avgLatencyMs = 280L,
            cascadeTier = 4,
            dailyRequestLimit = 5000
        ),
        ModelTubeEntity(
            id = "device:gemma3-1b-int4",
            modelId = "gemma3-1b-int4",
            providerKind = "ON_DEVICE_LITERT_LM",
            costTier = 1,
            costLabel = "$0",
            capabilitiesCsv = "retrieval,offline,summarization",
            specialistRole = "Gemma 3 1B LiteRT-LM (Tier 4)",
            roleDescription = "Fallback on-device 4-bit (~555 MB) LiteRT-LM offline Atomic Fact summarizer (maxMutations=0).",
            conductance = 1.32f,
            decisionConductance = 1.28f,
            toolUseConductance = 0.70f,
            multimodalConductance = 0.85f,
            longContextConductance = 0.80f,
            avgLatencyMs = 460L,
            cascadeTier = 4,
            dailyRequestLimit = 5000
        )
    )

    suspend fun ensureSeeded(dao: HeliosDao) {
        val existingIds = dao.getAllModelTubes().map { it.id }.toSet()
        val missing = defaultRoster().filter { it.id !in existingIds }
        if (missing.isNotEmpty()) {
            dao.upsertModelTubes(missing)
        }
    }

    /**
     * Reconciles Room Physarum specialist tubes against live models reported by `/api/tags`.
     * Existing matching tubes are enabled cleanly without clobbering learned conductance;
     * newly discovered tags get added with inferred cost tiers and capabilities.
     * For the probed provider kind, unhosted custom aliases not returned by a non-empty `/api/tags`
     * response are disabled from automatic selection so AUTO_PHYSARUM avoids 404s.
     */
    suspend fun syncDiscoveredModels(
        dao: HeliosDao,
        models: List<OllamaModelInfo>,
        isCloud: Boolean
    ): Int {
        if (models.isEmpty()) return 0
        ensureSeeded(dao)
        val providerKind = if (isCloud) "OLLAMA_CLOUD" else "LOCAL_OLLAMA"
        val prefix = if (isCloud) "cloud:" else "local:"
        val now = System.currentTimeMillis()
        val existingById = dao.getAllModelTubes().associateBy { it.id }
        val liveNames = models.map { it.name.trim() }.filter { it.isNotBlank() }.toSet()
        val toUpsert = mutableListOf<ModelTubeEntity>()

        for (info in models) {
            val modelName = info.name.trim().ifBlank { continue }
            val lower = modelName.lowercase()
            // Skip pure embedding models so chat turns never route to them automatically
            val isEmbedOnly = "embed" in lower && "gemma4" !in lower
            val tubeId = "$prefix$modelName"
            val existing = existingById[tubeId]
                ?: existingById.values.firstOrNull {
                    it.providerKind == providerKind && it.modelId.equals(modelName, ignoreCase = true)
                }
            if (existing != null) {
                val baseDesc = existing.roleDescription.removeSuffix(" [Live /api/tags]")
                toUpsert += existing.copy(
                    enabled = !isEmbedOnly,
                    roleDescription = if (isEmbedOnly) baseDesc else "$baseDesc [Live /api/tags]",
                    updatedAtMs = now
                )
            } else {
                toUpsert += buildDiscoveredTube(
                    tubeId = tubeId,
                    modelName = modelName,
                    providerKind = providerKind,
                    isCloud = isCloud,
                    isEmbedOnly = isEmbedOnly,
                    info = info,
                    now = now
                )
            }
        }

        // Disable unhosted tubes on this same providerKind so AUTO_PHYSARUM avoids dead tags
        existingById.values
            .filter { it.providerKind == providerKind && it.modelId !in liveNames && it.enabled }
            .forEach { unhosted ->
                val cleanDesc = unhosted.roleDescription.removeSuffix(" [Live /api/tags]")
                toUpsert += unhosted.copy(
                    enabled = false,
                    roleDescription = cleanDesc,
                    updatedAtMs = now
                )
            }

        if (toUpsert.isNotEmpty()) {
            dao.upsertModelTubes(toUpsert)
        }
        return liveNames.size
    }

    private fun buildDiscoveredTube(
        tubeId: String,
        modelName: String,
        providerKind: String,
        isCloud: Boolean,
        isEmbedOnly: Boolean,
        info: OllamaModelInfo,
        now: Long
    ): ModelTubeEntity {
        val lower = modelName.lowercase()
        val isGoalkeeper = "k3.1-pro" in lower || "405b" in lower || "671b" in lower
        val isMidTier = !isGoalkeeper && (
            "120b" in lower || "70b" in lower || "72b" in lower ||
                "kimi-k3" in lower || "inkling" in lower || "235b" in lower
            )
        val costTier = when {
            isGoalkeeper -> 4
            isMidTier -> 2
            else -> 1
        }
        val costLabel = when (costTier) {
            4 -> "$$$$"
            2 -> "$$"
            else -> "$"
        }
        val caps = buildList {
            if ("gemma4" in lower || "omni" in lower) add("audio")
            if ("vl" in lower || "vision" in lower || "gemma4" in lower || "qwen3.5" in lower || "kimi" in lower) add("vision")
            if (!isEmbedOnly) add("tools")
            if ("thinking" in lower || "r1" in lower || "gpt-oss" in lower || "qwen3" in lower || "gemma4:31b" in lower || "kimi" in lower) add("thinking")
            if (isMidTier || isGoalkeeper) add("long_context")
            if (isEmbedOnly) add("embedding")
        }.distinct().joinToString(",").ifBlank { "tools" }

        val paramTag = info.parameterSize.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        return ModelTubeEntity(
            id = tubeId,
            modelId = modelName,
            providerKind = providerKind,
            costTier = costTier,
            costLabel = costLabel,
            capabilitiesCsv = caps,
            specialistRole = if (isCloud) "Live Cloud · $modelName" else "Live Local · $modelName",
            roleDescription = "Discovered via ${if (isCloud) "Ollama Cloud" else "Local"} /api/tags$paramTag [Live /api/tags]",
            conductance = if (isGoalkeeper) 1.40f else if (isCloud) 1.38f else 1.28f,
            decisionConductance = 1.28f,
            toolUseConductance = if ("qwen" in lower || "gpt-oss" in lower) 1.50f else 1.35f,
            multimodalConductance = if ("vision" in caps) 1.45f else 0.90f,
            longContextConductance = if ("long_context" in caps) 1.55f else 1.00f,
            avgLatencyMs = if (isCloud) 950L else 550L,
            enabled = !isEmbedOnly,
            cascadeTier = when {
                isGoalkeeper -> 1
                isCloud -> 2
                else -> 4
            },
            dailyRequestLimit = when {
                isGoalkeeper -> 80
                isCloud -> 250
                else -> 5000
            },
            updatedAtMs = now
        )
    }

    suspend fun markCooldown(
        dao: HeliosDao,
        tubeId: String,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
        nowMs: Long = System.currentTimeMillis()
    ): ModelTubeEntity? {
        val current = dao.getModelTubeById(tubeId) ?: return null
        val updated = current.copy(
            cooldownUntilMs = nowMs + cooldownMs.coerceAtLeast(5_000L),
            consecutiveFailures = current.consecutiveFailures + 1,
            updatedAtMs = nowMs
        )
        dao.upsertModelTube(updated)
        return updated
    }

    suspend fun recordUsage(
        dao: HeliosDao,
        tubeId: String,
        tokensDelta: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ModelTubeEntity? {
        val current = dao.getModelTubeById(tubeId) ?: return null
        val today = currentEpochDay(nowMs)
        val sameDay = current.quotaResetEpochDay == today
        val nextCount = if (sameDay) current.dailyRequestCount + 1 else 1
        val nextTokens = if (sameDay) current.dailyTokensUsed + tokensDelta.coerceAtLeast(0) else tokensDelta.coerceAtLeast(0)
        val updated = current.copy(
            dailyRequestCount = nextCount,
            dailyTokensUsed = nextTokens,
            quotaResetEpochDay = today,
            updatedAtMs = nowMs
        )
        dao.upsertModelTube(updated)
        return updated
    }

    fun observeTubes(dao: HeliosDao): Flow<List<ModelTubeEntity>> = dao.observeModelTubes()

    fun inferTaskSignature(
        prompt: String,
        hasImagesOrMedia: Boolean = false,
        isVoiceSource: Boolean = false
    ): TaskSignature {
        val lower = prompt.lowercase()
        val hasLongContextCue = prompt.length > 900 || listOf(
            "entire repo", "all logs", "synthesize", "all documents", "full audit",
            "compare every", "1m", "history", "multi-document"
        ).any { it in lower }
        if (hasLongContextCue) return TaskSignature.LONG_CONTEXT

        val hasDecisionCue = listOf(
            "present", "missing", "damaged", "classify", "verdict", "json decision",
            "status of", "yes or no", "drawer", "caveman"
        ).any { it in lower }
        if (hasDecisionCue) return TaskSignature.DECISION

        val hasMultimodalCue = hasImagesOrMedia || listOf(
            "photo", "image", "video", "camera", "keyframe", "vision", "picture", "draw"
        ).any { it in lower }
        if (hasMultimodalCue) return TaskSignature.MULTIMODAL

        val hasToolCue = listOf(
            "file", "workspace", "drive", "gmail", "calendar", "csv", "sheet", "doc",
            "share", "run", "exec", "create", "list", "probe", "artcraft", "task"
        ).any { it in lower }
        if (hasToolCue) return TaskSignature.TOOL_USE

        if (isVoiceSource) return TaskSignature.VOICE_EDGE
        return TaskSignature.GENERAL
    }

    fun selectSpecialistTube(
        tubes: List<ModelTubeEntity>,
        taskSignature: TaskSignature,
        viscosity: Double,
        crtLocked: Boolean,
        localOllamaOnline: Boolean,
        hasOllamaCloudKey: Boolean,
        preferCloudOllama: Boolean,
        consecutiveLowerTierFailures: Int,
        judgmentRoute: JudgmentRoute? = null,
        thermalThrottled: Boolean = false,
        excludedTubeIds: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
        minCascadeTier: Int = 1,
        onDeviceNanoAvailable: Boolean = false,
        onDeviceLiteRtLmReady: Boolean = false,
        deviceOffline: Boolean = false
    ): TubeSelectionResult? {
        val activeTubes = tubes.filter { it.enabled && it.id !in excludedTubeIds }
        if (activeTubes.isEmpty()) return null

        val nonCoolingTubes = activeTubes.filter { it.cooldownUntilMs <= nowMs }.ifEmpty { activeTubes }
        val coolingCount = activeTubes.count { it.cooldownUntilMs > nowMs }

        // Cold-start !crtLocked must NEVER unlock $$$$ Tier-4 Goalkeepers automatically.
        val escalatedBy256d = judgmentRoute is JudgmentRoute.EscalateCarbonRing0
        val goalkeeperUnlocked = (viscosity >= GOALKEEPER_VISCOSITY_UNLOCK ||
            consecutiveLowerTierFailures >= GOALKEEPER_FAILURE_UNLOCK ||
            escalatedBy256d) && minCascadeTier <= 1

        // Filter candidates reachable in the current runtime environment
        val reachable = nonCoolingTubes.filter { tube ->
            when (tube.providerKind) {
                "LOCAL_OLLAMA" -> localOllamaOnline && !thermalThrottled && (!preferCloudOllama || minCascadeTier >= 4 || deviceOffline)
                "OLLAMA_CLOUD" -> !deviceOffline && hasOllamaCloudKey
                "GEMINI_CARBON" -> !deviceOffline
                "ON_DEVICE_NANO" -> onDeviceNanoAvailable
                "ON_DEVICE_LITERT_LM" -> onDeviceLiteRtLmReady && !thermalThrottled
                else -> false
            }
        }.ifEmpty {
            if (deviceOffline) {
                nonCoolingTubes.filter {
                    it.providerKind == "ON_DEVICE_NANO" ||
                        it.providerKind == "ON_DEVICE_LITERT_LM" ||
                        it.providerKind == "LOCAL_OLLAMA"
                }.ifEmpty { nonCoolingTubes }
            } else {
                nonCoolingTubes.filter { it.providerKind == "GEMINI_CARBON" }.ifEmpty { nonCoolingTubes }
            }
        }

        val tierFiltered = reachable.filter { it.cascadeTier >= minCascadeTier }.ifEmpty { reachable }

        val pool = if (goalkeeperUnlocked) {
            tierFiltered
        } else {
            tierFiltered.filter { it.costTier < 4 }.ifEmpty { tierFiltered }
        }

        val today = currentEpochDay(nowMs)
        val highTierQuotaPressured = pool.any { tube ->
            tube.cascadeTier <= 2 &&
                tube.quotaResetEpochDay == today &&
                tube.dailyRequestLimit > 0 &&
                (tube.dailyRequestCount.toDouble() / tube.dailyRequestLimit.toDouble()) >= SOFT_QUOTA_DOWNSHIFT_RATIO
        }

        val scored = pool.map { tube ->
            val taskCond = when (taskSignature) {
                TaskSignature.DECISION -> tube.decisionConductance
                TaskSignature.TOOL_USE -> tube.toolUseConductance
                TaskSignature.MULTIMODAL -> tube.multimodalConductance
                TaskSignature.LONG_CONTEXT -> tube.longContextConductance
                TaskSignature.VOICE_EDGE -> if (tube.hasCapability("audio")) tube.conductance * 1.25f else tube.conductance
                TaskSignature.GENERAL -> tube.conductance
            }.toDouble()

            val capBonus = when (taskSignature) {
                TaskSignature.DECISION -> if (tube.hasCapability("decision")) 1.30 else 1.0
                TaskSignature.TOOL_USE -> if (tube.hasCapability("tools")) 1.30 else 0.75
                TaskSignature.MULTIMODAL -> if (tube.hasCapability("vision")) 1.32 else 0.70
                TaskSignature.LONG_CONTEXT -> if (tube.hasCapability("long_context")) 1.45 else 0.85
                TaskSignature.VOICE_EDGE -> if (tube.hasCapability("audio")) 1.28 else 0.85
                TaskSignature.GENERAL -> 1.05
            }

            val costPenalty = if (!goalkeeperUnlocked) {
                1.0 / (1.0 + (tube.costTier - 1) * 0.25)
            } else {
                if (tube.costTier == 4) 1.35 else 1.0
            }
            val usageRatio = if (tube.quotaResetEpochDay == today && tube.dailyRequestLimit > 0) {
                tube.dailyRequestCount.toDouble() / tube.dailyRequestLimit.toDouble()
            } else 0.0
            val quotaFactor = when {
                usageRatio >= 1.0 -> 0.15
                usageRatio >= SOFT_QUOTA_DOWNSHIFT_RATIO -> 0.35
                highTierQuotaPressured && tube.cascadeTier >= 3 -> 1.38
                else -> 1.0
            }
            val latencyFactor = 1.0 / (1.0 + (tube.avgLatencyMs.coerceAtLeast(100L) / 3500.0))
            val failureThrottle = 1.0 / (1.0 + tube.consecutiveFailures * 0.85)
            val liveBonus = if (tube.roleDescription.contains("[Live /api/tags]")) 1.15 else 1.0
            val aicorePriorityBonus = if (tube.providerKind == "ON_DEVICE_NANO" && onDeviceNanoAvailable) 1.25 else 1.0
            val totalScore = (0.45 * tube.conductance + 0.55 * taskCond) *
                capBonus * costPenalty * quotaFactor * latencyFactor * failureThrottle * liveBonus * aicorePriorityBonus
            tube to totalScore
        }.maxByOrNull { it.second } ?: return null

        val chosen = scored.first
        val ecoShift = chosen.cascadeTier >= 3 && (minCascadeTier >= 3 || highTierQuotaPressured || coolingCount > 0)
        val reason = buildString {
            append("${chosen.specialistRole} [${chosen.costLabel}]")
            append(" · T${chosen.cascadeTier}")
            append(" · sig=${taskSignature.label}")
            append(" · cond=${"%.2f".format(chosen.conductance)}")
            if (ecoShift) append(" · Eco-Shift")
            if (goalkeeperUnlocked && chosen.costTier == 4) {
                append(" · Ring-0 Goalkeeper unlocked")
            }
            if (!crtLocked) {
                append(" · CRT warming")
            }
        }
        return TubeSelectionResult(
            tube = chosen,
            taskSignature = taskSignature,
            score = scored.second,
            goalkeeperUnlocked = goalkeeperUnlocked,
            rationale = reason,
            isEcoShift = ecoShift
        )
    }

    private fun ModelTubeEntity.hasCapability(cap: String): Boolean =
        capabilitiesCsv.split(",").any { it.trim().equals(cap, ignoreCase = true) }
}

/**
 * Closed-loop Physarum conductance updater driven strictly by ground-truth
 * `MotorProofVerifier` BLAKE3 Delta Assert verdicts and real latency measurements.
 */
class PhysarumTubeUpdater(
    private val dao: HeliosDao
) {
    suspend fun recordOutcome(
        tubeId: String,
        taskSignature: TaskSignature,
        deltaAssertPassed: Boolean,
        latencyMs: Long
    ): ModelTubeEntity? {
        val current = dao.getModelTubeById(tubeId) ?: return null
        val eta = 0.16f
        val decay = 0.08f
        val newAvgLatency = ((current.avgLatencyMs * 0.75) + (latencyMs.coerceAtLeast(50L) * 0.25)).toLong()

        val delta = if (deltaAssertPassed) eta else -eta * 1.45f
        val nextGlobal = (current.conductance * (1f - decay) + (if (deltaAssertPassed) 1.35f else 0.45f) * decay + delta)
            .coerceIn(0.20f, 3.0f)

        fun adjustSig(v: Float, matches: Boolean): Float {
            if (!matches) return v
            return (v + delta).coerceIn(0.20f, 3.2f)
        }

        val updated = current.copy(
            conductance = nextGlobal,
            decisionConductance = adjustSig(current.decisionConductance, taskSignature == TaskSignature.DECISION),
            toolUseConductance = adjustSig(current.toolUseConductance, taskSignature == TaskSignature.TOOL_USE),
            multimodalConductance = adjustSig(current.multimodalConductance, taskSignature == TaskSignature.MULTIMODAL),
            longContextConductance = adjustSig(current.longContextConductance, taskSignature == TaskSignature.LONG_CONTEXT),
            avgLatencyMs = newAvgLatency,
            passCount = if (deltaAssertPassed) current.passCount + 1 else current.passCount,
            failureCount = if (!deltaAssertPassed) current.failureCount + 1 else current.failureCount,
            consecutiveFailures = if (deltaAssertPassed) 0 else current.consecutiveFailures + 1,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertModelTube(updated)
        return updated
    }

    suspend fun resetTubeConductance(tubeId: String) {
        val baseline = PhysarumRegistry.defaultRoster().firstOrNull { it.id == tubeId }
        val existing = dao.getModelTubeById(tubeId) ?: return
        dao.upsertModelTube(
            existing.copy(
                conductance = baseline?.conductance ?: 1.20f,
                decisionConductance = baseline?.decisionConductance ?: 1.15f,
                toolUseConductance = baseline?.toolUseConductance ?: 1.15f,
                multimodalConductance = baseline?.multimodalConductance ?: 1.15f,
                longContextConductance = baseline?.longContextConductance ?: 1.15f,
                consecutiveFailures = 0,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun setTubeEnabled(tubeId: String, enabled: Boolean) {
        val existing = dao.getModelTubeById(tubeId) ?: return
        dao.upsertModelTube(existing.copy(enabled = enabled, updatedAtMs = max(System.currentTimeMillis(), existing.updatedAtMs)))
    }
}
