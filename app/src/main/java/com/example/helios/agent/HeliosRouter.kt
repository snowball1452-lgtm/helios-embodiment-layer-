package com.example.helios.agent

import com.example.helios.ai.ChatTurn
import com.example.helios.ai.GeminiCarbonClient
import com.example.helios.ai.LlmStreamEvent
import com.example.helios.ai.OllamaClient
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliosSettings
import com.example.helios.data.HeliocentricStore
import com.example.helios.data.ModelTubeEntity
import com.example.helios.data.OllamaEndpointMode
import com.example.helios.data.RoutingOverride
import com.example.helios.data.SkillEntity
import com.example.helios.data.TaskSignature
import com.example.helios.google.GoogleAuthState
import com.example.helios.security.AuthWallet
import com.example.helios.security.CapabilityLease
import com.example.helios.security.VaultAliases
import com.example.helios.sensory.HardwareProprioception
import com.example.helios.sensory.PrimitiveActionGraph
import com.example.helios.substrate.FieldMatch
import com.example.helios.substrate.ModelTier
import com.example.helios.substrate.PhenoTrait
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

enum class EndpointKind(val label: String) {
    LOCAL_OLLAMA("Local Ollama"),
    OLLAMA_CLOUD("Ollama Cloud"),
    GEMINI_CARBON("Gemini Carbon"),
    ON_DEVICE_NANO("Gemini Nano AICore"),
    ON_DEVICE_LITERT_LM("LiteRT-LM On-Device"),
    REFLEX_ARC("Zero-LLM Reflex")
}

data class RoutingDecision(
    val tier: ModelTier,
    val endpointKind: EndpointKind,
    val modelName: String,
    val viscosity: Double,
    val conductance: Double,
    val reason: String,
    val escalatedFrom: String? = null,
    val selectedTubeId: String? = null,
    val specialistRole: String = "",
    val costLabel: String = "$",
    val costTier: Int = 1,
    val taskSignature: TaskSignature = TaskSignature.GENERAL,
    val isEcoShift: Boolean = false,
    val cascadeTier: Int = 2
)

data class ParsedToolCall(
    val toolName: String,
    val args: JSONObject
)

/**
 * Layer 4 Dynamic Physarum Cognitive Router.
 * Uses [PhysarumRegistry] specialist tubes (with live Room slime-mold conductance),
 * native parallel JSON tool calling, and Ring-0 Boss-Fight Goalkeeper gating.
 */
