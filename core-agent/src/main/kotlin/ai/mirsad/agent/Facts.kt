package ai.mirsad.agent

import ai.mirsad.common.TextSafety

/** معلومة قالها صاحب الهاتف عن نفسه. [many] تُضاف إلى ما قبلها، وغيرها تحل محل القديم. */
data class Fact(val slot: Slot, val value: String, val label: String? = null) {
 enum class Slot(val ar: String, val en: String, val many: Boolean) {
  NAME("الاسم", "Name", false), AGE("العمر", "Age", false), HOME("السكن", "Lives in", false), FROM("من", "From", false),
  WORK("العمل", "Work", false), STUDY("الدراسة", "Studies", false), LIKES("يحب", "Likes", true), DISLIKES("لا يحب", "Dislikes", true),
  ALLERGY("حساسية من", "Allergic to", true), FAMILY("العائلة", "Family", true), NOTE("ملاحظة", "Note", false);
 }
 fun title(ar: Boolean) = label ?: if (ar) slot.ar else slot.en
}

/** تغيير واحد في الذاكرة: القيمة null تعني الحذف. */
data class FactChange(val label: String, val value: String?, val preference: Boolean)

/**
 * يلتقط ما يقوله صاحب الهاتف عن نفسه من كلامه حرفياً، بلا نموذج: لا يستنتج ولا يخمّن، فلا تُحفظ معلومة لم يقلها.
 */
object Facts {
 sealed interface Order {
  /** «تذكر أن…»: يُحفظ ما قاله كما هو. */
  data class Remember(val facts: List<Fact>) : Order
  data class Forget(val what: String) : Order
  /** «انسَ كل شيء عني»: لا يُمسح بجملة قد تُسمع خطأً، بل من صفحة الذاكرة. */
  data object ForgetAll : Order
  data object Recall : Order
 }

 private val marks = Regex("[\u064B-\u0652\u0640]")
 private fun plain(s: String) = s.replace(marks, "").replace(Regex("[ \\t]+"), " ").trim()
 private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

 private const val LEAD = "^(?:(?:و|بس|يعني|طيب|على فكرة|بالمناسبة|بصراحة|[أا]نا|[أا]ني|[أا]نو|[أا]نه|by the way|well|so|and)[ ,،]+)*"
 /** يبدأ عنده كلام جديد عن النفس داخل الجملة نفسها. */
 private const val SELF = "(?:[أا]نا |اسمي |عمري |ساكن|عايش|بسكن|بشتغل |[أا]شتغل |بحب |[أا]حب |بعشق |بفضل |ما بحب|لا [أا]حب|[أا]كره |عندي |بدرس |[أا]درس |مرتي |زوجتي |زوجي |ابني |بنتي |i |my name )"
 private val split = rx("[،,؛;!\\n]+|\\.(?=\\s|$)|\\s+و\\s*(?=$SELF)|\\s+(?:بس|لكن|لأني|لاني|لأنه|لانه|عشان|علشان|لأن|لان|because|but)\\s+|\\s+and\\s+(?=i |my )")

 /** ما يخص اليوم أو اللحظة ليس معلومة دائمة. */
 private val passing = rx("(?:^|\\s)(?:اليوم|الليلة|الليله|بكرا|بكرة|بكره|غدا|غداً|امبارح|مبارح|أمس|امس|هلا|هلأ|هلق|الآن|الان|حاليا|حالياً|بعد شوي|هالأسبوع|هالاسبوع|today|tonight|tomorrow|yesterday|now|right now|this week)(?:\\s|$)")
 private val asks = rx("^(?:هل|شو|ليش|كيف|مين|وين|متى|قديش|كم|لو|اذا|إذا|what|why|how|who|where|when|if|do|does|is|are)\\s")
 /** «بحب أعرف» و«بحب أسألك» طلب كلام لا ذوق. */
 private val chat = rx("^(?:[أا]عرف|[أا]س[أا]ل|[أا]شكر|[أا]قول|[أا]حكي|[أا]طلب|[أا]جرب|[أا]شوف|[أا]سمع منك|تحكي|تقول|تساعد|تعطي|تكون|تعمل|لو|[أا]نك|[أا]ن |to (?:know|ask|see|say)|you|it|that|this|هذا|هاد|هيك|ذلك|كلامك|صوتك)")

 private class Rule(val slot: Fact.Slot, pattern: String, val max: Int = 60, val ok: (String) -> Boolean = { true }) { val rx = rx(LEAD + pattern + "$") }

