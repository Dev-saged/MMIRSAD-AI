package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Apps

/** سؤال واحد قصير يكمل أمراً ناقصاً. [options] خيارات جاهزة للضغط، و[join] يبني الأمر الكامل من جوابه. */
class Question(val ask: String, val options: List<String> = emptyList(), val join: (String) -> String)

/**
 * يكشف ما ينقص الأمر قبل أن يبدأ: لمن الرسالة؟ وما نصها؟ وعن ماذا يبحث؟ وأي تطبيق من المتشابهين؟
 * ما كان واضحاً لا يُسأل عنه.
 */
object Clarify {
 private val SEND = setOf("ابعث", "ابعت", "ابعثلي", "ارسل", "ارسللي", "send")
 private val THING = setOf("رساله", "مسج", "واتس", "رد", "message", "a", "text")
 private val SEARCH = setOf("ابحث", "دور", "فتش", "ابحثلي", "دورلي", "search")
 private val OPEN = setOf("افتح", "افتحلي", "شغل", "شغلي", "open", "launch")
 private val EMPTY = setOf("تطبيق", "برنامج", "التطبيق", "البرنامج", "هاد", "شي", "app", "the")
 private val CONTENT = setOf("انه", "انو", "ان", "اني", "وقله", "قله", "قوله", "وقوله", "احكيله", "واحكيله", "نصها", "فيها", "وقلها", "قلها", "saying", "that", "say")

 /** [apps] أسماء التطبيقات المثبتة التي يطابقها الاسم، و[chats] تطبيقات المراسلة المثبتة. */
 fun gap(text: String, ar: Boolean, apps: (String) -> List<String>, chats: List<String>): Question? {
  val s = Said(text)
  if (s.n.isEmpty() || s.n.size > 14) return null
  val base = s.o.joinToString(" ")
  fun q(a: String, e: String) = if (ar) a else e
  val v = s.n[0]
  if (v in SEND) return send(s, base, ar, chats)
  if (v in SEARCH) {
   val app = s.app()
   val left = s.n.drop(1).filterIndexed { i, w -> w !in Said.PREP && w !in setOf("عن", "for", "لي") && !(app != null && (Apps.find(w)?.key == app || s.appAt(i + 1, s.n.size) == app)) }
   if (left.isEmpty()) return Question(q("عن ماذا أبحث؟", "What should I search for?")) { a -> if (app != null) q("ابحث ${s.o.drop(1).joinToString(" ")} عن $a", "search in $app for $a") else q("ابحث عن $a", "search for $a") }
  }
  if (v in OPEN) {
   val name = s.o.drop(1).filter { TextSafety.normalizeArabic(it).lowercase() !in EMPTY }
   if (name.isEmpty() && s.n.size <= 3) return Question(q("أي تطبيق أفتح؟", "Which app should I open?")) { a -> "${s.o[0]} $a" }
   if (name.size <= 2 && name.isNotEmpty() && Apps.find(name.joinToString(" ")) == null) {
    val found = apps(name.joinToString(" ")).distinct()
    // اسم مطابق تماماً لا يحتاج سؤالاً
    if (found.size in 2..6 && found.none { TextSafety.normalizeArabic(it).equals(TextSafety.normalizeArabic(name.joinToString(" ")), true) }) return Question(q("أي واحد تقصد؟", "Which one do you mean?"), found.take(4)) { a -> "${s.o[0]} $a" }
   }
  }
  return null
 }

 private fun send(s: Said, base: String, ar: Boolean, chats: List<String>): Question? {
  fun q(a: String, e: String) = if (ar) a else e
  val rest = s.n.drop(1)
  val app = s.app()
  // المستلم: «لأحمد» أو «إلى أحمد» أو «to Ahmad»
  val glued = rest.indexOfFirst { it.length > 2 && it.startsWith("ل") && it !in setOf("لي", "لما", "لانه", "لان", "لو", "ليش", "لكن") }
  val apart = rest.indexOfFirst { it in setOf("الي", "to") }
  val at = listOf(glued, apart).filter { it >= 0 }.minOrNull()
  val mark = rest.indexOfFirst { it in CONTENT }
  val body = rest.filterIndexed { i, w -> w !in THING && w !in Said.PREP && s.appAt(i + 1, s.n.size) == null && Apps.find(w) == null && (i == 0 || s.appAt(i, s.n.size) == null) }
  if (at == null || mark in 0 until at) {
   if (body.isEmpty() && mark < 0) return Question(q("لمن أرسلها؟", "Who should I send it to?")) { a -> q("$base إلى $a", "$base to $a") }
   return null
  }
  // بعد المستلم لا كلمة سوى التطبيق: النص ناقص. اسم من كلمتين يُحسب اسماً
  val after = rest.drop(if (at == apart) at + 2 else at + 1).filterIndexed { i, w -> val k = i + (if (at == apart) at + 2 else at + 1) + 1; w !in THING && w !in Said.PREP && s.appAt(k, s.n.size) == null && Apps.find(w) == null }
  if (mark < 0 && after.isEmpty()) return Question(q("ماذا أكتب له؟", "What should I say?")) { a -> q("$base وقله $a", "$base saying $a") }
  if (app == null && chats.size > 1) return Question(q("على أي تطبيق؟", "On which app?"), chats.take(4)) { a -> val i = s.o.indexOfFirst { TextSafety.normalizeArabic(it).lowercase() in CONTENT }; if (i > 0) q(s.o.take(i).joinToString(" ") + " على $a " + s.o.drop(i).joinToString(" "), s.o.take(i).joinToString(" ") + " on $a " + s.o.drop(i).joinToString(" ")) else q("على $a: $base", "on $a: $base") }
  return null
 }

 /** جواب قصير على السؤال، لا أمر جديد. */
 fun answers(text: String, q: Question): Boolean {
  if (q.options.any { TextSafety.normalizeArabic(it).equals(TextSafety.normalizeArabic(text.trim()), true) }) return true
  return !Talk.isOrder(text) && ai.mirsad.planner.Quick.parse(text) == null
 }
}

/** يبدأ من الكلام قبل أن ينتهي: ما يؤمَن فعله الآن هو فتح التطبيق المطلوب فقط. */
object Early {
 private val OPEN = setOf("افتح", "افتحلي", "شغل", "شغلي", "ادخل", "خش", "فوت", "روح", "open", "launch")
 private val STOP = setOf("لا", "مش", "ما", "بلاش", "don't", "dont", "not", "لما", "كل", "اذا", "when", "every")

 /** مفتاح التطبيق الذي بدأ به كلامه، بشرط أن يكون بعده كلام: «افتح يوتيوب و…»، فلا يُفتح نصف اسم. */
 fun app(partial: String, installed: (String) -> Boolean): String? {
  val s = Said(partial)
  if (s.n.size < 3 || s.n[0] !in OPEN || s.n.take(2).any { it in STOP }) return null
  var i = 1; while (s.n.getOrNull(i) in setOf("تطبيق", "برنامج", "علي", "ع", "الي", "app", "the")) i++
  for (k in 3 downTo 1) {
   if (i + k > s.n.size - 1) continue
   val name = s.n.subList(i, i + k).joinToString(" ")
   val next = s.n[i + k]
   val a = Apps.find(name) ?: continue
   // «يوتيوب ميوزك» و«المتجر الإلكتروني»: ما بعد الاسم قد يكون منه
   if (!next.startsWith("و") && next !in setOf("ثم", "بعدين", "and", "then") || installed("$name $next")) return null
   return a.key.takeIf { installed(it) }
  }
  return null
 }
}
