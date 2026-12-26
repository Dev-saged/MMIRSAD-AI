package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Apps
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Risk
import ai.mirsad.tools.Selector
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.ToolRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/**
 * تصريح المهمة: يوافق عليه المستخدم مرة واحدة في البداية. داخله لا أسئلة،
 * وخارجه لا شيء. الممنوعات الصلبة لا يلغيها أي تصريح.
 */
@Serializable
data class MissionPermit(
 val apps: Set<String>,
 val allowTyping: Boolean = true,
 val allowSend: Boolean = false,
 val maxSends: Int = 25,
 val maxMinutes: Int = 60,
 val maxDecisions: Int = 1500,
 /** نص طلب المستخدم نفسه: ما طلبه صراحة من حذف أو خروج يُسمح به، وما اقترحته الشاشة يُرفض. */
 val request: String = "",
) {
 fun packages(): Set<String> = apps.flatMap { Apps.find(it)?.packages ?: listOf(it) }.toSet()
}

enum class MissionPhase { IDLE, RUNNING, WAITING, PAUSED_OFFLINE, PAUSED_HOT, PAUSED_BLOCKED, FINISHED, STOPPED, FAILED }

data class MissionCounters(val cycles: Int = 0, val actions: Int = 0, val sends: Int = 0, val decisions: Int = 0, val failures: Int = 0, val blocked: Int = 0)

data class MissionState(
 val id: String = "",
 val goal: String = "",
 val phase: MissionPhase = MissionPhase.IDLE,
 val counters: MissionCounters = MissionCounters(),
 val startedAt: Long = 0,
 val last: String? = null,
 val log: List<String> = emptyList(),
 val message: String? = null,
 val review: List<String> = emptyList(),
 val collected: List<String> = emptyList(),
) {
 val active get() = phase == MissionPhase.RUNNING || phase == MissionPhase.WAITING || phase.name.startsWith("PAUSED")
}

/** ما يقرره العقل في كل دورة: خطوة واحدة، أو انتظار، أو إنهاء. */
sealed interface MissionMove {
 /** [then] خطوات تالية قُررت من الشاشة نفسها؛ تُنفَّذ واحدة واحدة ما دامت الشاشة تسمح، وإلا يُسأل العقل من جديد. */
 data class Act(val step: PlannedStep, val why: String = "", val then: List<PlannedStep> = emptyList()) : MissionMove
 data class Wait(val ms: Long, val why: String = "") : MissionMove
 data class Finish(val summary: String) : MissionMove
 data class Hold(val draft: String, val why: String) : MissionMove
 /** يحفظ نص الشاشة الحالية في ذاكرة المهمة لتلخيصه لاحقاً. */
 data class Collect(val why: String = "") : MissionMove
 /** لا يوجد من يكمل: تتوقف المهمة بهذا السبب. */
 data class GiveUp(val reason: String) : MissionMove
}

data class MissionContext(val goal: String, val screen: ScreenState, val recent: List<String>, val counters: MissionCounters, val permit: MissionPermit, val elapsedMin: Int,
 /** أرقام عناصر ضُغطت على هذه الشاشة ولم يحدث شيء. */
 val dead: Set<Int> = emptySet())

fun interface MissionBrain {
 suspend fun next(ctx: MissionContext): MissionMove?
 /** هل يُعرف من الشاشة وحدها أن الهدف تم؟ يُسأل قبل أي خطوة محفوظة. */
 fun reached(ctx: MissionContext): Boolean = false
}

fun interface Thermal { fun level(): Int }

/** قرار البوابة داخل مهمة: الممنوع يبقى ممنوعاً، والمسموح بالتصريح يمر دون سؤال. */
object PermitGate {
 private val hard = Words.phrases(
  "delete", "remove account", "log out", "logout", "sign out", "signout", "install", "uninstall", "block", "report", "unfollow", "deactivate",
  "حذف", "احذف", "تسجيل الخروج", "تثبيت", "الغاء التثبيت", "حظر", "ابلاغ", "الغاء المتابعه", "تعطيل الحساب",
 )
 /** «تثبيت المحادثة» تعليق لها في الأعلى، لا تثبيت تطبيق. */
 private val pin = Words.phrases("تثبيت المحادثه", "تثبيت الدردشه", "تثبيت الرساله", "تثبيت المنشور", "تثبيت التعليق", "الغاء تثبيت المحادثه", "الغاء تثبيت الرساله")
 private val send = Words.phrases("send", "resend", "reply", "post", "repost", "tweet", "publish", "submit", "comment", "share", "ارسال", "ارسل", "رد", "نشر", "انشر", "تعليق", "مشاركه", "شارك")
 private val sendId = Words.phrases("send", "submit", "publish")
 private val pay = Words.phrases("pay", "gpay", "paynow", "payment", "buy", "buynow", "purchase", "checkout", "check out", "transfer", "place order", "order now", "complete order",
  "دفع", "سدد", "تسديد", "شراء", "اشتر", "تحويل", "اطلب الان", "تاكيد الطلب", "اتمام الطلب", "ارسال الطلب")

