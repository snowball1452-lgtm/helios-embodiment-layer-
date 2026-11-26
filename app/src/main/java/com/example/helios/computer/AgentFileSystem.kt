package com.example.helios.computer

import android.content.Context
import com.example.helios.substrate.Blake3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class AgentFileEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

/**
 * Dedicated, strictly isolated file system accessible only to Helios Agent.
 * Rooted inside app-private `filesDir/helios_computer` with canonical path-jail enforcement.
 */
class AgentFileSystem(context: Context) {
    val rootDir: File = File(context.filesDir, "helios_computer").apply { mkdirs() }
    val workspaceDir: File = File(rootDir, "workspace").apply { mkdirs() }
    val stateDir: File = File(rootDir, "state").apply { mkdirs() }
    val mountsDir: File = File(rootDir, "mounts").apply { mkdirs() }

    private val _currentDirFlow = MutableStateFlow("/workspace")
    val currentDirFlow: StateFlow<String> = _currentDirFlow.asStateFlow()

    private val _filesRevision = MutableStateFlow(0L)
    val filesRevision: StateFlow<Long> = _filesRevision.asStateFlow()

    init {
        ensureBootstrapDirectories()
    }

    private fun ensureBootstrapDirectories() {
        File(workspaceDir, "inbox").mkdirs()
        File(workspaceDir, "notes").mkdirs()
        File(workspaceDir, "scripts").mkdirs()
        File(workspaceDir, "artifacts").mkdirs()
        File(workspaceDir, "staging").mkdirs()
        File(workspaceDir, "models").mkdirs()
        File(workspaceDir, "skills").mkdirs()
        val readme = File(workspaceDir, "README.md")
        if (!readme.exists()) {
            readme.writeText(
                """
                # Helios Agent Private Computer

                Isolated workspace inside app-private storage (`filesDir/helios_computer`).
                - `/workspace` : Persistent agent & user workspace files
                - `/state`     : Persisted agent state snapshots and environment variables
                - `/mounts`    : Staged Google Drive, Gmail, and Calendar layer exports
                """.trimIndent() + "\n"
            )
        }
        val stateFile = File(stateDir, "agent_state.json")
        if (!stateFile.exists()) {
            stateFile.writeText(
                JSONObject().apply {
                    put("cwd", "/workspace")
                    put("env", JSONObject().apply {
                        put("USER", "helios")
                        put("HOME", "/workspace")
                        put("SHELL", "helios-sh")
                    })
                }.toString(2)
            )
        }
    }

    fun getCurrentVirtualPath(): String = _currentDirFlow.value

    fun setCurrentVirtualPath(virtualPath: String): String {
        val resolved = resolvePath(virtualPath)
        require(resolved.exists() && resolved.isDirectory) { "Not a directory: $virtualPath" }
        val normalized = toVirtualPath(resolved)
        _currentDirFlow.value = normalized
        saveAgentStateKey("cwd", normalized)
        return normalized
    }

    /**
     * Resolves a virtual path (relative to cwd or rooted at /) strictly inside [rootDir].
     * Throws SecurityException on any path-traversal escape attempt.
     */
    fun resolvePath(rawPath: String, baseVirtualDir: String = _currentDirFlow.value): File {
        val trimmed = rawPath.trim().ifEmpty { "." }
        val combined = when {
            trimmed == "~" -> "/workspace"
            trimmed.startsWith("~/") -> "/workspace/" + trimmed.removePrefix("~/")
            trimmed.startsWith("/") -> trimmed
            else -> "$baseVirtualDir/$trimmed"
        }
        val rootCanonical = rootDir.canonicalFile
        val candidate = File(rootCanonical, combined.removePrefix("/")).canonicalFile
        val rootPath = rootCanonical.path
        if (candidate.path != rootPath && !candidate.path.startsWith("$rootPath${File.separator}")) {
            throw SecurityException("Access denied outside agent filesystem: $rawPath")
        }
        return candidate
    }

    fun toVirtualPath(file: File): String {
        val rootPath = rootDir.canonicalPath
        val targetPath = file.canonicalPath
        if (targetPath == rootPath) return "/"
        return "/" + targetPath.removePrefix(rootPath).trimStart(File.separatorChar)
            .replace(File.separatorChar, '/')
    }

    suspend fun listDirectory(virtualPath: String = _currentDirFlow.value): List<AgentFileEntry> =
        withContext(Dispatchers.IO) {
            val dir = resolvePath(virtualPath)
            if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
            (dir.listFiles() ?: emptyArray())
                .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                .map { f ->
                    AgentFileEntry(
                        name = f.name,
                        relativePath = toVirtualPath(f),
                        isDirectory = f.isDirectory,
                        sizeBytes = if (f.isDirectory) (f.listFiles()?.size?.toLong() ?: 0L) else f.length(),
                        lastModifiedMs = f.lastModified()
                    )
                }
        }

    suspend fun createDirectory(virtualPath: String): String = withContext(Dispatchers.IO) {
        val target = resolvePath(virtualPath)
        if (!target.exists() && !target.mkdirs()) {
            throw IllegalStateException("Failed to create directory: $virtualPath")
        }
        bumpRevision()
        toVirtualPath(target)
    }

    suspend fun writeFile(virtualPath: String, content: String, append: Boolean = false): String =
        withContext(Dispatchers.IO) {
            val target = resolvePath(virtualPath)
            target.parentFile?.mkdirs()
            if (append && target.exists()) {
                target.appendText(content)
            } else {
                target.writeText(content)
            }
            bumpRevision()
            toVirtualPath(target)
        }

