package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.AgentPhase
import ai.mirsad.agent.AgentRuntime
import ai.mirsad.agent.AgentState
import ai.mirsad.agent.Describe
import ai.mirsad.agent.DryRun
import ai.mirsad.execution.AndroidActions
import ai.mirsad.execution.AndroidScreen
import ai.mirsad.execution.ApprovalCenter
import ai.mirsad.feature.screencontrol.PipActions
import ai.mirsad.feature.screencontrol.PipOverlay
import ai.mirsad.feature.screencontrol.PipState
import ai.mirsad.memory.TaskStatus
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Plan
import ai.mirsad.tools.Risk
import ai.mirsad.ui.MascotMood
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

fun AgentPhase.status(): TaskStatus = when (this) {
 AgentPhase.IDLE -> TaskStatus.IDLE
 AgentPhase.PLANNING -> TaskStatus.PLANNING
 AgentPhase.WAITING_PERMISSION -> TaskStatus.WAITING_PERMISSION
 AgentPhase.OBSERVING, AgentPhase.VALIDATING, AgentPhase.EXECUTING -> TaskStatus.EXECUTING
 AgentPhase.VERIFYING -> TaskStatus.VERIFYING
 AgentPhase.RECOVERING -> TaskStatus.RECOVERING
 AgentPhase.COMPLETED -> TaskStatus.COMPLETED
 AgentPhase.UNVERIFIED -> TaskStatus.UNVERIFIED
 AgentPhase.FAILED -> TaskStatus.FAILED
 AgentPhase.CANCELLED -> TaskStatus.CANCELLED
}

fun AgentState.mood(listening: Boolean): MascotMood = when {
 listening -> MascotMood.LISTENING
 phase == AgentPhase.PLANNING && plan != null && message == "preview" -> MascotMood.THINKING
 phase == AgentPhase.PLANNING -> MascotMood.THINKING
 phase == AgentPhase.WAITING_PERMISSION -> MascotMood.THINKING
 busy -> MascotMood.WORKING
 phase == AgentPhase.COMPLETED -> MascotMood.HAPPY
 phase == AgentPhase.UNVERIFIED || phase == AgentPhase.FAILED -> MascotMood.WORRIED
 else -> MascotMood.IDLE
}

/**
 * متحكم الوكيل على مستوى التطبيق: يبقى حياً أثناء تنقلك بين التطبيقات، ويربط الدورة
 * بخدمة الوصول واللوحة العائمة والإشعار وسجل المهام ومركز الأمان.
 */
class AgentController(private val app: Application, private val graph: AppGraph) {
 @Volatile var trustAll = false
 // «الثقة الكاملة»: كل خطوة تمر دون سؤال ما عدا الممنوعات الصلبة (دفع، حذف، خروج، تثبيت، حظر)
 private val approvals = object : ai.mirsad.agent.ApprovalPort {
  override suspend fun approve(step: ai.mirsad.tools.PlannedStep, reason: String, targetLabel: String?): Boolean {
   val what = listOfNotNull(targetLabel, Describe.action(step.action, false)).joinToString(" ")
   val pay = ai.mirsad.agent.PermitGate.isPay(what)
   // قاعدة المصدر: ما طلبه المستخدم بنفسه يمر، وما اقترحته الشاشة أو رسالة غريبة يُسأل عنه
   val hard = (ai.mirsad.agent.PermitGate.isHard(what) && !ai.mirsad.agent.PermitGate.userAsked(what, _command.value)) || step.action is ai.mirsad.tools.AgentAction.McpCall
   if (trustAll && !hard && !pay) { runCatching { graph.security.log("auto-approved", Describe.action(step.action, false)) }; return true }
   return ApprovalCenter.approve(step, reason, targetLabel)
  }
 }
 val runtime = AgentRuntime(graph.scope, AndroidScreen(app) { st -> graph.vision.read(st) }, AndroidActions(app) { call -> graph.mcp.call(call.server, call.tool, call.args) }, approvals)
 val state: StateFlow<AgentState> = runtime.state
 private val _command = MutableStateFlow("")
 val command: StateFlow<String> = _command
 private var source = "text"
 private var taskId: String? = null
 private var recorded = 0
 private var pip: PipOverlay? = null
 @Volatile var arabic = true
 private var lastPlan: Plan? = null

