package com.example.helios.sensory

import com.example.helios.computer.AgentFileSystem
import com.example.helios.data.AnchorBankEntity
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliocentricStore
import com.example.helios.substrate.GaussianSplat8D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class AtomicFactSourceKind(val label: String) {
    RING1_BLOB("Ring 1 Memory"),
    ANCHOR_BANK("256-D Anchor"),
    SKILL_REF("SKILL.md"),
    WORKSPACE_FILE("Workspace File")
}

data class AtomicFactMatch(
    val sourceKind: AtomicFactSourceKind,
    val sourceId: String,
    val title: String,
    val snippet: String,
    val score: Double,
    val matchedTokenCount: Int
)

data class AtomicFactRetrievalResult(
    val query: String,
    val matches: List<AtomicFactMatch>,
    val totalScanned: Int,
    val queryMs: Long,
    val zeroMatchRefusal: Boolean = matches.isEmpty()
)

/**
 * Layer 2/4 Deterministic Offline Fact Retriever (`maxMutations = 0`).
 *
 * Tier 4 on-device models (Gemini Nano / Gemma 3 1B LiteRT-LM) NEVER answer from
 * frozen parametric weights. They MUST query this store first, retrieve verified
 * Ring-1 Tri-Merkle blobs, AnchorBank centroids, SKILL.md references, and sandbox
 * `/workspace` files, and refuse if 0 verified facts match.
 */
