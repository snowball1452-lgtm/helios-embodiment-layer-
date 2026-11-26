package com.example.helios.agent

import com.example.helios.data.AgentTaskEntity
import com.example.helios.data.HeliosDao
import com.example.helios.data.HeliosSettings
import com.example.helios.data.TaskPriority
import com.example.helios.data.TaskStatus
import com.example.helios.security.CapabilityLease
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Layer 4 Priority-Aware Task Management System.
 * Supports Capability Leases, hard step/token/TTL ceilings, checkpointed Pause & Resume,
 * and strict 5-step capability-leased background system audit jobs.
 */
class TaskManager(
    private val dao: HeliosDao,
    private val islandRunner: SubagentIslandRunner
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val runningJobs = ConcurrentHashMap<String, Job>()

    private val _isQueueRunning = MutableStateFlow(false)
    val isQueueRunning: StateFlow<Boolean> = _isQueueRunning.asStateFlow()

    val tasksFlow: Flow<List<AgentTaskEntity>> = dao.observeAllTasks().map { list ->
        list.sortedWith(
            compareBy<AgentTaskEntity> { statusSortRank(it.status) }
                .thenByDescending { priorityWeight(it.priority) }
                .thenByDescending { it.updatedAtMs }
        )
    }

    suspend fun addTask(
        title: String,
        description: String,
        priority: TaskPriority,
        preferredRoute: String = "AUTO",
        maxSteps: Int = 8,
        tokenBudget: Int = 8000,
        customLease: CapabilityLease? = null
    ): AgentTaskEntity {
        val now = System.currentTimeMillis()
        val id = "tsk-${UUID.randomUUID().toString().take(6)}"
        val lease = customLease ?: CapabilityLease.defaultInteractiveLease(
            ownerId = id,
            maxSteps = maxSteps,
            tokenBudget = tokenBudget
        )
        val task = AgentTaskEntity(
            id = id,
            title = title.trim(),
            description = description.trim().ifBlank { title.trim() },
            priority = priority.name,
            status = TaskStatus.QUEUED.name,
            preferredRoute = preferredRoute,
            maxSteps = lease.maxSteps,
            tokenBudget = lease.tokenBudget,
            leaseJson = lease.toJson().toString(),
            createdAtMs = now,
            updatedAtMs = now
        )
        dao.upsertTask(task)
        return task
    }

    /**
     * Queues and immediately launches a strict 5-step capability-leased background audit task
     * verifying endpoints, Tink Vault status, and workspace BLAKE3 integrity.
     */
    fun scheduleAndRunAuditTaskAsync(settings: HeliosSettings) {
        scope.launch {
            val taskId = "audit-${UUID.randomUUID().toString().take(6)}"
            val auditLease = CapabilityLease.fiveStepAuditLease(ownerId = taskId)
            val task = AgentTaskEntity(
                id = taskId,
                title = "5-Step Endpoint & Workspace Audit",
                description = "Run audit.probe_endpoints under a 5-step capability lease, verify /workspace BLAKE3 integrity, and save a signed audit summary to /workspace/artifacts/audit_receipt.md.",
                priority = TaskPriority.HIGH.name,
                status = TaskStatus.QUEUED.name,
                preferredRoute = "AUTO",
                maxSteps = auditLease.maxSteps,
                tokenBudget = auditLease.tokenBudget,
                leaseJson = auditLease.toJson().toString()
            )
            dao.upsertTask(task)
            executeTaskAsync(task.id, settings)
        }
    }

    suspend fun reprioritizeTask(taskId: String, newPriority: TaskPriority) {
        val existing = dao.getTaskById(taskId) ?: return
        dao.upsertTask(
            existing.copy(
                priority = newPriority.name,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun executeTaskAsync(taskId: String, settings: HeliosSettings, steeringNote: String = "") {
        if (runningJobs[taskId]?.isActive == true) return
        val job = scope.launch {
            runSingleTask(taskId, settings, steeringNote)
        }
        runningJobs[taskId] = job
        job.invokeOnCompletion { runningJobs.remove(taskId) }
    }

    fun runPriorityQueueAsync(settings: HeliosSettings) {
        if (_isQueueRunning.value) return
        scope.launch {
            _isQueueRunning.value = true
            try {
                while (true) {
                    val queued = dao.getQueuedTasks()
                        .sortedWith(
                            compareByDescending<AgentTaskEntity> { priorityWeight(it.priority) }
                                .thenBy { it.createdAtMs }
                        )
                    val next = queued.firstOrNull() ?: break
                    runSingleTask(next.id, settings)
                }
            } finally {
                _isQueueRunning.value = false
            }
        }
    }

    private suspend fun runSingleTask(
        taskId: String,
        settings: HeliosSettings,
        steeringNote: String = ""
    ) {
        val task = dao.getTaskById(taskId) ?: return
        val islandId = "task-island-${task.id}"
        val existingCheckpoint = dao.getCheckpointByKey(task.id)

        var lease = existingCheckpoint?.leaseJson?.let { raw ->
            runCatching { CapabilityLease.fromJson(JSONObject(raw)) }.getOrNull()
        } ?: task.leaseJson?.let { raw ->
            runCatching { CapabilityLease.fromJson(JSONObject(raw)) }.getOrNull()
        } ?: CapabilityLease.defaultInteractiveLease(
            ownerId = task.id,
            maxSteps = task.maxSteps.coerceAtLeast(1),
            tokenBudget = task.tokenBudget.coerceAtLeast(1000),
            ttlMs = settings.defaultWallClockSec * 1000L
        )

        if (existingCheckpoint != null && (steeringNote.isNotBlank() || task.status == TaskStatus.PAUSED_STEERING.name)) {
            lease = lease.copy(
                maxSteps = maxOf(lease.maxSteps, lease.stepsUsed + 3),
                tokenBudget = maxOf(lease.tokenBudget, lease.tokensUsed + 3000),
                expiresAtMs = System.currentTimeMillis() + settings.defaultWallClockSec * 1000L,
                revoked = false
            )
        }

        dao.upsertTask(
            task.copy(
                status = TaskStatus.RUNNING.name,
                assignedIslandId = islandId,
                progress = 0.08f,
                checkpointStage = CheckpointStage.PRE_LLM.name,
                errorMessage = null,
                updatedAtMs = System.currentTimeMillis()
            )
        )

        try {
            val prompt = """
                Execute scheduled agent task [${task.priority}] "${task.title}" under your Capability Lease:
                ${task.description}
                Use audit.probe_endpoints or computer/Google tools as permitted by your lease, verify hashes on disk, and report a concise completion summary.
            """.trimIndent()

            val restoredTurns = existingCheckpoint?.let { cp ->
                val list = runCatching {
                    val arr = org.json.JSONArray(cp.workingMemoryJson)
                    (0 until arr.length()).map {
                        val o = arr.getJSONObject(it)
                        com.example.helios.ai.ChatTurn(o.getString("role"), o.getString("content"))
                    }
                }.getOrDefault(emptyList()).toMutableList()
                if (steeringNote.isNotBlank()) {
                    list += com.example.helios.ai.ChatTurn("user", "[HITL STEERING DIRECTIVE]: $steeringNote")
                }
                list.ifEmpty { null }
            }

            val (summary, cid) = islandRunner.runIslandPipeline(
                islandId = islandId,
                checkpointKey = task.id,
                taskId = task.id,
                userPrompt = prompt,
                settings = settings,
                initialLease = lease,
                emitToConsole = true,
                resumeFromStep = existingCheckpoint?.stepIndex ?: 0,
                restoredTurns = restoredTurns,
                onProgress = { progress, stage ->
                    val current = dao.getTaskById(taskId) ?: return@runIslandPipeline
                    dao.upsertTask(
                        current.copy(
                            progress = progress,
                            checkpointStage = stage.name,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            )

            val done = dao.getTaskById(taskId) ?: task
            dao.upsertTask(
                done.copy(
                    status = TaskStatus.COMPLETED.name,
                    progress = 1f,
                    checkpointStage = CheckpointStage.COMPLETED.name,
                    resultSummary = summary,
                    artifactCid = cid,
                    tokensUsed = islandRunner.islandState.value.activeLease?.tokensUsed ?: done.tokensUsed,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: PausedForSteeringException) {
            val current = dao.getTaskById(taskId) ?: task
            dao.upsertTask(
                current.copy(
                    status = TaskStatus.PAUSED_STEERING.name,
                    checkpointStage = CheckpointStage.PAUSED_STEERING.name,
                    errorMessage = e.reason,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: HardStopException) {
            val current = dao.getTaskById(taskId) ?: task
            dao.upsertTask(
                current.copy(
                    status = TaskStatus.PAUSED_STEERING.name,
                    checkpointStage = CheckpointStage.PAUSED_STEERING.name,
                    errorMessage = e.reason,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            val current = dao.getTaskById(taskId) ?: task
            dao.upsertTask(
                current.copy(
                    status = TaskStatus.CANCELLED.name,
                    checkpointStage = CheckpointStage.INTERRUPTED.name,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            val current = dao.getTaskById(taskId) ?: task
            dao.upsertTask(
                current.copy(
                    status = TaskStatus.FAILED.name,
                    checkpointStage = CheckpointStage.ERROR.name,
                    errorMessage = e.localizedMessage ?: "Task execution failed",
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun cancelTask(taskId: String) {
        runningJobs[taskId]?.cancel(CancellationException("Task cancelled"))
        val existing = dao.getTaskById(taskId) ?: return
        dao.upsertTask(
            existing.copy(
                status = TaskStatus.CANCELLED.name,
                checkpointStage = CheckpointStage.INTERRUPTED.name,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteTask(taskId: String) {
        runningJobs[taskId]?.cancel()
        dao.deleteCheckpointByKey(taskId)
        dao.deleteTaskById(taskId)
    }

    private fun priorityWeight(priority: String): Int =
        runCatching { TaskPriority.valueOf(priority).weight }.getOrDefault(2)

    private fun statusSortRank(status: String): Int = when (status) {
        TaskStatus.RUNNING.name -> 0
        TaskStatus.PAUSED_STEERING.name -> 1
        TaskStatus.AWAITING_APPROVAL.name -> 2
        TaskStatus.QUEUED.name -> 3
        TaskStatus.FAILED.name -> 4
        TaskStatus.COMPLETED.name -> 5
        else -> 6
    }
}
