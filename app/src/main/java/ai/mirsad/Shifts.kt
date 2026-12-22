package ai.mirsad

import ai.mirsad.agent.Achievement
import ai.mirsad.agent.ApprovalBox
import ai.mirsad.agent.Ledger
import ai.mirsad.agent.PendingApproval
import ai.mirsad.agent.ShiftLibrary
import ai.mirsad.agent.ShiftPlan
import ai.mirsad.agent.ShiftTalk
import ai.mirsad.agent.ShiftTask
import ai.mirsad.agent.TaskPermissions
import ai.mirsad.agent.TaskTemplate
import ai.mirsad.execution.ApprovalCenter
import android.content.Context
import android.os.PowerManager
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val Context.shiftStore by preferencesDataStore("shifts")

/** ما تعرضه شاشة الوردية: الخطة، هل هي مفعّلة، ما يعمل الآن، وإنجازات اليوم وموافقاته. */
data class ShiftUi(
 val plan: ShiftPlan,
 val armed: Boolean = false,
 val active: Boolean = false,
 val paused: Boolean = false,
 val task: String? = null,
 val now: String? = null,
 val today: List<Achievement> = emptyList(),
 val approvals: List<PendingApproval> = emptyList(),
 val issue: String? = null,
)

/**
 * الوردية: تدور على مهام القوالب داخل نافذة وقت محددة، تبقي الشاشة مضاءة بخفوت حتى النهاية،
 * تسجّل كل إنجاز حقيقي في الدفتر، وتنتظر موافقة الدفع خمس دقائق ثم تلغيه وتكمل.
 */
class ShiftController(private val app: android.app.Application, private val graph: AppGraph) {
 private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
 private val planKey = stringPreferencesKey("plan")
 private val armedKey = booleanPreferencesKey("armed")
 private val ledgerFile = File(app.filesDir, "ledger.json")
 private val ledgerCodec = ListSerializer(Achievement.serializer())
 val ledger = Ledger()
 val box = ApprovalBox()
 private val _ui = MutableStateFlow(ShiftUi(defaultPlan()))
 val ui: StateFlow<ShiftUi> = _ui
 private var job: Job? = null
 private var lock: PowerManager.WakeLock? = null
 @Volatile private var paused = false

 private fun defaultPlan() = ShiftPlan("main", "ورديتي", start = "08:00", end = "15:00",
  tasks = ShiftLibrary.all.take(3).map { ShiftTask(it.template.id, it.category, it.minutes, TaskPermissions(send = it.sends)) })

 fun library(): List<ShiftLibrary.Entry> = ShiftLibrary.all

 fun restore() = graph.scope.launch {
  runCatching { if (ledgerFile.exists()) ledger.restore(json.decodeFromString(ledgerCodec, ledgerFile.readText())) }
  val p = app.shiftStore.data.first()
  val plan = p[planKey]?.let { runCatching { json.decodeFromString(ShiftPlan.serializer(), it) }.getOrNull() } ?: defaultPlan()
  _ui.value = _ui.value.copy(plan = plan, armed = p[armedKey] == true, today = today())
  if (p[armedKey] == true) loop()
 }

 fun save(plan: ShiftPlan) = graph.scope.launch {
  app.shiftStore.edit { it[planKey] = json.encodeToString(ShiftPlan.serializer(), plan) }
  _ui.value = _ui.value.copy(plan = plan)
 }

 fun arm(on: Boolean) = graph.scope.launch {
  app.shiftStore.edit { it[armedKey] = on }
  _ui.value = _ui.value.copy(armed = on, paused = false)
  paused = false
  if (on) loop() else { job?.cancel(); job = null; graph.templates.stop(); release(); _ui.value = _ui.value.copy(active = false, task = null, now = null) }
 }

 private fun startOfToday() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
 private fun today() = ledger.since(startOfToday())

 private fun loop() {
  if (job?.isActive == true) return
  job = graph.scope.launch {
   var index = 0
   while (true) {
    val plan = _ui.value.plan
    val now = LocalDateTime.now()
    val next = plan.next(index, now)
    if (next == null || paused) {
     if (next == null) release()
     _ui.value = _ui.value.copy(active = next != null, task = null, now = null, approvals = box.all())
     delay(if (paused) 5_000 else 30_000); continue
    }
    awake(plan.minutesLeft(now))
    val (i, task) = next
    val tpl = template(task.templateId)
    if (tpl == null) { index = i + 1; delay(1_000); continue }
    runTask(plan, task, tpl)
    index = i + 1
    delay(3_000)
   }
  }
 }

 private suspend fun template(id: String): TaskTemplate? = ShiftLibrary.find(id)?.template ?: graph.templates.saved.first().firstOrNull { it.id == id }

