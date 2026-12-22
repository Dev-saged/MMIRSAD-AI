package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

/** تصنيف المهمة: يحدد صلاحياتها الافتراضية وطريقة عرضها في الملخص. */
enum class TaskCategory { SOCIAL, MESSAGES, SHOP, CONTENT, PROJECTS, OTHER }

/** صلاحيات مهمة واحدة داخل الوردية؛ يختارها كل مستخدم بنفسه. */
@Serializable
data class TaskPermissions(val typing: Boolean = true, val send: Boolean = true, val publish: Boolean = false, val maxSends: Int = 60, val dailyCap: Int = 100)

@Serializable
data class ShiftTask(val templateId: String, val category: TaskCategory = TaskCategory.OTHER, val minutes: Int = 30,
 val permissions: TaskPermissions = TaskPermissions(), val params: Map<String, String> = emptyMap())

/** وردية: أيام ونافذة وقت ومهام تدور بالترتيب حتى تنتهي النافذة. */
@Serializable
data class ShiftPlan(val id: String, val name: String, val days: Set<Int> = (1..7).toSet(), val start: String = "08:00", val end: String = "15:00",
 val tasks: List<ShiftTask> = emptyList(), val fullControl: Boolean = true) {

 private fun t(v: String): LocalTime = runCatching { LocalTime.parse(v) }.getOrDefault(LocalTime.MIDNIGHT)

 fun activeAt(now: LocalDateTime): Boolean {
  if (now.dayOfWeek.value !in days) return false
  val s = t(start); val e = t(end); val n = now.toLocalTime()
  return if (s <= e) n >= s && n < e else n >= s || n < e
 }

 /** الدقائق المتبقية من النافذة الحالية؛ صفر خارجها. */
 fun minutesLeft(now: LocalDateTime): Int {
  if (!activeAt(now)) return 0
  val e = t(end); val n = now.toLocalTime()
  val left = java.time.Duration.between(n, e).toMinutes().toInt()
  return if (left > 0) left else left + 24 * 60
 }

 /** المهمة التالية بالتدوير، مع ألا تتجاوز مدتها ما بقي من الوردية. */
 fun next(index: Int, now: LocalDateTime): Pair<Int, ShiftTask>? {
  if (tasks.isEmpty() || !activeAt(now)) return null
  val i = ((index % tasks.size) + tasks.size) % tasks.size
  val left = minutesLeft(now)
  return i to tasks[i].copy(minutes = tasks[i].minutes.coerceAtMost(left).coerceAtLeast(1))
 }

 companion object {
  fun dayName(d: Int, ar: Boolean): String = DayOfWeek.of(d).let { if (ar) listOf("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")[d - 1] else it.name.take(3) }
 }
}

/** إنجاز واحد حقيقي حصل في الوردية؛ لا يُكتب إلا ما رآه أو فعله مرصاد فعلاً. */
@Serializable
data class Achievement(val at: Long, val category: TaskCategory, val text: String)

/** دفتر الإنجازات: منه يجيب «شو أنجزت؟» دون اختراع أرقام. */
class Ledger(private val max: Int = 500) {
 private val items = ArrayList<Achievement>()
 @Synchronized fun add(a: Achievement) { items += a.copy(text = TextSafety.clean(a.text, 200)); while (items.size > max) items.removeAt(0) }
 @Synchronized fun since(at: Long) = items.filter { it.at >= at }
 @Synchronized fun all() = items.toList()
 @Synchronized fun clear() = items.clear()
 @Synchronized fun restore(list: List<Achievement>) { items.clear(); items += list.takeLast(max) }