 /** أفعال حساسة: لا تمر إلا إذا طلبها المستخدم بنفسه في أمره. */
 fun isHard(text: String?): Boolean { val w = Words.of(text); return isPay(text) || Words.has(w, hard) && !Words.has(w, pin) }

 /** أمر لا حساس فيه إلا الدفع: موافقته تُطلب مرة واحدة حين يظهر المبلغ والجهة، لا قبل البدء أيضاً. */
 fun onlyPay(text: String): Boolean = isPay(text) && !Words.has(Words.of(text).map { if (it.length > 3) it.removePrefix("و") else it }, hard) && !LocalDriver.asksToSend(text)

 /** الدفع: لا يُنفَّذ إلا بموافقة صاحبه على الجهة والمبلغ. صيغ الفعل كلها تُحسب: ادفعي، ادفعها، اشتريه. */
 fun isPay(text: String?): Boolean { val w = Words.of(text); return Words.has(w, pay) || w.any { it.startsWith("ادفع") || it.startsWith("اشتري") } }

 /** هل الضغط على هذا العنصر يرسل أو ينشر؟ النص الطويل محتوى يُفتح لا زر، ما لم يكن زراً صريحاً. */
 fun sends(e: ai.mirsad.tools.UiElement): Boolean {
  if (e.editable || e.role == ai.mirsad.tools.Role.SWITCH || e.role == ai.mirsad.tools.Role.TAB) return false
  val id = Words.of(e.resourceId?.substringAfter('/')); val label = Words.of(listOf(e.text, e.desc).joinToString(" "))
  if (label.isEmpty()) return Words.has(id, send)
  return Words.has(id, sendId) || (label.size <= 6 || e.role == ai.mirsad.tools.Role.BUTTON) && Words.has(label, send)
 }

 private val groups = listOf(
  listOf("delete", "remove", "حذف", "احذف", "امسح", "مسح"),
  listOf("log out", "logout", "sign out", "تسجيل الخروج", "سجل خروج", "اخرج من الحساب"),
  listOf("uninstall", "الغاء التثبيت", "احذف التطبيق"),
  listOf("install", "تثبيت", "ثبت", "نزل التطبيق"),
  listOf("block", "حظر", "احظر"),
  listOf("report", "ابلاغ", "بلغ"),
  listOf("unfollow", "الغاء المتابعه", "الغ المتابعه"),
  listOf("deactivate", "تعطيل الحساب", "عطل الحساب"),
 ).map { g -> g.map { TextSafety.normalizeArabic(it) } }

 /** هل الفعل الحساس في الهدف طلبه المستخدم بكلماته؟ نص الشاشة لا يُحتسب طلباً. */
 fun userAsked(label: String?, request: String): Boolean {
  if (isPay(label)) return false
  val l = Words.of(label); val r = TextSafety.normalizeArabic(request)
  if (r.isBlank()) return false
  val needed = groups.filter { g -> Words.has(l, g.map(Words::of)) }
  return needed.isNotEmpty() && needed.all { g -> g.any { r.contains(it) } }
 }

 sealed interface Verdict {
  data class Go(val isSend: Boolean) : Verdict
  data class No(val reason: String) : Verdict
 }

 const val PAY = "payment needs approval"

 fun check(step: PlannedStep, screen: ScreenState?, target: ai.mirsad.tools.UiElement?, permit: MissionPermit, counters: MissionCounters, selfPackage: String, payOk: Boolean = false): Verdict {
  val a = step.action
  val pkgs = permit.packages()
  if (a is AgentAction.McpCall || a is AgentAction.WebSearch) return Verdict.No("outside mission tools")
  if (a is AgentAction.OpenApp) {
   val wanted = Apps.find(a.app)?.packages ?: listOf(a.app)
   return if (wanted.any { it in pkgs }) Verdict.Go(false) else Verdict.No("app not in permit")
  }
  val pkg = screen?.pkg
  if (pkg != null && pkg !in pkgs && pkg != selfPackage && a !is AgentAction.Back && a !is AgentAction.Home && a !is AgentAction.Done && a !is AgentAction.WaitFor && a !is AgentAction.ReadScreen) return Verdict.No("outside permitted apps")
  val asked = (a as? AgentAction.Tap)?.target
  val label = listOfNotNull(target?.text, target?.desc, target?.resourceId?.substringAfter('/'), asked?.text, asked?.desc).joinToString(" ")
  val pays = isPay(label)
  if (pays && !payOk) return Verdict.No(PAY)
  // الدفع الموافَق عليه يمر، وما في الزر نفسه من حذف أو تثبيت يبقى ممنوعاً
  val other = Words.of(label).let { Words.has(it, hard) && !Words.has(it, pin) }
  if ((if (pays) other else isHard(label)) && !userAsked(label, permit.request)) return Verdict.No("forbidden in missions")
  val isSend = isSend(a, target) && !pays
  if (a is AgentAction.TypeText && !permit.allowTyping) return Verdict.No("typing not permitted")
  if (isSend && !permit.allowSend) return Verdict.No("sending not permitted")
  if (isSend && counters.sends >= permit.maxSends) return Verdict.No("send cap reached")
  return Verdict.Go(isSend)
 }