 private const val KIN = "(ابني|بنتي|زوجتي|مرتي|زوجي|[أا]خوي|[أا]خي|[أا]ختي|[أا]مي|[أا]بوي|[أا]بي|صاحبي|صديقي|صاحبتي|صديقتي|خطيبتي|خطيبي)"
 private val kinOut = mapOf("ابني" to "ابنه", "بنتي" to "بنته", "زوجتي" to "زوجته", "مرتي" to "زوجته", "زوجي" to "زوجها", "اخوي" to "أخوه", "اخي" to "أخوه", "اختي" to "أخته", "امي" to "أمه", "ابوي" to "أبوه", "ابي" to "أبوه",
  "صاحبي" to "صاحبه", "صديقي" to "صديقه", "صاحبتي" to "صاحبته", "صديقتي" to "صديقته", "خطيبتي" to "خطيبته", "خطيبي" to "خطيبها")

 private val rules = listOf(
  Rule(Fact.Slot.NAME, "(?:اسمي(?: هو)?|ناديني|نادني|my name is|call me)\\s+(.+)", 30) { v -> v.split(' ').size <= 3 && v.none { it.isDigit() } },
  Rule(Fact.Slot.AGE, "عمري\\s+(.+?)(?:\\s+(?:سنة|سنه|سنين|سنوات|عام|عاما|عاماً))?", 20) { v -> v.any { it.isDigit() } || v.split(' ').size <= 3 },
  Rule(Fact.Slot.AGE, "i(?:'m| am)\\s+(\\d{1,3})\\s+years old", 5),
  Rule(Fact.Slot.HOME, "(?:ساكن[ةه]?|عايش[ةه]?|بسكن|[أا]سكن|[أا]عيش|مقيم[ةه]?|i live)\\s+(?:في|بـ?|in)\\s*(.+)"),
  Rule(Fact.Slot.FROM, "(?<=[أا]نا )من\\s+(.+)", 40) { v -> !Regex("^(?:زمان|يوم|اللي|الذي|هون|هنا|فترة|ساعة|بين|غير|دون)").containsMatchIn(v) },
  Rule(Fact.Slot.FROM, "i(?:'m| am) from\\s+(.+)", 40),
  Rule(Fact.Slot.ALLERGY, "(?:عندي|معي|لدي)\\s+حساسي[ةه]\\s+(?:من|على|تجاه|ضد)\\s+(.+)"),
  Rule(Fact.Slot.ALLERGY, "i(?:'m| am) allergic to\\s+(.+)"),
  Rule(Fact.Slot.WORK, "(?:بشتغل|[أا]شتغل|أعمل (?=في|لدى|مع|ك|مهندس|مدرس|معلم|طبيب|محاسب)|i work(?: as| at| in| for)?)\\s*(.+)") { v -> !Regex("^(?:عليه|عليها|كتير|كثير|معك|it|on it|hard)").containsMatchIn(v) },
  Rule(Fact.Slot.STUDY, "(?:بدرس|[أا]درس|طالب[ةه]?|تخصصي|i study|i'm studying)\\s+(.+)") { v -> !v.startsWith("ل") },
  Rule(Fact.Slot.DISLIKES, "(?:ما بحب(?:ش)?|لا [أا]حب|(?<=[أا]نا )بكره|[أا]كره|بقرف من|i (?:really )?(?:hate|dislike|don'?t like))\\s+(.+)") { v -> !chat.containsMatchIn(v) },
  Rule(Fact.Slot.LIKES, "(?:بحب|[أا]حب|بعشق|[أا]عشق|بفضل|(?<=[أا]نا )[أا]فضل|i (?:really )?(?:like|love|prefer|enjoy))\\s+(.+)") { v -> !chat.containsMatchIn(v) },
  Rule(Fact.Slot.FAMILY, "((?:عندي|i have)\\s+(?:.{1,12} )?(?:ولد|ولدين|بنت|بنتين|[أا]ولاد|بنات|[أا]طفال|توأم|قط[ةه]?|بس[ةه]|كلب|عصفور|kids?|sons?|daughters?|cats?|dogs?)(?:\\s.+)?)"),
 )
 private val kin = listOf(rx("$LEAD$KIN\\s+اسم(?:ه|ها)\\s+(.+)$"), rx("${LEAD}اسم\\s+$KIN\\s+(.+)$"))