 /** ملخص محلي قصير بالأعداد لكل تصنيف، يُقال بالصوت إن غاب العقل السحابي. */
 fun quickSummary(since: Long, ar: Boolean): String {
  val list = since(since)
  if (list.isEmpty()) return if (ar) "لم أنجز شيئاً يُذكر بعد، ما زلت أعمل." else "Nothing worth reporting yet, still working."
  val by = list.groupingBy { it.category }.eachCount()
  fun name(c: TaskCategory) = if (ar) when (c) { TaskCategory.SOCIAL -> "تفاعل"; TaskCategory.MESSAGES -> "رسالة ورد"; TaskCategory.SHOP -> "عمل في المتجر"; TaskCategory.CONTENT -> "منشور ومحتوى"; TaskCategory.PROJECTS -> "متابعة مشاريع"; TaskCategory.OTHER -> "مهمة" }
  else c.name.lowercase()
  val head = by.entries.sortedByDescending { it.value }.joinToString(if (ar) "، " else ", ") { "${it.value} ${name(it.key)}" }
  val last = list.takeLast(3).joinToString(if (ar) "، ثم " else ", then ") { it.text }
  return (if (ar) "أنجزت: " else "Done: ") + head + ". " + (if (ar) "آخرها: " else "Latest: ") + last + "."
 }
}

/** سجل موافقات الوردية: ما ينتظر صاحبه، وما وافق عليه أو رفضه أو انتهت مهلته (خمس دقائق). */
@Serializable
data class PendingApproval(val id: Long, val what: String, val createdAt: Long, val expiresAt: Long, val state: String = WAITING) {
 companion object { const val WAITING = "WAITING"; const val APPROVED = "APPROVED"; const val REJECTED = "REJECTED"; const val EXPIRED = "EXPIRED" }
}

class ApprovalBox(private val clock: () -> Long = System::currentTimeMillis, val timeoutMs: Long = 5 * 60_000L, private val max: Int = 50) {
 private val items = ArrayList<PendingApproval>()
 private var counter = 0L

 @Synchronized fun open(what: String): Long {
  val id = ++counter
  items += PendingApproval(id, TextSafety.clean(what, 200), clock(), clock() + timeoutMs)
  while (items.size > max) items.removeAt(0)
  return id
 }

 @Synchronized fun resolve(id: Long, approved: Boolean) {
  val i = items.indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: return
  val cur = items[i]
  if (cur.state != PendingApproval.WAITING) return
  items[i] = cur.copy(state = when { clock() >= cur.expiresAt -> PendingApproval.EXPIRED; approved -> PendingApproval.APPROVED; else -> PendingApproval.REJECTED })
 }

 @Synchronized fun all(): List<PendingApproval> {
  for (i in items.indices) {
   val it = items[i]
   if (it.state == PendingApproval.WAITING && clock() >= it.expiresAt) items[i] = it.copy(state = PendingApproval.EXPIRED)
  }
  return items.toList()
 }

 fun waiting() = all().filter { it.state == PendingApproval.WAITING }
}

/** حديث الرفيق أثناء الوردية: تحية أو سؤال عن الإنجاز أو إيقاف مؤقت، دون أن تتوقف المهمة. */
object ShiftTalk {
 enum class Intent { THANKS, PROGRESS, PAUSE, RESUME, NONE }
 private fun n(s: String) = TextSafety.normalizeArabic(s)
 private val thanks = listOf("يعطيك العافيه", "يعطيك العافية", "الله يعطيك العافيه", "تسلم", "تسلم ايدك", "شكرا", "مشكور", "احسنت", "thanks", "thank you", "good job", "well done").map(::n)
 private val progress = listOf("شو انجزت", "ماذا انجزت", "ايش انجزت", "شو عملت", "ايش عملت", "وين وصلت", "شو صار", "كم انجزت", "what have you done", "what did you do", "progress", "status").map(::n)
 private val pause = listOf("استنى", "انتظر", "وقف شوي", "توقف شوي", "هدي شوي", "pause", "hold on", "wait").map(::n)
 private val resume = listOf("كمل", "تابع", "استمر", "ارجع اشتغل", "resume", "continue", "carry on").map(::n)

 fun intent(text: String): Intent {
  val t = n(text)
  return when {
   progress.any { t.contains(it) } -> Intent.PROGRESS
   thanks.any { t.contains(it) } -> Intent.THANKS
   pause.any { t.contains(it) } -> Intent.PAUSE
   resume.any { t.contains(it) } -> Intent.RESUME
   else -> Intent.NONE
  }
 }

 fun thanksReply(ar: Boolean, task: String?): String =
  if (ar) "الله يعافيك. مكمّل" + (task?.let { " في «$it»" } ?: "") + "." else "Thank you. Carrying on" + (task?.let { " with “$it”" } ?: "") + "."
}

