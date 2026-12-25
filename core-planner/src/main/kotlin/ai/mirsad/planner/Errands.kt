package ai.mirsad.planner

import ai.mirsad.common.TextSafety

/** نوع الخطوة الواحدة من أمر مركّب. ما ليس له مسار معروف هو [DO]: هدف يقوده النموذج على الشاشة. */
enum class Act { OPEN, SEARCH, PLAY, QUALITY, WAIT, READ, EXIT, BACK, DO }

/** خطوة واحدة: ماذا يُفعل، في أي تطبيق، وبأي قيمة. [said] كلام صاحب الهاتف نفسه لهذه الخطوة. */
data class Errand(val act: Act, val app: String?, val value: String = "", val said: String = "") {
 /** الخطوة كما تُعرض لصاحبها. */
 fun title(ar: Boolean): String {
  val name = app?.let { k -> Apps.find(k)?.let { if (ar) it.ar else it.en } ?: k }
  return when (act) {
   Act.OPEN -> if (ar) "افتح $name" else "Open $name"
   Act.SEARCH -> if (ar) "ابحث عن «$value»" else "Search for “$value”"
   Act.PLAY -> if (ar) "شغّل الفيديو" else "Play the video"
   Act.QUALITY -> when (value) {
    MIN -> if (ar) "اختر أقل جودة" else "Pick the lowest quality"
    MAX -> if (ar) "اختر أعلى جودة" else "Pick the highest quality"
    else -> if (ar) "اضبط الجودة على $value" else "Set quality to $value"
   }
   Act.WAIT -> if (ar) "استمر $value ثانية" else "Keep going for $value seconds"
   Act.READ -> if (ar) "اقرأ وأجبك: ${said.ifBlank { value }}" else "Read and answer: ${said.ifBlank { value }}"
   Act.EXIT -> if (ar) "اخرج من التطبيق" else "Leave the app"
   Act.BACK -> if (ar) "ارجع" else "Go back"
   Act.DO -> said.ifBlank { value }
  }
 }

 /** كيف نعرف أن الخطوة نجحت. */
 fun done(ar: Boolean): String = when (act) {
  Act.OPEN -> if (ar) "التطبيق ظاهر على الشاشة" else "The app is on screen"
  Act.SEARCH -> if (ar) "نتائج «$value» ظاهرة" else "Results for “$value” are showing"
  Act.PLAY -> if (ar) "المشغّل ظاهر والفيديو يعمل" else "The player is showing and the video plays"
  Act.QUALITY -> if (ar) "اختيرت الجودة من قائمة المشغّل" else "The quality was picked in the player"
  Act.WAIT -> if (ar) "مرت $value ثانية دون احتساب الإعلان" else "$value seconds passed, ads not counted"
  Act.READ -> if (ar) "قُرئت الشاشة وكُتب الجواب" else "The screen was read and answered"
  Act.EXIT -> if (ar) "الشاشة الرئيسية ظاهرة" else "The home screen is showing"
  Act.BACK -> if (ar) "تغيّرت الشاشة" else "The screen changed"
  Act.DO -> ""
 }

 companion object { const val MIN = "min"; const val MAX = "max" }
}

/** نتيجة التقسيم. [sure] صحيح حين فُهمت كل جملة بفعلها؛ وإلا يُستشار النموذج. */
data class Itinerary(val errands: List<Errand>, val sure: Boolean)

/**
 * يقسم كلام صاحب الهاتف، فصيحاً أو عامياً، إلى خطوات مرتبة. يعمل في الكود بلا نموذج:
 * يعرف بداية كل خطوة من فعلها بعد أداة عطف، بكل صيغه (افتح، تفتح، بتفتحلي، بفتح)، فلا يسقط خطوة.
 */
object Errands {
 const val MAX = 14
 const val WEB = "chrome"

 private enum class Verb { OPEN, SEARCH, PLAY, READ, SEE, WAIT, EXIT, BACK, DO }

