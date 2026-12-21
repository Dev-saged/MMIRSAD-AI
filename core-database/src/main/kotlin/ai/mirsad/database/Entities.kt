package ai.mirsad.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tasks", indices = [Index("startedAt")])
data class TaskEntity(
 @PrimaryKey val id: String,
 val command: String,
 val source: String,
 val startedAt: Long,
 val endedAt: Long? = null,
 val targetApp: String? = null,
 val status: String,
 val model: String? = null,
 val attempts: Int = 0,
 val result: String? = null,
 val error: String? = null,
 val stopReason: String? = null,
 val dryRun: Boolean = false,
 val approvals: Int = 0,
)

@Entity(
 tableName = "task_steps",
 foreignKeys = [ForeignKey(entity = TaskEntity::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)],
 indices = [Index("taskId")],
)
data class TaskStepEntity(
 @PrimaryKey(autoGenerate = true) val id: Long = 0,
 val taskId: String,
 val position: Int,
 val phase: String,
 val action: String? = null,
 val risk: String? = null,
 val approval: String? = null,
 val verdict: String? = null,
 val detail: String? = null,
 val at: Long,
)

@Entity(tableName = "memories", indices = [Index(value = ["type", "label"], unique = true)])
data class MemoryEntity(
 @PrimaryKey(autoGenerate = true) val id: Long = 0,
 val type: String,
 val label: String,
 val value: String,
 val source: String,
 val createdAt: Long,
 val updatedAt: Long,
 val lastUsedAt: Long? = null,
 val useCount: Int = 0,
 val lastUseReason: String? = null,
 val pinned: Boolean = false,
)

@Entity(tableName = "skills")
data class SkillEntity(
 @PrimaryKey val id: String,
 val name: String,
 val phrase: String,
 val appPackage: String? = null,
 val stepsJson: String,
 val createdAt: Long,
 val updatedAt: Long,
 val runs: Int = 0,
 val lastRunAt: Long? = null,
 val enabled: Boolean = true,
)

@Entity(tableName = "providers")
data class ProviderEntity(
 @PrimaryKey val id: String,
 val kind: String,
 val name: String,
 val baseUrl: String,
 val modelId: String,
 val connection: String,
 val priority: Int,
 val usages: String,
 val enabled: Boolean,
 val keyCount: Int = 0,
 val lastStatus: String? = null,
 val lastLatencyMs: Long? = null,
 val lastCheckedAt: Long? = null,
 val capabilitiesJson: String? = null,
 val sealedKeys: String? = null,
)

@Entity(tableName = "local_models")
data class LocalModelEntity(
 @PrimaryKey val id: String,
 val path: String,
 val sizeBytes: Long,
 val sha256: String,
 val state: String,
 val installedAt: Long,
)

@Entity(tableName = "security_events", indices = [Index("at")])
data class SecurityEventEntity(
 @PrimaryKey(autoGenerate = true) val id: Long = 0,
 val at: Long,
 val kind: String,
 val detail: String,
)
