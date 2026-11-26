package com.example.helios.agent

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import org.json.JSONArray
import org.json.JSONObject

enum class ToolParamType {
    STRING,
    STRING_ARRAY,
    INTEGER,
    BOOLEAN,
    ENUM
}

data class HeliosToolParam(
    val name: String,
    val type: ToolParamType,
    val description: String,
    val required: Boolean = true,
    val enumValues: List<String> = emptyList()
)

data class HeliosToolSpec(
    val name: String,
    val description: String,
    val isReadOnly: Boolean,
    val requiresGoogleAuth: Boolean = false,
    val params: List<HeliosToolParam> = emptyList()
)

/**
 * Canonical native tool schemas shared across:
 * 1. Ollama `/api/chat` native `tools` JSON array
 * 2. Firebase AI Logic `Tool.functionDeclarations(...)`
 * 3. Gemini Live API session tool bridge
 * 4. Parallel Read-Only vs. Mutating PRE_TOOL partitioner in SubagentIslandRunner
 */
object HeliosToolSchemas {
    private val coreTools: List<HeliosToolSpec> = listOf(
        HeliosToolSpec(
            name = "computer.read_file",
            description = "Read UTF-8 text from a file inside the sandboxed /workspace, /state, or /mounts directories.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "Virtual path e.g. /workspace/README.md")
            )
        ),
        HeliosToolSpec(
            name = "computer.read_batch",
            description = "Read multiple sandboxed files in one single turn (up to 25 paths). Preferred over repeated computer.read_file calls.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("paths", ToolParamType.STRING_ARRAY, "List of virtual paths inside /workspace, /state, or /mounts")
            )
        ),
        HeliosToolSpec(
            name = "computer.list_dir",
            description = "List files and subdirectories inside the sandboxed agent filesystem.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "Directory path e.g. /workspace", required = false)
            )
        ),
        HeliosToolSpec(
            name = "computer.write_file",
            description = "Write text or CSV/Markdown content to a file inside /workspace, verified by BLAKE3 Proof-of-Work.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "Target virtual path e.g. /workspace/artifacts/report.md"),
                HeliosToolParam("content", ToolParamType.STRING, "Full text content to write")
            )
        ),
        HeliosToolSpec(
            name = "computer.mkdir",
            description = "Create a directory inside /workspace.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "Directory path to create")
            )
        ),
        HeliosToolSpec(
            name = "computer.exec",
            description = "Run a sandboxed command (ls, cat, grep, blake3, pwd, echo, env) or Remote Companion Bridge command.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("command", ToolParamType.STRING, "Command line to execute")
            )
        ),
        HeliosToolSpec(
            name = "audit.probe_endpoints",
            description = "Probe Local Ollama, Ollama Cloud, Tink Vault slots, Remote Bridge, Google OAuth, and /workspace BLAKE3 integrity.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "task.list",
            description = "List queued, running, paused, and completed tasks in TaskManager.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "task.create",
            description = "Enqueue a new capability-leased background task in TaskManager.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("title", ToolParamType.STRING, "Short task title"),
                HeliosToolParam("description", ToolParamType.STRING, "Detailed instructions"),
                HeliosToolParam(
                    "priority",
                    ToolParamType.ENUM,
                    "Queue priority",
                    required = false,
                    enumValues = listOf("CRITICAL", "HIGH", "NORMAL", "LOW")
                )
            )
        ),
        HeliosToolSpec(
            name = "helios.query_field",
            description = "Query Ring 1 Cleared Memory using 8D Gaussian splat semantic relevance.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Semantic search query")
            )
        ),
        HeliosToolSpec(
            name = "artifact.share",
            description = "Verify BLAKE3 integrity of an artifact and launch the Android native ShareSheet via FileProvider.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "Artifact path e.g. /workspace/artifacts/report.csv")
            )
        ),
        HeliosToolSpec(
            name = "shop.audit_drawer",
            description = "Run Gemini 4 Vision drawer tool audit on a staged photo keyframe and merge rows into /workspace/artifacts/tool_audit.csv.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("stagedPath", ToolParamType.STRING, "Path to staged keyframe image in /workspace/staging/"),
                HeliosToolParam("bayOrBoxId", ToolParamType.STRING, "Bay or toolbox ID e.g. Bay-1", required = false),
                HeliosToolParam("drawerNumber", ToolParamType.STRING, "Drawer label e.g. D1", required = false)
            )
        ),
        HeliosToolSpec(
            name = "shop.diff_lost_report",
            description = "Compare pinned Morning R1 Baseline against current tool_audit.csv to generate /workspace/artifacts/tool_lost_report.csv.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "artcraft_estimate_image_cost",
            description = "Estimate ArtCraft image generation credit cost before running a craft job.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("model", ToolParamType.STRING, "Model id e.g. artcraft-studio-gen2", required = false),
                HeliosToolParam("resolution", ToolParamType.STRING, "Resolution e.g. 1024x1024", required = false),
                HeliosToolParam("count", ToolParamType.INTEGER, "Number of images", required = false)
            )
        ),
        HeliosToolSpec(
            name = "artcraft_estimate_video_cost",
            description = "Estimate StoryTold / ArtCraft video generation credit cost before running a video job.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("model", ToolParamType.STRING, "Model id e.g. storytold-hyperframes-v2", required = false),
                HeliosToolParam("durationSec", ToolParamType.INTEGER, "Duration in seconds", required = false),
                HeliosToolParam("resolution", ToolParamType.STRING, "Resolution e.g. 1080p", required = false)
            )
        ),
        HeliosToolSpec(
            name = "artcraft_list_video_models",
            description = "List available headless ArtCraft & StoryTold video generation models.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "artcraft_generate_image",
            description = "Generate an image via Headless ArtCraft MCP (always estimate cost first; pre-spend gate triggers if >= 20 credits).",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("name", ToolParamType.STRING, "Deliverable title"),
                HeliosToolParam("prompt", ToolParamType.STRING, "Visual generation prompt"),
                HeliosToolParam("model", ToolParamType.STRING, "Model id e.g. artcraft-studio-gen2", required = false)
            )
        ),
        HeliosToolSpec(
            name = "artcraft_generate_video",
            description = "Generate a video via Headless StoryTold / ArtCraft MCP.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("name", ToolParamType.STRING, "Deliverable title"),
                HeliosToolParam("prompt", ToolParamType.STRING, "Video generation prompt"),
                HeliosToolParam("model", ToolParamType.STRING, "Model id e.g. storytold-hyperframes-v2", required = false),
                HeliosToolParam("durationSec", ToolParamType.INTEGER, "Clip duration in seconds", required = false)
            )
        ),
        HeliosToolSpec(
            name = "twin.rehearse_trajectory",
            description = "Run a deterministic 500ms Monte Carlo safety gate across K Halton-jittered futures with NaN/Inf armor before physical actuation.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("jointAnglesCsv", ToolParamType.STRING, "Comma-separated target joint angles in deg e.g. 22,-28,46,-15,10", required = false),
                HeliosToolParam("payloadKg", ToolParamType.STRING, "Payload mass in kg e.g. 0.85", required = false),
                HeliosToolParam("injectFault", ToolParamType.BOOLEAN, "Inject synthetic NaN/collision fault for safety test", required = false)
            )
        ),
        HeliosToolSpec(
            name = "twin.get_telemetry",
            description = "Read current Digital Twin kinematics, peak torque, and latest CVaR safety verdict.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "computer.search_files",
            description = "Search filenames and UTF-8 text contents inside /workspace, /state, or /mounts without triggering shell execution.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Filename substring or grep text query"),
                HeliosToolParam("path", ToolParamType.STRING, "Base directory e.g. /workspace", required = false)
            )
        ),
        HeliosToolSpec(
            name = "skill.list",
            description = "List all installed SKILL.md and Gem protocols in the Helios Skill Registry.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "skill.read",
            description = "Read the full SKILL.md instructions, allowed tools, and reference files for an installed skill.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("skill", ToolParamType.STRING, "Skill id or name e.g. shop-tool-audit")
            )
        ),
        HeliosToolSpec(
            name = "ollama.list_models",
            description = "List all registered Local, Ollama Cloud, and Gemini specialist tubes, optionally probing live /api/tags.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("probeLive", ToolParamType.BOOLEAN, "Set true to probe Local and Cloud Ollama /api/tags live", required = false)
            )
        ),
        HeliosToolSpec(
            name = "twin.send_mujoco",
            description = "Run the 500ms Monte Carlo safety gate first and, if CVaR < 5%, dispatch 6-DOF SO-ARM101 waypoints over the cloud or auto-discovered MuJoCo WebSocket bridge.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam("jointAnglesCsv", ToolParamType.STRING, "Comma-separated target joint angles in deg e.g. 15,-25,40,-15,10,20"),
                HeliosToolParam("payloadKg", ToolParamType.STRING, "Payload mass in kg e.g. 0.50", required = false)
            )
        ),
        HeliosToolSpec(
            name = "body.sense",
            description = "Sense the active HeliosBody (Physarum Canvas Creature) pose, velocity, 6 DiffusiveSynapse tendrils, and Ring 1 Tri-Merkle snapshot (Tier 4 read-only safe when maxMutations = 0).",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("limit", ToolParamType.INTEGER, "Optional number of recent Ring-1 body snapshots to summarize (default 1)", required = false)
            )
        ),
        HeliosToolSpec(
            name = "body.act",
            description = "Drive the active HeliosBody (Physarum Canvas Creature) inside the 2D normalized arena [-0.90, 0.90], enforced by CapabilityLease (blocked if Tier 4 maxMutations = 0) and BodySafetyGate.",
            isReadOnly = false,
            params = listOf(
                HeliosToolParam(
                    "actionKind",
                    ToolParamType.ENUM,
                    "Physarum action mode",
                    required = false,
                    enumValues = listOf("MOVE_TOWARD", "FORAGE_PULSE", "STRESS_NOISE_PULSE", "REST")
                ),
                HeliosToolParam("targetX", ToolParamType.STRING, "Normalized 2D arena target X in [-0.90, 0.90] e.g. 0.55"),
                HeliosToolParam("targetY", ToolParamType.STRING, "Normalized 2D arena target Y in [-0.90, 0.90] e.g. -0.30"),
                HeliosToolParam("fluxQ", ToolParamType.STRING, "Metabolic flux intensity (default 1.45, max 6.0)", required = false),
                HeliosToolParam("verifiedGroundTruth", ToolParamType.BOOLEAN, "True for verified foraging, false for noisy stress flux (default true)", required = false)
            )
        ),
        HeliosToolSpec(
            name = "device.telemetry",
            description = "Read live Android hardware proprioception (battery, thermal state, RAM, storage, network) and PrimitiveActionGraph.",
            isReadOnly = true
        ),
        HeliosToolSpec(
            name = "web.search",
            description = "Run live web search via Ollama Cloud (/api/web_search) or Gemini Search grounding; results are quarantined in Ring 0 before promotion.",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Search query string"),
                HeliosToolParam("max_results", ToolParamType.INTEGER, "Max search results (1..10, default 5)", required = false)
            )
        ),
        HeliosToolSpec(
            name = "web.fetch",
            description = "Fetch clean text/links from a live web URL into a zero-write Ring 0 Quarantine island (via Ollama /api/web_fetch or Gemini URL context).",
            isReadOnly = true,
            params = listOf(
                HeliosToolParam("url", ToolParamType.STRING, "Exact HTTP/HTTPS URL to fetch")
            )
        )
    )

    private val googleTools: List<HeliosToolSpec> = listOf(
        HeliosToolSpec(
            name = "google.drive.search",
            description = "Search Google Drive files by name.",
            isReadOnly = true,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Filename substring to search for", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.drive.read",
            description = "Read text content of a Google Drive file.",
            isReadOnly = true,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("fileId", ToolParamType.STRING, "Google Drive file ID"),
                HeliosToolParam("mimeType", ToolParamType.STRING, "MIME type of the file", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.drive.fetch_asset",
            description = "Search and download an image/video from Google Drive into /workspace/staging/.",
            isReadOnly = false,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Asset name query", required = false),
                HeliosToolParam("mimePrefix", ToolParamType.STRING, "MIME prefix e.g. image/ or video/", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.drive.convert_sheet",
            description = "Multipart upload a CSV from /workspace/artifacts/ and convert it into a live Google Sheet.",
            isReadOnly = false,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "CSV virtual path"),
                HeliosToolParam("title", ToolParamType.STRING, "Google Sheet title", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.drive.convert_doc",
            description = "Multipart upload Markdown/HTML and convert it into a live Google Doc.",
            isReadOnly = false,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("path", ToolParamType.STRING, "Markdown or HTML virtual path"),
                HeliosToolParam("title", ToolParamType.STRING, "Google Doc title", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.gmail.list",
            description = "List recent Gmail messages matching a query.",
            isReadOnly = true,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Gmail search query e.g. is:unread", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.gmail.search_and_fetch",
            description = "Coarse-grained inbox sweep: search Gmail and fetch headers + full/body previews for up to 25 messages in 1 call.",
            isReadOnly = true,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("query", ToolParamType.STRING, "Gmail query e.g. is:unread newer_than:2d", required = false),
                HeliosToolParam("max_results", ToolParamType.INTEGER, "Max emails to fetch (1..25, default 15)", required = false)
            )
        ),
        HeliosToolSpec(
            name = "google.gmail.draft",
            description = "Create a Gmail draft message (requires operator approval).",
            isReadOnly = false,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("to", ToolParamType.STRING, "Recipient email address"),
                HeliosToolParam("subject", ToolParamType.STRING, "Email subject"),
                HeliosToolParam("body", ToolParamType.STRING, "Email plain text body")
            )
        ),
        HeliosToolSpec(
            name = "google.calendar.list",
            description = "List upcoming primary Google Calendar events.",
            isReadOnly = true,
            requiresGoogleAuth = true
        ),
        HeliosToolSpec(
            name = "google.calendar.create",
            description = "Create a Google Calendar event (requires operator approval).",
            isReadOnly = false,
            requiresGoogleAuth = true,
            params = listOf(
                HeliosToolParam("summary", ToolParamType.STRING, "Event title/summary"),
                HeliosToolParam("startIso", ToolParamType.STRING, "ISO-8601 start timestamp"),
                HeliosToolParam("endIso", ToolParamType.STRING, "ISO-8601 end timestamp"),
                HeliosToolParam("description", ToolParamType.STRING, "Optional event notes", required = false)
            )
        )
    )

    private val readOnlySet: Set<String> = (coreTools + googleTools)
        .filter { it.isReadOnly }
        .map { it.name }
        .toSet()

    fun activeToolSpecs(googleConnected: Boolean): List<HeliosToolSpec> =
        if (googleConnected) coreTools + googleTools else coreTools

    fun isReadOnlyTool(toolName: String): Boolean =
        normalizeToolName(toolName) in readOnlySet

    /**
     * Normalizes underscore/dot function names (e.g. `computer_read_file` -> `computer.read_file`)
     * so both strict OpenAI/Gemini underscore identifiers and Helios dot notation map cleanly.
     */
    fun normalizeToolName(rawName: String): String {
        val trimmed = rawName.trim()
        val byExact = (coreTools + googleTools).firstOrNull { it.name == trimmed }
        if (byExact != null) return byExact.name
        return when (trimmed) {
            "computer_read_file" -> "computer.read_file"
            "computer_read_batch", "fs_read_batch", "fs.read_batch" -> "computer.read_batch"
            "computer_list_dir" -> "computer.list_dir"
            "computer_write_file" -> "computer.write_file"
            "computer_mkdir" -> "computer.mkdir"
            "computer_exec" -> "computer.exec"
            "audit_probe_endpoints" -> "audit.probe_endpoints"
            "task_list" -> "task.list"
            "task_create" -> "task.create"
            "helios_query_field" -> "helios.query_field"
            "artifact_share" -> "artifact.share"
            "artifact_open" -> "artifact.open"
            "shop_audit_drawer" -> "shop.audit_drawer"
            "shop_diff_lost_report" -> "shop.diff_lost_report"
            "google_drive_search" -> "google.drive.search"
            "google_drive_read" -> "google.drive.read"
            "google_drive_fetch_asset" -> "google.drive.fetch_asset"
            "google_drive_convert_sheet" -> "google.drive.convert_sheet"
            "google_drive_convert_doc" -> "google.drive.convert_doc"
            "google_gmail_list" -> "google.gmail.list"
            "google_gmail_search_and_fetch", "gmail.search_and_fetch" -> "google.gmail.search_and_fetch"
            "google_gmail_draft" -> "google.gmail.draft"
            "google_calendar_list" -> "google.calendar.list"
            "google_calendar_create" -> "google.calendar.create"
            "twin_rehearse_trajectory" -> "twin.rehearse_trajectory"
            "twin_get_telemetry" -> "twin.get_telemetry"
            "twin_send_mujoco" -> "twin.send_mujoco"
            "body_sense" -> "body.sense"
            "body_act" -> "body.act"
            "computer_search_files" -> "computer.search_files"
            "skill_list" -> "skill.list"
            "skill_read" -> "skill.read"
            "ollama_list_models" -> "ollama.list_models"
            "device_telemetry" -> "device.telemetry"
            "web_search" -> "web.search"
            "web_fetch", "web_read", "web.read" -> "web.fetch"
            else -> trimmed
        }
    }

    fun wireFunctionName(canonicalName: String): String =
        canonicalName.replace('.', '_')

    fun toOllamaToolsJson(googleConnected: Boolean): JSONArray {
        val arr = JSONArray()
        for (spec in activeToolSpecs(googleConnected)) {
            val props = JSONObject()
            val required = JSONArray()
            for (p in spec.params) {
                val pObj = JSONObject().apply {
                    put(
                        "type",
                        when (p.type) {
                            ToolParamType.INTEGER -> "integer"
                            ToolParamType.BOOLEAN -> "boolean"
                            ToolParamType.STRING_ARRAY -> "array"
                            ToolParamType.STRING, ToolParamType.ENUM -> "string"
                        }
                    )
                    if (p.type == ToolParamType.STRING_ARRAY) {
                        put("items", JSONObject().apply { put("type", "string") })
                    }
                    put("description", p.description)
                    if (p.enumValues.isNotEmpty()) {
                        put("enum", JSONArray(p.enumValues))
                    }
                }
                props.put(p.name, pObj)
                if (p.required) required.put(p.name)
            }
            val fnObj = JSONObject().apply {
                put("name", spec.name)
                put("description", spec.description)
                put(
                    "parameters",
                    JSONObject().apply {
                        put("type", "object")
                        put("properties", props)
                        if (required.length() > 0) put("required", required)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("type", "function")
                    put("function", fnObj)
                }
            )
        }
        return arr
    }

    fun toFirebaseTool(googleConnected: Boolean): Tool {
        val declarations = activeToolSpecs(googleConnected).map { spec ->
            val paramsMap = spec.params.associate { p ->
                val schema = when (p.type) {
                    ToolParamType.INTEGER -> Schema.integer(p.description)
                    ToolParamType.BOOLEAN -> Schema.boolean(p.description)
                    ToolParamType.STRING_ARRAY -> Schema.array(
                        items = Schema.string("Virtual file path"),
                        description = p.description
                    )
                    ToolParamType.ENUM -> Schema.enumeration(p.enumValues, p.description)
                    ToolParamType.STRING -> Schema.string(p.description)
                }
                p.name to schema
            }
            val optional = spec.params.filter { !it.required }.map { it.name }
            FunctionDeclaration(
                name = wireFunctionName(spec.name),
                description = spec.description,
                parameters = paramsMap,
                optionalParameters = optional
            )
        }
        return Tool.functionDeclarations(declarations)
    }
}