 private const val P = "(?:[اتين]|بت|بن|بي)?"
 private const val S = "(?:لي|لنا|لو|له|لها|ها|ه|ي|و|ني|يلي)?"
 private fun rx(body: String) = Regex("^(?:$P(?:$body)$S)$")
 private val verbs: List<Pair<Verb, Regex>> = listOf(
  Verb.OPEN to rx("فتح|فتاح|دخل|دخول|فوت|خش|روح|ذهب|ذهاب|توجه|نتقل|open|launch|go|enter"),
  Verb.SEARCH to rx("بحث|دور|فتش|search|find|google|look"),
  Verb.PLAY to rx("شغل|تشغيل|play"),
  Verb.READ to rx("قرا|قراءه|لخص|تلخيص|عطي|عطيني|خبر|خبرني|قول|قل|حكي|هات|هاتلي|جيب|جمع|حضر|read|summarize|summarise|tell|give"),
  Verb.SEE to rx("شوف|شوفلي|نظر|ورجي|ورجيني|فرجي|فرجيني|وريني|check|see"),
  Verb.WAIT to rx("سمع|ستمع|استماع|نتظر|انتظار|ستني|ستنا|شاهد|مشاهده|تفرج|خلي|خليه|خليها|wait|listen|watch"),
  Verb.EXIT to rx("خرج|خروج|طلع|سكر|غلق|اغلاق|قفل|exit|close|quit|leave"),
  Verb.BACK to rx("رجع|رجوع|back"),
  Verb.DO to rx("كتب|كتابه|حسب|رسل|ارسال|بعث|بعت|رد|رن|حذف|مسح|فرغ|ضغط|نقر|ختر|ختار|فعل|تفعيل|عطل|تعطيل|طفي|طفئ|نزل|حمل|تحميل|حفظ|نسخ|تصل|اتصال|صور|سجل|علق|عمل|حط|ضيف|ضف|غير|تغيير|نشر|شارك|حجز|سوي|ساوي|دفع|شتري|بدل|كبر|صغر|رفع|وطي|زيد|قلل|تابع|مرر|type|write|send|tap|press|turn|set|add|delete|call|save|scroll|enable|disable"),
 )
 private val nouns = Regex("^(?:فتح|دخول|ذهاب|بحث|تشغيل|قراءه|تلخيص|استماع|انتظار|مشاهده|خروج|اغلاق|رجوع|كتابه|ارسال|تفعيل|تعطيل|تحميل|اتصال|تغيير)$")
 private fun verb(word: String): Verb? {
  // «بالدخول» و«ثم الخروج»: المصدر وحده يقبل أداة التعريف
  val noun = word.removePrefix("بال").removePrefix("ال").takeIf { it != word && nouns.matches(it) }
  for (form in listOfNotNull(noun, word, word.removePrefix("ب"))) { if (form.length >= 2) verbs.firstOrNull { it.second.matches(form) }?.let { return it.first } }
  return null
 }

 /** هل الكلمة بأي صيغة من صيغها فعل دخول أو تشغيل أو إطفاء؟ «تدخل» مثل «ادخل». */
 fun opens(word: String) = verb(word) == Verb.OPEN
 fun turnsOn(word: String) = Regex("^$P(?:شغل|فعل|enable|on)$S$").matches(word)
 fun turnsOff(word: String) = Regex("^$P(?:طفي|طفئ|عطل|سكر|وقف|off|disable)$S$").matches(word)

 /** هدف واحد باسمه: «ادخل على Battery»، «شغل الوضع الداكن». [on] فارغ حين يكون فتحاً لا مفتاحاً. */
 data class Named(val name: String, val on: Boolean?)