 init {
  graph.scope.launch { graph.settings.settings.collect { trustAll = it.trustAll } }
  AccessibilityHub.onUserIntervention = { reason -> if (runtime.state.value.busy && runtime.state.value.phase != AgentPhase.WAITING_PERMISSION) runtime.interrupt(reason) }
  graph.scope.launch {
   state.collect { st ->
    AccessibilityHub.agentBusy = st.busy && st.phase != AgentPhase.WAITING_PERMISSION
    record(st)
    // من كلّمه بصوته يسمع النتيجة بصوته، ولو كان في تطبيق آخر
    if (st.terminal && source == "voice" && st.phase != AgentPhase.CANCELLED) {
     source = "text"
     graph.voice.say(st.answer?.takeIf { it.isNotBlank() }?.take(400) ?: phaseLabel(st.phase, arabic), graph.settings.settings.first())
    }
    if (st.busy) showPip() else if (st.terminal) { notify(false); graph.scope.launch { delay(4000); if (!runtime.state.value.busy) hidePip() } }
   }
  }
 }

 val planning = MutableStateFlow(false)
 val planNote = MutableStateFlow<String?>(null)

 fun preview(text: String, from: String, then: ((Plan?) -> Unit)? = null) {
  source = from
  _command.value = text
  planning.value = true; planNote.value = null
  graph.scope.launch {
   val out = runCatching { graph.planner.plan(text, null) }.getOrElse { PlanOutcome(null, it.javaClass.simpleName) }
   val p = out.plan
   if (out.reason != PlanningService.STAGED && out.reason != PlanningService.LOCAL_STEPS) runCatching {
    finishOpen(TaskStatus.CANCELLED, "superseded")
    val logged = if (from == "voice" && !graph.settings.settings.first().voiceLog) "[voice]" else text
    taskId = graph.history.start(logged, from, dryRun = true, targetApp = p?.app)
    recorded = 0
    graph.history.step(taskId, "PLAN", action = p?.steps?.joinToString(" → ") { Describe.action(it.action, arabic) }, verdict = if (p == null) "NOT_UNDERSTOOD" else "PREVIEW")
    if (p == null) { graph.history.finish(taskId, TaskStatus.FAILED, error = "not understood"); taskId = null }
   }
   if (p != null) { runtime.preview(p); lastPlan = p } else runtime.reset()
   planNote.value = out.reason
   planning.value = false
   kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { then?.invoke(p) }
  }
 }

 fun run(directMode: Boolean) {
  val p = state.value.plan ?: return
  lastPlan = p
  graph.scope.launch { runCatching { graph.history.step(taskId, "RUN", action = Describe.action(p.steps.first().action, arabic), risk = p.steps.maxOf { it.risk }.name) } }
  notify(true)
  graph.scope.launch { runtime.start(p, _command.value, directMode, if (graph.planner.modelsAllowed()) graph.planner.replanner() else null) }
 }

 /** استئناف بعد إيقاف بسبب تدخل المستخدم: يكمل من الخطوة التي توقف عندها. */
 fun resume(directMode: Boolean) {
  val st = state.value
  val p = st.plan ?: return
  if (st.phase != AgentPhase.CANCELLED) return
  val from = st.stepIndex.coerceAtLeast(0)
  val rest = p.copy(steps = p.steps.drop(from))
  if (rest.steps.isEmpty()) return
  graph.scope.launch { runCatching { graph.history.step(taskId, "RESUME", detail = "from step ${from + 1}") } }
  runtime.start(rest, _command.value, directMode)
 }

 fun stop(reason: String = "user") {
  ApprovalCenter.clear()
  runtime.cancel(reason)
 }

 val canResume get() = state.value.phase == AgentPhase.CANCELLED && state.value.message.startsWith("user input") && state.value.plan != null

 private suspend fun finishOpen(status: TaskStatus, reason: String) {
  val id = taskId ?: return
  graph.history.finish(id, status, stopReason = reason)
  taskId = null
 }

 private fun record(st: AgentState) {
  val id = taskId ?: return
  val fresh = st.reports.sortedBy { it.index }
  graph.scope.launch {
   runCatching {
    for (r in fresh.drop(recorded)) {
     graph.history.step(id, r.phase.name, action = Describe.action(r.action, arabic), risk = r.risk.name, approval = r.approval, verdict = r.verdict?.name, detail = r.detail)
     if (r.approval == "DENIED") graph.security.log("denied", "${Describe.action(r.action, false)}: ${r.detail}")
     if (r.approval == "GRANTED") graph.security.log("approved", Describe.action(r.action, false))
     if (r.approval == "DECLINED") graph.security.log("declined", Describe.action(r.action, false))
    }
    recorded = fresh.size
    if (st.terminal && st.message != "preview") {
     graph.history.finish(id, st.phase.status(), result = st.answer?.take(300), error = if (st.phase == AgentPhase.FAILED) st.message else null,
      stopReason = if (st.phase == AgentPhase.CANCELLED) st.message else null, attempts = st.attempts, model = st.plan?.source?.name, approvals = st.approvals, targetApp = st.plan?.app)
     if (taskId == id) taskId = null
    }
   }
  }
 }