    suspend fun readFile(virtualPath: String): String = withContext(Dispatchers.IO) {
        val target = resolvePath(virtualPath)
        require(target.exists() && target.isFile) { "File not found: $virtualPath" }
        target.readText()
    }

    suspend fun writeBytes(virtualPath: String, bytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val target = resolvePath(virtualPath)
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            bumpRevision()
            toVirtualPath(target)
        }

    suspend fun readBytes(virtualPath: String): ByteArray = withContext(Dispatchers.IO) {
        val target = resolvePath(virtualPath)
        require(target.exists() && target.isFile) { "File not found: $virtualPath" }
        target.readBytes()
    }

    suspend fun deletePath(virtualPath: String, recursive: Boolean = true): Boolean =
        withContext(Dispatchers.IO) {
            val target = resolvePath(virtualPath)
            val vPath = toVirtualPath(target)
            require(vPath != "/" && vPath != "/workspace" && vPath != "/state") {
                "Cannot delete protected root directory: $vPath"
            }
            val ok = if (recursive) target.deleteRecursively() else target.delete()
            if (ok) bumpRevision()
            ok
        }

    suspend fun movePath(srcVirtual: String, dstVirtual: String): String = withContext(Dispatchers.IO) {
        val src = resolvePath(srcVirtual)
        require(src.exists()) { "Source not found: $srcVirtual" }
        var dst = resolvePath(dstVirtual)
        if (dst.exists() && dst.isDirectory) {
            dst = File(dst, src.name)
        }
        dst.parentFile?.mkdirs()
        if (!src.renameTo(dst)) {
            src.copyRecursively(dst, overwrite = true)
            src.deleteRecursively()
        }
        bumpRevision()
        toVirtualPath(dst)
    }

    suspend fun copyPath(srcVirtual: String, dstVirtual: String): String = withContext(Dispatchers.IO) {
        val src = resolvePath(srcVirtual)
        require(src.exists()) { "Source not found: $srcVirtual" }
        var dst = resolvePath(dstVirtual)
        if (dst.exists() && dst.isDirectory) {
            dst = File(dst, src.name)
        }
        dst.parentFile?.mkdirs()
        src.copyRecursively(dst, overwrite = true)
        bumpRevision()
        toVirtualPath(dst)
    }

    suspend fun findFiles(baseVirtual: String, namePattern: String): List<String> =
        withContext(Dispatchers.IO) {
            val base = resolvePath(baseVirtual)
            if (!base.exists()) return@withContext emptyList()
            val query = namePattern.lowercase()
            base.walkTopDown()
                .filter { it != base && (query.isEmpty() || it.name.lowercase().contains(query)) }
                .take(100)
                .map { toVirtualPath(it) }
                .toList()
        }

    suspend fun grep(pattern: String, targetVirtual: String): List<String> =
        withContext(Dispatchers.IO) {
            val target = resolvePath(targetVirtual)
            if (!target.exists()) return@withContext emptyList()
            val hits = mutableListOf<String>()
            val files = if (target.isFile) listOf(target) else {
                target.walkTopDown().filter { it.isFile && it.length() <= 512_000 }.toList()
            }
            for (file in files) {
                val vPath = toVirtualPath(file)
                file.readLines().forEachIndexed { idx, line ->
                    if (line.contains(pattern, ignoreCase = true)) {
                        hits += "$vPath:${idx + 1}: $line"
                        if (hits.size >= 80) return@withContext hits
                    }
                }
            }
            hits
        }

    suspend fun digestSha256(virtualPath: String): String = withContext(Dispatchers.IO) {
        val target = resolvePath(virtualPath)
        require(target.exists() && target.isFile) { "File not found: $virtualPath" }
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(target.readBytes())
        bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun digestBlake3(virtualPath: String): String = withContext(Dispatchers.IO) {
        val target = resolvePath(virtualPath)
        require(target.exists() && target.isFile) { "File not found: $virtualPath" }
        Blake3.toHex(Blake3.hash(target.readBytes()))
    }

    fun loadAgentState(): JSONObject {
        val f = File(stateDir, "agent_state.json")
        return runCatching { JSONObject(f.readText()) }.getOrElse { JSONObject() }
    }

    fun saveAgentStateKey(key: String, value: Any) {
        val f = File(stateDir, "agent_state.json")
        val obj = loadAgentState()
        obj.put(key, value)
        obj.put("updatedAtMs", System.currentTimeMillis())
        f.writeText(obj.toString(2))
        bumpRevision()
    }

    fun getEnvMap(): MutableMap<String, String> {
        val obj = loadAgentState()
        val envObj = obj.optJSONObject("env") ?: JSONObject()
        val map = linkedMapOf<String, String>()
        val keys = envObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = envObj.optString(k, "")
        }
        return map
    }

    fun setEnvVar(key: String, value: String?) {
        val obj = loadAgentState()
        val envObj = obj.optJSONObject("env") ?: JSONObject()
        if (value == null) envObj.remove(key) else envObj.put(key, value)
        obj.put("env", envObj)
        File(stateDir, "agent_state.json").writeText(obj.toString(2))
        bumpRevision()
    }

    private fun bumpRevision() {
        _filesRevision.value += 1L
    }
}