 fun named(goal: String): Named? {
  val ws = goal.split(Regex("\\s+")).map(::Word).filter { it.shown.isNotEmpty() }
  if (ws.size !in 2..7) return null
  val first = ws[0].norm
  val on = when { turnsOn(first) -> true; turnsOff(first) -> false; opens(first) || Regex("^$P(?:ضغط|نقر|كبس|ختار|ختر|tap|press|select|choose)$S$").matches(first) -> null; else -> return null }
  val rest = ws.drop(1).dropWhile { it.norm in preps || it.norm in setOf("زر", "قسم", "صفحه", "قائمه", "تبويب", "خيار", "button") }
  // فعل ثانٍ في الجملة يعني هدفاً مركباً لا اسماً
  if (rest.isEmpty() || rest.size > 5 || rest.any { w -> loose(w.norm)?.let(::verb) != null } || rest.any { it.norm in anyWords }) return null
  return Named(rest.shown(), on)
 }

 private val joiners = setOf("ثم", "بعدين", "بعدها", "بعد", "وبعد", "وبعدين", "وبعدها", "ذلك", "هيك", "كده", "then", "and", "after", "that", "كمان", "ايضا")
 private val filler = setOf("ممكن", "بدي", "بدك", "عايزك", "عاوزك", "ابيك", "ابغاك", "ياك", "بدنا", "اريد", "اريدك", "عايز", "عاوز", "ابغي", "ابي", "قم", "قوم", "تقوم", "لو", "سمحت", "فضلك", "من", "رجاء", "ياريت", "ريت", "يا", "ان", "انك", "خليني", "خلينا", "حاول", "please", "can", "you", "could", "i", "want", "to", "الان", "هلا", "هلق", "اذا", "تكرمت")
 private val preps = setOf("عن", "علي", "على", "ع", "عال", "في", "الي", "الى", "ل", "لي", "for", "on", "in", "to", "at", "about", "the", "from", "من", "a", "app", "application", "تطبيق", "برنامج")
 private val media = Regex("(?:^|\\s)(?:ال|لل|ب|بال)?(?:فيديو|فديو|فيديوهات|مقطع|مقاطع|اغنيه|اغاني|سوره|قران|تلاوه|موسيقي|مسلسل|فيلم|حلقه|بودكاست|نشيد|اناشيد|بث|video|videos|song|music|clip|episode)(?:ه|ها)?(?=\\s|$)")
 private val mediaWord = Regex("^(?:ال|لل|ب|بال)?(?:فيديو|فديو|فيديوهات|مقطع|مقاطع|video|videos|clip)(?:ه|ها)?$")
 private val anyWords = setOf("اي", "اول", "ثاني", "ثالث", "واحد", "له", "لها", "الو", "الها", "تبعه", "تبعها", "عنه", "عنها", "منه", "منها", "any", "first", "a", "one", "his", "her", "of", "him", "مناسب", "النتائج", "نتيجه", "نتائج", "فيه", "الفيديو")
 private val web = setOf("جوجل", "google", "النت", "الانترنت", "انترنت", "الويب", "web", "internet", "جوجل كروم")
 private val mediaApps = setOf("youtube")
 private val about = Regex("^(?:بعض\\s+)?(?:ال)?(?:معلومات|معلومه|ملخص|خلاصه|نبذه|تفاصيل|شي|اشياء|info|information|summary|details)\\s*")
 private val refers = Regex("^(رقم|عنوان|موقع|صور|اخبار|سعر|حساب|مواعيد|عمر)(?:ه|ها|هم)$")