/** مكتبة الوردية: قوالب جاهزة لنشاط يومي متكرر، بمعاملات يعدّلها كل مستخدم. */
object ShiftLibrary {
 data class Entry(val template: TaskTemplate, val category: TaskCategory, val minutes: Int, val sends: Boolean)

 val all: List<Entry> = listOf(
  Entry(TaskTemplate("shift.ig.stories", "قصص إنستغرام", listOf(Stage("instagram",
   "On the home feed, open the first unseen story in the top tray and watch the stories one by one, about 1.5 seconds each, tapping the right edge to advance. If a story is still loading on a slow network, wait for it before advancing. When the tray ends, go back to home, pull down to refresh, and watch any new stories.",
   "No unseen story rings remain in the tray after a refresh.")), source = "watch instagram stories"), TaskCategory.SOCIAL, 20, false),
  Entry(TaskTemplate("shift.ig.dms", "رسائل إنستغرام", listOf(Stage("instagram",
   "Open Direct messages. For each unread conversation, read the latest messages and reply as the owner in his own style and language: short, warm and natural. Skip anything asking for money, passwords or codes. {notes}",
   "Every unread conversation has a reply or was skipped.")), params = mapOf("notes" to ""), source = "reply to instagram messages", allowSend = true), TaskCategory.MESSAGES, 30, true),
  Entry(TaskTemplate("shift.ig.comments", "تعليقات إنستغرام", listOf(Stage("instagram",
   "Open the notifications (heart) screen. For each new comment on the owner's posts, open it and reply as the owner in a short, friendly line in the commenter's language. Do not reply to spam.",
   "No new comment is left without a reply.")), source = "reply to instagram comments", allowSend = true), TaskCategory.SOCIAL, 20, true),
  Entry(TaskTemplate("shift.fb.stories", "قصص فيسبوك", listOf(Stage("facebook",
   "On the Facebook home feed, open the stories row and watch each story about 1.5 seconds, tapping the right side to advance; wait for slow stories to load. At the end go back and refresh.",
   "The stories row has no unseen stories left.")), source = "watch facebook stories"), TaskCategory.SOCIAL, 15, false),
  Entry(TaskTemplate("shift.fb.comments", "تعليقات فيسبوك", listOf(Stage("facebook",
   "Open notifications. For each new comment on the owner's posts or page, reply as the owner in a short, friendly line in the commenter's language. Skip spam and requests for money or codes.",
   "No new comment is left without a reply.")), source = "reply to facebook comments", allowSend = true), TaskCategory.SOCIAL, 20, true),
  Entry(TaskTemplate("shift.shop.inquiries", "استفسارات المتجر", listOf(Stage("instagram",
   "Open Direct messages and the message requests. For every message asking about a product, price, size or delivery, answer as the shop owner using only these facts: {offer}. Ask for the city and phone number to complete an order. Never promise anything not in the facts.",
   "Every product question has an answer.")), params = mapOf("offer" to ""), source = "answer shop customers", allowSend = true), TaskCategory.SHOP, 30, true),
  Entry(TaskTemplate("shift.projects", "متابعة المشاريع", listOf(Stage("browser",
   "Open https://github.com/{user}?tab=repositories and open the most recently updated repositories. For each, read the latest commit and the status of the latest Actions run, collecting what you see.",
   "The latest activity of the recent repositories was read.", collect = true)), params = mapOf("user" to ""), summarize = true, summaryHint = "حالة مشاريعي اليوم", source = "check my projects"), TaskCategory.PROJECTS, 15, false),
 )

 fun find(id: String): Entry? = all.firstOrNull { it.template.id == id }
}

/** حدث في الصندوق الأسود للوردية. */
@Serializable
data class JournalEntry(val at: Long, val kind: String, val text: String, val shot: String? = null) {
 companion object {
  const val ARMED = "ARMED"; const val DISARMED = "DISARMED"; const val WINDOW = "WINDOW"; const val TASK = "TASK"; const val DONE = "DONE"
  const val FAILED = "FAILED"; const val PAY = "PAY"; const val PAUSE = "PAUSE"; const val RESUME = "RESUME"; const val CRASH = "CRASH"; const val GUARD = "GUARD"
 }
}