 /** إرسال باسم صاحبه: زر إرسال، أو كتابة تُرسَل فوراً في غير حقل بحث. */
 fun isSend(a: AgentAction, target: ai.mirsad.tools.UiElement?): Boolean =
  a is AgentAction.Tap && (target?.let(::sends) ?: Words.has(Words.of(a.target.text ?: a.target.desc), send)) || a is AgentAction.TypeText && a.submit && !Words.isSearchField(target)

 /** رد يحتوي رابطاً أو رقماً طويلاً أو بيانات حساسة يُحجز للمراجعة ولا يُرسل. */
 fun needsReview(text: String): String? {
  val t = text.lowercase()
  return when {
   Regex("https?://|www\\.|\\.com\\b|\\.net\\b|wa\\.me|t\\.me").containsMatchIn(t) -> "link"
   Regex("\\d[\\d\\s-]{9,}").containsMatchIn(t) -> "long number"
   Regex("iban|swift|password|كلمه المرور|كلمة المرور|رقم الحساب|حساب بنكي|بطاقه|بطاقة").containsMatchIn(TextSafety.normalizeArabic(t)) -> "sensitive"
   else -> null
  }
 }
}

/**
 * محرك المهمات الطويلة: حلقة ملاحظة ← قرار خطوة واحدة ← فحص ← تنفيذ ← تحقق ← تكرار،
 * حتى ينتهي الهدف أو المدة أو السقف أو يضغط المستخدم إيقاف.
 */