 private val quality = Regex("(?:^|\\s)(?:ب|علي |على |و)?(?:ال)?(?:جوده|دقه|quality)\\s*(?:علي |على |الي |to )?\\s*(\\d{3,4})\\s*(?:p|بكسل)?(?=\\s|$)|(?:^|\\s)(\\d{3,4})p(?=\\s|$)")
 private val lowest = Regex("(?:^|\\s)(?:ب|علي |على )?(?:اقل|ادني|اضعف|lowest)\\s+(?:ال)?(?:جوده|دقه|quality)(?=\\s|$)")
 private val highest = Regex("(?:^|\\s)(?:ب|علي |على )?(?:اعلي|افضل|احسن|highest|best)\\s+(?:ال)?(?:جوده|دقه|quality)(?=\\s|$)")
 private val counted = mapOf("خمس" to 5, "عشر" to 10, "عشره" to 10, "ربع" to -1, "نص" to -2, "نصف" to -2, "ثلاث" to 3, "اربع" to 4, "ست" to 6, "سبع" to 7, "ثمن" to 8, "ثمان" to 8, "تسع" to 9, "عشرين" to 20, "ثلاثين" to 30, "خمستعشر" to 15)
 private val span = Regex("(?:^|\\s)(?:(?:لمده|مده|اول|حوالي|for|first)\\s+)*(?:(\\d{1,4}|${counted.keys.joinToString("|")})\\s*)?(ثانيه|ثواني|ثوان|ثانيتين|دقيقه|دقايق|دقائق|دقيقتين|seconds?|secs?|minutes?|mins?)(?:\\s+(?:منه|منها|من الفيديو|فقط|بس))?(?=\\s|$)")

 /** المدة بالثواني إن ذُكرت. */
 fun seconds(text: String): Int? {
  val m = span.find(digits(TextSafety.normalizeArabic(text))) ?: return null
  val unit = m.groupValues[2]
  if (unit == "ثانيتين") return 2
  if (unit == "دقيقتين") return 120
  val scale = if (unit.startsWith("د") || unit.startsWith("m")) 60 else 1
  val n = m.groupValues[1].let { g -> g.toIntOrNull() ?: counted[g] ?: 1 }
  return when (n) { -1 -> scale / 4; -2 -> scale / 2; else -> n * scale }.coerceIn(1, 3600)
 }

 private fun digits(s: String) = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")

 private class Word(raw: String) {
  /** الكلمة نفسها بلا واو العطف أو فائه. */
  fun bare() = Word(shown.drop(1))
  val comma = raw.trimEnd().lastOrNull() in setOf('،', ',', '.', '؛', ';')
  val shown = raw.trim('،', ',', '.', '؟', '?', '!', '؛', ';', ':', '"', '«', '»')
  val norm = digits(TextSafety.normalizeArabic(shown))
 }

 private data class Part(val verb: Verb?, val words: List<Word>)

 private fun loose(w: String): String? = w.takeIf { it.length > 3 && (it[0] == 'و' || it[0] == 'ف') }?.drop(1)

 private fun parts(text: String): Pair<List<Part>, Boolean> {
  val words = text.replace("،", "، ").split(Regex("\\s+")).map(::Word).filter { it.shown.isNotEmpty() }
  val out = ArrayList<Part>(); var cur = ArrayList<Word>(); var verb: Verb? = null
  var sure = true; var open = true; var soft = false
  fun flush() { if (verb != null || cur.isNotEmpty()) out += Part(verb, cur); cur = ArrayList(); verb = null }
  for (w in words) {
   val n = w.norm; val rest = loose(n)
   // «روح ع اليوتيوب شوف فيديو»: بعد اسم التطبيق يبدأ فعل جديد بلا واو
   val afterApp = !open && verb == Verb.OPEN && cur.size in 2..5 && cur.last().let { Apps.find(it.norm) ?: Apps.find(it.norm.removePrefix("ل")) } != null
   val found = if (open || soft || afterApp) verb(n) ?: rest?.let(::verb) else rest?.let(::verb)
   when {
    open && n in filler || rest != null && rest in filler && rest.length > 2 -> { if (!open) flush(); open = true }
    n in joiners && (open || n != "بعد" && n != "that") -> { if (!open) flush(); open = true }
    found != null -> { if (!open) flush(); verb = found; cur.add(if ((open || soft || afterApp) && verb(n) != null) w else w.bare()); open = false }
    // بعد أداة عطف كلمة لا نعرفها: قد تكون فعلاً، والنموذج يحكم
    open -> { cur.add(w); open = false; sure = false }
    // بعد «افتح كذا» كل ما يبدأ بواو خطوة جديدة داخله، ولو لم نعرف فعلها
    afterApp && n[0] == 'و' && n.length > 3 -> { flush(); verb = Verb.DO; cur.add(w.bare()) }
    else -> { if (rest != null && rest.length >= 4 && rest[0] == 'ت' && Regex("^ت\\p{L}{3,}(?:لي|ها|ه)?$").matches(rest) && Apps.find(rest) == null) sure = false; cur.add(w) }
   }
   soft = w.comma
  }
  flush()
  return out to sure
 }

