package com.example.helios.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        Ring0QuarantineEntity::class,
        Ring1ManifestEntity::class,
        Ring1SplatEntity::class,
        Ring1TriadEntity::class,
        Ring2SynapseEntity::class,
        Ring3PhenotypeEntity::class,
        MetaRootEntity::class,
        AgentTaskEntity::class,
        ExecutionCheckpointEntity::class,
        RoutingAuditEntity::class,
        ComputerLogEntity::class,
        AnchorBankEntity::class,
        AuditBaselineEntity::class,
        ModelTubeEntity::class,
        SkillEntity::class,
        TwinSnapshotEntity::class,
        CompanionItemEntity::class,
        VaultChainEntryEntity::class,
        VaultSnapshotEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class HeliosDatabase : RoomDatabase() {
    abstract fun heliosDao(): HeliosDao

    companion object {
        @Volatile
        private var INSTANCE: HeliosDatabase? = null

        fun getInstance(context: Context): HeliosDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HeliosDatabase::class.java,
                    "helios_pheno.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
