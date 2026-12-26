package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Apps
import ai.mirsad.planner.Quick
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

/** متى يبدأ الأمر التلقائي. */
@Serializable
sealed interface Trigger {
 /** [days] أيام ISO من 1 (الاثنين) إلى 7. [once] مرة واحدة ثم ينطفئ. */
 @Serializable @SerialName("time") data class At(val hour: Int, val minute: Int, val days: Set<Int> = (1..7).toSet(), val once: Boolean = false) : Trigger
 @Serializable @SerialName("note") data class Note(val app: String? = null, val from: String? = null, val word: String? = null) : Trigger
 @Serializable @SerialName("power") data class Power(val plugged: Boolean) : Trigger
}

/** رد على من كتب: نص صاحبه، أو يكتبه العقل. [direct] يرسل دون سؤال. */
@Serializable data class ReplyPlan(val text: String = "", val direct: Boolean = false)

@Serializable
data class Rule(val id: String, val said: String, val trigger: Trigger, val command: String = "", val reply: ReplyPlan? = null, val on: Boolean = true, val lastRun: Long = 0, val lastResult: String = "") {
 val reads get() = command == READ
 companion object { /** يقرأ الرسالة التي أطلقته. */ const val READ = "@read" }
}

/** يفهم «كل يوم الساعة 8 …» و«لما أشبك الشاحن …» و«لما توصل رسالة من أحمد …»، ويحسب الموعد التالي. */
object Auto {
 private val WHEN = setOf("لما", "لمن", "عندما", "بس", "كلما", "وقت", "اذا", "when", "whenever", "if")
 private val PLUG_OFF = Regex("(?:ا|ي|ت|ان|ين)?(?:فصل|شيل|نزع|قطع)\\S*|شلت|unplug\\S*|disconnect\\S*")
 private val PLUG_ON = Regex("(?:ا|ي|ت|ان|ين)?(?:شبك|وصل|حط|بدا|ركب)\\S*|حطيت|plug\\S*|connect\\S*|يشحن|اشحن|ينشحن|انشحن|charging")
 private val CHARGER = Regex("\\S*(?:شاحن|شحن|كهربا|كهرباء)|charg\\S*")
 private val ARRIVE = Regex("(?:ب|ت|ي)?(?:توصل|يوصل|وصل|تيجي|تجي|يجي|ييجي|اجت|اجا|يبعت|يبعث|تبعت|تبعث|بعت|بعث|يرسل|ترسل|ارسل|يراسل|تراسل|راسل|يكتب|تكتب|كتب)(?:ل?ني|لي|ت|تني)?|arrives?|comes?|messages?|texts?|sends?")
 private val THING = setOf("رساله", "رسائل", "مسج", "اشعار", "جديده", "جديد", "شي", "اي", "a", "an", "message", "notification", "new", "me", "i", "get", "my", "the", "لي", "الي")
 private val ACT = Regex("(?:و|ف)?(?:رد|ردلي|جاوب|جاوبه|قله|قوله|قلها|قللو|احكيله|احكيلها|اكتبله|ابعثله|ابعتله|اقرا|اقراها|اقرالي|خبرني|نبهني|قولي|احكيلي|ذكرني|افتح|افتحلي|شغل|شغلي|طفي|اطفي|اطفئ|سكر|اغلق|وقف|اوقف|ابعث|ابعت|ارسل|وطي|ارفع|علي|خلي|حط|حول|فعل|عطل|اعمل|ابحث|دور|لخص|لخصلي|شوف|اكتم|reply|answer|read|tell|open|turn|play|send|start|stop|set|search|mute|launch|summarize)")
 private val LISTEN = Regex("(?:و|ف)?(?:اقرا|اقراها|اقرالي|خبرني|نبهني|قولي|احكيلي|read|tell)")
 private val ANSWER = Regex("(?:و|ف)?(?:رد|ردلي|جاوب|جاوبه|قله|قوله|قلها|قللو|احكيله|احكيلها|اكتبله|ابعثله|ابعتله|reply|answer)")
 private val ALONE = Regex("تلقائي\\S*|لحالك|من حالك|من عندك|مباشره|بدون ما تسال\\S*|بلا ما تسال\\S*|without asking|automatically")
 private val DAYS = listOf("اثنين" to 1, "اتنين" to 1, "ثلاثاء" to 2, "ثلاثا" to 2, "تلاتا" to 2, "اربعاء" to 3, "اربعا" to 3, "خميس" to 4, "جمعه" to 5, "سبت" to 6, "احد" to 7,
  "monday" to 1, "tuesday" to 2, "wednesday" to 3, "thursday" to 4, "friday" to 5, "saturday" to 6, "sunday" to 7).toMap()