 private fun List<Word>.shown() = joinToString(" ") { it.shown }.trim()
 private fun List<Word>.norm() = joinToString(" ") { it.norm }.trim()

 /** أول تطبيق مذكور في الكلمات: موضعه وطوله ومفتاحه. */
 private fun appAt(ws: List<Word>, installed: (String) -> Boolean, exact: Boolean): Triple<Int, Int, String>? {
  for (i in ws.indices) for (n in 3 downTo 1) {
   if (i + n > ws.size) continue
   val name = ws.subList(i, i + n).norm()
   val bare = listOf(name, name.removePrefix("ب"), name.removePrefix("لل"), name.removePrefix("ل"), name.removePrefix("عال"), name.replace(Regex("^عال"), "ال")).distinct()
   if (bare.any { it in web }) return Triple(i, n, WEB)
   bare.firstNotNullOfOrNull { b -> b.takeIf { it.length >= 3 }?.let { Apps.find(it) } }?.let { a ->
    // «متصفح كروم» اسم واحد من كلمتين كل منهما اسم
    var len = n
    while (i + len < ws.size && (Apps.find(ws[i + len].norm)?.key == a.key || a.key == WEB && ws[i + len].norm in web)) len++
    return Triple(i, len, a.key)
   }
   if (exact && i == 0 && name.length >= 3 && installed(ws.subList(i, i + n).shown())) return Triple(i, n, ws.subList(i, i + n).shown())
  }
  return null
 }

 private fun trim(ws: List<Word>): List<Word> = ws.dropWhile { it.norm in preps }.dropLastWhile { it.norm in preps || it.norm in setOf("و", "متصفح", "المتصفح") }

 private fun without(ws: List<Word>, at: Triple<Int, Int, String>?): List<Word> {
  at ?: return ws
  val before = ws.take(at.first).dropLastWhile { it.norm in preps || it.norm in setOf("متصفح", "المتصفح") }
  return before + ws.drop(at.first + at.second)
 }

 /** يحذف من الكلمات المدى الذي طابقه التعبير في نصها الموحّد. */
 private fun cut(ws: List<Word>, m: MatchResult?): List<Word> {
  m ?: return ws
  var at = 0
  return ws.filter { w -> val from = at; val to = at + w.norm.length; at = to + 1; to <= m.range.first || from > m.range.last }
 }