 private suspend fun runTask(plan: ShiftPlan, task: ShiftTask, tpl: TaskTemplate) {
  val ar = graph.settings.settings.first().arabic
  _ui.value = _ui.value.copy(active = true, task = tpl.name, now = null, issue = null)
  val limits = ShiftLimits(task.permissions.typing, task.permissions.send && plan.fullControl, task.permissions.maxSends, task.minutes) { step, what -> approvePay(step, what, ar) }
  val terminal = setOf(RunPhase.DONE, RunPhase.FAILED, RunPhase.STOPPED)
  withContext(Dispatchers.Main) { graph.templates.start(tpl, tpl.params + task.params.filterValues { it.isNotBlank() }, 0, limits) }
  val watch = graph.scope.launch { graph.templates.run.collect { r -> _ui.value = _ui.value.copy(now = r.now) } }
  val end = withTimeoutOrNull(task.minutes * 60_000L + 60_000L) { graph.templates.run.first { it.phase in terminal && it.template?.id == tpl.id } }
   ?: run { graph.templates.stop(); graph.templates.run.value }
  watch.cancel()
  record(task, tpl, end, ar)
 }

 private fun record(task: ShiftTask, tpl: TaskTemplate, r: TemplateRun, ar: Boolean) {
  val done = r.stages.count { it == StageStatus.DONE }
  val parts = buildList {
   if (r.sends > 0) add(if (ar) "أرسل ${r.sends} رداً" else "sent ${r.sends} replies")
   if (done > 0 && r.sends == 0) add(if (ar) "أنهى $done من ${r.stages.size} مراحل" else "finished $done of ${r.stages.size} stages")
   r.answer?.lineSequence()?.firstOrNull { it.isNotBlank() }?.let { add(it.take(140)) }
  }
  if (parts.isEmpty()) { _ui.value = _ui.value.copy(issue = r.failure?.lineSequence()?.firstOrNull()); return }
  ledger.add(Achievement(System.currentTimeMillis(), task.category, tpl.name + ": " + parts.joinToString(if (ar) "، " else ", ")))
  runCatching { ledgerFile.writeText(json.encodeToString(ledgerCodec, ledger.all())) }
  _ui.value = _ui.value.copy(today = today(), issue = if (r.phase == RunPhase.FAILED) r.failure?.lineSequence()?.firstOrNull() else null)
 }

 private suspend fun approvePay(step: ai.mirsad.tools.PlannedStep, what: String, ar: Boolean): Boolean {
  val id = box.open(what)
  _ui.value = _ui.value.copy(approvals = box.all())
  runCatching { graph.voice.say(if (ar) "أحتاج موافقتك على دفع: $what. أنتظرك خمس دقائق." else "I need your approval to pay: $what. I'll wait five minutes.", graph.settings.settings.first()) }
  val ok = ApprovalCenter.ask(step, "payment", what, box.timeoutMs)
  box.resolve(id, ok)
  _ui.value = _ui.value.copy(approvals = box.all())
  return ok
 }

 /** رد الرفيق أثناء الوردية؛ يعيد null إن لم يكن الكلام موجهاً للوردية فيكمل كأمر عادي. */
 suspend fun talk(text: String, ar: Boolean): String? {
  val u = _ui.value
  if (!u.armed) return null
  return when (ShiftTalk.intent(text)) {
   ShiftTalk.Intent.THANKS -> ShiftTalk.thanksReply(ar, u.task)
   ShiftTalk.Intent.PROGRESS -> summary(ar)
   ShiftTalk.Intent.PAUSE -> { paused = true; graph.templates.stop(); _ui.value = _ui.value.copy(paused = true); if (ar) "حاضر، توقفت مؤقتاً. قل «كمّل» حين تريد." else "Paused. Say “continue” when ready." }
   ShiftTalk.Intent.RESUME -> { paused = false; _ui.value = _ui.value.copy(paused = false); if (ar) "مكمّل." else "Carrying on." }
   ShiftTalk.Intent.NONE -> null
  }
 }

 fun setPaused(on: Boolean) { paused = on; if (on) graph.templates.stop(); _ui.value = _ui.value.copy(paused = on) }

 /** ملخص اليوم بالصوت: من الدفتر وحده، فلا رقم إلا ما رآه أو فعله فعلاً. */
 suspend fun summary(ar: Boolean): String {
  val list = today()
  val quick = ledger.quickSummary(startOfToday(), ar)
  if (list.isEmpty()) return quick
  val system = if (ar) "أنت مرصاد تكلّم صاحبك بالصوت. لخّص ما أنجزته اليوم في جملتين أو ثلاث قصيرة بالعربية. استخدم فقط الحقائق والأرقام الموجودة في السطور، ولا تخترع أي رقم أو نتيجة."
  else "You are Mirsad speaking to your owner. Summarize today's work in two or three short sentences. Use only the facts and numbers in the lines; never invent a number or result."
  val lines = list.takeLast(40).joinToString("\n") { "- " + it.text }
  return runCatching { brainComplete(graph, system, lines, 300) }.getOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: quick
 }

 fun respond(id: Long, ok: Boolean) { ApprovalCenter.request.value?.takeIf { it.reason == "payment" }?.let { ApprovalCenter.respond(it.id, ok) }; box.resolve(id, ok); _ui.value = _ui.value.copy(approvals = box.all()) }

 @Suppress("DEPRECATION")
 private fun awake(minutes: Int) {
  if (lock?.isHeld == true) return
  val pm = app.getSystemService(PowerManager::class.java) ?: return
  lock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "mirsad:shift").apply { acquire(minutes.coerceAtLeast(1) * 60_000L) }
 }

 private fun release() { runCatching { lock?.takeIf { it.isHeld }?.release() }; lock = null }
}
