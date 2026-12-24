package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Apps
import ai.mirsad.planner.Quick

/**
 * «لا، قصدي تلجرام» بعد «افتح واتساب»: يفهم التصحيح القريب ويعيد الأمر كاملاً كما أراده صاحبه.
 * لا يعمل إلا بعبارة تصحيح صريحة، فلا يُخلط كلام جديد بأمر سابق.
 */
object Correction {
 sealed interface Result {
  /** الأمر بعد تصحيحه. */
  data class Command(val text: String) : Result
  /** تصحيح لا يُعرف مكانه من الجملة بالقواعد؛ يصوغه النموذج من الاثنين. */
  data class Rewrite(val before: String, val said: String) : Result
 }

 private val again = Regex("^(?:(?:لا )?(?:جرب|جربها|حاول|عيد|عيدها|اعد|اعدها|كرر|كررها)(?: المحاوله)?(?: (?:مره|كمان مره|مره (?:ثانيه|تانيه|اخري)|من جديد))*|كمان مره|try (?:it )?again|once more|do it again)$")
 private val meant = Regex("^(?:(?:لا+|لع|no|nope)(?: (?:لا|استني|لحظه|wait))* )?(?:كان )?(?:قصدي|اقصد|بقصد|قصدت|i mean|i meant|actually)(?: (?:انه|ان|هو|هي))? (.+)$")
 private val not = Regex("^(?:(?:لا+|لع|no) )?(?:مش|مو|موش|ليس|not) (.+?)(?: (?:بل|قصدي|اقصد|but|i mean))? (\\S+(?: \\S+){0,3})$")
 private val instead = Regex("^(.+?) (?:مش|مو|بدل|بدال|instead of|not) (.+)$")
 private val no = Regex("^(?:لا+|لع|no|nope)(?: (?:لا|استني|لحظه|wait))* (.+)$")
 /** بعد «لا» هذه ليست تصحيحاً للأمر. */
 private val refusal = Regex("^(?:شكر|ما |مش |مو |خلص|تمام|بس|داعي|يهم|مشكل|اله|والله|تعمل|تفتح|ترسل|تبعت|تحذف|بد|اريد|thank|problem|need|don'?t|way)")
 private val joints = setOf("في", "من", "علي", "الي", "ثم", "عن", "مع", "بعدين", "and", "then", "in", "on", "to", "for", "from")

 /** أفعال مفعولها كل ما بعدها. */
 private val oneThing = setOf("افتح", "افتحلي", "شغل", "شغلي", "طفي", "اطفي", "سكر", "ادخل", "روح", "نزل", "حمل", "open", "launch", "install", "download")

 private val lastPlace = Regex("^(\\S+ .*و(?:ادخل|روح|افتح|اضغط)(?: علي| الي)? )(.+)$")

 private fun plain(s: String) = TextSafety.normalizeArabic(s).replace(Regex("[،,.!؛;:]+"), " ").replace(Regex("\\s+"), " ").trim()
 private fun digits(s: String) = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")
 private fun whole(x: String) = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(x)}(?![\\p{L}\\p{N}])")

 fun of(before: String, said: String): Result? {
  if (said.trimEnd().let { it.endsWith('?') || it.endsWith('؟') } || said.length > 120) return null
  val s = plain(said); val prev = plain(before)
  if (prev.isEmpty()) return null
  if (again.matches(s)) return Result.Command(before.trim())
  // «مش قطط، كلاب»: الكلمة المرفوضة موجودة في الأمر فيُعرف مكان البديل
  not.find(s)?.let { m -> val (bad, good) = m.destructured; if (whole(bad).containsMatchIn(prev)) return Result.Command(prev.replaceFirst(whole(bad), good)) }
  val clear = meant.find(s)?.groupValues?.get(1)
  val body = clear ?: no.find(s)?.groupValues?.get(1)?.takeUnless { refusal.containsMatchIn(it) } ?: return null
  instead.find(body)?.let { m -> val (good, bad) = m.destructured; if (whole(bad).containsMatchIn(prev)) return Result.Command(prev.replaceFirst(whole(bad), good)) }
  if (Quick.parse(body) != null || Talk.isOrder(body)) return Result.Command(body)
  // «لا …» وحدها قد تكون بداية كلام؛ لا تُحسب تصحيحاً إلا إن كانت قصيرة
  if (clear == null && body.split(' ').size > 4) return null
  val number = Regex("\\d+"); val n = digits(body)
  if (number.matches(n.removeSuffix("%").trim())) { val p = digits(prev); if (number.findAll(p).count() == 1) return Result.Command(p.replace(number, number.find(n)!!.value)) }
  val words = prev.split(' ')
  // أمر من فعل ومفعول واحد: يتبدل المفعول ويبقى الفعل
  if ((words.size == 2 && !words[1].startsWith("ل") || words.size in 3..4 && words[0] in oneThing) && words.drop(1).none { it in joints || it.length > 3 && it.startsWith("و") && Talk.isOrder(it.drop(1)) }) return Result.Command(words[0] + " " + body)
  // «افتح ملفاتي وادخل على الصور» ثم «لا، التنزيلات»: يتبدل آخر ما طُلب، إلا إن سمّى تطبيقاً فقد يقصد الأول
  lastPlace.find(prev)?.let { m -> val (start, place) = m.destructured; if (place.split(' ').none { it in joints } && Apps.find(body) == null) return Result.Command(start + body) }
  return Result.Rewrite(before.trim(), said.trim())
 }

 const val SYSTEM = "The owner gave a phone command, then corrected it. Write the single corrected command in the owner's language and words, changing only what the correction changes. Reply with the command alone, one line, no quotes, no explanation."
 fun user(r: Result.Rewrite) = "COMMAND: ${TextSafety.clean(r.before, 300)}\nCORRECTION: ${TextSafety.clean(r.said, 120)}\nCORRECTED COMMAND:"

 /** يقبل صياغة النموذج فقط إن بقيت من كلام صاحبه نفسه: لا كلمة لم يقلها. */
 fun accept(r: Result.Rewrite, raw: String?): String? {
  val line = raw?.lineSequence()?.map { it.trim(' ', '"', '«', '»', '.', '*') }?.firstOrNull { it.isNotBlank() }?.removePrefix("CORRECTED COMMAND:")?.trim() ?: return null
  val known = Words.of(r.before + " " + r.said).map { it.removePrefix("و") }.let { w -> w + w.map { "ل$it" } }.toSet()
  val new = Words.of(line).map { it.removePrefix("و") }
  return line.takeIf { it.length <= 300 && new.size >= 2 && new.all { w -> w in known } && Words.of(line) != Words.of(r.before) }
 }
}