 fun split(text: String, installed: (String) -> Boolean = { false }): Itinerary {
  val (parts, clean) = parts(TextSafety.clean(text, 1000))
  val out = ArrayList<Errand>(); var sure = clean
  var app: String? = null; var topic = ""; var searched: String? = null
  fun add(e: Errand) { out += e }
  fun doIt(p: Part) { val said = p.words.shown(); if (said.isNotBlank()) add(Errand(Act.DO, app, said, said)) }
  for (p in parts) {
   val said = p.words.shown()
   val rest = if (p.verb == null) p.words else p.words.drop(1)
   var body = rest
   val q = quality.find(body.norm()); val low = lowest.find(body.norm()); val high = highest.find(body.norm())
   val level = when { q != null -> q.groupValues[1].ifEmpty { q.groupValues[2] }; low != null -> Errand.MIN; high != null -> Errand.MAX; else -> null }
   if (level != null) body = cut(body, q ?: low ?: high)
   fun level() { if (level != null) add(Errand(Act.QUALITY, app, level, said)) }
   val isMedia = media.containsMatchIn(body.norm())
   // «ابحث عن تلجرام»: ما بعد «عن» هو المطلوب لا مكان البحث
   val named = if (p.verb == Verb.SEARCH || p.verb == Verb.READ || p.verb == Verb.SEE) body.indices.firstOrNull { i -> body[i].norm in setOf("علي", "ع", "عال", "في", "من", "on", "in", "from") || Regex("^ب\\p{L}{3,}").matches(body[i].norm) }?.let { body.drop(it) } else body
   val at = named?.let { appAt(it, installed, p.verb == Verb.OPEN || p.verb == Verb.PLAY) }?.let { Triple(it.first + body.size - named.size, it.second, it.third) }?.takeIf { a -> body.getOrNull(a.first - 1)?.norm != "عن" }
   fun play(target: List<Word>) {
    val time = span.find(target.norm()); val secs = seconds(target.norm())
    val left = trim(without(cut(target, time), appAt(cut(target, time), { false }, false)))
    app = at?.third ?: app ?: "youtube"
    val nth = when { left.any { it.norm in setOf("ثاني", "second") } -> "2"; left.any { it.norm in setOf("ثالث", "third") } -> "3"; else -> "" }
    val term = trim(left.filterNot { it.norm in anyWords || mediaWord.matches(it.norm) }).map { w -> w }.shown().let { if (left.any { w -> mediaWord.matches(w.norm) } && it.startsWith("ل") && it.length > 4) it.drop(1) else it }
    if (term.isNotBlank() && TextSafety.normalizeArabic(term) != searched?.let(TextSafety::normalizeArabic)) { add(Errand(Act.SEARCH, app, term, said)); searched = term; topic = term }
    add(Errand(Act.PLAY, app, nth, said)); level()
    if (secs != null && time != null) add(Errand(Act.WAIT, app, secs.toString(), said))
   }
   fun search(target: List<Word>) {
    app = at?.third ?: app ?: WEB
    var term = trim(without(target, at)).let { ws -> if (ws.firstOrNull()?.norm in setOf("لي", "عن", "علي")) ws.drop(1) else ws }.shown()
    refers.matchEntire(TextSafety.normalizeArabic(term))?.let { if (topic.isNotBlank()) term = it.groupValues[1] + " " + topic }
    if (term.isBlank()) { sure = false; doIt(p); return }
    add(Errand(Act.SEARCH, app, term, said)); searched = term; topic = term
    level()
   }
   when (p.verb) {
    null -> { sure = false; doIt(p) }
    Verb.OPEN -> {
     val left = trim(without(body, at))
     when {
      at != null && left.isEmpty() -> { if (app != at.third) { app = at.third; add(Errand(Act.OPEN, app, "", said)); searched = null }; level() }
      at != null -> { if (app != at.third) { app = at.third; add(Errand(Act.OPEN, app, "", said)); searched = null }; add(Errand(Act.DO, app, said, said)) }
      isMedia && (app == null || app in mediaApps) -> play(body)
      left.isEmpty() -> sure = false
      left.norm().let { it == "الرئيسيه" || it == "للرئيسيه" || it == "الشاشه الرئيسيه" } -> { add(Errand(Act.EXIT, app, "", said)); app = null }
      app == null -> { sure = false; app = left.take(3).shown(); add(Errand(Act.OPEN, app, "", said)) }
      else -> doIt(p)
     }
    }
    Verb.PLAY -> when {
     isMedia || app in mediaApps && at == null -> play(body)
     at != null && trim(without(body, at)).isEmpty() -> { if (app != at.third) { app = at.third; add(Errand(Act.OPEN, app, "", said)) } }
     else -> doIt(p)
    }
    Verb.SEARCH -> search(body)
    Verb.SEE -> when {
     isMedia -> play(body)
     app == null || app in setOf(WEB, "maps", "youtube", "store") && searched == null -> search(body)
     else -> add(Errand(Act.READ, app, topic, said))
    }
    Verb.READ -> {
     if (at != null && at.third != app) { app = at.third; add(Errand(Act.OPEN, app, "", said)); searched = null }
     val left = trim(without(body, at)); val asks = about.find(left.norm())
     // «معلومات عن فلان» بلا بحث سابق عنه: يُبحث أولاً
     val who = if (asks == null) emptyList() else trim(cut(left, asks)).filterNot { it.norm in anyWords }
     if (who.isNotEmpty() && (app == null || app == WEB) && searched?.let { TextSafety.normalizeArabic(it) } != who.norm()) { app = WEB; topic = who.shown(); searched = topic; add(Errand(Act.SEARCH, app, topic, said)) }
     add(Errand(Act.READ, app, topic, said))
    }
    Verb.WAIT -> {
     val secs = seconds(body.norm())
     when {
      secs != null && isMedia && out.none { it.act == Act.PLAY } -> play(body)
      secs != null -> { level(); add(Errand(Act.WAIT, app, secs.toString(), said)) }
      isMedia -> if (out.none { it.act == Act.PLAY }) play(body)
      else -> { sure = false; doIt(p) }
     }
    }
    Verb.EXIT -> {
     val left = trim(without(body, at)).filterNot { mediaWord.matches(it.norm) || it.norm in setOf("منه", "منها", "من", "التطبيق", "البرنامج", "المتصفح", "it", "app", "كل", "شي") }
     if (left.isEmpty()) { add(Errand(Act.EXIT, app, "", said)); app = null; searched = null } else doIt(p)
    }
    Verb.BACK -> if (trim(body).isEmpty()) add(Errand(Act.BACK, app, "", said)) else if (Regex("رئيسيه|home").containsMatchIn(body.norm())) { add(Errand(Act.EXIT, app, "", said)); app = null } else doIt(p)
    Verb.DO -> {
     if (level != null && trim(body).isEmpty()) level()
     else { if (at != null && at.third != app && app == null) { app = at.third; add(Errand(Act.OPEN, app, "", said)) }; doIt(p) }
    }
   }
  }
  return Itinerary(join(out).take(MAX), sure && out.isNotEmpty() && out.size <= MAX)
 }