 private fun tidy(v: String) = v.trim(' ', '.', '،', ',', '!', '…', '"', '«', '»').replace(rx("\\s+(?:كتير|كثير|جدا|جداً|كثيرا|كثيراً|اوي|a lot|very much|so much)$"), "").removePrefix("لي ").trim()

 private fun clause(c: String): Fact? {
  if (passing.containsMatchIn(c)) return null
  for (r in kin) r.find(c)?.let { m ->
   val who = kinOut[TextSafety.normalizeArabic(m.groupValues[1])] ?: return@let
   val name = tidy(m.groupValues[2])
   if (name.split(' ').size <= 3 && name.isNotBlank()) return Fact(Fact.Slot.FAMILY, "$who $name")
  }
  for (r in rules) {
   val v = tidy(r.rx.find(c)?.groupValues?.get(1) ?: continue).replace(rx("^(?:عندي|i have)\\s+"), "")
   if (v.length in 2..r.max && !asks.containsMatchIn("$v ") && r.ok(v)) return Fact(r.slot, v) else if (r.rx.containsMatchIn(c)) return null
  }
  return null
 }

 /** ما قاله عن نفسه في هذه الجملة. السؤال لا يُحفظ منه شيء. */
 fun of(text: String): List<Fact> = text.split(Regex("(?<=[?؟\\n])")).flatMap { part ->
  if (part.trimEnd().endsWith('?') || part.trimEnd().endsWith('؟')) emptyList()
  else plain(part).split(split).map { it.trim() }.filter { it.length in 4..200 && !asks.containsMatchIn(it) }.mapNotNull(::clause)
 }.distinct().take(6)

 private val remember = rx("^(?:(?:تذكر|تذكري|احفظ(?: عندك| عني| في ذاكرتك)|سجل عندك|خلي ببالك|remember(?: that)?)[ :،,]+(?:[أا]ن(?:ه|ي|و|ا)?\\s+|that\\s+)?|لا تنس[ىا]?\\s+[أا]ن(?:ه|ي|و)?\\s+|don'?t forget that\\s+)(.{3,200})$")
 private val forget = rx("^(?:انس[ىاه]?|امسح من ذاكرتك|احذف من ذاكرتك|forget)\\s+(?:[أا]ن(?:ي|ه|و)?\\s+|that\\s+|about\\s+)?(.{2,120})$")
 private val all = rx("^(?:كل (?:شي|شيء|اشي|حاجة|ما)|everything)(?:\\s.*)?$")
 private val recall = rx("^(?:(?:شو|ماذا|ايش|إيش|ما الذي|ما|what|what do|what else)\\s+(?:بتعرف|تعرف|بتتذكر|تتذكر|متذكر|do you know|you know|do you remember)\\s+(?:عني|عنّي|about me).*|(?:مين|من)\\s+[أا]نا|who am i)[?؟ ]*$")

 /** أمر صريح للذاكرة: تذكّر، انسَ، أو ماذا تعرف عني. */
 fun order(text: String): Order? {
  val s = plain(text)
  if (recall.matches(s)) return Order.Recall
  if (s.endsWith('?') || s.endsWith('؟')) return null
  remember.find(s)?.let { m ->
   val body = m.groupValues[1].trim(' ', '.', '!')
   val known = of(body)
   return Order.Remember(known.ifEmpty { listOf(Fact(Fact.Slot.NOTE, body, body.split(' ').take(4).joinToString(" "))) })
  }
  forget.find(s)?.let { m -> val what = m.groupValues[1].trim(' ', '.', '!'); return if (all.matches(what)) Order.ForgetAll else Order.Forget(what) }
  return null
 }

 private const val SEP = "، "
 private fun same(a: String, b: String) = key(a) == key(b)
 private fun key(s: String) = TextSafety.normalizeArabic(s).split(' ').joinToString(" ") { it.removePrefix("ال") }