class AtomicFactRetriever(
    private val store: HeliocentricStore,
    private val dao: HeliosDao,
    private val fileSystem: AgentFileSystem
) {
    companion object {
        private const val MAX_SNIPPET_CHARS = 340
        private const val MIN_RELEVANCE_SCORE = 0.28
        private val STOPWORDS = setOf(
            "the", "and", "for", "with", "that", "this", "what", "when", "where", "which",
            "while", "from", "into", "about", "your", "have", "has", "had", "was", "were",
            "are", "is", "can", "could", "should", "would", "will", "not", "but", "how",
            "why", "who", "you", "our", "out", "use", "using", "tell", "give", "show",
            "find", "check", "please", "offline", "local", "helios", "does", "did", "done",
            "its", "it", "they", "them", "there", "here", "than", "then", "also", "just"
        )

        fun tokenizeQuery(text: String): List<String> = text.lowercase()
            .split(Regex("[^a-z0-9_.-]+"))
            .map { it.trim('.', '-', '_') }
            .filter { it.length >= 3 && it !in STOPWORDS }
            .distinct()

        fun buildGroundedPrompt(
            userPrompt: String,
            retrieval: AtomicFactRetrievalResult,
            includeRefinementOption: Boolean = true
        ): String = buildString {
            appendLine("STRICT OFFLINE GROUNDED RETRIEVAL MODE (maxMutations = 0).")
            appendLine("You MUST answer ONLY by summarizing the verified Atomic Facts provided below.")
            appendLine("NEVER invent instructions, chemical steps, torque values, or procedures from parametric memory.")
            appendLine("Cite every statement with its exact source tag (e.g. [cid:...] or [/workspace/...]).")
            if (includeRefinementOption) {
                appendLine("If an exact sub-fact seems referenced but missing, you may emit `[FACT_LOOKUP: <2-4 keywords>]` once.")
            }
            appendLine()
            appendLine("## User Question")
            appendLine(userPrompt.trim())
            appendLine()
            appendLine("## Verified Local Atomic Facts (${retrieval.matches.size} hits)")
            retrieval.matches.forEachIndexed { idx, match ->
                appendLine("${idx + 1}. [${match.sourceId}] (${match.sourceKind.label} · ${match.title})")
                appendLine("   ${match.snippet.replace("\n", " ").trim()}")
            }
            appendLine()
            appendLine("Provide a concise, low-viscosity summary strictly grounded in the facts above with `[sourceId]` citations.")
        }

        fun extractRefinementLookupQuery(modelOutput: String): String? {
            val match = Regex("\\[FACT_LOOKUP:\\s*([^\\]]+)\\]", RegexOption.IGNORE_CASE)
                .find(modelOutput) ?: return null
            return match.groupValues.getOrNull(1)?.trim()?.takeIf { it.length >= 3 }
        }

        fun buildZeroMatchRefusalText(query: String, totalScanned: Int): String = buildString {
            appendLine("No Verified Atomic Fact Found Offline")
            appendLine()
            appendLine("Tier 4 Safety Refusal: Scanned $totalScanned local Ring-1 blobs, 256-D anchors, SKILL.md packs, and `/workspace` documents for \"${query.trim().take(120)}\" with 0 verified matches.")
            append("Because Tier 4 small on-device models (Gemini Nano / Gemma 3 1B) do not answer factual queries from frozen weights to prevent hallucinations, this request was stopped before ungrounded generation. Reconnect to Cloud/LAN to run an online sweep or save the reference note into `/workspace/notes/`.")
        }
    }

    suspend fun retrieveFacts(
        query: String,
        topK: Int = 6
    ): AtomicFactRetrievalResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val queryTokens = tokenizeQuery(query)
        val queryMu = GaussianSplat8D.projectTextToMu8D(query)
        val candidates = mutableListOf<AtomicFactMatch>()
        var totalScanned = 0

        // 1. Ring-1 Cleared Tri-Merkle Blobs (NEVER Ring-0 Quarantined blobs)
        val manifests = dao.getAllRing1Manifests().take(48)
        for (manifest in manifests) {
            totalScanned++
            if (manifest.envelopeJson.contains("\"originIslandId\":\"bootstrap-genesis\"") &&
                queryTokens.none { it in setOf("genesis", "hardware", "cores", "ram", "telemetry") }
            ) {
                continue
            }
            val text = runCatching { store.readBlobBytes(manifest.cid).toString(Charsets.UTF_8) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() } ?: continue
            val splatRel = runCatching {
                dao.getSplatByCid(manifest.cid)?.let { row ->
                    GaussianSplat8D.fromBytes(row.splatBytes).fieldInfluence(queryMu).toDouble()
                }
            }.getOrNull() ?: 0.0

            val scorePair = scoreTextAgainstQuery(text, queryTokens, gaussianInfluence = splatRel)
            if (scorePair.first >= MIN_RELEVANCE_SCORE && (scorePair.second > 0 || splatRel >= 0.86)) {
                candidates += AtomicFactMatch(
                    sourceKind = AtomicFactSourceKind.RING1_BLOB,
                    sourceId = "cid:${manifest.cid.take(12)}",
                    title = "Ring-1 Verified Blob",
                    snippet = buildBestSnippet(text, queryTokens),
                    score = scorePair.first + 0.08,
                    matchedTokenCount = scorePair.second
                )
            }
        }

        // 2. AnchorBank(256d) pinned centroids & procedural notes
        val anchors: List<AnchorBankEntity> = dao.getAllAnchors()
        for (anchor in anchors) {
            totalScanned++
            val combined = "${anchor.label}: ${anchor.rawText}"
            val scorePair = scoreTextAgainstQuery(combined, queryTokens, gaussianInfluence = 0.0)
            if (scorePair.first >= MIN_RELEVANCE_SCORE && scorePair.second > 0) {
                candidates += AtomicFactMatch(
                    sourceKind = AtomicFactSourceKind.ANCHOR_BANK,
                    sourceId = "anchor:${anchor.id.take(16)}",
                    title = anchor.label,
                    snippet = buildBestSnippet(combined, queryTokens),
                    score = scorePair.first,
                    matchedTokenCount = scorePair.second
                )
            }
        }

        // 3. Installed SKILL.md & Gem reference bodies
        val skills = dao.getAllSkills().filter { it.enabled }
        for (skill in skills) {
            totalScanned++
            val combined = "${skill.name} — ${skill.description}\n${skill.markdownBody}"
            val scorePair = scoreTextAgainstQuery(combined, queryTokens, gaussianInfluence = 0.0)
            if (scorePair.first >= MIN_RELEVANCE_SCORE && scorePair.second > 0) {
                candidates += AtomicFactMatch(
                    sourceKind = AtomicFactSourceKind.SKILL_REF,
                    sourceId = "skill:${skill.id}",
                    title = skill.name,
                    snippet = buildBestSnippet(combined, queryTokens),
                    score = scorePair.first + 0.04,
                    matchedTokenCount = scorePair.second
                )
            }
        }

        // 4. Morning R1 Shop Baseline (if pinned)
        dao.getLatestAuditBaseline()?.let { baseline ->
            totalScanned++
            val combined = "${baseline.label}\n${baseline.csvContent}"
            val scorePair = scoreTextAgainstQuery(combined, queryTokens, gaussianInfluence = 0.0)
            if (scorePair.first >= MIN_RELEVANCE_SCORE && scorePair.second > 0) {
                candidates += AtomicFactMatch(
                    sourceKind = AtomicFactSourceKind.WORKSPACE_FILE,
                    sourceId = baseline.csvVirtualPath,
                    title = baseline.label,
                    snippet = buildBestSnippet(combined, queryTokens),
                    score = scorePair.first + 0.06,
                    matchedTokenCount = scorePair.second
                )
            }
        }

        // 5. Sandboxed /workspace files (notes, artifacts, inbox, skills, README.md)
        val allowedRoots = listOf("/workspace/notes", "/workspace/artifacts", "/workspace/inbox", "/workspace/README.md")
        for (virtualRoot in allowedRoots) {
            val resolved = runCatching { fileSystem.resolvePath(virtualRoot) }.getOrNull() ?: continue
            if (!resolved.exists()) continue
            val files: List<File> = if (resolved.isFile) {
                listOf(resolved)
            } else {
                resolved.walkTopDown()
                    .filter { f ->
                        f.isFile &&
                            f.length() in 1L..256_000L &&
                            f.extension.lowercase() in setOf("md", "txt", "csv", "json", "log", "")
                    }
                    .take(40)
                    .toList()
            }
            for (file in files) {
                totalScanned++
                val vPath = fileSystem.toVirtualPath(file)
                val body = runCatching { file.readText().take(8_000) }.getOrNull() ?: continue
                val scorePair = scoreTextAgainstQuery("$vPath\n$body", queryTokens, gaussianInfluence = 0.0)
                if (scorePair.first >= MIN_RELEVANCE_SCORE && scorePair.second > 0) {
                    candidates += AtomicFactMatch(
                        sourceKind = AtomicFactSourceKind.WORKSPACE_FILE,
                        sourceId = vPath,
                        title = file.name,
                        snippet = buildBestSnippet(body, queryTokens),
                        score = scorePair.first + 0.07,
                        matchedTokenCount = scorePair.second
                    )
                }
            }
        }

        val ranked = candidates
            .distinctBy { it.sourceId to it.snippet.take(64) }
            .sortedWith(compareByDescending<AtomicFactMatch> { it.matchedTokenCount }.thenByDescending { it.score })
            .take(topK.coerceIn(1, 10))

        AtomicFactRetrievalResult(
            query = query,
            matches = ranked,
            totalScanned = totalScanned,
            queryMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
            zeroMatchRefusal = ranked.isEmpty()
        )
    }

    private fun scoreTextAgainstQuery(
        text: String,
        queryTokens: List<String>,
        gaussianInfluence: Double
    ): Pair<Double, Int> {
        if (queryTokens.isEmpty()) {
            return if (gaussianInfluence >= 0.72) gaussianInfluence to 0 else 0.0 to 0
        }
        val lower = text.lowercase()
        var matched = 0
        for (tok in queryTokens) {
            if (lower.contains(tok)) matched++
        }
        if (matched == 0 && gaussianInfluence < 0.86) {
            return 0.0 to 0
        }
        val tokenRatio = matched.toDouble() / queryTokens.size.toDouble()
        val combined = (tokenRatio * 0.78) + (gaussianInfluence.coerceIn(0.0, 1.0) * 0.22)
        return combined to matched
    }

    private fun buildBestSnippet(text: String, queryTokens: List<String>): String {
        val clean = text.trim()
        if (clean.length <= MAX_SNIPPET_CHARS) return clean
        val lower = clean.lowercase()
        val firstHitIdx = queryTokens
            .mapNotNull { tok -> lower.indexOf(tok).takeIf { it >= 0 } }
            .minOrNull() ?: 0
        val start = (firstHitIdx - 90).coerceAtLeast(0)
        val end = (start + MAX_SNIPPET_CHARS).coerceAtMost(clean.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < clean.length) "…" else ""
        return prefix + clean.substring(start, end).trim() + suffix
    }
}
