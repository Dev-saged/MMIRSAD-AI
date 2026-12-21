package ai.mirsad.memory

import ai.mirsad.common.Redact
import ai.mirsad.common.TextSafety
import ai.mirsad.database.MemoryDao
import ai.mirsad.database.MemoryEntity
import ai.mirsad.database.SecurityDao
import ai.mirsad.database.SecurityEventEntity
import ai.mirsad.database.TaskDao
import ai.mirsad.database.TaskEntity
import ai.mirsad.database.TaskStepEntity
import ai.mirsad.security.TextSealer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

enum class TaskStatus { IDLE, LISTENING, UNDERSTANDING, PLANNING, WAITING_PERMISSION, EXECUTING, VERIFYING, RECOVERING, COMPLETED, FAILED, CANCELLED, UNVERIFIED }

data class TaskView(
 val id: String, val command: String, val source: String, val startedAt: Long, val endedAt: Long?,
 val targetApp: String?, val status: TaskStatus, val model: String?, val attempts: Int,
 val result: String?, val error: String?, val stopReason: String?, val dryRun: Boolean, val approvals: Int,
)

/** سجل المهام: نص الأمر مشفر، ولا يُحفظ شيء إذا عطّل المستخدم السجل. */
class HistoryRepository(
 private val dao: TaskDao,
 private val sealer: TextSealer,
 private val enabled: suspend () -> Boolean,
 private val clock: () -> Long = System::currentTimeMillis,
) {
 private fun aad(id: String) = "task:$id"

 suspend fun start(command: String, source: String, dryRun: Boolean, targetApp: String?): String? {
  if (!enabled()) return null
  val id = UUID.randomUUID().toString()
  val clean = TextSafety.clean(command, 400)
  dao.upsert(TaskEntity(id = id, command = sealer.seal(clean, aad(id)), source = source, startedAt = clock(),
   targetApp = targetApp, status = TaskStatus.UNDERSTANDING.name, dryRun = dryRun))
  return id
 }

 suspend fun step(taskId: String?, phase: String, action: String? = null, risk: String? = null,
  approval: String? = null, verdict: String? = null, detail: String? = null) {
  if (taskId == null) return
  val position = dao.stepCount(taskId)
  dao.insertStep(TaskStepEntity(taskId = taskId, position = position, phase = phase,
   action = action?.let { Redact.text(it).take(300) }, risk = risk, approval = approval, verdict = verdict,
   detail = detail?.let { Redact.text(it).take(300) }, at = clock()))
 }

 suspend fun finish(taskId: String?, status: TaskStatus, result: String? = null, error: String? = null,
  stopReason: String? = null, attempts: Int = 0, model: String? = null, approvals: Int = 0, targetApp: String? = null) {
  if (taskId == null) return
  val t = dao.get(taskId) ?: return
  dao.upsert(t.copy(endedAt = clock(), status = status.name, result = result?.take(300), error = error?.let { Redact.text(it).take(300) },
   stopReason = stopReason, attempts = attempts, model = model, approvals = approvals, targetApp = targetApp ?: t.targetApp))
 }

 fun recent(limit: Int = 100): Flow<List<TaskView>> = dao.recent(limit).map { list -> list.map { it.view() } }
 fun steps(taskId: String) = dao.steps(taskId)
 suspend fun delete(id: String) = dao.delete(id)
 suspend fun clear() = dao.clear()
 suspend fun applyRetention(days: Int) = dao.deleteBefore(clock() - days * 86_400_000L)

 private fun TaskEntity.view() = TaskView(
  id, runCatching { sealer.open(command, aad(id)) }.getOrDefault("—"), source, startedAt, endedAt, targetApp,
  runCatching { TaskStatus.valueOf(status) }.getOrDefault(TaskStatus.FAILED), model, attempts, result, error,
  stopReason, dryRun, approvals,
 )
}