class MissionEngine(
 private val scope: CoroutineScope,
 private val screen: ScreenPort,
 private val actions: ActionPort,
 private val brain: MissionBrain,
 private val thermal: Thermal = Thermal { 0 },
 private val pacer: Pacer = Pacer(),
 private val clock: () -> Long = System::currentTimeMillis,
 private val selfPackage: String = "ai.mirsad",
 private val onCheckpoint: (MissionState) -> Unit = {},
 private val onAim: (ai.mirsad.tools.Bounds?) -> Unit = {},
 private val atlas: AppAtlas? = null,
 /** الدفع ينتظر موافقة صاحبه على الجهة والمبلغ؛ إن لم يوافق في الوقت يُلغى وتكمل المهمة. */
 private val pay: PayGuard? = null,
 private val stopOnBlock: Boolean = false,
 /** النموذج المحلي يعمل بلا إنترنت، ويحتاج وقتاً أطول لأول قرار. */
 private val needsNetwork: Boolean = true,
 private val offlineOk: () -> Boolean = { false },
 /** قبل إرسال طلبه صاحبه: يرى النص ولديه ثوانٍ ليلغيه. false يعني ألغاه. */
 private val hold: (suspend (HeldSend) -> Boolean)? = null,
 private val brainTimeoutMs: Long = 60_000,
) {
 private val stepJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
 private var lastReplay: String? = null
 /** كم مرة لُمس عنصر على شاشة بعينها دون أن يتغير شيء. */
 private val missed = HashMap<Pair<Int, String>, Int>()
 /** كم مرة أعيدت كل خطوة محفوظة في هذه المهمة. */
 private val replays = HashMap<String, Int>()
 private var seenAt = 0L
 private var after: ScreenState? = null
 private var movedInRow = 0
 private val _state = MutableStateFlow(MissionState())
 val state: StateFlow<MissionState> = _state
 private var job: Job? = null
 @Volatile private var generation = 0L


 fun start(id: String, goal: String, permit: MissionPermit, resume: MissionState? = null) {
  stop("restart")
  missed.clear(); replays.clear(); movedInRow = 0
  val gen = ++generation
  _state.value = (resume?.copy(phase = MissionPhase.RUNNING, message = "resumed") ?: MissionState(id, goal, MissionPhase.RUNNING, startedAt = clock()))
  job = scope.launch {
   val r = runCatching { loop(gen, goal, permit) }
   if (gen == generation && _state.value.active) {
    val e = r.exceptionOrNull()
    set(gen) { it.copy(phase = if (e is kotlinx.coroutines.CancellationException) MissionPhase.STOPPED else MissionPhase.FAILED, message = e?.message ?: e?.javaClass?.simpleName) }
   }
   if (gen == generation) onCheckpoint(_state.value)
  }
 }

 fun stop(reason: String = "user") {
  val was = _state.value
  generation++
  job?.cancel(); job = null
  if (was.active) _state.value = was.copy(phase = MissionPhase.STOPPED, message = reason)
 }

 private inline fun set(gen: Long, change: (MissionState) -> MissionState) { if (gen == generation) _state.value = change(_state.value) }

 private fun note(gen: Long, line: String) = set(gen) { it.copy(last = line, log = (it.log + line).takeLast(60)) }

 private suspend fun alive(gen: Long) {
  currentCoroutineContext().ensureActive()
  if (gen != generation) throw kotlinx.coroutines.CancellationException("superseded")
 }

 private suspend fun loop(gen: Long, goal: String, permit: MissionPermit) {
  val endAt = _state.value.startedAt + permit.maxMinutes * 60_000L
  var consecutiveFails = 0; var unseen = 0
  while (true) {
   alive(gen)
   val st = _state.value
   if (clock() >= endAt) { set(gen) { it.copy(phase = MissionPhase.FINISHED, message = "time limit") }; return }
   if (st.counters.decisions >= permit.maxDecisions) { set(gen) { it.copy(phase = MissionPhase.FINISHED, message = "decision budget") }; return }
   if (!screen.unlocked()) { set(gen) { it.copy(phase = MissionPhase.WAITING, message = "device locked") }; delay(5_000); continue }
   if (needsNetwork && !offlineOk() && !screen.online()) { set(gen) { it.copy(phase = MissionPhase.PAUSED_OFFLINE, message = "offline") }; delay(8_000); continue }
   when (thermal.level()) {
    in 4..Int.MAX_VALUE -> { set(gen) { it.copy(phase = MissionPhase.PAUSED_HOT, message = "device hot") }; delay(60_000); continue }
    3 -> delay(4_000)
   }
   set(gen) { it.copy(phase = MissionPhase.RUNNING) }
   val view = screen.observe()
   if (view == null) {
    if (++unseen >= 20) { set(gen) { it.copy(phase = MissionPhase.FAILED, message = "لا أستطيع قراءة هذه الشاشة؛ نافذة يحميها النظام أو التطبيق مفتوحة فوقها") }; return }
    delay(1_500); continue
   }
   unseen = 0
   seenAt = clock()
   val hit = AccountSafety.restricted(view.elements.map { it.label })
   if (hit != null && stopOnBlock) {
    // في الوردية: قيد المنصة يوقف هذا التطبيق لليوم كله، ولا محاولة لتجاوزه
    actions.perform(AgentAction.Back, null, null, view)
    set(gen) { it.copy(phase = MissionPhase.FAILED, counters = it.counters.copy(blocked = it.counters.blocked + 1), message = AccountSafety.MESSAGE) }
    return
   }
   if (hit != null) {
    // قاطع الدائرة: المنصة تقيّد الحساب، نتوقف عن الإرسال الجديد فوراً
    set(gen) { it.copy(phase = MissionPhase.PAUSED_BLOCKED, counters = it.counters.copy(blocked = it.counters.blocked + 1), message = "platform limit") }
    actions.perform(AgentAction.Back, null, null, view)
    delay(10 * 60_000L); continue
   }
   val ctx = MissionContext(goal, view, st.log.takeLast(14), st.counters, permit, ((clock() - st.startedAt) / 60_000).toInt(), dead(view))
   set(gen) { it.copy(counters = it.counters.copy(decisions = it.counters.decisions + 1, cycles = it.counters.cycles + 1)) }
   // شاشة معروفة وهدف سبق أن نجح فيها: نكرر الخطوة من الأطلس دون انتظار أي نموذج
   val sig = atlas?.observe(view)
   val routeText = sig?.let { atlas?.route(goal, it) }?.takeIf { sig + it != lastReplay }
   val over = brain.reached(ctx)
   val remembered = routeText?.takeIf { !over && (replays[it] ?: 0) < MAX_REPLAYS }?.let { runCatching { stepJson.decodeFromString(PlannedStep.serializer(), it) }.getOrNull() }?.takeIf { replayable(it, view) }
   if (remembered != null) replays.merge(routeText, 1, Int::plus)
   // لا نكرر نفس الخطوة المحفوظة على نفس الشاشة مرتين متتاليتين؛ الثانية يقررها العقل
   lastReplay = if (remembered != null) sig + routeText else null
   val move = if (over) MissionMove.Finish("") else if (remembered != null) { note(gen, "atlas: ${Describe.action(remembered.action, true).take(60)}"); MissionMove.Act(remembered) } else withTimeoutOrNull(brainTimeoutMs) { brain.next(ctx) }
   alive(gen)
   when (move) {
    null -> { consecutiveFails++; note(gen, "no decision"); if (consecutiveFails >= 6) { set(gen) { it.copy(phase = MissionPhase.FAILED, message = "brain unavailable") }; return }; delay(3_000 * consecutiveFails.toLong()) }
    is MissionMove.GiveUp -> { set(gen) { it.copy(phase = MissionPhase.FAILED, message = move.reason.take(400)) }; return }
    is MissionMove.Finish -> { set(gen) { it.copy(phase = MissionPhase.FINISHED, message = move.summary.take(300)) }; return }
    is MissionMove.Wait -> { set(gen) { it.copy(phase = MissionPhase.WAITING) }; note(gen, "wait: ${move.why.take(80)}"); delay(move.ms.coerceIn(1_000, 5 * 60_000)) }
    is MissionMove.Collect -> {
     val text = ScreenReader.summarize(view, 60)
     if (text.isNotBlank()) set(gen) { it.copy(collected = (it.collected + text.take(4000)).takeLast(12)) }
     note(gen, "collected: ${move.why.take(60)}")
    }
    is MissionMove.Hold -> { set(gen) { it.copy(review = (it.review + move.draft.take(500)).takeLast(30)) }; note(gen, "held for review: ${move.why}") }
    is MissionMove.Act -> {
     val done = act(gen, move.step, move.why, view, permit)
     if (!_state.value.active) return
     // تغيّرت الشاشة أثناء التفكير: ننظر من جديد، ولا يُحسب ذلك فشلاً ما لم يتكرر
     if (done == null) { if (++movedInRow <= 4) continue; movedInRow = 0; fail(gen); consecutiveFails++; continue }
     movedInRow = 0
     val ok = done
     if (sig != null) learn(goal, sig, move.step, view, ok)
     consecutiveFails = if (ok) 0 else consecutiveFails + 1
     if (ok) follow(gen, goal, move, view, permit)
     if (consecutiveFails >= 8) { set(gen) { it.copy(phase = MissionPhase.FAILED, message = "too many failed steps") }; return }
    }
   }
   if (st.counters.cycles % 10 == 0) onCheckpoint(_state.value)
  }
 }

 /** رقم قاله صاحب الهاتف بنفسه في أمره لا يحتاج مراجعته. */
 private fun saidByOwner(text: String, request: String): Boolean { val n = text.filter(Char::isDigit); return n.length >= 6 && n in request.filter(Char::isDigit) }

 /**
  * يحفظ الطريق باسم الهدف لا برقمه: الأرقام تتبدل، وبصمة الشاشة قد تجمع صفحتين متشابهتين.
  * الرجوع والتمرير خطوات بحث لا طريق، فلا تُحفظ.
  */
 private fun learn(goal: String, sig: String, step: PlannedStep, view: ScreenState, ok: Boolean) {
  val a = step.action
  val saved = when (a) {
   is AgentAction.OpenApp -> step
   is AgentAction.Tap -> {
    val e = Resolver.resolve(a.target, view) ?: return
    val name = Selector(text = e.label).takeIf { e.label.isNotBlank() && view.elements.count { it.label == e.label } == 1 }
     ?: Selector(resourceId = e.resourceId).takeIf { !e.resourceId.isNullOrBlank() && e.label.isBlank() && view.elements.count { it.resourceId == e.resourceId } == 1 } ?: return
    step.copy(action = a.copy(target = name))
   }
   else -> return
  }
  atlas?.learn(goal, sig, stepJson.encodeToString(PlannedStep.serializer(), saved), ok)
 }

 /** خطوة محفوظة تُعاد فقط إن كان هدفها باسمه على هذه الشاشة الآن؛ وما حُفظ قديماً برقم أو كان رجوعاً يُهمل. */
 private fun replayable(step: PlannedStep, view: ScreenState): Boolean = when (val a = step.action) {
  is AgentAction.OpenApp -> true
  is AgentAction.Tap -> a.target.id == null && Resolver.present(a.target, view)
  else -> false
 }

 private fun dead(v: ScreenState): Set<Int> = v.elements.filter { (missed[v.signature to Anchor.key(it)] ?: 0) >= MAX_MISSES }.map { it.id }.toSet()

 /** يكمل خطوات القرار نفسه دون سؤال جديد، ما بقيت الشاشة هي التي رآها العقل. أي شك يعيد القرار إليه. */
 private suspend fun follow(gen: Long, goal: String, move: MissionMove.Act, decidedOn: ScreenState, permit: MissionPermit) {
  for (next in move.then.take(MAX_THEN)) {
   val now = after ?: return
   val sel = when (val a = next.action) { is AgentAction.Tap -> a.target; is AgentAction.TypeText -> a.target; else -> return }
   if (!Anchor.sameScreen(decidedOn, now)) return
   val was = (if (next.action is AgentAction.TypeText) Resolver.resolveEditable(sel, decidedOn) else Resolver.resolve(sel, decidedOn)) ?: return
   val target = Anchor.find(was, decidedOn, now) ?: return
   // الإرسال والأفعال الحساسة لا تُنفَّذ إلا بقرار جديد يرى ما كُتب فعلاً
   if (PermitGate.isSend(next.action, target) || PermitGate.isHard(listOf(target.text, target.desc).joinToString(" "))) return
   val here = Selector(id = target.id)
   val step = when (val a = next.action) {
    is AgentAction.TypeText -> next.copy(action = a.copy(target = here), expect = if (a.submit) next.expect else ai.mirsad.tools.Expectation.FieldEquals(here, a.text))
    else -> next.copy(action = AgentAction.Tap(here))
   }
   seenAt = clock()
   if (act(gen, step, "", now, permit) != true) return
   val sig = atlas?.observe(now)
   if (sig != null) learn(goal, sig, step, now, true)
   if (_state.value.counters.actions % 10 == 0) onCheckpoint(_state.value)
  }
 }

 /** ينفذ خطوة ويتحقق منها. null: تغيّرت الشاشة قبل اللمس فلم يُلمس شيء. */
 private suspend fun act(gen: Long, step: PlannedStep, why: String, observed: ScreenState, permit: MissionPermit): Boolean? {
  after = null
  val a = step.action
  fun find(v: ScreenState) = when (a) {
   is AgentAction.Tap -> Resolver.resolve(a.target, v)
   is AgentAction.LongPress -> Resolver.resolve(a.target, v)
   is AgentAction.DoubleTap -> Resolver.resolve(a.target, v)
   is AgentAction.TypeText -> Resolver.resolveEditable(a.target, v) ?: v.elements.firstOrNull { it.focused && it.editable }
   else -> null
  }
  var view = observed
  var target = find(view)
  // فكّر العقل ثوانٍ: نتأكد قبل اللمس أن الهدف ما زال مكانه، ولا نضغط ما حلّ محله. شاشات القراءة البصرية تختلف نصوصها قليلاً كل مرة فلا تُقارن
  if (clock() - seenAt >= STALE_MS && !observed.fromVision) screen.observe()?.takeIf { it.signature != observed.signature && !it.fromVision }?.let { fresh ->
   val still = target?.let { Anchor.find(it, observed, fresh) }
   if (target != null && still == null || target == null && !Anchor.sameScreen(observed, fresh) && a !is AgentAction.OpenApp && a !is AgentAction.Home) { note(gen, "screen moved before: ${say(step, target)}"); return null }
   view = fresh; if (still != null) target = still
  }
  // الهدف قد تحجبه لوحة المفاتيح أو يكون خارج الشاشة: نغلق اللوحة أو نمرر ثم نبحث من جديد
  if (DecisionEngine.needsTarget(a) && target == null) {
   val down = AgentAction.Scroll(ai.mirsad.tools.Direction.DOWN); val up = AgentAction.Scroll(ai.mirsad.tools.Direction.UP)
   // بحث منظم: سطرين للأسفل ثم للأعلى حتى يتجاوز نقطة البداية، فالقائمة قد تطول برسالة جديدة
   val sweep = listOf(down, down, up, up, up, up)
   val tries = if (view.elements.any { it.focused && it.editable }) listOf<AgentAction>(AgentAction.Back) + sweep else sweep
   for (fix in tries) {
    actions.perform(fix, null, null, view)
    screen.settle(pacer.quietWindow(), pacer.deadline("recover", false))
    view = screen.observe() ?: break
    target = find(view)
    if (target != null) break
   }
  }
  if (DecisionEngine.needsTarget(a) && target == null) { note(gen, "target missing: ${Describe.action(a, true).take(80)}"); fail(gen); return false }
  val base = SecurityGate.evaluate(step, GateContext(screen.unlocked(), PlanSource.CLOUD_MODEL, "", null, view, target, directMode = true))
  if (base is GateDecision.Deny) { note(gen, "denied: ${base.reason}"); fail(gen); return false }
  if (a is AgentAction.TypeText) PermitGate.needsReview(a.text)?.takeUnless { it == "long number" && saidByOwner(a.text, permit.request) }?.let { why ->
   set(gen) { it.copy(review = (it.review + a.text.take(500)).takeLast(30)) }; note(gen, "held for review ($why)"); return true
  }
  var verdict = PermitGate.check(step, view, target, permit, _state.value.counters, selfPackage)
  val guard = pay; var order: PayOrder? = null
  if (verdict is PermitGate.Verdict.No && verdict.reason == PermitGate.PAY && guard != null) {
   val button = listOfNotNull(target?.text, target?.desc).joinToString(" ").ifBlank { Describe.action(a, true) }
   val o = PayScreen.order(view, Apps.byPackage(view.pkg)?.ar ?: view.pkg, button)
   note(gen, "payment waiting for approval: ${o.say(true)}")
   when (val may = guard.may(o)) {
    PayGuard.Answer.Pay -> {
     // مرت دقائق ربما: المبلغ والزر يُقرآن من جديد قبل اللمس، وأي اختلاف يعيد القرار من أوله
     val fresh = screen.look() ?: return null
     if (PayScreen.order(fresh, Apps.byPackage(fresh.pkg)?.ar ?: fresh.pkg, button) != o) { note(gen, "payment page changed while waiting"); return null }
     target = target?.let { Anchor.find(it, view, fresh) } ?: return null
     view = fresh; order = o; verdict = PermitGate.check(step, view, target, permit, _state.value.counters, selfPackage, payOk = true) }
    PayGuard.Answer.No -> { note(gen, "payment cancelled: no approval in time"); actions.perform(AgentAction.Back, null, null, view); screen.settle(pacer.quietWindow(), 3_000); return true }
    PayGuard.Answer.Declined -> { set(gen) { it.copy(phase = MissionPhase.FAILED, message = "لم توافق على ${o.say(true)}، فلم أدفع.") }; return true }
    is PayGuard.Answer.Already -> { set(gen) { it.copy(phase = if (may.paid) MissionPhase.FINISHED else MissionPhase.FAILED, message = if (may.paid) "تم الدفع: ${o.say(true)}" else unknownPay(o)) }; return true }
   }
  }
  if (verdict is PermitGate.Verdict.No) { note(gen, "not permitted: ${verdict.reason}"); fail(gen); return false }
  val spot = target?.takeIf { a is AgentAction.Tap || a is AgentAction.LongPress || a is AgentAction.DoubleTap }?.let { view.signature to Anchor.key(it) }
  if (spot != null && (missed[spot] ?: 0) >= MAX_MISSES) { note(gen, "no effect again, not pressed: ${say(step, target)}"); fail(gen); return false }
  val isSend = (verdict as PermitGate.Verdict.Go).isSend
  if (isSend && hold != null) {
   if (!hold.invoke(HeldSend.of(a, target, view, Apps.byPackage(view.pkg)?.ar ?: view.pkg))) { set(gen) { it.copy(phase = MissionPhase.FAILED, message = HeldSend.CANCELLED) }; return true }
   alive(gen)
   // مرت ثوانٍ: الزر والنص يُقرآن من جديد، وأي اختلاف يعيد القرار من أوله
   val fresh = screen.observe() ?: return null
   if (target != null) target = Anchor.find(target, view, fresh) ?: run { note(gen, "screen moved before: ${say(step, target)}"); return null }
   view = fresh
  } else if (isSend) delay(pacer.humanGap(_state.value.counters.sends))
  alive(gen)
  // مؤشر يعاين مكان النقر قبل تنفيذه
  if (target != null) { onAim(target.bounds); delay(160) }
  order?.let { guard?.sending(it) }
  val sent = withTimeoutOrNull(ToolRegistry.of(a).timeoutMs.coerceAtLeast(1000)) { actions.perform(a, target, null, view) } == true
  onAim(null)
  val kind = ToolRegistry.of(a).id
  val settle = screen.settle(pacer.quietWindow(), pacer.deadline(kind, false))
  pacer.record(kind, settle.elapsedMs, settle.meanGapMs)
  if (settle.loading) screen.settle(pacer.quietWindow(), pacer.deadline(kind, true))
  val now = screen.observe()
  after = now
  val v = DecisionEngine.verify(step.expect, view, now, actions::packagesFor)
  val ok = sent && v != Verdict.FAIL
  set(gen) { s -> s.copy(counters = s.counters.copy(actions = s.counters.actions + 1, sends = s.counters.sends + if (ok && isSend) 1 else 0)) }
  // اللمسة وصلت ولم يتغير شيء: يعرف العقل ذلك، والإرسال لا يُعاد أبداً لأنه قد يكون وصل
  val still = spot != null && sent && now != null && !DecisionEngine.changed(view, now)
  if (still && spot != null) missed[spot] = if (isSend) MAX_MISSES else (missed[spot] ?: 0) + 1
  note(gen, (if (ok) "" else if (still || a is AgentAction.Scroll) "no effect: " else "failed: ") + say(step, target) + if (why.isNotBlank()) " · " + why.take(60) else "")
  if (!ok) fail(gen)
  if (order != null && guard != null) return paid(gen, guard, order, target?.label.orEmpty(), sent)
  return ok
 }

 private fun unknownPay(o: PayOrder) = "أُرسل طلب ${o.say(true)} ولم تظهر نتيجته. تحقق من حسابك أولاً؛ لن أعيد المحاولة حتى لا يُخصم المبلغ مرتين."

 /** بعد الضغطة: ننتظر النتيجة، ونترك رمز البنك وبصمته لصاحبهما ثم نكمل. لا ضغطة ثانية قبل أن تُعرف النتيجة. */
 private suspend fun paid(gen: Long, guard: PayGuard, o: PayOrder, button: String, sent: Boolean): Boolean {
  if (!sent) { guard.notYet(o); return false }
  var left = PAY_WAIT_MS; var told = false
  while (true) {
   alive(gen)
   val now = screen.look()
   if (now != null) {
    PayScreen.result(now)?.let { ok ->
     guard.result(o, ok); note(gen, if (ok) "تم ${o.say(true)}" else "رُفض ${o.say(true)}")
     if (!ok) set(gen) { it.copy(phase = MissionPhase.FAILED, message = "رفض البنك أو المتجر ${o.say(true)}. لم أعد المحاولة.") }
     return true
    }
    if (PayScreen.asksOwner(now)) {
     if (!told) { told = true; left = OWNER_WAIT_MS; set(gen) { it.copy(phase = MissionPhase.WAITING) }; note(gen, "البنك يطلب رمزاً أو بصمة. أدخلها بنفسك وسأكمل بعدها") }
    } else {
     if (told) { told = false; left = PAY_WAIT_MS; set(gen) { it.copy(phase = MissionPhase.RUNNING) } }
     // صفحة تأكيد أخرى بزر دفع مختلف: العملية نفسها لم تُرسل بعد، والموافقة نفسها تكفيها
     if (now.elements.any { it.enabled && it.clickable && PermitGate.isPay(it.label) && Words.of(it.label) != Words.of(button) } && now.elements.none { it.label == button }) { guard.notYet(o); return true }
    }
   }
   if (left <= 0) { guard.result(o, null); set(gen) { it.copy(phase = MissionPhase.FAILED, message = unknownPay(o)) }; return true }
   delay(1_500); left -= 1_500
  }
 }

 /** وصف الخطوة باسم الهدف الظاهر لا برقمه، ليفهمه صاحبه والعقل في الدورة التالية. */
 private fun say(step: PlannedStep, target: ai.mirsad.tools.UiElement?): String {
  val name = target?.takeIf { !it.editable }?.label?.takeIf { it.isNotBlank() } ?: target?.hint?.takeIf { it.isNotBlank() }
  val a = step.action
  return Describe.action(if (name == null) a else when (a) { is AgentAction.Tap -> a.copy(target = Selector(text = name)); is AgentAction.TypeText -> a.copy(target = Selector(text = name)); else -> a }, true).take(100)
 }

 private companion object {
  const val MAX_THEN = 5
  const val MAX_REPLAYS = 3
  const val MAX_MISSES = 2
  /** أقدم لقطة يُلمس على أساسها دون نظرة جديدة. */
  const val STALE_MS = 700L
  /** انتظار نتيجة الدفع، ثم انتظار صاحبه ليدخل رمز البنك. */
  const val PAY_WAIT_MS = 45_000L
  const val OWNER_WAIT_MS = 5 * 60_000L
 }

 private fun fail(gen: Long) = set(gen) { it.copy(counters = it.counters.copy(failures = it.counters.failures + 1)) }
}

/** شاشات تقييد المنصة أو التحقق من الهوية: تُكتشف ولا يحاول مرصاد تجاوزها أبداً. */
object AccountSafety {
 const val MESSAGE = "platform limit"
 private val words = listOf(
  "try again later", "action blocked", "we restrict certain activity", "we limit how often", "confirm it's you", "help us confirm", "unusual activity",
  "captcha", "are you a robot", "your account has been temporarily", "verify your account",
  "حاول مرة اخري لاحقا", "حاول لاحقا", "تم تقييد", "نقيد بعض", "نحد من عدد المرات", "تاكيد هويتك", "نشاط غير معتاد", "تم حظر", "تحقق من حسابك",
 ).map { TextSafety.normalizeArabic(it) }

 /** العبارة التي كشفت التقييد، أو null. */
 fun restricted(labels: List<String>): String? {
  val hay = TextSafety.normalizeArabic(labels.joinToString(" "))
  return words.firstOrNull { hay.contains(it) }
 }
}
