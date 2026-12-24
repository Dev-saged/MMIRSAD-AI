package ai.mirsad.planner

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Direction
import ai.mirsad.tools.Expectation
import ai.mirsad.tools.Plan
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Risk
import ai.mirsad.tools.Role
import ai.mirsad.tools.Selector

enum class Goal { OPEN_APP, SEARCH_IN_APP, WEB_SEARCH, TAP, TYPE, FILL_FORM, READ_SCREEN, SCROLL, NAVIGATE, WAIT, SENSITIVE, UNKNOWN }

/** نتيجة فهم الأمر: الهدف والتطبيق والمعلومات الناقصة والخطورة، قبل أي تخطيط. */
data class Understanding(
 val raw: String,
 val goals: List<Goal>,
 val app: String?,
 val risk: Risk,
 val missing: List<String>,
 val executable: Boolean,
 val needsModel: Boolean,
)

/**
 * مخطط قواعد محلي يعمل دون أي نموذج: يفهم العربية الفصحى والعامية والإنجليزية والأوامر المختلطة،
 * ويحوّل الأمر إلى خطة أفعال مغلقة مع توقع نتيجة لكل خطوة.
 */
object RulePlanner {
 const val MAX_CLAUSES = 6

 private val politeness = Regex("^(?:لو سمحت|من فضلك|بليز|please|pls|kindly)\\s+|\\s+(?:لو سمحت|من فضلك|please)$", RegexOption.IGNORE_CASE)
 private val splitter = Regex("\\s+(?:ثم|وبعدين|وبعدها|بعدها|بعد ذلك|بعدين|then|and then|after that)\\s+|\\s*[؛;]\\s*", RegexOption.IGNORE_CASE)

 private val open = rx("^(?:افتح|افتحلي|افتح لي|فتح|شغل|شغللي|شغلي|روح على|روح ع|روح ل|ادخل على|ادخل الى|ادخل|open|launch|start|go to)\\s+(?:تطبيق\\s+|برنامج\\s+|the\\s+|app\\s+)?(.{1,40}?)(?:\\s+(?:و|and)\\s*(?:ابحث|دور|فتش|search)\\s+(?:فيه\\s+|فيها\\s+|in it\\s+)?(?:عن|ع|for)\\s+(.{1,120}))?$")
 /** «افتح الإعدادات وادخل على…» أمران؛ القواعد لا تعرف شاشات ما بعد الفتح فتتركه للنموذج بدل أن تفتح وتسكت. */
 private val goesOn = rx("(?:^|\\s)(?:و\\s*|and\\s+)(?:ادخل|افتح|روح|اضغط|انقر|اختر|اختار|قم|احذف|امسح|افرغ|فرغ|اكتب|ارسل|ابعث|رد|شغل|شغلي|اطفي|اطفئ|طفي|فعل|عطل|غير|انسخ|اقرا|لخص|احكيلي|اخبرني|خبرني|قلي|ادفع|احجز|انزل|نزل|go|open|tap|press|click|select|choose|delete|remove|empty|clear|type|write|send|reply|turn|enable|disable|change|copy|read|tell|scroll|download)(?:\\s|$)")
 private val searchIn = rx("^(?:ابحث|دور|فتش|search)\\s+(?:في|ب|على|ع|in|on)\\s+(.{1,40}?)\\s+(?:عن|ع|for)\\s+(.{1,120})$")
 private val searchForIn = rx("^(?:search\\s+for|ابحث\\s+عن|دور\\s+على)\\s+(.{1,120}?)\\s+(?:in|on|في|على)\\s+(.{1,40})$")
 private val searchFor = rx("^(?:ابحث|دور|فتش|ابحثلي|دورلي|search|google|look up)\\s*(?:لي\\s+)?(?:عن|ع|على|for)?\\s+(.{1,120})$")
 private val tap = rx("^(?:اضغط|انقر|اكبس|كبس|دوس|tap|click|press)\\s+(?:على|ع|on)?\\s*(?:زر\\s+|button\\s+)?(.{1,60})$")
 private val longPress = rx("^(?:اضغط\\s+مطولا|ضغطه\\s+مطوله|ضغط مطول|long\\s*press)\\s+(?:على|ع|on)?\\s*(.{1,60})$")
 private val doubleTap = rx("^(?:انقر\\s+مرتين|نقرتين|اضغط\\s+مرتين|double\\s*tap)\\s+(?:على|ع|on)?\\s*(.{1,60})$")
 private val type = rx("^(?:اكتب|type|write)\\s+(.{1,500}?)(?:\\s+(?:في|ب|in|into)\\s+(?:حقل\\s+|خانه\\s+|field\\s+)?(.{1,40}))?$")
 private val fill = rx("^(?:املا|املأ|عبي|عبّي|fill)(?:\\s+(?:النموذج|الفورم|الاستماره|the form|form))?\\s*[:،,]?\\s*(.{3,600})$")
 private val read = rx("^(?:اقرا|اقرأ|لخص|لخصلي|شو مكتوب|ماذا يوجد|ما الموجود|read|summarize|what'?s on)(?:\\s+.{0,30})?$")
 private val scroll = rx("^(?:مرر|انزل|نزل|اطلع|طلع|scroll|swipe)\\s*(?:لـ|ل|الى|إلى|to)?\\s*(تحت|الاسفل|الأسفل|down|فوق|الاعلى|الأعلى|up|يمين|اليمين|right|يسار|اليسار|left)?$")
 private val back = rx("^(?:ارجع|رجوع|رجعني|back|go back)$")
 private val home = rx("^(?:الشاشه الرئيسيه|روح للرئيسيه|ارجع للرئيسيه|home|go home|home screen)$")
 private val recents = rx("^(?:التطبيقات الاخيره|التطبيقات المفتوحه|recent apps|recents)$")
 private val waitFor = rx("^(?:انتظر|استنى|wait)\\s+(?:حتى\\s+يظهر|ليظهر|for)\\s+(.{1,60})$")

