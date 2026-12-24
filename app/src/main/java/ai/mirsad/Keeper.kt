package ai.mirsad

import ai.mirsad.agent.Fact
import ai.mirsad.agent.FactChange
import ai.mirsad.agent.Facts
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.MemoryItem
import ai.mirsad.memory.MemoryType
import ai.mirsad.memory.RememberResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** يحفظ ما يقوله صاحب الهاتف عن نفسه في ذاكرة مرصاد المشفّرة، ويتراجع عن آخر حفظ إن طُلب. */
class Keeper(private val graph: AppGraph) {
 private val lock = Mutex()
 private var before: Map<String, MemoryItem?> = emptyMap()

 private suspend fun items(): Map<String, MemoryItem> =
  graph.memory.items.first().filter { it.type == MemoryType.PREFERENCE || it.type == MemoryType.FACT }.sortedBy { it.updatedAt }.associateBy { it.label }

 private suspend fun apply(now: Map<String, MemoryItem>, changes: List<FactChange>): RememberResult? {
  var last: RememberResult? = null
  val undo = LinkedHashMap<String, MemoryItem?>()
  for (c in changes) {
   val old = now[c.label]; val value = c.value
   if (value == null) { old?.let { graph.memory.delete(it.id); undo[c.label] = it } }
   else {
    val r = graph.memory.remember(old?.type ?: if (c.preference) MemoryType.PREFERENCE else MemoryType.FACT, c.label, value, "talk", old?.pinned ?: false)
    if (r is RememberResult.Saved) undo[c.label] = old
    last = r
   }
  }
  if (undo.isNotEmpty()) before = undo
  return last
 }

 /** يتعلم من كلامه أثناء المحادثة. يعيد ما حُفظ ليراه، أو null إن لم يقل جديداً. */
 suspend fun learn(text: String, s: AppSettings): String? {
  if (!s.learnInBackground) return null
  val facts = Facts.of(text).ifEmpty { return null }
  return lock.withLock {
   val now = items()
   val changes = Facts.merge(now.mapValues { it.value.value }, facts, s.arabic)
   if (changes.isEmpty() || apply(now, changes) !is RememberResult.Saved) null else show(facts, s.arabic)
  }
 }

 suspend fun undo() = lock.withLock {
  val back = before; before = emptyMap()
  val now = items()
  for ((label, old) in back) if (old == null) now[label]?.let { graph.memory.delete(it.id) } else graph.memory.remember(old.type, old.label, old.value, old.source, old.pinned)
 }

 /** أوامر الذاكرة الصريحة بجواب من المحفوظ نفسه. */
 suspend fun answer(text: String, s: AppSettings): String? {
  val ar = s.arabic
  val o = Facts.order(text) ?: return null
  return lock.withLock {
   val now = items(); val known = now.mapValues { it.value.value }
   when (o) {
    Facts.Order.Recall -> Facts.recall(known, ar)
    Facts.Order.ForgetAll -> if (ar) "امسحها من «الإعدادات» ثم «الخصوصية» ثم «مسح كل الذاكرة»، حتى لا تضيع بالخطأ." else "Erase it under Settings, Privacy, Erase all memory, so it can't happen by mistake."
    is Facts.Order.Forget -> Facts.forget(known, o.what).takeIf { it.isNotEmpty() }?.let { apply(now, it); if (ar) "نسيتها." else "Forgotten." }
    is Facts.Order.Remember -> {
     val changes = Facts.merge(known, o.facts, ar)
     if (changes.isEmpty()) return@withLock if (ar) "أعرف ذلك." else "I already know that."
     when (apply(now, changes)) {
      is RememberResult.Saved -> if (ar) "حفظتها: ${show(o.facts, true)}." else "Saved: ${show(o.facts, false)}."
      RememberResult.Disabled -> if (ar) "حفظ المعلومات متوقف. فعّله من «الخصوصية»." else "Saving facts is off. Turn it on under Privacy."
      RememberResult.Sensitive -> if (ar) "لا أحفظ كلمات المرور والرموز." else "I don't keep passwords or codes."
      else -> if (ar) "لم أستطع حفظها." else "I couldn't save that."
     }
    }
   }
  }
 }

 private fun show(facts: List<Fact>, ar: Boolean) = facts.joinToString("، ") { Facts.line(it.title(ar), it.value) }
}
