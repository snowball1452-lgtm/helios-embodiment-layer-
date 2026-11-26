package com.example.helios.sensory

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.helios.ai.VisionDrawerAuditResult
import com.example.helios.computer.AgentFileSystem
import com.example.helios.computer.ArtifactParser
import com.example.helios.data.HeliosSettings
import com.example.helios.substrate.Blake3
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DrawerAuditRow(
    val auditTimestamp: String,
    val bayOrBoxId: String,
    val drawerNumber: String,
    val drawerCategory: String,
    val toolName: String,
    val sizeOrSpec: String,
    val status: String,
    val slotNotes: String,
    val frameBlake3Cid: String
) {
    fun normalizedKey(): String = listOf(
        bayOrBoxId.trim().lowercase(),
        drawerNumber.trim().lowercase(),
        toolName.trim().lowercase(),
        sizeOrSpec.trim().lowercase()
    ).joinToString("|")

    fun toCsvCells(): List<String> = listOf(
        auditTimestamp,
        bayOrBoxId,
        drawerNumber,
        drawerCategory,
        toolName,
        sizeOrSpec,
        status,
        slotNotes,
        frameBlake3Cid
    )
}

data class StagedMediaItem(
    val virtualPath: String,
    val fullBlake3Hex: String,
    val cidPrefix12: String,
    val byteSize: Int,
    val label: String,
    val routeLabel: String,
    val latencyMicros: Long,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ShopDiffReport(
    val morningR1Root: String,
    val afternoonR1Root: String,
    val morningCount: Int,
    val afternoonPresentCount: Int,
    val missingOrLostRows: List<DrawerAuditRow>,
    val lostReportCsv: String
)

/**
 * Pillar 2 Shop Tool Drawer Keyframe Audit Engine:
 * - Stages zero-permission PickVisualMedia, Share Target, and CameraX keyframes into /workspace/staging/<cid>.jpg
 * - Emits strict 9-column `tool_audit.csv` rows verified against on-disk BLAKE3 frame CIDs
 * - Deterministically diffs Morning Baseline R1 vs Afternoon Pass R1 into `tool_lost_report.csv`
 */
object ShopDrawerAuditEngine {
    val CSV_HEADER = listOf(
        "audit_timestamp",
        "bay_or_box_id",
        "drawer_number",
        "drawer_category",
        "tool_name",
        "size_or_spec",
        "status",
        "slot_notes",
        "frame_blake3_cid"
    )

    const val TOOL_AUDIT_PATH = "/workspace/artifacts/tool_audit.csv"
    const val TOOL_LOST_REPORT_PATH = "/workspace/artifacts/tool_lost_report.csv"

    fun currentIsoTimestamp(nowMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date(nowMs))

    suspend fun stageMediaBytes(
        fileSystem: AgentFileSystem,
        gemmaDaemon: GemmaJudgmentDaemon,
        settings: HeliosSettings,
        bytes: ByteArray,
        extension: String,
        sourceLabel: String
    ): StagedMediaItem {
        val fullDigest = Blake3.toHex(Blake3.hash(bytes))
        val cid12 = fullDigest.take(12)
        val safeExt = extension.lowercase().ifBlank { "jpg" }.replace(Regex("[^a-z0-9]"), "")
        val vPath = fileSystem.writeBytes("/workspace/staging/frame_$cid12.$safeExt", bytes)

        val judgment = gemmaDaemon.evaluateInput(
            rawInput = "shop drawer visual keyframe $sourceLabel cid=$cid12 size=${bytes.size}",
            taskPrefix = "document",
            settings = settings
        )

        return StagedMediaItem(
            virtualPath = vPath,
            fullBlake3Hex = fullDigest,
            cidPrefix12 = cid12,
            byteSize = bytes.size,
            label = sourceLabel,
            routeLabel = judgment.route.label(),
            latencyMicros = judgment.latencyMicros
        )
    }

    fun decodeSampledBitmap(bytes: ByteArray, maxEdgePx: Int = 1280): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        var maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxDim / 2 >= maxEdgePx) {
            sample *= 2
            maxDim /= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    fun buildDrawerAuditRows(
        bayOrBoxId: String,
        drawerNumber: String,
        frameCid: String,
        visionResult: VisionDrawerAuditResult,
        timestampIso: String = currentIsoTimestamp()
    ): List<DrawerAuditRow> {
        val rawTools = visionResult.tools.ifEmpty {
            listOf(
                com.example.helios.ai.VisionToolEntry(
                    drawerCategory = visionResult.drawerCategory,
                    toolName = "Drawer Summary Slot",
                    sizeOrSpec = "Mixed",
                    status = "PRESENT",
                    slotNotes = visionResult.summary
                )
            )
        }
        return rawTools.map { entry ->
            DrawerAuditRow(
                auditTimestamp = timestampIso,
                bayOrBoxId = bayOrBoxId.trim().ifBlank { "Bay-1" },
                drawerNumber = drawerNumber.trim().ifBlank { "D1" },
                drawerCategory = entry.drawerCategory.ifBlank { visionResult.drawerCategory },
                toolName = entry.toolName,
                sizeOrSpec = entry.sizeOrSpec.ifBlank { "Standard" },
                status = entry.status.uppercase(),
                slotNotes = entry.slotNotes,
                frameBlake3Cid = frameCid
            )
        }
    }

    fun parseAuditCsv(csvText: String): List<DrawerAuditRow> {
        val rows = ArtifactParser.parseCsv(csvText)
        if (rows.size <= 1) return emptyList()
        val dataRows = if (rows.first().firstOrNull() == "audit_timestamp") rows.drop(1) else rows
        return dataRows.mapNotNull { cols ->
            if (cols.size < 9) return@mapNotNull null
            DrawerAuditRow(
                auditTimestamp = cols[0],
                bayOrBoxId = cols[1],
                drawerNumber = cols[2],
                drawerCategory = cols[3],
                toolName = cols[4],
                sizeOrSpec = cols[5],
                status = cols[6],
                slotNotes = cols[7],
                frameBlake3Cid = cols[8]
            )
        }
    }

    fun toCsv(rows: List<DrawerAuditRow>): String = buildString {
        appendLine(CSV_HEADER.joinToString(","))
        rows.forEach { r ->
            appendLine(r.toCsvCells().joinToString(",") { ArtifactParser.escapeCsvCell(it) })
        }
    }

    fun mergeDrawerRowsIntoCsv(existingCsv: String, newRows: List<DrawerAuditRow>): String {
        val existing = parseAuditCsv(existingCsv)
        val replacedKeys = newRows.map { "${it.bayOrBoxId.lowercase()}|${it.drawerNumber.lowercase()}" }.toSet()
        val kept = existing.filterNot {
            "${it.bayOrBoxId.lowercase()}|${it.drawerNumber.lowercase()}" in replacedKeys
        }
        return toCsv(kept + newRows)
    }

    fun computeInventoryRootHex(csvContent: String): String =
        Blake3.toHex(Blake3.hash(csvContent.toByteArray(Charsets.UTF_8))).take(16)

    /**
     * Deterministically diffs Morning Baseline R1 (`tool_audit.csv`) vs Afternoon R1 Pass.
     * Any tool that was PRESENT in Morning and is MISSING, LOANED_OR_LOST, or absent from an
     * audited Afternoon drawer emits into `tool_lost_report.csv`.
     */
    fun diffMorningAndAfternoonPasses(
        morningCsv: String,
        afternoonCsv: String,
        morningR1Root: String,
        afternoonR1Root: String,
        nowIso: String = currentIsoTimestamp()
    ): ShopDiffReport {
        val morningRows = parseAuditCsv(morningCsv)
        val afternoonRows = parseAuditCsv(afternoonCsv)

        val afternoonMap = afternoonRows.associateBy { it.normalizedKey() }
        val auditedDrawersAfternoon = afternoonRows
            .map { "${it.bayOrBoxId.lowercase()}|${it.drawerNumber.lowercase()}" }
            .toSet()

        val flagged = mutableListOf<DrawerAuditRow>()

        // 1. Check every Morning PRESENT tool against Afternoon pass
        for (m in morningRows) {
            if (m.status.uppercase() != "PRESENT") continue
            val key = m.normalizedKey()
            val after = afternoonMap[key]
            val drawerKey = "${m.bayOrBoxId.lowercase()}|${m.drawerNumber.lowercase()}"

            if (after == null && drawerKey in auditedDrawersAfternoon) {
                flagged += m.copy(
                    auditTimestamp = nowIso,
                    status = "LOANED_OR_LOST",
                    slotNotes = "Absent vs Morning R1:$morningR1Root (Afternoon R1:$afternoonR1Root). ${m.slotNotes}".trim()
                )
            } else if (after != null && (after.status.uppercase() == "MISSING" || after.status.uppercase() == "LOANED_OR_LOST")) {
                flagged += after.copy(
                    auditTimestamp = nowIso,
                    slotNotes = "Verified delta from Morning PRESENT R1:$morningR1Root -> ${after.status}. ${after.slotNotes}".trim()
                )
            }
        }

        // 2. Also include any explicit MISSING/LOANED_OR_LOST discovered only in Afternoon
        val flaggedKeys = flagged.map { it.normalizedKey() }.toSet()
        for (a in afternoonRows) {
            if ((a.status.uppercase() == "MISSING" || a.status.uppercase() == "LOANED_OR_LOST") &&
                a.normalizedKey() !in flaggedKeys
            ) {
                flagged += a.copy(auditTimestamp = nowIso)
            }
        }

        val presentAfter = afternoonRows.count { it.status.uppercase() == "PRESENT" }
        return ShopDiffReport(
            morningR1Root = morningR1Root,
            afternoonR1Root = afternoonR1Root,
            morningCount = morningRows.size,
            afternoonPresentCount = presentAfter,
            missingOrLostRows = flagged,
            lostReportCsv = toCsv(flagged)
        )
    }
}
