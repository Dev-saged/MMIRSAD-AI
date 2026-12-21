package ai.mirsad.memory

import ai.mirsad.common.TextSafety
import ai.mirsad.database.SkillDao
import ai.mirsad.database.SkillEntity
import ai.mirsad.security.TextSealer
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Plan
import ai.mirsad.tools.PlanSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.util.UUID

data class Skill(
 val id: String, val name: String, val phrase: String, val app: String?, val plan: Plan,
 val runs: Int, val lastRunAt: Long?, val enabled: Boolean, val createdAt: Long,
)

sealed interface SkillSave {
 data class Saved(val id: String) : SkillSave
 data object Sensitive : SkillSave
 data object Invalid : SkillSave
 data object Duplicate : SkillSave
}

/** مطابقة عبارة المهارة: تطابق كامل بعد التوحيد، أو بداية الأمر بالعبارة متبوعة بفاصل. */
object SkillMatch {
 private fun norm(s: String) = TextSafety.normalizeArabic(s).replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
 fun matches(text: String, phrase: String): Boolean {
  val t = norm(text); val p = norm(phrase)
  if (p.length < 2) return false
  return t == p || t == "نفذ $p" || t == "شغل $p" || t == "run $p"
 }
}

/** مهارات المستخدم: خطط محفوظة بخطواتها مشفّرة، تمر كل خطوة منها ببوابة الأمان عند التشغيل. */
class SkillRepository(
 private val dao: SkillDao,
 private val sealer: TextSealer,
 private val clock: () -> Long = System::currentTimeMillis,
) {
 private val json = Json { classDiscriminator = "verb"; ignoreUnknownKeys = true }
 private fun aad(id: String) = "skill:$id"

 val items: Flow<List<Skill>> = dao.all().map { list -> list.mapNotNull { decode(it) } }

 private fun decode(e: SkillEntity): Skill? {
  val plan = runCatching { json.decodeFromString(Plan.serializer(), sealer.open(e.stepsJson, aad(e.id))) }.getOrNull() ?: return null
  return Skill(e.id, e.name, e.phrase, e.appPackage, plan.copy(source = PlanSource.SKILL, goal = e.name), e.runs, e.lastRunAt, e.enabled, e.createdAt)
 }

 suspend fun save(name: String, phrase: String, plan: Plan, id: String? = null): SkillSave {
  val n = TextSafety.clean(name, 60); val p = TextSafety.clean(phrase, 80).ifBlank { n }
  if (n.isBlank() || plan.steps.isEmpty() || plan.steps.size > 24) return SkillSave.Invalid
  val typed = plan.steps.mapNotNull { (it.action as? AgentAction.TypeText)?.text }
  if (typed.any { SensitiveFilter.isSensitive(it) } || SensitiveFilter.isSensitive(n) || SensitiveFilter.isSensitive(p)) return SkillSave.Sensitive
  val all = dao.all().first()
  if (all.any { it.id != id && SkillMatch.matches(p, it.phrase) }) return SkillSave.Duplicate
  val key = id ?: UUID.randomUUID().toString()
  val old = dao.get(key)
  val now = clock()
  val body = json.encodeToString(Plan.serializer(), plan.copy(source = PlanSource.SKILL))
  dao.upsert(SkillEntity(key, n, p, plan.app, sealer.seal(body, aad(key)), old?.createdAt ?: now, now, old?.runs ?: 0, old?.lastRunAt, old?.enabled ?: true))
  return SkillSave.Saved(key)
 }

 suspend fun find(text: String): Skill? = dao.enabled().firstOrNull { SkillMatch.matches(text, it.phrase) || SkillMatch.matches(text, it.name) }?.let { decode(it) }
 suspend fun setEnabled(id: String, on: Boolean) { dao.get(id)?.let { dao.upsert(it.copy(enabled = on, updatedAt = clock())) } }
 suspend fun rename(id: String, name: String, phrase: String): SkillSave {
  val e = dao.get(id) ?: return SkillSave.Invalid
  val s = decode(e) ?: return SkillSave.Invalid
  return save(name, phrase, s.plan, id)
 }
 suspend fun markRun(id: String) = dao.markRun(id, clock())
 suspend fun delete(id: String) = dao.delete(id)
}
