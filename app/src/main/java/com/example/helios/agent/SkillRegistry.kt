package com.example.helios.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.helios.computer.AgentFileSystem
import com.example.helios.data.AnchorKind
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliosSettings
import com.example.helios.data.SkillEntity
import com.example.helios.data.SkillKind
import com.example.helios.sensory.EmbeddingBackendKind
import com.example.helios.sensory.EmbeddingGemmaPrefixer
import com.example.helios.sensory.GemmaJudgmentDaemon
import com.example.helios.substrate.Blake3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlin.math.sqrt

data class ParsedSkillFrontmatter(
    val name: String,
    val description: String,
    val trigger: String,
    val preferredTier: String,
    val allowedTools: List<String>,
    val markdownBody: String
)

data class SkillMatchResult(
    val skill: SkillEntity,
    val similarityScore: Float,
    val matchedByTrigger: Boolean
)

/**
 * Open-Standard SKILL.md & Google Gem Registry synchronized between Room (`skills`)
 * and `/workspace/skills/<skill-name>/SKILL.md`.
 *
 * Supports:
 * - Standard `---` YAML frontmatter + Markdown body + sibling reference files (.pdf, .csv, .json, .md)
 * - Starter SKILL.md bundle unpacking (Shop Tool Audit, Calendar & Daily Briefing, Artifact & Table Publisher)
 * - `.md` and `.zip` SAF imports (blocking executable extensions per Play System Integrity policy)
 * - Gem-to-Skill compiler ("Paste / Import Gem") + 256-D AnchorBank semantic centroid registration
 * - Optional `DEEP_LINK` Gem launcher (`gemini.google.com/gem/<id>`) via Intent.ACTION_VIEW
 */
object SkillRegistry {
    private val ALLOWED_REF_EXT = setOf("pdf", "csv", "json", "md", "txt")
    private val BLOCKED_EXECUTABLE_EXT = setOf("dex", "jar", "so", "apk", "exe", "sh")

    fun slugify(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "skill-${Blake3.toHex(Blake3.hash(raw.toByteArray())).take(6)}" }

    fun parseSkillMarkdown(rawContent: String, fallbackName: String = "Untitled Skill"): ParsedSkillFrontmatter {
        val normalized = rawContent.replace("\r\n", "\n")
        if (!normalized.trimStart().startsWith("---")) {
            return ParsedSkillFrontmatter(
                name = fallbackName,
                description = normalized.lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: fallbackName,
                trigger = fallbackName.lowercase(),
                preferredTier = "clef",
                allowedTools = emptyList(),
                markdownBody = normalized.trim()
            )
        }

        val startIdx = normalized.indexOf("---")
        val endIdx = normalized.indexOf("\n---", startIdx + 3)
        if (endIdx < 0) {
            return ParsedSkillFrontmatter(
                name = fallbackName,
                description = fallbackName,
                trigger = fallbackName.lowercase(),
                preferredTier = "clef",
                allowedTools = emptyList(),
                markdownBody = normalized.trim()
            )
        }

        val yamlBlock = normalized.substring(startIdx + 3, endIdx).trim()
        val body = normalized.substring(endIdx + 4).trim()

        var name = fallbackName
        var description = ""
        var trigger = ""
        var preferredTier = "clef"
        val allowedTools = mutableListOf<String>()
        var readingToolsList = false

        for (rawLine in yamlBlock.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue

            if (readingToolsList && line.startsWith("- ")) {
                val item = line.removePrefix("- ").trim().trim('"', '\'')
                if (item.isNotBlank()) allowedTools += HeliosToolSchemas.normalizeToolName(item)
                continue
            } else if (!line.startsWith("- ")) {
                readingToolsList = false
            }

            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val key = line.substring(0, colonIdx).trim().lowercase()
            val value = line.substring(colonIdx + 1).trim().trim('"', '\'')
            when (key) {
                "name" -> if (value.isNotBlank()) name = value
                "description" -> if (value.isNotBlank()) description = value
                "trigger" -> if (value.isNotBlank()) trigger = value
                "preferred_tier", "preferredtier" -> if (value.isNotBlank()) preferredTier = value
                "allowed_tools", "allowedtools" -> {
                    if (value.isBlank()) {
                        readingToolsList = true
                    } else {
                        value.removeSurrounding("[", "]")
                            .split(',')
                            .map { it.trim().trim('"', '\'') }
                            .filter { it.isNotBlank() }
                            .forEach { allowedTools += HeliosToolSchemas.normalizeToolName(it) }
                    }
                }
            }
        }

        return ParsedSkillFrontmatter(
            name = name,
            description = description.ifBlank { name },
            trigger = trigger.ifBlank { name.lowercase() },
            preferredTier = preferredTier,
            allowedTools = allowedTools.distinct(),
            markdownBody = body
        )
    }

