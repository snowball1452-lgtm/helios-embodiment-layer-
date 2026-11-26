package com.example.helios.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HeliosDao {
    // --- Ring 0 Quarantine ---
    @Query("SELECT * FROM ring0_quarantine ORDER BY createdAtMs DESC")
    fun observeRing0Quarantine(): Flow<List<Ring0QuarantineEntity>>

    @Query("SELECT * FROM ring0_quarantine WHERE cid = :cid")
    suspend fun getRing0ByCid(cid: String): Ring0QuarantineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRing0(entity: Ring0QuarantineEntity)

    @Query("DELETE FROM ring0_quarantine WHERE cid = :cid")
    suspend fun deleteRing0ByCid(cid: String): Int

    // --- Ring 1 Sun Core Manifests, Splats (68B), Triads (128B) ---
    @Query("SELECT * FROM ring1_manifests ORDER BY createdAtMs DESC")
    fun observeRing1Manifests(): Flow<List<Ring1ManifestEntity>>

    @Query("SELECT * FROM ring1_manifests ORDER BY createdAtMs DESC")
    suspend fun getAllRing1Manifests(): List<Ring1ManifestEntity>

    @Query("SELECT * FROM ring1_manifests WHERE cid = :cid")
    suspend fun getRing1ByCid(cid: String): Ring1ManifestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRing1Manifest(entity: Ring1ManifestEntity)

    @Query("SELECT * FROM ring1_splats WHERE cid = :cid")
    suspend fun getSplatByCid(cid: String): Ring1SplatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSplat(entity: Ring1SplatEntity)

    @Query("SELECT * FROM ring1_triads WHERE cid = :cid")
    suspend fun getTriadByCid(cid: String): Ring1TriadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTriad(entity: Ring1TriadEntity)

    // --- Ring 2 Synapses ---
    @Query("SELECT * FROM ring2_synapses ORDER BY updatedAtMs DESC")
    fun observeRing2Synapses(): Flow<List<Ring2SynapseEntity>>

    @Query("SELECT * FROM ring2_synapses ORDER BY edgeKey ASC")
    suspend fun getAllRing2Synapses(): List<Ring2SynapseEntity>

    @Query("SELECT * FROM ring2_synapses WHERE edgeKey = :edgeKey")
    suspend fun getSynapseByKey(edgeKey: String): Ring2SynapseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSynapse(entity: Ring2SynapseEntity)

    // --- Ring 3 Phenotype Traits ---
    @Query("SELECT * FROM ring3_phenotype ORDER BY traitKey ASC")
    fun observeRing3Phenotypes(): Flow<List<Ring3PhenotypeEntity>>

    @Query("SELECT * FROM ring3_phenotype ORDER BY traitKey ASC")
    suspend fun getAllRing3PhenotypesSorted(): List<Ring3PhenotypeEntity>

    @Query("SELECT * FROM ring3_phenotype WHERE traitKey = :traitKey")
    suspend fun getPhenotypeByKey(traitKey: String): Ring3PhenotypeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhenotype(entity: Ring3PhenotypeEntity)

    // --- Meta Roots ---
    @Query("SELECT * FROM meta_roots")
    fun observeMetaRoots(): Flow<List<MetaRootEntity>>

    @Query("SELECT * FROM meta_roots WHERE key = :key")
    suspend fun getMetaRoot(key: String): MetaRootEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetaRoot(entity: MetaRootEntity)

    // --- Agent Task Management System ---
    @Query("SELECT * FROM agent_tasks ORDER BY updatedAtMs DESC")
    fun observeAllTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE status = 'QUEUED' ORDER BY createdAtMs ASC")
    suspend fun getQueuedTasks(): List<AgentTaskEntity>

    @Query("SELECT * FROM agent_tasks WHERE id = :id")
    suspend fun getTaskById(id: String): AgentTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: AgentTaskEntity)

    @Query("DELETE FROM agent_tasks WHERE id = :id")
    suspend fun deleteTaskById(id: String)

    // --- Execution Checkpoints & Replayable State ---
    @Query("SELECT * FROM execution_checkpoints ORDER BY updatedAtMs DESC LIMIT 30")
    fun observeCheckpoints(): Flow<List<ExecutionCheckpointEntity>>

    @Query("SELECT * FROM execution_checkpoints WHERE checkpointKey = :key")
    suspend fun getCheckpointByKey(key: String): ExecutionCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckpoint(checkpoint: ExecutionCheckpointEntity)

    @Query("DELETE FROM execution_checkpoints WHERE checkpointKey = :key")
    suspend fun deleteCheckpointByKey(key: String)

    // --- Model Routing Transparency Audit Log ---
    @Query("SELECT * FROM routing_audits ORDER BY timestampMs DESC LIMIT 80")
    fun observeRoutingAudits(): Flow<List<RoutingAuditEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutingAudit(entry: RoutingAuditEntity)

    // --- Computer Execution Audit Log ---
    @Query("SELECT * FROM computer_logs ORDER BY timestampMs DESC LIMIT 200")
    fun observeComputerLogs(): Flow<List<ComputerLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComputerLog(log: ComputerLogEntity)

    @Query("DELETE FROM computer_logs")
    suspend fun clearComputerLogs()

    // --- Layer 1 AnchorBank(256d) ---
    @Query("SELECT * FROM anchor_bank ORDER BY pinned DESC, createdAtMs DESC")
    fun observeAnchorBank(): Flow<List<AnchorBankEntity>>

    @Query("SELECT * FROM anchor_bank ORDER BY pinned DESC, createdAtMs DESC")
    suspend fun getAllAnchors(): List<AnchorBankEntity>

    @Query("SELECT COUNT(*) FROM anchor_bank")
    suspend fun countAnchors(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnchor(anchor: AnchorBankEntity)

    @Query("DELETE FROM anchor_bank WHERE id = :id")
    suspend fun deleteAnchorById(id: String)

    // --- Shop Audit Morning R1 Baselines ---
    @Query("SELECT * FROM audit_baselines ORDER BY createdAtMs DESC LIMIT 1")
    fun observeLatestAuditBaseline(): Flow<AuditBaselineEntity?>

    @Query("SELECT * FROM audit_baselines ORDER BY createdAtMs DESC LIMIT 1")
    suspend fun getLatestAuditBaseline(): AuditBaselineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditBaseline(baseline: AuditBaselineEntity)

    // --- Dynamic Physarum Specialist Registry ---
    @Query("SELECT * FROM model_tubes ORDER BY costTier ASC, conductance DESC")
    fun observeModelTubes(): Flow<List<ModelTubeEntity>>

    @Query("SELECT * FROM model_tubes ORDER BY costTier ASC, conductance DESC")
    suspend fun getAllModelTubes(): List<ModelTubeEntity>

    @Query("SELECT * FROM model_tubes WHERE id = :id")
    suspend fun getModelTubeById(id: String): ModelTubeEntity?

    @Query("SELECT COUNT(*) FROM model_tubes")
    suspend fun countModelTubes(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModelTube(tube: ModelTubeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModelTubes(tubes: List<ModelTubeEntity>)

    // --- Native SKILL.md & Gem Registry ---
    @Query("SELECT * FROM skills ORDER BY enabled DESC, lastUsedMs DESC, updatedAtMs DESC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY enabled DESC, updatedAtMs DESC")
    suspend fun getAllSkills(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE id = :id")
    suspend fun getSkillById(id: String): SkillEntity?

    @Query("SELECT COUNT(*) FROM skills")
    suspend fun countSkills(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: SkillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkills(skills: List<SkillEntity>)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkillById(id: String)

    // --- Digital Twin Sim-to-Real / Ring-0/1 Telemetry Replay Snapshots ---
    @Query("SELECT * FROM twin_snapshots ORDER BY timestampMs DESC LIMIT 120")
    fun observeTwinSnapshots(): Flow<List<TwinSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTwinSnapshot(snapshot: TwinSnapshotEntity): Long

    // --- Companion Agent Pulse (Feed, Ideas, Goals) inside Console ---
    @Query("SELECT * FROM companion_items ORDER BY updatedAtMs DESC")
    fun observeCompanionItems(): Flow<List<CompanionItemEntity>>

    @Query("SELECT * FROM companion_items ORDER BY updatedAtMs DESC")
    suspend fun getAllCompanionItems(): List<CompanionItemEntity>

    @Query("SELECT COUNT(*) FROM companion_items")
    suspend fun countCompanionItems(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanionItem(item: CompanionItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompanionItems(items: List<CompanionItemEntity>)

    @Query("DELETE FROM companion_items WHERE id = :id")
    suspend fun deleteCompanionItemById(id: String)

    // --- Edge 5: Hardware Vault Integrity Chain & CoW Snapshots ---
    @Query("SELECT * FROM vault_chain_entries ORDER BY entryIndex ASC, id ASC")
    fun observeVaultChain(): Flow<List<VaultChainEntryEntity>>

    @Query("SELECT * FROM vault_chain_entries ORDER BY entryIndex ASC, id ASC")
    suspend fun getAllVaultChain(): List<VaultChainEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaultChainEntry(entry: VaultChainEntryEntity): Long

    @Query("DELETE FROM vault_chain_entries WHERE entryIndex > :maxIndex")
    suspend fun deleteVaultChainAfter(maxIndex: Int)

    @Query("SELECT * FROM vault_snapshots ORDER BY timestampMs DESC LIMIT 20")
    fun observeVaultSnapshots(): Flow<List<VaultSnapshotEntity>>

    @Query("SELECT * FROM vault_snapshots WHERE id = :id")
    suspend fun getVaultSnapshotById(id: String): VaultSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaultSnapshot(snapshot: VaultSnapshotEntity)
}

