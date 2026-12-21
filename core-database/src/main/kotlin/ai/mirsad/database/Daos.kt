package ai.mirsad.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
 @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(task: TaskEntity)
 @Insert suspend fun insertStep(step: TaskStepEntity): Long
 @Query("SELECT * FROM tasks WHERE id = :id") suspend fun get(id: String): TaskEntity?
 @Query("SELECT * FROM tasks ORDER BY startedAt DESC LIMIT :limit") fun recent(limit: Int): Flow<List<TaskEntity>>
 @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY position, id") fun steps(taskId: String): Flow<List<TaskStepEntity>>
 @Query("SELECT COUNT(*) FROM task_steps WHERE taskId = :taskId") suspend fun stepCount(taskId: String): Int
 @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: String)
 @Query("DELETE FROM tasks") suspend fun clear()
 @Query("DELETE FROM tasks WHERE startedAt < :before") suspend fun deleteBefore(before: Long)
}

@Dao
interface MemoryDao {
 @Query("SELECT * FROM memories ORDER BY pinned DESC, updatedAt DESC") fun all(): Flow<List<MemoryEntity>>
 @Query("SELECT * FROM memories WHERE label LIKE '%' || :q || '%' OR value LIKE '%' || :q || '%' ORDER BY updatedAt DESC")
 fun search(q: String): Flow<List<MemoryEntity>>
 @Query("SELECT * FROM memories WHERE type = :type") suspend fun byType(type: String): List<MemoryEntity>
 @Query("SELECT * FROM memories WHERE type = :type AND label = :label") suspend fun find(type: String, label: String): MemoryEntity?
 @Upsert suspend fun upsert(memory: MemoryEntity): Long
 @Query("UPDATE memories SET lastUsedAt = :at, useCount = useCount + 1, lastUseReason = :reason WHERE id = :id")
 suspend fun markUsed(id: Long, at: Long, reason: String)
 @Query("DELETE FROM memories WHERE id = :id") suspend fun delete(id: Long)
 @Query("DELETE FROM memories WHERE type = :type") suspend fun deleteType(type: String)
 @Query("DELETE FROM memories") suspend fun clear()
}

@Dao
interface SkillDao {
 @Query("SELECT * FROM skills ORDER BY updatedAt DESC") fun all(): Flow<List<SkillEntity>>
 @Query("SELECT * FROM skills WHERE id = :id") suspend fun get(id: String): SkillEntity?
 @Query("SELECT * FROM skills WHERE enabled = 1") suspend fun enabled(): List<SkillEntity>
 @Upsert suspend fun upsert(skill: SkillEntity)
 @Query("UPDATE skills SET runs = runs + 1, lastRunAt = :at WHERE id = :id") suspend fun markRun(id: String, at: Long)
 @Query("DELETE FROM skills WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface ProviderDao {
 @Query("SELECT * FROM providers ORDER BY priority, name") fun all(): Flow<List<ProviderEntity>>
 @Query("SELECT * FROM providers WHERE enabled = 1 ORDER BY priority, name") suspend fun enabled(): List<ProviderEntity>
 @Query("SELECT * FROM providers WHERE id = :id") suspend fun get(id: String): ProviderEntity?
 @Upsert suspend fun upsert(provider: ProviderEntity)
 @Query("UPDATE providers SET lastStatus = :status, lastLatencyMs = :latency, lastCheckedAt = :at, capabilitiesJson = :caps WHERE id = :id")
 suspend fun status(id: String, status: String, latency: Long?, at: Long, caps: String?)
 @Query("UPDATE providers SET sealedKeys = :keys, keyCount = :count WHERE id = :id") suspend fun keys(id: String, keys: String?, count: Int)
 @Query("DELETE FROM providers WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface ModelDao {
 @Query("SELECT * FROM local_models ORDER BY installedAt DESC") fun all(): Flow<List<LocalModelEntity>>
 @Query("SELECT * FROM local_models WHERE id = :id") suspend fun get(id: String): LocalModelEntity?
 @Upsert suspend fun upsert(model: LocalModelEntity)
 @Query("DELETE FROM local_models WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface SecurityDao {
 @Insert suspend fun insert(event: SecurityEventEntity)
 @Query("SELECT * FROM security_events ORDER BY at DESC LIMIT :limit") fun recent(limit: Int): Flow<List<SecurityEventEntity>>
 @Query("DELETE FROM security_events WHERE at < :before") suspend fun deleteBefore(before: Long)
 @Query("DELETE FROM security_events") suspend fun clear()
}