 fun parse(text: String, id: String): Rule? {
  // منبه أو مؤقت أو سؤال عن الوقت: له أمره الفوري
  if (Quick.parse(text) != null) return null
  val s = Said(text)
  if (s.n.size !in 3..80) return null
  return if (s.n[0] in WHEN) onEvent(s, text, id) else atTime(s, text, id)
 }

 private fun onEvent(s: Said, text: String, id: String): Rule? {
  // الشرط ينتهي عند أول فعل أمر بعد فعل الوصول أو الشبك
  val head = (1 until s.n.size).firstOrNull { CHARGER.matches(s.n[it]) } ?: (1 until s.n.size).firstOrNull { ARRIVE.matches(s.n[it]) } ?: return null
  val at = (head + 1 until s.n.size).firstOrNull { i -> ACT.matches(s.n[i]) && s.n[i] != "علي" } ?: return null
  val cond = 1 until at
  val rest = s.o.drop(at).toMutableList().also { it[0] = it[0].let { w -> if (w.length > 3 && (w.startsWith("و") || w.startsWith("ف")) && ACT.matches(TextSafety.normalizeArabic(w.drop(1)))) w.drop(1) else w } }
  if (CHARGER.matches(s.n[head])) {
   if (cond.any { "بطاريه" in s.n[it] }) return null
   val off = cond.any { PLUG_OFF.matches(s.n[it]) }
   if (!off && cond.none { PLUG_ON.matches(s.n[it]) || it == head && s.n[it].startsWith("ي") }) return null
   return Rule(id, text.trim(), Trigger.Power(!off), rest.joinToString(" "))
  }
  var app: String? = null; val name = ArrayList<String>(); var word: String? = null; var i = 1
  while (i < at) {
   val w = s.n[i]
   val a = s.appAt(i, at)
   when {
    a != null -> { app = a; i += if (w in Said.PREP) (if (i + 2 < at && Apps.find(s.n.subList(i + 1, i + 3).joinToString(" ")) != null) 3 else 2) else 1; continue }
    w == "فيها" || w == "فيه" || w == "containing" -> { word = s.o.subList(i + 1, at).dropWhile { TextSafety.normalizeArabic(it) in setOf("كلمه", "word") }.joinToString(" ").trim('«', '»', '"').ifBlank { null }; i = at; continue }
    i == head || w in THING || w in Said.PREP || ARRIVE.matches(w) -> Unit
    else -> name += s.o[i]
   }
   i++
  }
  val trigger = Trigger.Note(app, name.joinToString(" ").ifBlank { null }, word)
  val first = TextSafety.normalizeArabic(rest[0]).lowercase()
  if (ANSWER.matches(first)) {
   val alone = ALONE.find(Said(rest.joinToString(" ")).joined)
   var said = if (alone == null) rest.drop(1) else { val k = Said(rest.joinToString(" ")).n; val from = alone.value.split(' ').size; val p = k.indexOfFirst { it == alone.value.split(' ')[0] }; if (p < 0) rest.drop(1) else (rest.take(p) + rest.drop(p + from)).drop(1) }
   said = said.filterIndexed { n, w -> !(n < 2 && TextSafety.normalizeArabic(w) in setOf("عليه", "عليها", "عليهم", "him", "her")) }
   val msg = Said.message(said)
   return Rule(id, text.trim(), trigger, reply = ReplyPlan(msg, direct = msg.isNotEmpty() || alone != null))
  }
  if (LISTEN.matches(first) && rest.size <= 4) return Rule(id, text.trim(), trigger, Rule.READ)
  return Rule(id, text.trim(), trigger, rest.joinToString(" "))
 }