 /** ما يتغير في الذاكرة حين تُقال هذه المعلومات: [now] هو المحفوظ الآن بعنوانه. لا يعيد ما لم يتغير. */
 fun merge(now: Map<String, String>, said: List<Fact>, ar: Boolean): List<FactChange> {
  val next = LinkedHashMap<String, FactChange>()
  fun value(l: String): String? = if (l in next) next.getValue(l).value else now[l]
  for (f in said) {
   val label = f.title(ar)
   val pref = f.slot == Fact.Slot.LIKES || f.slot == Fact.Slot.DISLIKES
   // غيّر رأيه: ما صار يحبه يخرج من قائمة ما لا يحبه، والعكس
   val other = when (f.slot) { Fact.Slot.LIKES -> Fact.Slot.DISLIKES; Fact.Slot.DISLIKES -> Fact.Slot.LIKES; else -> null }?.let { if (ar) it.ar else it.en }
   if (other != null) value(other)?.split(SEP)?.let { old -> val left = old.filterNot { same(it, f.value) }; if (left.size < old.size) next[other] = FactChange(other, left.joinToString(SEP).ifBlank { null }, true) }
   val old = value(label)
   val new = if (!f.slot.many || old == null) f.value else if (old.split(SEP).any { same(it, f.value) }) old else (old.split(SEP) + f.value).takeLast(20).joinToString(SEP)
   if (old == null || !same(old, new)) next[label] = FactChange(label, new, pref)
  }
  return next.values.filter { it.value != now[it.label] }
 }

 /** ما يُحذف حين يقول «انسَ …»: القيمة المطابقة فقط، أو العنوان كله إن سمّاه. */
 fun forget(now: Map<String, String>, what: String): List<FactChange> {
  val named = of(what).firstOrNull()?.value ?: what
  val target = key(named).removeSuffix("ي").trim()
  if (target.length < 2) return emptyList()
  return now.mapNotNull { (label, value) ->
   val pref = label in setOf(Fact.Slot.LIKES.ar, Fact.Slot.LIKES.en, Fact.Slot.DISLIKES.ar, Fact.Slot.DISLIKES.en)
   val parts = value.split(SEP)
   val left = parts.filterNot { key(it) == key(named) || (target.length >= 3 && Regex("(?:^|\\s)${Regex.escape(target)}(?:\\s|$)").containsMatchIn(key(it))) }
   when {
    key(label) == key(named) || key(label) == target -> FactChange(label, null, pref)
    left.size < parts.size -> FactChange(label, left.joinToString(SEP).ifBlank { null }, pref)
    else -> null
   }
  }
 }

 /** سطر الذاكرة كما يقرؤه النموذج. */
 fun line(label: String, value: String) = if (value.startsWith(label)) value else "$label: $value"

 /** جواب «شو بتعرف عني؟» من المحفوظ نفسه لا من النموذج. */
 fun recall(known: Map<String, String>, ar: Boolean): String {
  if (known.isEmpty()) return if (ar) "لا أعرف عنك شيئاً بعد. احكِ لي عن نفسك، أو قل: تذكر أن…" else "I don't know anything about you yet. Tell me about yourself, or say: remember that…"
  val order = Fact.Slot.entries.filter { it != Fact.Slot.NOTE }
  val said = order.mapNotNull { slot -> known[slot.ar.takeIf { it in known } ?: slot.en]?.let { slot to it } }.map { (slot, v) ->
   if (!ar) when (slot) { Fact.Slot.NAME -> "Your name is $v"; Fact.Slot.AGE -> "you're $v"; Fact.Slot.HOME -> "you live in $v"; Fact.Slot.FROM -> "you're from $v"; Fact.Slot.WORK -> "you work as $v"; Fact.Slot.STUDY -> "you study $v"
    Fact.Slot.LIKES -> "you like $v"; Fact.Slot.DISLIKES -> "you don't like $v"; Fact.Slot.ALLERGY -> "you're allergic to $v"; else -> "family: $v" }
   else when (slot) { Fact.Slot.NAME -> "اسمك $v"; Fact.Slot.AGE -> "عمرك $v"; Fact.Slot.HOME -> "تسكن في $v"; Fact.Slot.FROM -> "أنت من $v"; Fact.Slot.WORK -> "عملك $v"; Fact.Slot.STUDY -> "تدرس $v"
    Fact.Slot.LIKES -> "تحب $v"; Fact.Slot.DISLIKES -> "لا تحب $v"; Fact.Slot.ALLERGY -> "عندك حساسية من $v"
    else -> "عائلتك: " + v.split(SEP).joinToString(SEP) { p -> kinOut.values.firstOrNull { p.startsWith("$it ") }?.let { k -> k.removeSuffix("ها").removeSuffix("ه") + "ك" + p.removePrefix(k) } ?: p } }
  }
  val names = order.flatMap { listOf(it.ar, it.en) }.toSet()
  return (said + known.filterKeys { it !in names }.map { (l, v) -> line(l, v) }.take(12)).joinToString(". ") + "."
 }
}
