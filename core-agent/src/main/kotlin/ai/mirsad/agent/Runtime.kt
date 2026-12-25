package ai.mirsad.agent

import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Direction
import ai.mirsad.tools.Plan
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Risk
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.Selector
import ai.mirsad.tools.ToolRegistry
import ai.mirsad.tools.UiElement
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

enum class AgentPhase { IDLE, PLANNING, WAITING_PERMISSION, OBSERVING, VALIDATING, EXECUTING, VERIFYING, RECOVERING, COMPLETED, UNVERIFIED, FAILED, CANCELLED }

data class StepReport(
 val index: Int, val action: AgentAction, val phase: AgentPhase, val verdict: Verdict?,
 val risk: Risk, val approval: String?, val attempts: Int, val detail: String,
)

data class AgentState(
 val session: String = "",
 val generation: Long = 0,
 val phase: AgentPhase = AgentPhase.IDLE,
 val plan: Plan? = null,
 val stepIndex: Int = -1,
 val reports: List<StepReport> = emptyList(),
 val message: String = "",
 val answer: String? = null,
 val approvals: Int = 0,
 val attempts: Int = 0,
) {
 val terminal get() = phase in setOf(AgentPhase.COMPLETED, AgentPhase.UNVERIFIED, AgentPhase.FAILED, AgentPhase.CANCELLED)
 val busy get() = !terminal && phase != AgentPhase.IDLE
}

data class Settle(val elapsedMs: Long, val meanGapMs: Long?, val loading: Boolean, val quiet: Boolean)

interface ScreenPort {
 suspend fun observe(): ScreenState?
 /** الشاشة كما هي دون إزالة أي عائق: على صفحة الدفع لا يُضغط شيء نيابة عن صاحبها. */
 suspend fun look(): ScreenState? = observe()
 fun unlocked(): Boolean
 /** ينتظر حتى تهدأ الشاشة (لا أحداث تغيير خلال نافذة السكون) أو ينتهي الحد الأقصى. */
 suspend fun settle(quietMs: Long, maxMs: Long): Settle { kotlinx.coroutines.delay(quietMs); return Settle(quietMs, null, false, true) }
 /** هل الشبكة متاحة الآن؛ المهمات الطويلة تتوقف مؤقتاً عند انقطاعها. */
 fun online(): Boolean = true
}

interface ActionPort {
 /** ينفذ فعلاً واحداً؛ يعيد true إذا قبل النظام الحدث فقط، وهذا ليس دليلاً على النجاح. */
 suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean
 fun packagesFor(app: String): Set<String>
 /** يستدعي أداة MCP بعد موافقة البوابة؛ النتيجة بيانات للعرض لا تعليمات. */
 suspend fun call(action: AgentAction.McpCall): String? = null
}

interface ApprovalPort {
 suspend fun approve(step: PlannedStep, reason: String, targetLabel: String?): Boolean
}

fun interface ReplanPort {
 suspend fun replan(goal: String, failed: PlannedStep, screen: ScreenState?): Plan?
}

data class RuntimeConfig(
 val maxTaskMs: Long = 120_000,
 val pollMs: Long = 300,
 val maxAttempts: Int = 3,
 val maxReplans: Int = 2,
 val settleMs: Long = 450,
)

/**
 * دورة الوكيل: OBSERVE → VALIDATE → EXECUTE → VERIFY → RECOVER أو CONTINUE → COMPLETE.
 * كل مهمة لها جلسة ورقم جيل؛ أي رد متأخر أو خطوة بعد الإلغاء تُتجاهل.
 */