 private fun atTime(s: Said, text: String, id: String): Rule? {
  val used = BooleanArray(s.n.size)
  val h = s.n.indexOfFirst { it == "الساعه" || it == "at" || it == "عالساعه" || it == "علساعه" }
  if (h < 0) return null
  val (alarm, len) = (4 downTo 1).firstNotNullOfOrNull { k ->
   if (h + k >= s.n.size + 0 && h + k > s.n.size - 1) null else (Quick.parse("منبه الساعه " + s.n.subList(h + 1, h + 1 + k).joinToString(" ")) as? Quick.Alarm)?.let { it to k }
  } ?: return null
  for (i in h..h + len) used[i] = true
  if (h > 0 && s.n[h - 1] in setOf("علي", "ع")) used[h - 1] = true
  val days = sortedSetOf<Int>(); var every = false; var tomorrow = false
  s.n.forEachIndexed { i, w ->
   when {
    w in setOf("يوميا", "everyday", "daily") -> { every = true; used[i] = true }
    w in setOf("كل", "every") && s.n.getOrNull(i + 1) in setOf("يوم", "day") && DAYS[s.n.getOrNull(i + 2)?.removePrefix("ال")] == null -> { every = true; used[i] = true; used[i + 1] = true }
    w in setOf("كل", "every") -> {
     var k = i + 1; if (s.n.getOrNull(k) == "يوم") k++
     while (k < s.n.size) { val d = DAYS[s.n[k].removePrefix("و").removePrefix("ال")] ?: DAYS[s.n[k].removePrefix("ال")] ?: if (s.n[k] == "and") 0 else break; if (d > 0) days += d; k++ }
     if (days.isNotEmpty()) for (j in i until k) used[j] = true
    }
    w in setOf("بكرا", "بكره", "غدا", "tomorrow") -> { tomorrow = true; used[i] = true }
   }
  }
  val left = s.o.filterIndexed { i, _ -> !used[i] }
  if (left.isEmpty()) return null
  val command = left.joinToString(" ").trim(' ', '،', ',')
  // الموعد إما أول الكلام أو آخره؛ وسط رسالة يبعثها هو من كلامها لا من الجدول
  val span = used.indices.filter { used[it] }
  val atStart = span.first() == 0; val atEnd = span.last() == s.n.lastIndex && span.last() - span.first() == span.size - 1
  val recurring = every || days.isNotEmpty()
  if (!atStart && !(atEnd && (recurring || !LocalDriver.asksToSend(command) && !Regex("^(?:اكتب|ابحث|احجز|type|write|search|book)").containsMatchIn(TextSafety.normalizeArabic(command))))) return null
  if (Talk.isQuestion(command) && !recurring) return null
  return Rule(id, text.trim(), Trigger.At(alarm.hour, alarm.minute, if (days.isEmpty()) (1..7).toSet() else days, once = !recurring), command).let { r -> if (tomorrow) r.copy(trigger = (r.trigger as Trigger.At).copy(days = emptySet())) else r }
 }

 /** الموعد التالي بعد [now]. يوم بلا أيام محددة يعني غداً. */
 fun next(t: Trigger.At, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
  val n = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
  fun ms(d: LocalDateTime) = d.atZone(zone).toInstant().toEpochMilli()
  if (t.days.isEmpty()) return ms(n.toLocalDate().plusDays(1).atTime(t.hour, t.minute))
  for (i in 0..7L) {
   val d = n.toLocalDate().plusDays(i).atTime(t.hour, t.minute)
   if (d.isAfter(n) && d.dayOfWeek.value in t.days) return ms(d)
  }
  return ms(n.toLocalDate().plusDays(1).atTime(t.hour, t.minute))
 }