enum class MemoryType { PREFERENCE, ASSISTANT, FAVORITE_APP, PROCEDURE, TASK_CONTEXT, SHORTCUT, ROUTINE, FACT }

data class MemoryItem(
 val id: Long, val type: MemoryType, val label: String, val value: String, val source: String,
 val createdAt: Long, val updatedAt: Long, val lastUsedAt: Long?, val useCount: Int, val lastUseReason: String?, val pinned: Boolean,
)

sealed interface RememberResult {
 data class Saved(val id: Long) : RememberResult
 data object Disabled : RememberResult
 data object Sensitive : RememberResult
 data object Invalid : RememberResult
}

/** ذاكرة محلية منظمة. القيم مشفرة، والأسرار مرفوضة قبل الحفظ. */
class MemoryRepository(
 private val dao: MemoryDao,
 private val sealer: TextSealer,
 private val disabled: suspend () -> Set<String>,
 private val clock: () -> Long = System::currentTimeMillis,
) {
 private fun aad(type: MemoryType, label: String) = "mem:${type.name}:$label"

 val items: Flow<List<MemoryItem>> = dao.all().map { list ->
  list.mapNotNull { e ->
   val type = runCatching { MemoryType.valueOf(e.type) }.getOrNull() ?: return@mapNotNull null
   val value = runCatching { sealer.open(e.value, aad(type, e.label)) }.getOrNull() ?: return@mapNotNull null
   MemoryItem(e.id, type, e.label, value, e.source, e.createdAt, e.updatedAt, e.lastUsedAt, e.useCount, e.lastUseReason, e.pinned)
  }
 }

 suspend fun remember(type: MemoryType, label: String, value: String, source: String, pinned: Boolean = false): RememberResult {
  if (type.name in disabled()) return RememberResult.Disabled
  val l = TextSafety.clean(label, 80); val v = TextSafety.clean(value, 1000)
  if (l.isBlank() || v.isBlank()) return RememberResult.Invalid
  if (SensitiveFilter.isSensitive(l) || SensitiveFilter.isSensitive(v)) return RememberResult.Sensitive
  val now = clock()
  val existing = dao.find(type.name, l)
  val id = dao.upsert(MemoryEntity(id = existing?.id ?: 0, type = type.name, label = l, value = sealer.seal(v, aad(type, l)),
   source = source, createdAt = existing?.createdAt ?: now, updatedAt = now, lastUsedAt = existing?.lastUsedAt,
   useCount = existing?.useCount ?: 0, lastUseReason = existing?.lastUseReason, pinned = pinned))
  return RememberResult.Saved(if (id > 0) id else existing?.id ?: id)
 }

 suspend fun markUsed(id: Long, reason: String) = dao.markUsed(id, clock(), TextSafety.clean(reason, 200))
 suspend fun delete(id: Long) = dao.delete(id)
 suspend fun deleteType(type: MemoryType) = dao.deleteType(type.name)
 suspend fun clear() = dao.clear()
}

/** يمنع حفظ كلمات المرور والرموز وأرقام البطاقات في الذاكرة. */
object SensitiveFilter {
 private val words = Regex("(?i)(password|passcode|pin\\b|otp|cvv|كلمة ?(السر|المرور)|رمز ?(التحقق|الدخول)|الرقم السري)")
 private val card = Regex("\\b(?:\\d[ -]?){13,19}\\b")
 private val code = Regex("^\\s*\\d{4,8}\\s*$")
 fun isSensitive(s: String): Boolean = words.containsMatchIn(s) || card.containsMatchIn(s) || code.matches(s) ||
  Redact.text(s) != s
}

class SecurityLog(private val dao: SecurityDao, private val clock: () -> Long = System::currentTimeMillis) {
 suspend fun log(kind: String, detail: String) = dao.insert(SecurityEventEntity(at = clock(), kind = kind, detail = Redact.text(detail).take(300)))
 fun recent(limit: Int = 100) = dao.recent(limit)
 suspend fun clear() = dao.clear()
}
