package com.example.helios.computer

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.util.UUID

data class ArtifactDescriptor(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: String, // csv, md, json, mp4, png, jpg, html
    val virtualPath: String,
    val mimeType: String,
    val blake3Cid: String = "",
    val sizeBytes: Long = 0L,
    val previewRows: List<List<String>> = emptyList(),
    val totalRows: Int = previewRows.size,
    val driveWebViewLink: String? = null,
    val driveFileId: String? = null,
    val isDiffAlert: Boolean = false
)

object ArtifactParser {
    private val artifactRegex = Regex(
        """ARTIFACT\(([^)]+)\)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun extractArtifactDirectives(text: String): List<ArtifactDescriptor> {
        return artifactRegex.findAll(text).mapNotNull { match ->
            val inside = match.groupValues[1]
            val kv = parseKeyValues(inside)
            val path = kv["path"]?.trim().orEmpty()
            if (path.isBlank()) return@mapNotNull null
            val type = kv["type"]?.lowercase()?.ifBlank { inferTypeFromPath(path) } ?: inferTypeFromPath(path)
            val name = kv["name"]?.ifBlank { path.substringAfterLast('/') } ?: path.substringAfterLast('/')
            ArtifactDescriptor(
                name = name,
                type = type,
                virtualPath = path,
                mimeType = mimeTypeForPath(path, type),
                isDiffAlert = name.contains("lost", ignoreCase = true) || path.contains("lost", ignoreCase = true)
            )
        }.toList()
    }

    private fun parseKeyValues(raw: String): Map<String, String> {
        val map = linkedMapOf<String, String>()
        val pairRegex = Regex("""(\w+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^,\s]+))""")
        pairRegex.findAll(raw).forEach { m ->
            val key = m.groupValues[1].lowercase()
            val value = m.groupValues[2].ifEmpty { m.groupValues[3].ifEmpty { m.groupValues[4] } }
            map[key] = value
        }
        return map
    }

    fun inferTypeFromPath(path: String): String {
        val ext = path.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "csv" -> "csv"
            "md", "markdown" -> "md"
            "json" -> "json"
            "html", "htm" -> "html"
            "mp4" -> "mp4"
            "png" -> "png"
            "jpg", "jpeg", "webp" -> "jpg"
            "pdf" -> "pdf"
            "docx" -> "docx"
            else -> "txt"
        }
    }

    fun mimeTypeForPath(path: String, typeHint: String? = null): String {
        return when ((typeHint ?: inferTypeFromPath(path)).lowercase()) {
            "csv" -> "text/csv"
            "md", "markdown" -> "text/markdown"
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            "mp4" -> "video/mp4"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "text/plain"
        }
    }

    /**
     * Parses RFC-4180 CSV text into rows of cells cleanly handling quoted commas and `""` escapes.
     */
    fun parseCsv(csvText: String): List<List<String>> {
        val trimmed = csvText.trim()
        if (trimmed.isEmpty()) return emptyList()
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < trimmed.length && trimmed[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    currentRow += cell.toString().trim()
                    cell.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && i + 1 < trimmed.length && trimmed[i + 1] == '\n') i++
                    currentRow += cell.toString().trim()
                    cell.clear()
                    if (currentRow.any { it.isNotEmpty() }) {
                        rows += currentRow.toList()
                    }
                    currentRow.clear()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += cell.toString().trim()
            if (currentRow.any { it.isNotEmpty() }) {
                rows += currentRow.toList()
            }
        }
        return rows
    }

    fun escapeCsvCell(value: String): String {
        val clean = value.replace("\r\n", " ").replace("\n", " ")
        return if (clean.contains(',') || clean.contains('"')) {
            "\"" + clean.replace("\"", "\"\"") + "\""
        } else {
            clean
        }
    }

    /**
     * Extracts the first Markdown pipe table (if present) into rows of strings, stripping divider lines.
     */
    fun parseMarkdownTable(text: String): List<List<String>> {
        val lines = text.lines()
        val tableLines = mutableListOf<String>()
        var inTable = false
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("|") && t.endsWith("|") && t.count { it == '|' } >= 2) {
                tableLines += t
                inTable = true
            } else if (inTable) {
                break
            }
        }
        if (tableLines.size < 2) return emptyList()
        val dividerRegex = Regex("""^\|[\s:\-|]+\|$""")
        return tableLines
            .filterNot { dividerRegex.matches(it) }
            .map { row ->
                row.trim('|').split('|').map { it.trim() }
            }
            .filter { it.isNotEmpty() }
    }

    fun markdownToHtml(markdown: String, title: String = "Helios Briefing"): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">")
        sb.append("<title>${escapeHtml(title)}</title>")
        sb.append("<style>body{font-family:sans-serif;line-height:1.5;padding:16px;}table{border-collapse:collapse;width:100%;margin:12px 0;}th,td{border:1px solid #cbd5e1;padding:6px 10px;text-align:left;}th{background:#ebf1f3;}</style>")
        sb.append("</head><body>\n")

        val lines = markdown.lines()
        var i = 0
        var inList = false
        while (i < lines.size) {
            val line = lines[i].trimEnd()
            val trimmed = line.trim()
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                if (inList) {
                    sb.append("</ul>\n")
                    inList = false
                }
                val tableBlock = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    tableBlock += lines[i].trim()
                    i++
                }
                val parsed = parseMarkdownTable(tableBlock.joinToString("\n"))
                if (parsed.isNotEmpty()) {
                    sb.append("<table><thead><tr>")
                    parsed.first().forEach { sb.append("<th>${escapeHtml(it)}</th>") }
                    sb.append("</tr></thead><tbody>\n")
                    parsed.drop(1).forEach { r ->
                        sb.append("<tr>")
                        r.forEach { sb.append("<td>${escapeHtml(it)}</td>") }
                        sb.append("</tr>\n")
                    }
                    sb.append("</tbody></table>\n")
                }
                continue
            }

            when {
                trimmed.startsWith("### ") -> {
                    if (inList) { sb.append("</ul>\n"); inList = false }
                    sb.append("<h3>${escapeHtml(trimmed.removePrefix("### "))}</h3>\n")
                }
                trimmed.startsWith("## ") -> {
                    if (inList) { sb.append("</ul>\n"); inList = false }
                    sb.append("<h2>${escapeHtml(trimmed.removePrefix("## "))}</h2>\n")
                }
                trimmed.startsWith("# ") -> {
                    if (inList) { sb.append("</ul>\n"); inList = false }
                    sb.append("<h1>${escapeHtml(trimmed.removePrefix("# "))}</h1>\n")
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    if (!inList) { sb.append("<ul>\n"); inList = true }
                    sb.append("<li>${escapeHtml(trimmed.drop(2))}</li>\n")
                }
                trimmed.isEmpty() -> {
                    if (inList) { sb.append("</ul>\n"); inList = false }
                }
                else -> {
                    if (inList) { sb.append("</ul>\n"); inList = false }
                    sb.append("<p>${escapeHtml(trimmed)}</p>\n")
                }
            }
            i++
        }
        if (inList) sb.append("</ul>\n")
        sb.append("</body></html>")
        return sb.toString()
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}

object ArtifactShareDispatcher {
    fun resolveContentUri(context: Context, fileSystem: AgentFileSystem, virtualPath: String) =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            fileSystem.resolvePath(virtualPath).also { file ->
                require(file.exists() && file.isFile) { "Artifact missing on disk: $virtualPath" }
            }
        )

    fun shareArtifact(
        context: Context,
        fileSystem: AgentFileSystem,
        virtualPath: String,
        mimeType: String = ArtifactParser.mimeTypeForPath(virtualPath),
        title: String = "Share Helios Artifact"
    ): Result<String> = runCatching {
        val uri = resolveContentUri(context, fileSystem, virtualPath)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, virtualPath.substringAfterLast('/'))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        "Dispatched ShareSheet for $virtualPath ($mimeType)"
    }

    fun openArtifactExternally(
        context: Context,
        fileSystem: AgentFileSystem,
        virtualPath: String,
        mimeType: String = ArtifactParser.mimeTypeForPath(virtualPath)
    ): Result<String> = runCatching {
        val uri = resolveContentUri(context, fileSystem, virtualPath)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(viewIntent, "Open in Viewer / Sheets").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        "Opened external viewer for $virtualPath ($mimeType)"
    }
}
