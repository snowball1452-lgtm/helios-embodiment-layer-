package com.example.helios.computer

import com.example.helios.data.ComputerLogEntity
import com.example.helios.data.ComputerTargetMode
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliosSettings
import com.example.helios.data.HeliocentricStore
import com.example.helios.security.CapabilityLease
import com.example.helios.security.CapabilityLeaseGuard
import com.example.helios.substrate.Blake3
import com.example.helios.substrate.BlobModality
import com.example.helios.substrate.GaussianSplat8D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ShellExecResult(
    val output: String,
    val exitCode: Int,
    val cwd: String,
    val artifactCid: String? = null,
    val proofHashHex: String? = null,
    val verifiedOnDisk: Boolean = false
)

data class WorkspaceScanReport(
    val fileCount: Int,
    val totalBytes: Long,
    val rootDigestHex: String,
    val artifactCid: String,
    val triadSealHex: String,
    val fileLines: List<String>
)

/**
 * Layer 3 Closed-Loop Computer Engine for Helios Agent.
 * Executes commands against the On-Device Private AgentFileSystem or Remote Bridge,
 * enforces CapabilityLeases, verifies disk state with MotorProofVerifier (BLAKE3 PoW),
 * and seals receipts into the Helios 4-Ring substrate.
 */
class AgentComputerEngine(
    val fileSystem: AgentFileSystem,
    val remoteBridge: RemoteComputerBridge,
    private val dao: HeliosDao,
    private val store: HeliocentricStore
) {
    val proofVerifier = MotorProofVerifier(fileSystem)
    val logsFlow: Flow<List<ComputerLogEntity>> = dao.observeComputerLogs()

    suspend fun scanWorkspaceWithBlake3(islandId: String = "inspect-workspace"): WorkspaceScanReport =
        withContext(Dispatchers.IO) {
            val base = fileSystem.workspaceDir
            val files = base.walkTopDown()
                .filter { it.isFile }
                .sortedBy { it.canonicalPath }
                .toList()

            val lines = mutableListOf<String>()
            var totalBytes = 0L
            val hasher = Blake3.Hasher().update("HELIOS_WORKSPACE_SCAN_V1")

            for (f in files) {
                val bytes = f.readBytes()
                totalBytes += bytes.size
                val digest = Blake3.toHex(Blake3.hash(bytes))
                val vPath = fileSystem.toVirtualPath(f)
                hasher.update(vPath).update(digest)
                lines += "$vPath  (${bytes.size}B)  blake3:${digest.take(14)}"
            }

            val rootDigest = Blake3.toHex(hasher.finalizeBytes())
            val payloadText = buildString {
                appendLine("# Helios Workspace BLAKE3 Scan")
                appendLine("Files: ${files.size} | Total: $totalBytes B | Root Digest: $rootDigest")
                lines.forEach { appendLine(it) }
            }

            val receipt = store.ingestBlob(
                payload = payloadText.toByteArray(Charsets.UTF_8),
                modality = BlobModality.ToolArtifact,
                originIslandId = islandId,
                parentCids = emptyList(),
                splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(payloadText), 0.35f),
                trustedInternal = true
            )

            dao.insertComputerLog(
                ComputerLogEntity(
                    targetMode = ComputerTargetMode.LOCAL_SANDBOX.name,
                    command = "inspect_workspace --blake3",
                    output = "${files.size} files hashed (${totalBytes}B) · root:${rootDigest.take(16)}",
                    exitCode = 0,
                    cwd = "/workspace",
                    timestampMs = System.currentTimeMillis(),
                    artifactCid = receipt.envelope.cid,
                    proofHashHex = rootDigest.take(16),
                    verifiedOnDisk = true
                )
            )

            WorkspaceScanReport(
                fileCount = files.size,
                totalBytes = totalBytes,
                rootDigestHex = rootDigest,
                artifactCid = receipt.envelope.cid,
                triadSealHex = receipt.vertex.triadSealHex,
                fileLines = lines
            )
        }

    suspend fun executeCommand(
        rawCommand: String,
        settings: HeliosSettings,
        islandId: String = "computer-console",
        lease: CapabilityLease? = null
    ): ShellExecResult {
        if (lease != null) {
            CapabilityLeaseGuard.assertActive(lease)
        }
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) {
            return ShellExecResult("", 0, fileSystem.getCurrentVirtualPath())
        }

        if (settings.computerMode == ComputerTargetMode.REMOTE_BRIDGE) {
            return executeRemote(cmd, settings, islandId)
        }

        return executeLocalSandbox(cmd, islandId, lease)
    }

    private suspend fun executeRemote(
        cmd: String,
        settings: HeliosSettings,
        islandId: String
    ): ShellExecResult {
        val startMs = System.currentTimeMillis()
        val preHash = proofVerifier.capturePreHash(null)
        val result = try {
            val res = remoteBridge.exec(settings.remoteBridgeUrl, settings.remoteBridgeToken, cmd)
            val combined = buildString {
                if (res.stdout.isNotBlank()) append(res.stdout.trimEnd())
                if (res.stderr.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("[stderr] ").append(res.stderr.trimEnd())
                }
            }.ifBlank { "(exit ${res.exitCode})" }

            val receipt = store.ingestBlob(
                payload = "$cmd\n---\n$combined".toByteArray(Charsets.UTF_8),
                modality = BlobModality.ToolArtifact,
                originIslandId = islandId,
                parentCids = emptyList(),
                splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(cmd), 0.55f),
                trustedInternal = false // Remote bridge output enters Ring 0 Quarantine first!
            )
            val pow = proofVerifier.verifyGenericMotorOutput(
                toolName = "remote.exec",
                primitiveSummary = "REMOTE_EXEC($cmd)",
                preHashHex = preHash,
                outputText = combined,
                succeeded = res.exitCode == 0,
                startMs = startMs
            )

            ShellExecResult(
                output = combined,
                exitCode = res.exitCode,
                cwd = res.cwd,
                artifactCid = receipt.envelope.cid,
                proofHashHex = pow.postStateHashHex,
                verifiedOnDisk = pow.proofVerified
            )
        } catch (e: Exception) {
            ShellExecResult("Remote bridge error: ${e.localizedMessage}", 1, "remote", null, preHash, false)
        }

        dao.insertComputerLog(
            ComputerLogEntity(
                targetMode = ComputerTargetMode.REMOTE_BRIDGE.name,
                command = cmd,
                output = result.output,
                exitCode = result.exitCode,
                cwd = result.cwd,
                timestampMs = System.currentTimeMillis(),
                artifactCid = result.artifactCid,
                proofHashHex = result.proofHashHex,
                verifiedOnDisk = result.verifiedOnDisk
            )
        )
        return result
    }

    private suspend fun executeLocalSandbox(
        cmd: String,
        islandId: String,
        lease: CapabilityLease?
    ): ShellExecResult {
        val startMs = System.currentTimeMillis()
        val tokens = tokenizeArgs(cmd)
        if (tokens.isEmpty()) {
            return ShellExecResult("", 0, fileSystem.getCurrentVirtualPath())
        }

        val op = tokens[0]
        val args = tokens.drop(1)
        val candidatePath = when (op) {
            "cd", "ls", "mkdir", "touch", "cat", "head", "tail", "write", "append", "rm", "wc", "sha256", "blake3", "json" ->
                args.firstOrNull()
            "mv", "cp" -> args.getOrNull(1) ?: args.firstOrNull()
            else -> null
        }
        val preHash = proofVerifier.capturePreHash(candidatePath)
        var exitCode = 0

        val output = try {
            if (lease != null && !candidatePath.isNullOrBlank()) {
                val resolvedVPath = fileSystem.toVirtualPath(fileSystem.resolvePath(candidatePath))
                CapabilityLeaseGuard.validatePathAllowed(lease, resolvedVPath)
            }
            when (op) {
                "help" -> """
                    Helios Sandbox Shell Commands:
                      pwd, cd <dir>, ls [dir], mkdir <dir>, touch <file>
                      cat <file>, head <file> [n], tail <file> [n]
                      write <file> <text...>, append <file> <text...>
                      rm <path>, mv <src> <dst>, cp <src> <dst>
                      find [pattern], grep <pattern> [path], wc <file>
                      env, export KEY=VAL, unset KEY, state [get|set k v]
                      sha256 <file>, blake3 <file>, json <file>, calc <expr>
                      echo <text...>, date, whoami, uname, clear
                """.trimIndent()

                "clear" -> {
                    dao.clearComputerLogs()
                    return ShellExecResult("", 0, fileSystem.getCurrentVirtualPath())
                }

                "pwd" -> fileSystem.getCurrentVirtualPath()

                "cd" -> {
                    val target = args.firstOrNull() ?: "/workspace"
                    fileSystem.setCurrentVirtualPath(target)
                }

                "ls" -> {
                    val target = args.firstOrNull() ?: fileSystem.getCurrentVirtualPath()
                    val entries = fileSystem.listDirectory(target)
                    if (entries.isEmpty()) "(empty directory)"
                    else entries.joinToString("\n") { e ->
                        val type = if (e.isDirectory) "dir " else "file"
                        val size = if (e.isDirectory) "${e.sizeBytes} items" else "${e.sizeBytes} B"
                        "$type  ${size.padEnd(10)}  ${e.name}"
                    }
                }

                "mkdir" -> {
                    val path = args.firstOrNull() ?: error("Usage: mkdir <dir>")
                    "Created ${fileSystem.createDirectory(path)}"
                }

                "touch" -> {
                    val path = args.firstOrNull() ?: error("Usage: touch <file>")
                    val resolved = fileSystem.resolvePath(path)
                    if (!resolved.exists()) {
                        fileSystem.writeFile(path, "")
                    } else {
                        resolved.setLastModified(System.currentTimeMillis())
                    }
                    "Touched ${fileSystem.toVirtualPath(resolved)}"
                }

                "cat" -> {
                    val path = args.firstOrNull() ?: error("Usage: cat <file>")
                    fileSystem.readFile(path)
                }

                "head" -> {
                    val path = args.firstOrNull() ?: error("Usage: head <file> [lines]")
                    val n = args.getOrNull(1)?.toIntOrNull() ?: 10
                    fileSystem.readFile(path).lines().take(n).joinToString("\n")
                }

                "tail" -> {
                    val path = args.firstOrNull() ?: error("Usage: tail <file> [lines]")
                    val n = args.getOrNull(1)?.toIntOrNull() ?: 10
                    val lines = fileSystem.readFile(path).lines()
                    lines.takeLast(n).joinToString("\n")
                }

                "write" -> {
                    val path = args.firstOrNull() ?: error("Usage: write <file> <content>")
                    val text = args.drop(1).joinToString(" ")
                    val written = fileSystem.writeFile(path, text + if (text.endsWith("\n")) "" else "\n", append = false)
                    "Wrote ${text.length} chars to $written"
                }

                "append" -> {
                    val path = args.firstOrNull() ?: error("Usage: append <file> <content>")
                    val text = args.drop(1).joinToString(" ")
                    val written = fileSystem.writeFile(path, text + "\n", append = true)
                    "Appended ${text.length} chars to $written"
                }

                "rm" -> {
                    val path = args.firstOrNull() ?: error("Usage: rm <path>")
                    val ok = fileSystem.deletePath(path, recursive = true)
                    if (ok) "Removed $path" else {
                        exitCode = 1
                        "Not found: $path"
                    }
                }

                "mv" -> {
                    if (args.size < 2) error("Usage: mv <src> <dst>")
                    "Moved to ${fileSystem.movePath(args[0], args[1])}"
                }

                "cp" -> {
                    if (args.size < 2) error("Usage: cp <src> <dst>")
                    "Copied to ${fileSystem.copyPath(args[0], args[1])}"
                }

                "find" -> {
                    val pattern = args.firstOrNull() ?: ""
                    val hits = fileSystem.findFiles(fileSystem.getCurrentVirtualPath(), pattern)
                    if (hits.isEmpty()) "(no matches)" else hits.joinToString("\n")
                }

                "grep" -> {
                    val pattern = args.firstOrNull() ?: error("Usage: grep <pattern> [path]")
                    val target = args.getOrNull(1) ?: fileSystem.getCurrentVirtualPath()
                    val hits = fileSystem.grep(pattern, target)
                    if (hits.isEmpty()) "(no matches)" else hits.joinToString("\n")
                }

                "wc" -> {
                    val path = args.firstOrNull() ?: error("Usage: wc <file>")
                    val text = fileSystem.readFile(path)
                    val lines = text.lines().size
                    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size
                    val bytes = text.toByteArray(Charsets.UTF_8).size
                    "$lines lines, $words words, $bytes bytes ($path)"
                }

                "env" -> {
                    fileSystem.getEnvMap().entries.joinToString("\n") { "${it.key}=${it.value}" }
                }

                "export" -> {
                    val assignment = args.firstOrNull() ?: error("Usage: export KEY=VALUE")
                    val eqIdx = assignment.indexOf('=')
                    require(eqIdx > 0) { "Usage: export KEY=VALUE" }
                    val k = assignment.substring(0, eqIdx).trim()
                    val v = assignment.substring(eqIdx + 1)
                    fileSystem.setEnvVar(k, v)
                    "$k=$v"
                }

                "unset" -> {
                    val k = args.firstOrNull() ?: error("Usage: unset KEY")
                    fileSystem.setEnvVar(k, null)
                    "Unset $k"
                }

                "state" -> {
                    when (args.firstOrNull()) {
                        "set" -> {
                            if (args.size < 3) error("Usage: state set <key> <value>")
                            fileSystem.saveAgentStateKey(args[1], args.drop(2).joinToString(" "))
                            "Persisted state[${args[1]}]"
                        }
                        else -> fileSystem.loadAgentState().toString(2)
                    }
                }

                "sha256" -> {
                    val path = args.firstOrNull() ?: error("Usage: sha256 <file>")
                    "${fileSystem.digestSha256(path)}  $path"
                }

                "blake3" -> {
                    val path = args.firstOrNull() ?: error("Usage: blake3 <file>")
                    "${fileSystem.digestBlake3(path)}  $path"
                }

                "json" -> {
                    val path = args.firstOrNull() ?: error("Usage: json <file>")
                    JSONObject(fileSystem.readFile(path)).toString(2)
                }

                "calc" -> {
                    val expr = args.joinToString(" ")
                    evalArithmetic(expr).toString()
                }

                "echo" -> args.joinToString(" ")
                "date" -> SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
                "whoami" -> fileSystem.getEnvMap()["USER"] ?: "helios"
                "uname" -> "HeliosSandboxOS 1.0 (Android Kotlin Substrate / Isolated FS)"

                else -> {
                    exitCode = 127
                    "helios-sh: command not found: $op (type 'help')"
                }
            }
        } catch (e: Exception) {
            exitCode = 1
            "Error: ${e.message ?: e.javaClass.simpleName}"
        }

        val cwd = fileSystem.getCurrentVirtualPath()
        val pow = proofVerifier.verifyGenericMotorOutput(
            toolName = "computer.exec",
            primitiveSummary = "EXEC($op)",
            preHashHex = preHash,
            outputText = output,
            succeeded = exitCode == 0,
            startMs = startMs
        )
        val receipt = store.ingestBlob(
            payload = "$ $cmd\n$output\n[pow:${pow.postStateHashHex}]".toByteArray(Charsets.UTF_8),
            modality = BlobModality.ToolArtifact,
            originIslandId = islandId,
            parentCids = emptyList(),
            splat = GaussianSplat8D.fromSigma(GaussianSplat8D.projectTextToMu8D(cmd), 0.5f),
            trustedInternal = exitCode == 0
        )

        dao.insertComputerLog(
            ComputerLogEntity(
                targetMode = ComputerTargetMode.LOCAL_SANDBOX.name,
                command = cmd,
                output = output,
                exitCode = exitCode,
                cwd = cwd,
                timestampMs = System.currentTimeMillis(),
                artifactCid = receipt.envelope.cid,
                proofHashHex = pow.postStateHashHex,
                verifiedOnDisk = pow.proofVerified
            )
        )

        return ShellExecResult(
            output = output,
            exitCode = exitCode,
            cwd = cwd,
            artifactCid = receipt.envelope.cid,
            proofHashHex = pow.postStateHashHex,
            verifiedOnDisk = pow.proofVerified
        )
    }

    private fun tokenizeArgs(input: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c.isWhitespace() && !inSingle && !inDouble -> {
                    if (current.isNotEmpty()) {
                        out += current.toString()
                        current.clear()
                    }
                }
                else -> current.append(c)
            }
            i++
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }

    private fun evalArithmetic(expr: String): Double {
        val clean = expr.replace(" ", "")
        require(clean.isNotEmpty()) { "Empty expression" }
        var pos = 0

        return object {
            fun expr(): Double {
                var v = term()
                while (pos < clean.length && (clean[pos] == '+' || clean[pos] == '-')) {
                    val op = clean[pos++]
                    val r = term()
                    v = if (op == '+') v + r else v - r
                }
                return v
            }

            fun term(): Double {
                var v = factor()
                while (pos < clean.length && (clean[pos] == '*' || clean[pos] == '/')) {
                    val op = clean[pos++]
                    val r = factor()
                    v = if (op == '*') v * r else v / r
                }
                return v
            }

            fun factor(): Double {
                if (pos < clean.length && clean[pos] == '(') {
                    pos++
                    val v = expr()
                    require(pos < clean.length && clean[pos] == ')') { "Missing ')'" }
                    pos++
                    return v
                }
                val start = pos
                if (pos < clean.length && (clean[pos] == '-' || clean[pos] == '+')) pos++
                while (pos < clean.length && (clean[pos].isDigit() || clean[pos] == '.')) pos++
                return clean.substring(start, pos).toDouble()
            }
        }.expr()
    }
}