 fun fits(t: Trigger.Note, n: ai.mirsad.agent.Note): Boolean =
  (t.app == null || Apps.byPackage(n.pkg)?.key == t.app) && (t.from == null || People.same(t.from, n.who)) && (t.word == null || TextSafety.normalizeArabic(n.text).contains(TextSafety.normalizeArabic(t.word), ignoreCase = true))

 private val names = mapOf(1 to ("الاثنين" to "Mon"), 2 to ("الثلاثاء" to "Tue"), 3 to ("الأربعاء" to "Wed"), 4 to ("الخميس" to "Thu"), 5 to ("الجمعة" to "Fri"), 6 to ("السبت" to "Sat"), 7 to ("الأحد" to "Sun"))
 fun clock(h: Int, m: Int, ar: Boolean): String { val t = "${if (h % 12 == 0) 12 else h % 12}:${m.toString().padStart(2, '0')}"; return t + if (ar) (if (h < 12) " صباحاً" else " مساءً") else if (h < 12) " AM" else " PM" }

 /** متى، بكلام يقرؤه صاحبه ويتأكد منه. */
 fun whenText(t: Trigger, ar: Boolean): String = when (t) {
  is Trigger.At -> clock(t.hour, t.minute, ar).let { c -> when {
   t.days.isEmpty() -> if (ar) "غداً الساعة $c" else "Tomorrow at $c"
   t.once -> if (ar) "مرة واحدة، الساعة $c" else "Once, at $c"
   t.days.size == 7 -> if (ar) "كل يوم الساعة $c" else "Every day at $c"
   else -> (if (ar) "كل " else "Every ") + t.days.sorted().joinToString(if (ar) " و" else ", ") { d -> names.getValue(d).let { if (ar) it.first else it.second } } + (if (ar) " الساعة $c" else " at $c")
  } }
  is Trigger.Power -> if (t.plugged) (if (ar) "عند وصل الشاحن" else "When the charger is plugged in") else if (ar) "عند فصل الشاحن" else "When the charger is unplugged"
  is Trigger.Note -> (if (ar) "حين تصل رسالة" else "When a message arrives") + (t.from?.let { if (ar) " من $it" else " from $it" } ?: "") + (t.app?.let { k -> Apps.known.firstOrNull { it.key == k }?.let { if (ar) " على ${it.ar}" else " on ${it.en}" } } ?: "") + (t.word?.let { if (ar) " فيها «$it»" else " containing “$it”" } ?: "")
 }

 fun doText(r: Rule, ar: Boolean): String = when {
  r.reads -> if (ar) "يقرؤها لك بصوته" else "Reads it aloud to you"
  r.reply != null && r.reply.text.isNotEmpty() -> if (ar) "يرد: «${r.reply.text}»" else "Replies: “${r.reply.text}”"
  r.reply != null -> if (r.reply.direct) (if (ar) "يكتب رداً ويرسله وحده" else "Writes a reply and sends it") else if (ar) "يكتب رداً وينتظر موافقتك" else "Writes a reply and waits for your OK"
  else -> r.command
 }
}

/** يمنع الرد التلقائي من الدوران مع رد آلي آخر، ومن إزعاج الناس. */
class ReplyBrake(private val clock: () -> Long = System::currentTimeMillis) {
 private val sent = ArrayList<Pair<String, Long>>()
 @Synchronized fun may(who: String): Boolean {
  val now = clock(); sent.removeAll { now - it.second > 60 * 60_000 }
  return sent.none { it.first == who && now - it.second < 60_000 } && sent.count { it.first == who } < 6 && sent.size < 30
 }
 @Synchronized fun sent(who: String) { sent += who to clock() }
}