 /** أهداف حرة متتالية في التطبيق نفسه هدف واحد: «ادخل على السلة واحذف ما فيها وأفرغها» يفقد معناه مقطّعاً. */
 private fun join(list: List<Errand>): List<Errand> = list.fold(emptyList()) { acc, e ->
  val last = acc.lastOrNull()
  if (last?.act == Act.DO && e.act == Act.DO && last.app == e.app && !(alone(last.value) && alone(e.value))) acc.dropLast(1) + last.copy(value = last.value + " و" + e.value, said = last.said + " و" + e.said) else acc + e
 }

 /** هدف مفهوم وحده: اسم يُفتح أو مفتاح يُقلب، فلا حاجة لما حوله. */
 private fun alone(goal: String) = named(goal) != null || Quick.parse(goal) != null

 /** خطوات لها مسارات معروفة، لا مجرد فتح تطبيق وهدف داخله. */
 fun hasPaths(list: List<Errand>): Boolean = list.any { it.act !in setOf(Act.OPEN, Act.DO) } || list.count { it.act == Act.OPEN } > 1

 /** خطوات لا تعرفها القواعد الثابتة: لولا هذا لعدّت «وقولي شو هي» من كلمات البحث. */
 fun beyondRules(text: String): Boolean = split(text).let { r -> r.sure && r.errands.size >= 2 && r.errands.any { it.act in setOf(Act.PLAY, Act.QUALITY, Act.WAIT, Act.READ) } }

 /** أمر من خطوتين فأكثر مفهوم كله، أو خطوة لها مسار جاهز. */
 fun isPlan(text: String): Boolean = split(text).let { it.sure && it.errands.any { e -> e.act != Act.DO && e.act != Act.READ } }
}