    fun formatSkillMarkdown(
        name: String,
        description: String,
        trigger: String,
        preferredTier: String,
        allowedTools: List<String>,
        body: String
    ): String {
        val toolsLine = allowedTools.joinToString(", ") { "\"$it\"" }
        return buildString {
            appendLine("---")
            appendLine("name: \"$name\"")
            appendLine("description: \"$description\"")
            appendLine("trigger: \"$trigger\"")
            appendLine("preferred_tier: \"$preferredTier\"")
            appendLine("allowed_tools: [$toolsLine]")
            appendLine("---")
            appendLine()
            append(body.trim())
            appendLine()
        }
    }

    suspend fun ensureStarterSkillsUnpacked(
        dao: HeliosDao,
        fileSystem: AgentFileSystem,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings? = null
    ): List<SkillEntity> = withContext(Dispatchers.IO) {
        val starters = listOf(
            StarterBundle(
                slug = "shop-tool-audit",
                name = "Shop Tool Audit",
                description = "Audits staged shop tool drawer keyframes into a deterministic tool_audit.csv and diffs Morning vs Afternoon R1 baselines.",
                trigger = "shop drawer audit cat box morning afternoon missing tools",
                preferredTier = "clef",
                allowedTools = listOf(
                    "shop.audit_drawer",
                    "shop.diff_lost_report",
                    "computer.read_file",
                    "computer.write_file",
                    "google.drive.convert_sheet",
                    "artifact.share"
                ),
                body = """
                    # Shop Tool Drawer Audit Protocol
                    1. Inspect staged keyframe images in `/workspace/staging/` using `shop.audit_drawer`.
                    2. Enforce strict deterministic columns (`audit_timestamp,bay_or_box_id,drawer_number,drawer_category,tool_name,size_or_spec,status,slot_notes,frame_blake3_cid`).
                    3. Run `shop.diff_lost_report` against the pinned Morning R1 Baseline when checking end-of-shift inventory.
                    4. Output an `ARTIFACT(type=csv, ...)` directive for one-tap ShareSheet or Google Sheet export.
                """.trimIndent()
            ),
            StarterBundle(
                slug = "calendar-daily-briefing",
                name = "Calendar & Daily Briefing",
                description = "Synthesizes upcoming Google Calendar events, unread Gmail threads, and TaskManager backlog into a clean daily briefing.",
                trigger = "daily briefing calendar schedule inbox agenda today",
                preferredTier = "beam",
                allowedTools = listOf(
                    "google.calendar.list",
                    "google.gmail.list",
                    "task.list",
                    "computer.write_file",
                    "google.drive.convert_doc"
                ),
                body = """
                    # Calendar & Daily Briefing Protocol
                    1. Fan out `google.calendar.list`, `google.gmail.list`, and `task.list` in parallel.
                    2. Group schedule blocks chronologically, highlighting conflicts and top action items.
                    3. Optionally save a Markdown briefing in `/workspace/artifacts/daily_briefing.md` and offer Google Doc export.
                """.trimIndent()
            ),
            StarterBundle(
                slug = "artifact-table-publisher",
                name = "Artifact & Table Publisher",
                description = "Compiles structured tables and briefings into verified CSV/Markdown artifacts and publishes via ShareSheet or Google Drive conversion.",
                trigger = "format weekly pack publish table export sheet doc artifact share",
                preferredTier = "gemma4:31b",
                allowedTools = listOf(
                    "computer.read_file",
                    "computer.write_file",
                    "google.drive.convert_sheet",
                    "google.drive.convert_doc",
                    "artifact.share"
                ),
                body = """
                    # Artifact & Table Publisher Protocol
                    1. Write uniform-column CSVs or clean Markdown tables into `/workspace/artifacts/`.
                    2. Verify BLAKE3 integrity and CSV column uniformity before emitting `ARTIFACT(...)`.
                    3. Provide direct ShareSheet and Drive Sheet/Doc conversion actions.
                """.trimIndent()
            )
        )

        val result = mutableListOf<SkillEntity>()
        for (bundle in starters) {
            val existing = dao.getSkillById(bundle.slug)
            val skillDir = "/workspace/skills/${bundle.slug}"
            val skillMdPath = "$skillDir/SKILL.md"
            val diskFile = fileSystem.resolvePath(skillMdPath)
            if (!diskFile.exists()) {
                val md = formatSkillMarkdown(
                    name = bundle.name,
                    description = bundle.description,
                    trigger = bundle.trigger,
                    preferredTier = bundle.preferredTier,
                    allowedTools = bundle.allowedTools,
                    body = bundle.body
                )
                fileSystem.writeFile(skillMdPath, md)
            }
            if (existing == null) {
                val anchorId = registerSkillAnchor(
                    slug = bundle.slug,
                    name = bundle.name,
                    description = "${bundle.description} ${bundle.trigger}",
                    daemon = daemon,
                    settings = settings
                )
                val entity = SkillEntity(
                    id = bundle.slug,
                    name = bundle.name,
                    description = bundle.description,
                    triggerPhrase = bundle.trigger,
                    preferredTier = bundle.preferredTier,
                    allowedToolsCsv = bundle.allowedTools.joinToString(","),
                    kind = SkillKind.LOCAL_SKILL.name,
                    skillDirPath = skillDir,
                    markdownBody = bundle.body,
                    referenceFilesCsv = "",
                    anchorId = anchorId
                )
                dao.upsertSkill(entity)
                result += entity
            } else {
                result += existing
            }
        }
        syncSkillsDirectoryFromDisk(dao, fileSystem, daemon, settings)
        dao.getAllSkills()
    }