class AgentRuntime(
 private val scope: CoroutineScope,
 private val screen: ScreenPort,
 private val actions: ActionPort,
 private val approvals: ApprovalPort,
 private val clock: () -> Long = System::currentTimeMillis,
 private val config: RuntimeConfig = RuntimeConfig(),
 val pacer: Pacer = Pacer(),
) {
 private val _state = MutableStateFlow(AgentState())
 val state: StateFlow<AgentState> = _state
 private var job: Job? = null
 @Volatile private var generation = 0L
 @Volatile private var interrupted: String? = null

 fun preview(plan: Plan) {
  cancelJob()
  generation++
  _state.value = AgentState(UUID.randomUUID().toString(), generation, AgentPhase.PLANNING, plan, message = "preview")
 }

 fun start(plan: Plan, command: String, directMode: Boolean, replanner: ReplanPort? = null, onFinish: (AgentState) -> Unit = {}) {
  cancelJob()
  val gen = ++generation
  interrupted = null
  val session = _state.value.session.ifBlank { UUID.randomUUID().toString() }
  _state.value = AgentState(session, gen, AgentPhase.PLANNING, plan)
  job = scope.launch {
   val result = runCatching { execute(gen, plan, command, directMode, replanner) }
   val st = _state.value
   if (gen == generation && !st.terminal) {
    val e = result.exceptionOrNull()
    set(gen) { it.copy(phase = if (e is kotlinx.coroutines.CancellationException) AgentPhase.CANCELLED else AgentPhase.FAILED, message = e?.javaClass?.simpleName ?: "stopped") }
   }
   if (gen == generation) onFinish(_state.value)
  }
 }

 /** إيقاف فوري: يلغي العمل الجاري ويمنع أي خطوة جديدة أو رد متأخر. */
 fun cancel(reason: String = "user") {
  val st = _state.value
  generation++
  cancelJob()
  if (st.busy) _state.value = st.copy(phase = AgentPhase.CANCELLED, message = reason, generation = generation)
  else if (!st.terminal) _state.value = AgentState(generation = generation)
 }

 /** تدخل المستخدم بلمس الشاشة يوقف التنفيذ الآلي لتجنب تعارض التحكم. */
 fun interrupt(reason: String) { interrupted = reason; if (_state.value.busy) cancel(reason) }

 fun reset() { cancel("reset"); _state.value = AgentState(generation = generation) }

 private fun cancelJob() { job?.cancel(); job = null }

 private inline fun set(gen: Long, change: (AgentState) -> AgentState) {
  if (gen == generation) _state.value = change(_state.value)
 }

 private suspend fun alive(gen: Long, deadline: Long) {
  currentCoroutineContext().ensureActive()
  if (gen != generation) throw kotlinx.coroutines.CancellationException("superseded")
  interrupted?.let { throw kotlinx.coroutines.CancellationException(it) }
  if (clock() > deadline) throw TaskTimeout()
 }

 class TaskTimeout : RuntimeException("timeout")

 private fun report(gen: Long, r: StepReport) = set(gen) { st ->
  st.copy(reports = st.reports.filterNot { it.index == r.index } + r, stepIndex = r.index)
 }

 private suspend fun execute(gen: Long, initial: Plan, command: String, directMode: Boolean, replanner: ReplanPort?) {
  val deadline = clock() + config.maxTaskMs
  var plan = initial
  var replans = 0
  var unverified = false
  var i = 0
  try {
   while (i < plan.steps.size) {
    alive(gen, deadline)
    val step = plan.steps[i]
    val spec = ToolRegistry.of(step.action)
    var attempts = 0
    var scrollTries = 0
    var outcome: Verdict? = null
    stepLoop@ while (true) {
     alive(gen, deadline)
     set(gen) { it.copy(phase = AgentPhase.OBSERVING, stepIndex = i, message = spec.id) }
     var before = screen.observe()
     var (target, second) = resolveTargets(step.action, before)
     val missing = DecisionEngine.needsTarget(step.action) && step.action !is AgentAction.WaitFor && target == null
     val wait = step.action as? AgentAction.WaitFor
     if (wait != null) {
      val seen = waitFor(gen, deadline, wait.target, wait.timeoutMs)
      outcome = if (seen) Verdict.PASS else Verdict.FAIL
      report(gen, StepReport(i, step.action, AgentPhase.VERIFYING, outcome, step.risk, null, attempts, if (seen) "visible" else "not found"))
      if (!seen && !step.optional) { unverified = true; break@stepLoop }
      break@stepLoop
     }
     if (missing) {
      when (DecisionEngine.recover(step, attempts, config.maxAttempts, true, true, replanner != null && replans < config.maxReplans, scrollTries)) {
       Recovery.SKIP -> { report(gen, StepReport(i, step.action, AgentPhase.RECOVERING, null, step.risk, null, attempts, "optional target absent; skipped")); outcome = Verdict.PASS; break@stepLoop }
       Recovery.SCROLL_TO_FIND -> {
        scrollTries++
        set(gen) { it.copy(phase = AgentPhase.RECOVERING, message = "scroll to find") }
        actions.perform(AgentAction.Scroll(Direction.DOWN), null, null, before); delay(config.settleMs); continue@stepLoop
       }
       Recovery.REPLAN -> {
        val next = replan(gen, replanner!!, plan, step, before) ?: run { unverified = true; null }
        if (next != null) { plan = next; replans++; i = -1 }
        break@stepLoop
       }
       else -> { report(gen, StepReport(i, step.action, AgentPhase.RECOVERING, Verdict.FAIL, step.risk, null, attempts, "target not found")); unverified = true; break@stepLoop }
      }
     }
     set(gen) { it.copy(phase = AgentPhase.VALIDATING) }
     val decision = SecurityGate.evaluate(step, GateContext(screen.unlocked(), plan.source, command, plan.scope, before, target, directMode))
     var approval: String? = null
     when (decision) {
      is GateDecision.Deny -> {
       report(gen, StepReport(i, step.action, AgentPhase.FAILED, Verdict.FAIL, step.risk, "DENIED", attempts, decision.reason))
       set(gen) { it.copy(phase = AgentPhase.FAILED, message = decision.reason) }
       return
      }
      is GateDecision.NeedsApproval -> if (attempts == 0) {
       set(gen) { it.copy(phase = AgentPhase.WAITING_PERMISSION, message = decision.reason) }
       val ok = approvals.approve(step.copy(risk = decision.risk), decision.reason, target?.label)
       alive(gen, deadline)
       if (!ok) {
        report(gen, StepReport(i, step.action, AgentPhase.CANCELLED, null, decision.risk, "DECLINED", attempts, decision.reason))
        set(gen) { it.copy(phase = AgentPhase.CANCELLED, message = "approval declined") }
        return
       }
       approval = "GRANTED"; set(gen) { it.copy(approvals = it.approvals + 1) }
      }
      is GateDecision.Allow -> Unit
     }
     // بعد انتظار الموافقة قد تكون الشاشة تغيّرت؛ نعيد تحديد الهدف من لقطة جديدة قبل النقر
     if (approval != null && DecisionEngine.needsTarget(step.action)) {
      screen.observe()?.let { fresh -> val (t2, s2) = resolveTargets(step.action, fresh); if (t2 != null) { before = fresh; target = t2; second = s2 } }
     }
     set(gen) { it.copy(phase = AgentPhase.EXECUTING) }
     attempts++
     set(gen) { it.copy(attempts = it.attempts + 1) }
     val mcp = step.action as? AgentAction.McpCall
     if (mcp != null) {
      val text = withTimeoutOrNull(spec.timeoutMs) { actions.call(mcp) }
      alive(gen, deadline)
      if (text != null) set(gen) { it.copy(answer = text) }
      outcome = if (text != null) Verdict.PASS else Verdict.FAIL
      report(gen, StepReport(i, step.action, AgentPhase.VERIFYING, outcome, step.risk, approval, attempts, if (text != null) "tool returned ${text.length} chars" else "tool failed"))
      if (text != null) break@stepLoop
      set(gen) { it.copy(phase = AgentPhase.FAILED, message = "tool failed") }
      return
     }
     val sent = withTimeoutOrNull(spec.timeoutMs.coerceAtLeast(1000)) { actions.perform(step.action, target, second, before) } == true
     alive(gen, deadline)
     if (step.action is AgentAction.ReadScreen) {
      val text = ScreenReader.summarize(before)
      set(gen) { it.copy(answer = text) }
      outcome = if (text.isNotBlank()) Verdict.PASS else Verdict.UNKNOWN
      report(gen, StepReport(i, step.action, AgentPhase.VERIFYING, outcome, step.risk, approval, attempts, "read ${text.lines().size} lines"))
      break@stepLoop
     }
     if (step.action is AgentAction.Done) {
      set(gen) { it.copy(answer = (step.action as AgentAction.Done).answer ?: it.answer) }
      outcome = Verdict.PASS; break@stepLoop
     }
     set(gen) { it.copy(phase = AgentPhase.VERIFYING) }
     val (verdict, after) = if (sent) awaitVerdict(gen, deadline, step, before, spec.timeoutMs) else Verdict.FAIL to before
     outcome = verdict
     report(gen, StepReport(i, step.action, AgentPhase.VERIFYING, verdict, step.risk, approval, attempts, if (sent) "dispatched" else "not dispatched"))
     if (verdict == Verdict.PASS) break@stepLoop
     val unchanged = !DecisionEngine.changed(before, after)
     when (DecisionEngine.recover(step, attempts, config.maxAttempts, false, unchanged, replanner != null && replans < config.maxReplans, scrollTries)) {
      Recovery.RETRY -> { set(gen) { it.copy(phase = AgentPhase.RECOVERING, message = "retry") }; delay(config.settleMs); continue@stepLoop }
      Recovery.REPLAN -> {
       val next = replan(gen, replanner!!, plan, step, after)
       if (next != null) { plan = next; replans++; i = -1 } else unverified = true
       break@stepLoop
      }
      Recovery.SKIP -> break@stepLoop
      else -> { unverified = true; break@stepLoop }
     }
    }
    if (unverified) break
    i++
   }
   set(gen) { it.copy(phase = if (unverified) AgentPhase.UNVERIFIED else AgentPhase.COMPLETED, message = if (unverified) "unverified" else "done") }
  } catch (e: TaskTimeout) {
   set(gen) { it.copy(phase = AgentPhase.UNVERIFIED, message = "timeout") }
  }
 }

 private suspend fun replan(gen: Long, replanner: ReplanPort, plan: Plan, failed: PlannedStep, s: ScreenState?): Plan? {
  set(gen) { it.copy(phase = AgentPhase.PLANNING, message = "replan") }
  val next = withTimeoutOrNull(45_000) { replanner.replan(plan.goal, failed, s) } ?: return null
  if (gen != generation) return null
  set(gen) { it.copy(plan = next) }
  return next
 }

 private fun resolveTargets(a: AgentAction, s: ScreenState?): Pair<UiElement?, UiElement?> {
  if (s == null) return null to null
  fun r(sel: Selector?) = sel?.let { Resolver.resolve(it, s) }
  return when (a) {
   is AgentAction.Tap -> r(a.target) to null
   is AgentAction.LongPress -> r(a.target) to null
   is AgentAction.DoubleTap -> r(a.target) to null
   is AgentAction.TypeText -> (Resolver.resolveEditable(a.target, s) ?: s.elements.firstOrNull { it.focused && it.editable }
    ?: r(a.target)) to null
   is AgentAction.Scroll -> r(a.target) to null
   is AgentAction.Drag -> r(a.from) to r(a.to)
   else -> null to null
  }
 }

 private suspend fun waitFor(gen: Long, deadline: Long, sel: Selector, timeout: Long): Boolean {
  val end = clock() + timeout.coerceIn(100, 15_000)
  while (clock() < end) {
   alive(gen, deadline)
   val s = screen.observe()
   if (s != null && Resolver.present(sel, s)) return true
   delay(config.pollMs)
  }
  return false
 }

 private suspend fun awaitVerdict(gen: Long, deadline: Long, step: PlannedStep, before: ScreenState?, timeout: Long): Pair<Verdict, ScreenState?> {
  val end = clock() + timeout.coerceIn(1000, 15_000)
  var last: ScreenState? = before
  val kind = ToolRegistry.of(step.action).id
  val st = screen.settle(pacer.quietWindow(), pacer.deadline(kind, false))
  pacer.record(kind, st.elapsedMs, st.meanGapMs)
  // مؤشر تحميل ظاهر يعني شبكة بطيئة: نمنح الشاشة وقتاً أطول قبل الحكم
  val end2 = if (st.loading) maxOf(end, clock() + pacer.deadline(kind, true)) else end
  while (true) {
   alive(gen, deadline)
   last = screen.observe() ?: last
   val v = DecisionEngine.verify(step.expect, before, last, actions::packagesFor)
   if (v == Verdict.PASS) return v to last
   if (clock() >= end2) return (if (v == Verdict.UNKNOWN) Verdict.UNKNOWN else Verdict.FAIL) to last
   delay(minOf(config.pollMs, pacer.quietWindow()))
  }
 }
}