/** الصندوق الأسود: كل ما حدث في الوردية بوقته وسببه، ليُعرف لماذا توقف دون تخمين. */
class ShiftJournal(private val max: Int = 600) {
 private val items = ArrayList<JournalEntry>()
 @Synchronized fun add(e: JournalEntry) { items += e.copy(text = TextSafety.clean(e.text, 400)); while (items.size > max) items.removeAt(0) }
 @Synchronized fun all() = items.toList()
 @Synchronized fun since(at: Long) = items.filter { it.at >= at }
 @Synchronized fun restore(list: List<JournalEntry>) { items.clear(); items += list.takeLast(max) }

 /** آخر توقف غير طبيعي بعد آخر بدء مهمة، إن وُجد. */
 fun lastProblem(): JournalEntry? = all().lastOrNull { it.kind == JournalEntry.FAILED || it.kind == JournalEntry.CRASH || it.kind == JournalEntry.GUARD }

 /** نص التقرير: سطر لكل حدث بوقته المحلي. */
 fun render(since: Long, time: (Long) -> String): String = since(since).joinToString("\n") { e -> "${time(e.at)} ${e.kind} ${e.text}" + (e.shot?.let { " [shot]" } ?: "") }
}

/** حارس الجهاز: يوقف الوردية مؤقتاً عند انخفاض البطارية أو ارتفاع الحرارة ويكملها حين تتحسن، بهامش يمنع التذبذب. */
object ShiftGuard {
 const val LOW = 20; const val RESUME_LEVEL = 25
 const val HOT = 43f; const val COOL = 39f

 enum class Reason { NONE, BATTERY, HEAT }

 fun check(level: Int, charging: Boolean, tempC: Float, held: Reason): Reason = when {
  tempC >= HOT -> Reason.HEAT
  held == Reason.HEAT && tempC > COOL -> Reason.HEAT
  !charging && level in 0 until LOW -> Reason.BATTERY
  held == Reason.BATTERY && !charging && level in 0 until RESUME_LEVEL -> Reason.BATTERY
  else -> Reason.NONE
 }

 fun explain(r: Reason, level: Int, tempC: Float, ar: Boolean): String = when (r) {
  Reason.BATTERY -> if (ar) "توقفت مؤقتاً: البطارية $level% وليست على الشاحن. أكمل عند الشحن أو حين تصل $RESUME_LEVEL%." else "Paused: battery at $level% and not charging. Resuming when charging or at $RESUME_LEVEL%."
  Reason.HEAT -> if (ar) "توقفت مؤقتاً: حرارة الهاتف ${tempC.toInt()}°. أكمل حين يبرد." else "Paused: phone at ${tempC.toInt()}°. Resuming when it cools down."
  Reason.NONE -> if (ar) "تحسنت حالة الهاتف، مكمّل." else "Phone is fine again, carrying on."
 }
}

/** حصيلة تطبيق واحد في يوم واحد: ما أُرسل فيه، وهل قيّدته المنصة اليوم. */
@Serializable
data class AppDay(val day: Long, val sends: Int = 0, val blocked: Boolean = false)

/** ميزانية يومية لكل تطبيق تحمي الحساب من الإفراط، وتُصفَّر مع بداية كل يوم. */
object DailyBudget {
 fun current(d: AppDay?, today: Long): AppDay = if (d == null || d.day != today) AppDay(today) else d
 fun remaining(d: AppDay?, today: Long, cap: Int): Int = (cap - current(d, today).sends).coerceAtLeast(0)
 fun blocked(d: AppDay?, today: Long): Boolean = current(d, today).blocked
 fun after(d: AppDay?, today: Long, sends: Int, blocked: Boolean): AppDay = current(d, today).let { it.copy(sends = it.sends + sends, blocked = it.blocked || blocked) }

 /** استراحة بشرية متغيرة بين المهام بالثواني. */
 fun rest(random: kotlin.random.Random = kotlin.random.Random.Default): Int = 45 + random.nextInt(106)
}
