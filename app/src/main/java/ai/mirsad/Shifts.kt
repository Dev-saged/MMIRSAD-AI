package ai.mirsad

import ai.mirsad.agent.Achievement
import ai.mirsad.agent.ApprovalBox
import ai.mirsad.agent.JournalEntry
import ai.mirsad.agent.ShiftJournal
import ai.mirsad.agent.ShiftGuard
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
import androidx.datastore.preferences.core.intPreferencesKey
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
 val journal: List<JournalEntry> = emptyList(),
 val guard: String? = null,
)

/**
 * الوردية: تدور على مهام القوالب داخل نافذة وقت محددة، تبقي الشاشة مضاءة بخفوت حتى النهاية،
 * تسجّل كل إنجاز حقيقي في الدفتر، وتنتظر موافقة الدفع خمس دقائق ثم تلغيه وتكمل.
 */
class ShiftController(private val app: android.app.Application, private val graph: AppGraph) {
 private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
 private val planKey = stringPreferencesKey("plan")
 private val armedKey = booleanPreferencesKey("armed")
 private val indexKey = intPreferencesKey("index")
 private var held = ShiftGuard.Reason.NONE
 private val ledgerFile = File(app.filesDir, "ledger.json")
 private val ledgerCodec = ListSerializer(Achievement.serializer())
 val ledger = Ledger()
 val box = ApprovalBox()
 val journal = ShiftJournal()
 private val journalFile = File(app.filesDir, "shift-journal.json")
 private val journalCodec = ListSerializer(JournalEntry.serializer())
 private val shots = File(app.filesDir, "shift-shots").apply { mkdirs() }
 private var inWindow = false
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
  runCatching { if (journalFile.exists()) journal.restore(json.decodeFromString(journalCodec, journalFile.readText())) }
  val p = app.shiftStore.data.first()
  val plan = p[planKey]?.let { runCatching { json.decodeFromString(ShiftPlan.serializer(), it) }.getOrNull() } ?: defaultPlan()
  _ui.value = _ui.value.copy(plan = plan, armed = p[armedKey] == true, today = today(), journal = journal.since(startOfToday()))
  if (p[armedKey] == true) {
   log(JournalEntry.RESUME, "عادت الوردية للعمل بعد إعادة تشغيل التطبيق، من المهمة ${(p[indexKey] ?: 0) + 1}")
   service(true); loop(p[indexKey] ?: 0)
  }
 }

 fun save(plan: ShiftPlan) = graph.scope.launch {
  app.shiftStore.edit { it[planKey] = json.encodeToString(ShiftPlan.serializer(), plan) }
  _ui.value = _ui.value.copy(plan = plan)
 }

 fun arm(on: Boolean) = graph.scope.launch {
  app.shiftStore.edit { it[armedKey] = on }
  _ui.value = _ui.value.copy(armed = on, paused = false)
  paused = false
  log(if (on) JournalEntry.ARMED else JournalEntry.DISARMED, if (on) "فُعّلت الوردية" else "أُنهيت الوردية")
  if (on) { service(true); loop(0) } else { service(false); job?.cancel(); job = null; graph.templates.stop(); release(); _ui.value = _ui.value.copy(active = false, task = null, now = null) }
 }

 private fun startOfToday() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
 private fun today() = ledger.since(startOfToday())

 private fun service(on: Boolean) {
  if (!on) { ShiftService.stop(app); return }
  if (!ShiftService.start(app)) log(JournalEntry.GUARD, "لم يسمح النظام بتشغيل إشعار الوردية الدائم؛ افتح التطبيق مرة ليعمل، وأعطه استثناء البطارية")
 }

 /** حالة البطارية والحرارة الآن من النظام نفسه. */
 private fun battery(): Triple<Int, Boolean, Float> {
  val i = app.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
  val level = i?.let { val l = it.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1); val sc = it.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100); if (l < 0) -1 else l * 100 / sc.coerceAtLeast(1) } ?: -1
  val plugged = (i?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
  val temp = (i?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
  return Triple(level, plugged, temp)
 }

 /** يعيد true إن كان على الوردية أن تنتظر الآن لأجل الجهاز. */
 private suspend fun guarded(): Boolean {
  val (level, charging, temp) = battery()
  val r = ShiftGuard.check(level, charging, temp, held)
  if (r != held) {
   val ar = graph.settings.settings.first().arabic
   val text = ShiftGuard.explain(r, level, temp, ar)
   if (r == ShiftGuard.Reason.NONE) log(JournalEntry.RESUME, text) else { graph.templates.stop(); log(JournalEntry.GUARD, text); alert(text) }
   held = r
   _ui.value = _ui.value.copy(guard = if (r == ShiftGuard.Reason.NONE) null else text)
  }
  return r != ShiftGuard.Reason.NONE
 }

 private fun loop(from: Int) {
  if (job?.isActive == true) return
  job = graph.scope.launch {
   var index = from
   while (true) {
    try {
    val plan = _ui.value.plan
    val now = LocalDateTime.now()
    val next = plan.next(index, now)
    val open = plan.activeAt(now)
    if (open != inWindow) { inWindow = open; log(JournalEntry.WINDOW, if (open) "بدأت ساعات الوردية" else "انتهت ساعات الوردية") }
    if (next == null || paused) {
     if (next == null) release()
     _ui.value = _ui.value.copy(active = next != null, task = null, now = null, approvals = box.all())
     delay(if (paused) 5_000 else 30_000); continue
    }
    if (guarded()) { release(); delay(60_000); continue }
    awake(plan.minutesLeft(now))
    val (i, task) = next
    val tpl = template(task.templateId)
    if (tpl == null) { index = i + 1; delay(1_000); continue }
    runTask(plan, task, tpl)
    index = i + 1
    app.shiftStore.edit { it[indexKey] = index }
    delay(3_000)
    } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (e: Throwable) {
     // خطأ غير متوقع لا يُنهي الوردية: يُسجَّل ويُبلَّغ ثم تكمل بعد قليل
     val why = "خطأ غير متوقع: " + (e.message ?: e.javaClass.simpleName).take(160)
     log(JournalEntry.CRASH, why, shot())
     alert(why)
     index++
     delay(10_000)
    }
   }
  }
 }

 private suspend fun template(id: String): TaskTemplate? = ShiftLibrary.find(id)?.template ?: graph.templates.saved.first().firstOrNull { it.id == id }

 private suspend fun runTask(plan: ShiftPlan, task: ShiftTask, tpl: TaskTemplate) {
  val ar = graph.settings.settings.first().arabic
  _ui.value = _ui.value.copy(active = true, task = tpl.name, now = null, issue = null)
  log(JournalEntry.TASK, "بدأ «${tpl.name}» لمدة ${task.minutes} دقيقة")
  val limits = ShiftLimits(task.permissions.typing, task.permissions.send && plan.fullControl, task.permissions.maxSends, task.minutes) { step, what -> approvePay(step, what, ar) }
  val terminal = setOf(RunPhase.DONE, RunPhase.FAILED, RunPhase.STOPPED)
  withContext(Dispatchers.Main) { graph.templates.start(tpl, tpl.params + task.params.filterValues { it.isNotBlank() }, 0, limits) }
  val watch = graph.scope.launch { graph.templates.run.collect { r -> _ui.value = _ui.value.copy(now = r.now) } }
  val end = withTimeoutOrNull(task.minutes * 60_000L + 60_000L) { graph.templates.run.first { it.phase in terminal && it.template?.id == tpl.id } }
   ?: run { graph.templates.stop(); graph.templates.run.value }
  watch.cancel()
  val problem = record(task, tpl, end, ar)
  if (problem != null) {
   val why = "«${tpl.name}» توقف: " + problem
   log(JournalEntry.FAILED, why, shot())
   alert(why)
  }
 }

 /** يسجّل الإنجاز ويعيد سبب التوقف إن فشلت المهمة. */
 private fun record(task: ShiftTask, tpl: TaskTemplate, r: TemplateRun, ar: Boolean): String? {
  val done = r.stages.count { it == StageStatus.DONE }
  val parts = buildList {
   if (r.sends > 0) add(if (ar) "أرسل ${r.sends} رداً" else "sent ${r.sends} replies")
   if (done > 0 && r.sends == 0) add(if (ar) "أنهى $done من ${r.stages.size} مراحل" else "finished $done of ${r.stages.size} stages")
   r.answer?.lineSequence()?.firstOrNull { it.isNotBlank() }?.let { add(it.take(140)) }
  }
  val failure = r.failure?.lineSequence()?.firstOrNull()?.takeIf { r.phase == RunPhase.FAILED }
  if (parts.isEmpty()) {
   _ui.value = _ui.value.copy(issue = failure)
   if (failure == null) log(JournalEntry.DONE, "«${tpl.name}» انتهى دون إنجاز يُسجَّل")
   return failure
  }
  ledger.add(Achievement(System.currentTimeMillis(), task.category, tpl.name + ": " + parts.joinToString(if (ar) "، " else ", ")))
  runCatching { ledgerFile.writeText(json.encodeToString(ledgerCodec, ledger.all())) }
  _ui.value = _ui.value.copy(today = today(), issue = failure)
  log(JournalEntry.DONE, tpl.name + ": " + parts.joinToString("، "))
  return failure
 }

 private fun log(kind: String, text: String, shot: String? = null) {
  journal.add(JournalEntry(System.currentTimeMillis(), kind, text, shot))
  runCatching { journalFile.writeText(json.encodeToString(journalCodec, journal.all())) }
  _ui.value = _ui.value.copy(journal = journal.since(startOfToday()))
 }

 /** لقطة مصغرة للشاشة عند التوقف؛ تبقى على الهاتف وتُحفظ آخر 30 فقط. */
 private suspend fun shot(): String? = runCatching {
  val bmp = graph.vision.screenshot() ?: return null
  val w = 540; val h = (bmp.height * w / bmp.width.toFloat()).toInt().coerceAtLeast(1)
  val small = android.graphics.Bitmap.createScaledBitmap(bmp, w, h, true)
  val f = File(shots, "shot-${System.currentTimeMillis()}.jpg")
  f.outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, it) }
  shots.listFiles()?.sortedBy { it.name }?.dropLast(30)?.forEach { it.delete() }
  f.absolutePath
 }.getOrNull()

 private fun alert(text: String) {
  val nm = app.getSystemService(android.app.NotificationManager::class.java) ?: return
  if (!nm.areNotificationsEnabled()) return
  nm.createNotificationChannel(android.app.NotificationChannel("shift_alerts", "تنبيهات الوردية", android.app.NotificationManager.IMPORTANCE_DEFAULT))
  val open = android.app.PendingIntent.getActivity(app, 51, android.content.Intent(app, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP), android.app.PendingIntent.FLAG_IMMUTABLE)
  val n = android.app.Notification.Builder(app, "shift_alerts").setSmallIcon(R.drawable.ic_notification)
   .setContentTitle("الوردية · " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date()))
   .setContentText(text).setStyle(android.app.Notification.BigTextStyle().bigText(text))
   .setContentIntent(open).setAutoCancel(true).build()
  runCatching { nm.notify(52, n) }
 }

 /** تقرير الوردية لليوم: الأحداث بأسبابها ثم الإنجازات. */
 fun report(): String = buildString {
  val fmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
  appendLine("MIRSAD AI shift report — " + LocalDate.now())
  val p = _ui.value.plan
  appendLine("plan=${p.start}-${p.end} days=${p.days.sorted()} fullControl=${p.fullControl} tasks=${p.tasks.joinToString { it.templateId + ":" + it.minutes }}")
  appendLine("armed=${_ui.value.armed} paused=${_ui.value.paused} shots=${journal.since(startOfToday()).count { it.shot != null }}")
  appendLine()
  appendLine("## Journal")
  appendLine(journal.render(startOfToday()) { fmt.format(java.util.Date(it)) })
  appendLine()
  appendLine("## Ledger")
  today().forEach { appendLine(fmt.format(java.util.Date(it.at)) + " " + it.category + " " + it.text) }
 }

 private suspend fun approvePay(step: ai.mirsad.tools.PlannedStep, what: String, ar: Boolean): Boolean {
  val id = box.open(what)
  log(JournalEntry.PAY, "طلب موافقة دفع: $what")
  _ui.value = _ui.value.copy(approvals = box.all())
  runCatching { graph.voice.say(if (ar) "أحتاج موافقتك على دفع: $what. أنتظرك خمس دقائق." else "I need your approval to pay: $what. I'll wait five minutes.", graph.settings.settings.first()) }
  val ok = ApprovalCenter.ask(step, "payment", what, box.timeoutMs)
  box.resolve(id, ok)
  _ui.value = _ui.value.copy(approvals = box.all())
  log(JournalEntry.PAY, if (ok) "وافقت على الدفع" else "أُلغي الدفع (لا موافقة خلال 5 دقائق أو رُفض) وأكملت الوردية")
  return ok
 }

 /** رد الرفيق أثناء الوردية؛ يعيد null إن لم يكن الكلام موجهاً للوردية فيكمل كأمر عادي. */
 suspend fun talk(text: String, ar: Boolean): String? {
  val u = _ui.value
  if (!u.armed) return null
  return when (ShiftTalk.intent(text)) {
   ShiftTalk.Intent.THANKS -> ShiftTalk.thanksReply(ar, u.task)
   ShiftTalk.Intent.PROGRESS -> summary(ar)
   ShiftTalk.Intent.PAUSE -> { log(JournalEntry.PAUSE, "إيقاف مؤقت بالصوت"); paused = true; graph.templates.stop(); _ui.value = _ui.value.copy(paused = true); if (ar) "حاضر، توقفت مؤقتاً. قل «كمّل» حين تريد." else "Paused. Say “continue” when ready." }
   ShiftTalk.Intent.RESUME -> { log(JournalEntry.RESUME, "متابعة بالصوت"); paused = false; _ui.value = _ui.value.copy(paused = false); if (ar) "مكمّل." else "Carrying on." }
   ShiftTalk.Intent.NONE -> null
  }
 }

 fun setPaused(on: Boolean) { log(if (on) JournalEntry.PAUSE else JournalEntry.RESUME, if (on) "إيقاف مؤقت" else "متابعة"); paused = on; if (on) graph.templates.stop(); _ui.value = _ui.value.copy(paused = on) }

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