    /**
     * Scans `/workspace/skills/<slug>/SKILL.md` so manually dropped open-standard bundles
     * sync cleanly into Room and 256-D AnchorBank.
     */
    suspend fun syncSkillsDirectoryFromDisk(
        dao: HeliosDao,
        fileSystem: AgentFileSystem,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings? = null
    ) = withContext(Dispatchers.IO) {
        val skillsRoot = fileSystem.resolvePath("/workspace/skills")
        if (!skillsRoot.exists() || !skillsRoot.isDirectory) return@withContext
        val dirs = skillsRoot.listFiles()?.filter { it.isDirectory } ?: return@withContext
        for (dir in dirs) {
            val mdFile = File(dir, "SKILL.md")
            if (!mdFile.exists() || !mdFile.isFile) continue
            val slug = dir.name
            val existing = dao.getSkillById(slug)
            val parsed = parseSkillMarkdown(mdFile.readText(), fallbackName = slug)
            val refs = dir.listFiles()
                ?.filter { it.isFile && it.name != "SKILL.md" && it.extension.lowercase() in ALLOWED_REF_EXT }
                ?.map { "/workspace/skills/$slug/${it.name}" }
                ?.sorted()
                .orEmpty()
            val anchorId = existing?.anchorId ?: registerSkillAnchor(
                slug = slug,
                name = parsed.name,
                description = "${parsed.description} ${parsed.trigger}",
                daemon = daemon,
                settings = settings
            )
            dao.upsertSkill(
                SkillEntity(
                    id = slug,
                    name = parsed.name,
                    description = parsed.description,
                    triggerPhrase = parsed.trigger,
                    preferredTier = parsed.preferredTier,
                    allowedToolsCsv = parsed.allowedTools.joinToString(","),
                    kind = existing?.kind ?: SkillKind.LOCAL_SKILL.name,
                    skillDirPath = "/workspace/skills/$slug",
                    markdownBody = parsed.markdownBody,
                    referenceFilesCsv = refs.joinToString(","),
                    deepLinkUrl = existing?.deepLinkUrl,
                    anchorId = anchorId,
                    enabled = existing?.enabled ?: true,
                    lastUsedMs = existing?.lastUsedMs ?: 0L,
                    createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis(),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun importGemAsSkill(
        gemName: String,
        instructions: String,
        preferredTier: String,
        allowedTools: List<String>,
        referenceFiles: List<Pair<String, ByteArray>> = emptyList(),
        dao: HeliosDao,
        fileSystem: AgentFileSystem,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings? = null
    ): SkillEntity = withContext(Dispatchers.IO) {
        val cleanName = gemName.trim().ifBlank { "Custom Gem" }
        val slug = slugify(cleanName)
        val desc = instructions.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(140)
            ?: cleanName
        val trigger = "$cleanName $desc".lowercase().take(120)
        val finalTools = allowedTools.ifEmpty {
            listOf("computer.read_file", "computer.write_file", "artifact.share")
        }
        val skillDir = "/workspace/skills/$slug"
        fileSystem.createDirectory(skillDir)

        val savedRefs = mutableListOf<String>()
        for ((filename, bytes) in referenceFiles) {
            val safeName = File(filename).name
            val ext = safeName.substringAfterLast('.', "").lowercase()
            if (ext in BLOCKED_EXECUTABLE_EXT || safeName.isBlank()) continue
            val refPath = "$skillDir/$safeName"
            fileSystem.writeBytes(refPath, bytes)
            savedRefs += refPath
        }

        val mdContent = formatSkillMarkdown(
            name = cleanName,
            description = desc,
            trigger = trigger,
            preferredTier = preferredTier.ifBlank { "gemma4:31b" },
            allowedTools = finalTools,
            body = instructions.trim()
        )
        fileSystem.writeFile("$skillDir/SKILL.md", mdContent)

        val anchorId = registerSkillAnchor(
            slug = slug,
            name = cleanName,
            description = "$desc $trigger",
            daemon = daemon,
            settings = settings
        )
        val entity = SkillEntity(
            id = slug,
            name = cleanName,
            description = desc,
            triggerPhrase = trigger,
            preferredTier = preferredTier.ifBlank { "gemma4:31b" },
            allowedToolsCsv = finalTools.joinToString(","),
            kind = SkillKind.GEM_IMPORT.name,
            skillDirPath = skillDir,
            markdownBody = instructions.trim(),
            referenceFilesCsv = savedRefs.joinToString(","),
            anchorId = anchorId
        )
        dao.upsertSkill(entity)
        entity
    }

    suspend fun registerDeepLinkGem(
        name: String,
        gemUrl: String,
        description: String,
        dao: HeliosDao,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings? = null
    ): SkillEntity {
        val cleanName = name.trim().ifBlank { "Gemini Deep-Link Gem" }
        val cleanUrl = gemUrl.trim()
        require(cleanUrl.startsWith("https://gemini.google.com/gem/") || cleanUrl.startsWith("https://")) {
            "Provide a valid https://gemini.google.com/gem/<id> URL"
        }
        val slug = slugify("gem-$cleanName")
        val desc = description.trim().ifBlank { "Opens $cleanName directly in Gemini." }
        val anchorId = registerSkillAnchor(slug, cleanName, desc, daemon, settings)
        val entity = SkillEntity(
            id = slug,
            name = cleanName,
            description = desc,
            triggerPhrase = "$cleanName open gem".lowercase(),
            preferredTier = "gemini-4-hydrogen",
            allowedToolsCsv = "",
            kind = SkillKind.DEEP_LINK.name,
            skillDirPath = "",
            markdownBody = "Deep-link launcher to $cleanUrl",
            deepLinkUrl = cleanUrl,
            anchorId = anchorId
        )
        dao.upsertSkill(entity)
        return entity
    }

    fun launchDeepLinkGem(context: Context, skill: SkillEntity): Result<Unit> = runCatching {
        val url = skill.deepLinkUrl ?: error("Skill has no deep-link URL")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun importSkillBundleStream(
        displayName: String,
        inputStream: InputStream,
        dao: HeliosDao,
        fileSystem: AgentFileSystem,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings? = null
    ): SkillEntity = withContext(Dispatchers.IO) {
        val lower = displayName.lowercase()
        if (lower.endsWith(".zip")) {
            var rootSlug = slugify(displayName.removeSuffix(".zip"))
            var extractedMdText: String? = null
            val refPaths = mutableListOf<String>()

            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeName = entry.name.replace('\\', '/')
                        if (!safeName.contains("..")) {
                            val fileName = File(safeName).name
                            val ext = fileName.substringAfterLast('.', "").lowercase()
                            if (ext !in BLOCKED_EXECUTABLE_EXT && fileName.isNotBlank()) {
                                val bytes = zis.readBytes()
                                if (fileName.equals("SKILL.md", ignoreCase = true)) {
                                    val text = bytes.toString(Charsets.UTF_8)
                                    val parsed = parseSkillMarkdown(text, rootSlug)
                                    rootSlug = slugify(parsed.name)
                                    extractedMdText = text
                                    fileSystem.writeFile("/workspace/skills/$rootSlug/SKILL.md", text)
                                } else if (ext in ALLOWED_REF_EXT) {
                                    val p = "/workspace/skills/$rootSlug/$fileName"
                                    fileSystem.writeBytes(p, bytes)
                                    refPaths += p
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            val mdText = extractedMdText
                ?: throw IllegalArgumentException("Zip bundle must contain a SKILL.md file")
            val parsed = parseSkillMarkdown(mdText, rootSlug)
            val anchorId = registerSkillAnchor(rootSlug, parsed.name, "${parsed.description} ${parsed.trigger}", daemon, settings)
            val entity = SkillEntity(
                id = rootSlug,
                name = parsed.name,
                description = parsed.description,
                triggerPhrase = parsed.trigger,
                preferredTier = parsed.preferredTier,
                allowedToolsCsv = parsed.allowedTools.joinToString(","),
                kind = SkillKind.LOCAL_SKILL.name,
                skillDirPath = "/workspace/skills/$rootSlug",
                markdownBody = parsed.markdownBody,
                referenceFilesCsv = refPaths.joinToString(","),
                anchorId = anchorId
            )
            dao.upsertSkill(entity)
            entity
        } else {
            val mdText = inputStream.bufferedReader(Charsets.UTF_8).readText()
            val parsed = parseSkillMarkdown(mdText, displayName.substringBeforeLast('.'))
            val slug = slugify(parsed.name)
            fileSystem.writeFile("/workspace/skills/$slug/SKILL.md", mdText)
            val anchorId = registerSkillAnchor(slug, parsed.name, "${parsed.description} ${parsed.trigger}", daemon, settings)
            val entity = SkillEntity(
                id = slug,
                name = parsed.name,
                description = parsed.description,
                triggerPhrase = parsed.trigger,
                preferredTier = parsed.preferredTier,
                allowedToolsCsv = parsed.allowedTools.joinToString(","),
                kind = SkillKind.LOCAL_SKILL.name,
                skillDirPath = "/workspace/skills/$slug",
                markdownBody = parsed.markdownBody,
                anchorId = anchorId
            )
            dao.upsertSkill(entity)
            entity
        }
    }

    /**
     * Matches an incoming natural-language prompt against indexed Skills using
     * AnchorBank 256-D cosine similarity + trigger keyword matching.
     */
    suspend fun matchSkillForPrompt(
        prompt: String,
        dao: HeliosDao,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings? = null
    ): SkillMatchResult? {
        val enabledSkills = dao.getAllSkills().filter { it.enabled && it.kind != SkillKind.DEEP_LINK.name }
        if (enabledSkills.isEmpty()) return null
        val lowerPrompt = prompt.lowercase()

        // Fast exact/trigger keyword check
        for (skill in enabledSkills) {
            val tokens = skill.triggerPhrase.lowercase().split(Regex("[\\s,]+")).filter { it.length >= 4 }
            val nameHit = lowerPrompt.contains(skill.name.lowercase())
            val overlap = tokens.count { it in lowerPrompt }
            if (nameHit || overlap >= 2) {
                return SkillMatchResult(skill, similarityScore = 0.88f, matchedByTrigger = true)
            }
        }

        // Semantic 256-D AnchorBank cosine check
        if (daemon == null) return null
        val anchorsById = dao.getAllAnchors().associateBy { it.id }
        val prefixed = EmbeddingGemmaPrefixer.formatQuery(prompt, "classification")
        val raw768 = GemmaJudgmentDaemon.projectDeterministic768(prefixed)
        val qVec = GemmaJudgmentDaemon.mrlSliceAndNormalize256(raw768) ?: return null

        var bestSkill: SkillEntity? = null
        var bestSim = -1f
        for (skill in enabledSkills) {
            val anc = skill.anchorId?.let { anchorsById[it] } ?: continue
            val ancVec = GemmaJudgmentDaemon.decodeFloatArray256(anc.vector256Bytes) ?: continue
            val sim = cosine(qVec, ancVec)
            if (sim > bestSim) {
                bestSim = sim
                bestSkill = skill
            }
        }
        return if (bestSkill != null && bestSim >= 0.56f) {
            SkillMatchResult(bestSkill, bestSim, matchedByTrigger = false)
        } else {
            null
        }
    }

    private suspend fun registerSkillAnchor(
        slug: String,
        name: String,
        description: String,
        daemon: GemmaJudgmentDaemon?,
        settings: HeliosSettings?
    ): String? {
        if (daemon == null) return null
        val entity = daemon.addAnchor(
            label = "Skill: $name",
            rawText = description,
            kind = AnchorKind.POSITIVE_HYDROGEN,
            reflexCommand = "skill:$slug",
            settings = settings
        )
        return entity.id
    }

    private fun cosine(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        var na = 0f
        var nb = 0f
        for (i in 0 until minOf(a.size, b.size)) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na * nb)
        return if (denom > 1e-6f) dot / denom else 0f
    }

    private data class StarterBundle(
        val slug: String,
        val name: String,
        val description: String,
        val trigger: String,
        val preferredTier: String,
        val allowedTools: List<String>,
        val body: String
    )
}