 val pipState: StateFlow<PipState> = combine(state, ApprovalCenter.request) { st, req ->
  val plan = st.plan
  val step = plan?.steps?.getOrNull(st.stepIndex)
  PipState(
   visible = st.busy, mood = st.mood(false), command = _command.value,
   step = step?.let { Describe.action(it.action, arabic) }.orEmpty(),
   progress = if (plan != null && st.stepIndex >= 0) "${st.stepIndex + 1}/${plan.steps.size}" else "",
   phase = phaseLabel(st.phase, arabic), busy = st.busy, canResume = canResume,
   target = null,
   approval = req, approvalText = req?.let { Describe.action(it.step.action, arabic) + (it.label?.let { l -> " · «$l»" } ?: "") }.orEmpty(),
  )
 }.stateIn(graph.scope, SharingStarted.Eagerly, PipState())

 private fun showPip() {
  val service = AccessibilityHub.service.value ?: return
  if (pip?.shown == true) return
  val overlay = PipOverlay(service) { arabic }
  graph.scope.launch(kotlinx.coroutines.Dispatchers.Main) {
   overlay.show(pipState, PipActions(
    stop = { stop("user stop") },
    resume = { resume(true) },
    open = { openApp(service) },
    close = { overlay.hide() },
    answer = { id, ok -> ApprovalCenter.respond(id, ok) },
   ))
  }
  pip = overlay
 }

 private fun hidePip() { val p = pip ?: return; pip = null; graph.scope.launch(kotlinx.coroutines.Dispatchers.Main) { p.hide() } }

 private fun openApp(ctx: Context) = runCatching {
  ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
 }

 private fun notify(on: Boolean) {
  val nm = app.getSystemService(NotificationManager::class.java) ?: return
  if (!on) { nm.cancel(NOTE_ID); return }
  if (!nm.areNotificationsEnabled()) return
  nm.createNotificationChannel(NotificationChannel(CHANNEL, if (arabic) "مهام مرصاد" else "Mirsad tasks", NotificationManager.IMPORTANCE_LOW))
  val stop = PendingIntent.getBroadcast(app, 1, Intent(app, StopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
  val open = PendingIntent.getActivity(app, 2, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
  val n = android.app.Notification.Builder(app, CHANNEL)
   .setSmallIcon(R.drawable.ic_notification)
   .setContentTitle(if (arabic) "مرصاد ينفذ مهمة" else "Mirsad is running a task")
   .setContentText(_command.value.take(80))
   .setOngoing(true).setContentIntent(open)
   .addAction(android.app.Notification.Action.Builder(null, if (arabic) "إيقاف" else "Stop", stop).build())
   .build()
  runCatching { nm.notify(NOTE_ID, n) }
 }

 companion object {
  private const val CHANNEL = "agent"
  private const val NOTE_ID = 7
  fun phaseLabel(p: AgentPhase, ar: Boolean) = when (p) {
   AgentPhase.IDLE -> if (ar) "جاهز" else "Ready"
   AgentPhase.PLANNING -> if (ar) "يخطط" else "Planning"
   AgentPhase.WAITING_PERMISSION -> if (ar) "بانتظار موافقتك" else "Waiting for your approval"
   AgentPhase.OBSERVING -> if (ar) "يراقب الشاشة" else "Observing"
   AgentPhase.VALIDATING -> if (ar) "يفحص الأمان" else "Checking safety"
   AgentPhase.EXECUTING -> if (ar) "ينفّذ" else "Executing"
   AgentPhase.VERIFYING -> if (ar) "يتحقق" else "Verifying"
   AgentPhase.RECOVERING -> if (ar) "يستعيد" else "Recovering"
   AgentPhase.COMPLETED -> if (ar) "اكتملت وتحققتُ منها" else "Completed and verified"
   AgentPhase.UNVERIFIED -> if (ar) "النتيجة غير مؤكدة" else "Result unverified"
   AgentPhase.FAILED -> if (ar) "رُفضت أو فشلت" else "Blocked or failed"
   AgentPhase.CANCELLED -> if (ar) "أُوقفت" else "Stopped"
  }
 }
}

class StopReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) {
  val graph = (context.applicationContext as MirsadApp).graph
  graph.agent.stop("notification stop")
  if (intent.getBooleanExtra("steps", false)) graph.templates.stop()
 }
}