 private fun rx(p: String) = Regex(p.replace('ى', 'ي').replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه'), RegexOption.IGNORE_CASE)
 private val webWords = setOf("جوجل", "google", "النت", "الانترنت", "الويب", "web", "internet", "المتصفح", "browser")
 private fun isWeb(name: String) = TextSafety.normalizeArabic(name).trim() in webWords.map { TextSafety.normalizeArabic(it) }

 /** كلمات تدل على إجراء عالي الخطورة يتطلب موافقة صريحة. */
 val sensitiveWords = listOf("ارسل", "إرسال", "ارسال", "ابعث", "send", "ادفع", "دفع", "pay", "اشتر", "اشتري", "شراء", "buy", "purchase",
  "احذف", "حذف", "امسح", "delete", "remove", "انشر", "نشر", "post", "publish", "احجز", "حجز", "book", "اطلب", "order", "حول", "تحويل",
  "transfer", "شارك", "share", "تاكيد", "confirm", "اشترك", "subscribe")

 fun normalize(text: String): String = TextSafety.clean(text, 600).let { s ->
  var r = s.trimEnd('.', '!', '؟', '?', '،')
  repeat(2) { r = politeness.replace(r, "").trim() }
  r
 }

 fun clauses(text: String): List<String> = normalize(text).split(splitter).map { it.trim() }.filter { it.isNotEmpty() }

 fun understand(text: String): Understanding {
  val parts = clauses(text)
  if (parts.isEmpty() || parts.size > MAX_CLAUSES) return Understanding(text, listOf(Goal.UNKNOWN), null, Risk.LOW, listOf("command"), false, false)
  val goals = parts.map { classify(it) }
  val app = parts.firstNotNullOfOrNull { appOf(it) }
  val risk = when {
   goals.any { it == Goal.SENSITIVE } -> Risk.HIGH
   goals.any { it == Goal.TYPE || it == Goal.FILL_FORM || it == Goal.WEB_SEARCH } -> Risk.MEDIUM
   else -> Risk.LOW
  }
  val missing = buildList {
   if (goals.any { it == Goal.SEARCH_IN_APP } && app == null) add("app")
  }
  val unknown = goals.any { it == Goal.UNKNOWN }
  return Understanding(text, goals, app, risk, missing, !unknown && missing.isEmpty(), unknown)
 }

 private fun classify(c: String): Goal {
  val n = TextSafety.normalizeArabic(c)
  return when {
   longPress.matches(n) || doubleTap.matches(n) -> Goal.TAP
   open.matchEntire(n)?.let { goesOn.containsMatchIn(it.groupValues[1]) } == true -> if (isSensitive(n)) Goal.SENSITIVE else Goal.UNKNOWN
   open.matches(n) -> if (open.matchEntire(n)?.groupValues?.get(2).isNullOrBlank()) Goal.OPEN_APP else Goal.SEARCH_IN_APP
   searchIn.matchEntire(n)?.let { !isWeb(it.groupValues[1]) } == true -> Goal.SEARCH_IN_APP
   searchForIn.matchEntire(n)?.let { Apps.find(it.groupValues[2]) != null } == true -> Goal.SEARCH_IN_APP
   searchIn.matches(n) -> Goal.WEB_SEARCH
   fill.matches(n) -> Goal.FILL_FORM
   type.matches(n) -> Goal.TYPE
   read.matches(n) -> Goal.READ_SCREEN
   scroll.matches(n) -> Goal.SCROLL
   back.matches(n) || home.matches(n) || recents.matches(n) -> Goal.NAVIGATE
   waitFor.matches(n) -> Goal.WAIT
   tap.matches(n) -> if (isSensitive(tap.matchEntire(n)!!.groupValues[1])) Goal.SENSITIVE else Goal.TAP
   searchFor.matches(n) -> Goal.WEB_SEARCH
   isSensitive(n) -> Goal.SENSITIVE
   else -> Goal.UNKNOWN
  }
 }

 private fun appOf(c: String): String? {
  val n = TextSafety.normalizeArabic(c)
  open.matchEntire(n)?.let { return appName(it.groupValues[1].split(goesOn)[0]) }
  searchIn.matchEntire(n)?.let { if (!isWeb(it.groupValues[1])) return appName(it.groupValues[1]) }
  searchForIn.matchEntire(n)?.let { if (Apps.find(it.groupValues[2]) != null) return appName(it.groupValues[2]) }
  return null
 }

 private fun appName(raw: String): String = Apps.find(raw)?.key ?: raw.trim()

 /** «شو مكتوب» سؤال لكن جوابه على الشاشة. */
 fun readsScreen(text: String) = clauses(text).any { read.matches(TextSafety.normalizeArabic(it)) }

 fun isSensitive(s: String): Boolean {
  val n = TextSafety.normalizeArabic(s)
  return sensitiveWords.any { w -> val k = TextSafety.normalizeArabic(w); n == k || n.startsWith("$k ") || n.contains(" $k") }
 }

 /** يعيد null إذا لم تفهم القواعد الأمر كاملاً؛ حينها يُستعان بالنموذج إن سمح الوضع. */
 fun plan(text: String): Plan? {
  val parts = clauses(text)
  if (parts.isEmpty() || parts.size > MAX_CLAUSES) return null
  val steps = mutableListOf<PlannedStep>()
  var currentApp: String? = null
  for (c in parts) {
   val produced = clause(c, currentApp) ?: return null
   produced.firstNotNullOfOrNull { (it.action as? AgentAction.OpenApp)?.app }?.let { currentApp = it }
   steps += produced
  }
  if (steps.isEmpty() || steps.size > 12) return null
  return Plan(goal = normalize(text), steps = steps, source = ai.mirsad.tools.PlanSource.RULES, app = currentApp)
 }

 private fun searchSteps(app: String?, query: String): List<PlannedStep> = buildList {
  if (app != null) add(PlannedStep(AgentAction.OpenApp(app), Expectation.AppForeground(app), Risk.LOW, "open"))
  add(PlannedStep(AgentAction.Tap(Selector(role = Role.SEARCH)), Expectation.Visible(Selector(role = Role.INPUT)), Risk.LOW, "focus search", optional = true))
  add(PlannedStep(AgentAction.TypeText(Selector(role = Role.SEARCH), query, submit = true), Expectation.ScreenChanged, Risk.MEDIUM, "search"))
 }

 private fun clause(c: String, currentApp: String?): List<PlannedStep>? {
  val n = TextSafety.normalizeArabic(c)
  val raw = c
  longPress.matchEntire(n)?.let { return listOf(PlannedStep(AgentAction.LongPress(label(original(raw, it.groupValues[1]))), Expectation.ScreenChanged, riskOf(it.groupValues[1]))) }
  doubleTap.matchEntire(n)?.let { return listOf(PlannedStep(AgentAction.DoubleTap(label(original(raw, it.groupValues[1]))), Expectation.ScreenChanged, riskOf(it.groupValues[1]))) }
  open.matchEntire(n)?.let { m ->
   if (goesOn.containsMatchIn(m.groupValues[1])) return null
   val app = appName(m.groupValues[1])
   val q = m.groupValues[2]
   return if (q.isBlank()) listOf(PlannedStep(AgentAction.OpenApp(app), Expectation.AppForeground(app), Risk.LOW, "open"))
   else searchSteps(app, original(raw, q))
  }
  searchIn.matchEntire(n)?.let { m ->
   val q = original(raw, m.groupValues[2])
   return if (isWeb(m.groupValues[1])) listOf(webStep(q)) else searchSteps(appName(m.groupValues[1]), q)
  }
  searchForIn.matchEntire(n)?.let { m -> if (Apps.find(m.groupValues[2]) != null) return searchSteps(appName(m.groupValues[2]), original(raw, m.groupValues[1])) }
  fill.matchEntire(n)?.let { m ->
   val pairs = original(raw, m.groupValues[1]).split(Regex("\\s*[،,]\\s*")).mapNotNull { pair ->
    val kv = pair.split(Regex("\\s*[:=]\\s*"), limit = 2)
    if (kv.size == 2 && kv[0].isNotBlank() && kv[1].isNotBlank()) kv[0].trim() to kv[1].trim() else null
   }
   if (pairs.isEmpty() || pairs.size > 8) return null
   return pairs.map { (k, v) -> PlannedStep(AgentAction.TypeText(Selector(text = k), v), Expectation.FieldEquals(Selector(text = k), v), Risk.MEDIUM, "fill $k") }
  }
  type.matchEntire(n)?.let { m ->
   val text = original(raw, m.groupValues[1])
   val field = m.groupValues[2].takeIf { it.isNotBlank() }?.let { Selector(text = original(raw, it)) } ?: Selector(role = Role.INPUT)
   return listOf(PlannedStep(AgentAction.TypeText(field, text), Expectation.FieldEquals(field, text), Risk.MEDIUM, "type"))
  }
  read.matchEntire(n)?.let { return listOf(PlannedStep(AgentAction.ReadScreen(true), Expectation.None, Risk.LOW, "read")) }
  scroll.matchEntire(n)?.let { m ->
   val d = when (m.groupValues[1]) { "فوق", "الاعلي", "الاعلى", "الأعلى", "up" -> Direction.UP; "يمين", "اليمين", "right" -> Direction.RIGHT; "يسار", "اليسار", "left" -> Direction.LEFT; else -> Direction.DOWN }
   return listOf(PlannedStep(AgentAction.Scroll(d), Expectation.ScreenChanged, Risk.LOW, "scroll"))
  }
  if (back.matches(n)) return listOf(PlannedStep(AgentAction.Back, Expectation.ScreenChanged))
  if (home.matches(n)) return listOf(PlannedStep(AgentAction.Home, Expectation.None))
  if (recents.matches(n)) return listOf(PlannedStep(AgentAction.Recents, Expectation.ScreenChanged))
  waitFor.matchEntire(n)?.let { val s = label(original(raw, it.groupValues[1])); return listOf(PlannedStep(AgentAction.WaitFor(s, 8000), Expectation.Visible(s))) }
  tap.matchEntire(n)?.let { m -> val t = original(raw, m.groupValues[1]); return listOf(PlannedStep(AgentAction.Tap(label(t)), Expectation.ScreenChanged, riskOf(t))) }
  searchFor.matchEntire(n)?.let { m ->
   val q = original(raw, m.groupValues[1])
   return if (currentApp != null && currentApp != "chrome") searchSteps(null, q)
   else listOf(webStep(q))
  }
  if (isSensitive(n)) return listOf(PlannedStep(AgentAction.Tap(label(raw)), Expectation.ScreenChanged, Risk.HIGH, "sensitive"))
  return null
 }

 private fun webStep(q: String) = PlannedStep(AgentAction.WebSearch(q), Expectation.AppForeground("chrome"), Risk.MEDIUM, "web")

 private fun label(t: String) = Selector(text = t.trim().trim('"', '«', '»', '“', '”'))
 private fun riskOf(t: String) = if (isSensitive(t)) Risk.HIGH else Risk.LOW

 /** يسترجع الجزء الأصلي من النص بعد مطابقته على النسخة الموحّدة، ليبقى ما يكتبه المستخدم كما كتبه. */
 private fun original(raw: String, normalizedPart: String): String {
  val target = normalizedPart.trim()
  if (target.isEmpty()) return target
  val words = raw.trim().split(Regex("\\s+"))
  val count = target.split(Regex("\\s+")).size
  for (start in words.indices) {
   if (start + count > words.size) break
   val candidate = words.subList(start, start + count).joinToString(" ")
   if (TextSafety.normalizeArabic(candidate) == target) return candidate
  }
  return target
 }
}