class HeliosRouter(
    private val ollamaClient: OllamaClient,
    private val geminiClient: GeminiCarbonClient,
    private val store: HeliocentricStore,
    private val authWallet: AuthWallet,
    private val dao: HeliosDao? = null
) {
    fun estimateTaskViscosity(prompt: String): Double {
        val lower = prompt.lowercase()
        var score = 0.25
        if (prompt.length > 200) score += 0.18
        val deepKeywords = listOf(
            "analyze", "architect", "audit", "security", "plan", "compare",
            "summarize", "schedule", "email", "drive", "calendar", "debug", "refactor", "verify",
            "csv", "sheet", "doc", "artifact", "drawer", "tool", "lost", "missing",
            "artcraft", "storytold", "video", "image", "craft"
        )
        val matches = deepKeywords.count { it in lower }
        score += (matches * 0.13)
        return score.coerceIn(0.05, 0.98)
    }

    suspend fun decideRoute(
        prompt: String,
        settings: HeliosSettings,
        crtLocked: Boolean,
        activeIslands: Int,
        localOllamaOnline: Boolean,
        telemetry: HardwareProprioception? = null,
        judgmentRoute: com.example.helios.sensory.JudgmentRoute? = null,
        consecutiveLowerTierFailures: Int = 0,
        hasImagesOrMedia: Boolean = false,
        isVoiceSource: Boolean = false,
        excludedTubeIds: Set<String> = emptySet(),
        preferredTierHint: String? = null,
        minCascadeTier: Int = 1,
        onDeviceNanoAvailable: Boolean = false,
        onDeviceLiteRtLmReady: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): RoutingDecision {
        val viscosity = estimateTaskViscosity(prompt)
        val hasCloudKey = authWallet.hasSecret(VaultAliases.OLLAMA_CLOUD)
        val preferCloudOllama = settings.ollamaEndpointMode == OllamaEndpointMode.CLOUD
        val deviceOffline = telemetry?.networkKind == "OFFLINE"
        val taskSignature = PhysarumRegistry.inferTaskSignature(
            prompt = prompt,
            hasImagesOrMedia = hasImagesOrMedia,
            isVoiceSource = isVoiceSource
        )

        val allSeededTubes: List<ModelTubeEntity> = if (dao != null) {
            PhysarumRegistry.ensureSeeded(dao)
            dao.getAllModelTubes().ifEmpty { PhysarumRegistry.defaultRoster() }
        } else {
            PhysarumRegistry.defaultRoster()
        }

        when (settings.routingOverride) {
            RoutingOverride.PIN_SPECIALIST -> {
                val pinnedModel = settings.pinnedModelId.trim().ifBlank {
                    if (preferCloudOllama) settings.ollamaCloudModel else settings.ollamaModel
                }
                val matchedTube = allSeededTubes.firstOrNull {
                    it.id == settings.pinnedTubeId || it.modelId.equals(pinnedModel, ignoreCase = true)
                }
                val resolvedKind = when (settings.pinnedProviderKind.ifBlank { matchedTube?.providerKind.orEmpty() }) {
                    "OLLAMA_CLOUD" -> EndpointKind.OLLAMA_CLOUD
                    "LOCAL_OLLAMA" -> EndpointKind.LOCAL_OLLAMA
                    "GEMINI_CARBON" -> EndpointKind.GEMINI_CARBON
                    "ON_DEVICE_NANO" -> EndpointKind.ON_DEVICE_NANO
                    "ON_DEVICE_LITERT_LM" -> EndpointKind.ON_DEVICE_LITERT_LM
                    else -> if (preferCloudOllama) EndpointKind.OLLAMA_CLOUD else EndpointKind.LOCAL_OLLAMA
                }
                val costTier = matchedTube?.costTier ?: if (resolvedKind == EndpointKind.GEMINI_CARBON && pinnedModel == GeminiCarbonClient.MODEL_CARBON) 4 else 1
                val costLabel = matchedTube?.costLabel ?: if (costTier >= 4) "$$$$" else if (costTier == 2) "$$" else "$"
                return RoutingDecision(
                    tier = if (costTier >= 4 || resolvedKind == EndpointKind.GEMINI_CARBON) ModelTier.CarbonDeep else ModelTier.HydrogenFast,
                    endpointKind = resolvedKind,
                    modelName = pinnedModel,
                    viscosity = viscosity,
                    conductance = matchedTube?.conductance?.toDouble() ?: 1.0,
                    reason = "Pinned Specialist: ${resolvedKind.label} ($pinnedModel)",
                    selectedTubeId = matchedTube?.id ?: "${resolvedKind.name.lowercase()}:$pinnedModel",
                    specialistRole = matchedTube?.specialistRole ?: "Pinned · $pinnedModel",
                    costLabel = costLabel,
                    costTier = costTier,
                    taskSignature = taskSignature,
                    isEcoShift = (matchedTube?.cascadeTier ?: 2) >= 3,
                    cascadeTier = matchedTube?.cascadeTier ?: if (costTier >= 4) 1 else 2
                )
            }
            RoutingOverride.FORCE_HYDROGEN_OLLAMA -> {
                val targetModel = if (preferCloudOllama) settings.ollamaCloudModel else settings.ollamaModel
                val targetProvider = if (preferCloudOllama) "OLLAMA_CLOUD" else "LOCAL_OLLAMA"
                val matchedTube = allSeededTubes.firstOrNull {
                    it.providerKind == targetProvider && it.modelId.equals(targetModel, ignoreCase = true)
                }
                return RoutingDecision(
                    tier = ModelTier.HydrogenFast,
                    endpointKind = if (preferCloudOllama) EndpointKind.OLLAMA_CLOUD else EndpointKind.LOCAL_OLLAMA,
                    modelName = targetModel,
                    viscosity = viscosity,
                    conductance = matchedTube?.conductance?.toDouble() ?: 1.0,
                    reason = "Manual override: ${if (preferCloudOllama) "Ollama Cloud" else "Local Ollama"} ($targetModel)",
                    selectedTubeId = matchedTube?.id ?: "${if (preferCloudOllama) "cloud" else "local"}:$targetModel",
                    specialistRole = matchedTube?.specialistRole ?: if (preferCloudOllama) "Manual Cloud Tube" else "Manual Edge Tube",
                    costLabel = matchedTube?.costLabel ?: "$",
                    costTier = matchedTube?.costTier ?: 1,
                    taskSignature = taskSignature
                )
            }
            RoutingOverride.FORCE_CARBON_GEMINI -> return RoutingDecision(
                tier = ModelTier.CarbonDeep,
                endpointKind = EndpointKind.GEMINI_CARBON,
                modelName = settings.geminiModel,
                viscosity = viscosity,
                conductance = 1.0,
                reason = "Manual override: Carbon (${settings.geminiModel})",
                selectedTubeId = "gemini:${settings.geminiModel}",
                specialistRole = "Manual Carbon Tube",
                costLabel = if (settings.geminiModel == GeminiCarbonClient.MODEL_CARBON) "$$$$" else "$",
                costTier = if (settings.geminiModel == GeminiCarbonClient.MODEL_CARBON) 4 else 1,
                taskSignature = taskSignature
            )
            RoutingOverride.AUTO_PHYSARUM -> Unit
        }

        // Dynamic Physarum Specialist Registry selection
        val tubes = allSeededTubes

        val thermalThrottled = telemetry?.isThermalThrottled == true
        val effectiveMinTier = if (deviceOffline && minCascadeTier < 4) 4 else minCascadeTier
        val matchedPreferred = preferredTierHint?.trim()?.takeIf { it.isNotBlank() }?.let { hint ->
            tubes.firstOrNull { tube ->
                tube.enabled &&
                    tube.id !in excludedTubeIds &&
                    tube.cooldownUntilMs <= nowMs &&
                    tube.cascadeTier >= effectiveMinTier &&
                    (tube.modelId.equals(hint, ignoreCase = true) || tube.id.equals(hint, ignoreCase = true) || tube.modelId.contains(hint, ignoreCase = true)) &&
                    when (tube.providerKind) {
                        "LOCAL_OLLAMA" -> localOllamaOnline
                        "OLLAMA_CLOUD" -> !deviceOffline && hasCloudKey
                        "GEMINI_CARBON" -> !deviceOffline
                        "ON_DEVICE_NANO" -> onDeviceNanoAvailable
                        "ON_DEVICE_LITERT_LM" -> onDeviceLiteRtLmReady
                        else -> true
                    }
            }
        }
        val selected = if (matchedPreferred != null && (matchedPreferred.costTier < 4 || viscosity >= PhysarumRegistry.GOALKEEPER_VISCOSITY_UNLOCK || consecutiveLowerTierFailures >= PhysarumRegistry.GOALKEEPER_FAILURE_UNLOCK)) {
            TubeSelectionResult(
                tube = matchedPreferred,
                taskSignature = taskSignature,
                score = matchedPreferred.conductance.toDouble(),
                goalkeeperUnlocked = matchedPreferred.costTier >= 4,
                rationale = "Skill preferred tier -> ${matchedPreferred.modelId} (${matchedPreferred.specialistRole})",
                isEcoShift = matchedPreferred.cascadeTier >= 3 && effectiveMinTier >= 3
            )
        } else {
            PhysarumRegistry.selectSpecialistTube(
                tubes = tubes,
                taskSignature = taskSignature,
                viscosity = viscosity,
                crtLocked = crtLocked,
                localOllamaOnline = localOllamaOnline,
                hasOllamaCloudKey = hasCloudKey,
                preferCloudOllama = preferCloudOllama,
                consecutiveLowerTierFailures = consecutiveLowerTierFailures,
                judgmentRoute = judgmentRoute,
                thermalThrottled = thermalThrottled,
                excludedTubeIds = excludedTubeIds,
                nowMs = nowMs,
                minCascadeTier = effectiveMinTier,
                onDeviceNanoAvailable = onDeviceNanoAvailable,
                onDeviceLiteRtLmReady = onDeviceLiteRtLmReady,
                deviceOffline = deviceOffline
            )
        }

        if (selected != null) {
            val tube = selected.tube
            val endpoint = when (tube.providerKind) {
                "LOCAL_OLLAMA" -> EndpointKind.LOCAL_OLLAMA
                "OLLAMA_CLOUD" -> EndpointKind.OLLAMA_CLOUD
                "ON_DEVICE_NANO" -> EndpointKind.ON_DEVICE_NANO
                "ON_DEVICE_LITERT_LM" -> EndpointKind.ON_DEVICE_LITERT_LM
                else -> EndpointKind.GEMINI_CARBON
            }
            val tier = if (tube.costTier >= 4 || endpoint == EndpointKind.GEMINI_CARBON) {
                ModelTier.CarbonDeep
            } else {
                ModelTier.HydrogenFast
            }
            val modelName = tube.modelId.ifBlank { settings.geminiModel }
            val escalatedFrom = if (consecutiveLowerTierFailures >= PhysarumRegistry.GOALKEEPER_FAILURE_UNLOCK) {
                "Lower tier (${consecutiveLowerTierFailures}x Delta Assert fail)"
            } else if (!localOllamaOnline && endpoint != EndpointKind.LOCAL_OLLAMA) {
                settings.ollamaModel
            } else null

            return RoutingDecision(
                tier = tier,
                endpointKind = endpoint,
                modelName = modelName,
                viscosity = viscosity,
                conductance = tube.conductance.toDouble(),
                reason = selected.rationale,
                escalatedFrom = escalatedFrom,
                selectedTubeId = tube.id,
                specialistRole = tube.specialistRole,
                costLabel = tube.costLabel,
                costTier = tube.costTier,
                taskSignature = taskSignature,
                isEcoShift = selected.isEcoShift,
                cascadeTier = tube.cascadeTier
            )
        }

        return RoutingDecision(
            tier = ModelTier.CarbonDeep,
            endpointKind = EndpointKind.GEMINI_CARBON,
            modelName = settings.geminiModel,
            viscosity = viscosity,
            conductance = 1.0,
            reason = "Default Gemini Carbon fallback",
            costLabel = "$$$$",
            costTier = 4,
            taskSignature = taskSignature
        )
    }

    fun buildSystemPrompt(
        settings: HeliosSettings,
        authState: GoogleAuthState,
        primitiveGraph: PrimitiveActionGraph,
        lease: CapabilityLease,
        telemetry: HardwareProprioception,
        fieldHits: List<FieldMatch>,
        phenotypes: List<PhenoTrait>,
        activeSkill: SkillEntity? = null
    ): String = buildString {
        appendLine("You are Helios Agent operating on a 4-Layer Embodied Substrate (Substrate -> Sensory -> Closed-Loop Motor -> Cognitive Router).")
        appendLine("Note: API keys are brokered out-of-band by Tink AuthWallet (`vault://...`). Never ask for or print raw API keys.")
        appendLine()
        appendLine("## Layer 2 Sensory Snapshot (~150 tokens)")
        appendLine("- PrimitiveGraph[${primitiveGraph.graphHashHex}]: ${primitiveGraph.compactGraphText}")
        appendLine("- Device: bat=${telemetry.batteryPct}% charging=${telemetry.isCharging} thermal=${telemetry.thermalLabel} net=${telemetry.networkKind}")
        appendLine("- Mode: ${settings.computerMode.name} | Lease: ${lease.toSummaryLabel()} | Dirs=${lease.allowedDirectories}")
        appendLine("- Google Workspace OAuth: ${if (authState.isWorkspaceConnected) "CONNECTED (${authState.signedInEmail.ifBlank { "authorized" }})" else "NOT CONNECTED"}")
        if (activeSkill != null) {
            appendLine()
            appendLine("## Active SKILL.md Protocol (${activeSkill.name})")
            appendLine("Scoped Tools: ${activeSkill.allowedToolsCsv.ifBlank { "all leased tools" }}")
            if (activeSkill.referenceFilesCsv.isNotBlank()) {
                appendLine("Attached References: ${activeSkill.referenceFilesCsv}")
            }
            appendLine(activeSkill.markdownBody)
        }
        appendLine()
        appendLine("## Tool Invocation & Batched Read Fan-Out Protocol")
        appendLine("Invoke tools natively using structured function calls. Up to ${lease.maxParallelReads} parallel read calls in ONE LLM turn count as a single turn (split budget: ${lease.maxReadCalls} reads vs ${lease.maxMutations} mutations).")
        appendLine("Prefer batched sweep tools when inspecting multiple items: `computer.read_batch(paths=[...])`, `google.gmail.search_and_fetch(query, max_results=25)`, `web.search(query)`, `web.fetch(url)`.")
        appendLine("Other zero-pause read-only tools: computer.read_file, computer.list_dir, computer.search_files, skill.list, skill.read, ollama.list_models, device.telemetry, twin.rehearse_trajectory, twin.get_telemetry, body.sense, helios.query_field, google.calendar.list, google.drive.search.")
        appendLine("All file writes/exec/actuation undergo deterministic BLAKE3 Proof-of-Work & Delta Assert verification; embodied actuation (`body.act` via BodySafetyGate 2D arena bounds/velocity/NaN gate, and `twin.send_mujoco` via TwinPhysicsGate 500ms Monte Carlo + optional PRE_TOOL) is governed by CapabilityLease.")
        appendLine("When producing a structured table or file deliverable, also emit ARTIFACT(type=csv|md|html|json, name=\"Title\", path=\"/workspace/artifacts/file.ext\") so the Console renders interactive Share/Sheets/Drive buttons.")
        if (fieldHits.isNotEmpty()) {
            appendLine()
            appendLine("## Ring 1 Cleared Memory Hits")
            for (h in fieldHits.take(4)) {
                appendLine("- [rel=${"%.2f".format(h.relevance)} cid=${h.cid.take(10)}] ${h.previewText.replace("\n", " ")}")
            }
        }
        if (phenotypes.isNotEmpty()) {
            appendLine()
            appendLine("## Ring 3 Phenotypes")
            for (p in phenotypes.take(4)) {
                appendLine("- ${p.traitKey}: ${"%.2f".format(p.expressionStrength)}")
            }
        }
        appendLine()
        appendLine("Report verified Proof-of-Work hashes honestly. Never fabricate outputs.")
    }

    fun streamTier(
        decision: RoutingDecision,
        settings: HeliosSettings,
        systemPrompt: String,
        turns: List<ChatTurn>,
        onPreAuthWitness: ((String) -> Unit)? = null
    ): Flow<String> = streamTierWithTools(
        decision = decision,
        settings = settings,
        systemPrompt = systemPrompt,
        turns = turns,
        googleConnected = false,
        onPreAuthWitness = onPreAuthWitness
    ).map { ev -> if (ev is LlmStreamEvent.TextChunk) ev.text else "" }

    fun streamTierWithTools(
        decision: RoutingDecision,
        settings: HeliosSettings,
        systemPrompt: String,
        turns: List<ChatTurn>,
        googleConnected: Boolean,
        onPreAuthWitness: ((String) -> Unit)? = null
    ): Flow<LlmStreamEvent> {
        val toolsJson = HeliosToolSchemas.toOllamaToolsJson(googleConnected)
        return when (decision.endpointKind) {
            EndpointKind.LOCAL_OLLAMA -> ollamaClient.streamChatWithTools(
                baseUrl = settings.ollamaUrl,
                model = decision.modelName,
                systemPrompt = systemPrompt,
                messages = turns,
                toolsJson = toolsJson,
                useCloudAuth = false,
                onPreAuthWitness = onPreAuthWitness
            )
            EndpointKind.OLLAMA_CLOUD -> ollamaClient.streamChatWithTools(
                baseUrl = settings.ollamaCloudUrl,
                model = decision.modelName,
                systemPrompt = systemPrompt,
                messages = turns,
                toolsJson = toolsJson,
                useCloudAuth = true,
                onPreAuthWitness = onPreAuthWitness
            )
            EndpointKind.GEMINI_CARBON, EndpointKind.REFLEX_ARC -> geminiClient.streamChatWithTools(
                modelName = decision.modelName,
                systemPrompt = systemPrompt,
                turns = turns,
                googleConnected = googleConnected
            )
            EndpointKind.ON_DEVICE_NANO, EndpointKind.ON_DEVICE_LITERT_LM -> kotlinx.coroutines.flow.flow {
                throw IllegalStateException("Tier 4 on-device endpoints require AtomicFactRetriever grounded execution.")
            }
        }
    }

    fun extractToolCall(text: String): ParsedToolCall? = extractToolCalls(text).firstOrNull()

    fun extractToolCalls(text: String): List<ParsedToolCall> {
        val regex = Regex("<tool_call>(.*?)</tool_call>", RegexOption.DOT_MATCHES_ALL)
        return regex.findAll(text).mapNotNull { match ->
            val jsonStr = match.groupValues.getOrNull(1)?.trim().orEmpty()
            runCatching {
                val obj = JSONObject(jsonStr)
                ParsedToolCall(
                    toolName = HeliosToolSchemas.normalizeToolName(obj.getString("tool")),
                    args = obj.optJSONObject("args") ?: JSONObject()
                )
            }.getOrNull()
        }.toList()
    }
}
