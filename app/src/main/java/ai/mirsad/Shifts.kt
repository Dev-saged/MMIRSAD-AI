package ai.mirsad

import ai.mirsad.agent.Achievement
import ai.mirsad.agent.AppDay
import ai.mirsad.agent.ApprovalBox
import ai.mirsad.agent.DailyBudget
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
 private val appsKey = stringPreferencesKey("apps")
 private val appsCodec = kotlinx.serialization.builtins.MapSerializer(kotlinx.serialization.serializer<String>(), AppDay.serializer())
 private var apps: Map<String, AppDay> = emptyMap()
 private val skipped = HashSet<String>()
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
  runCatching { app.shiftStore.data.first()[appsKey]?.let { apps = json.decodeFromString(appsCodec, it) } }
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
    val ran = runTask(plan, task, tpl)
    index = i + 1
    app.shiftStore.edit { it[indexKey] = index }
    // استراحة بشرية متغيرة بين المهام كي لا يبدو الإيقاع آلياً
    delay(if (ran) DailyBudget.rest() * 1_000L else 1_000L)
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

 private fun epochDay(): Long = LocalDate.now().toEpochDay()

 /** يعيد false إن تُخطّيت المهمة اليوم لقيد المنصة أو لبلوغ الحد اليومي. */
 private suspend fun runTask(plan: ShiftPlan, task: ShiftTask, tpl: TaskTemplate, rehearsal: Boolean = false): Boolean {
  val ar = graph.settings.settings.first().arabic
  val appKey = tpl.stages.firstOrNull()?.app.orEmpty()
  val day = epochDay()
  if (!rehearsal && DailyBudget.blocked(apps[appKey], day)) {
   if (skipped.add("$day:block:$appKey")) log(JournalEntry.GUARD, "تخطيت «${tpl.name}»: $appKey قيّد الحساب اليوم، أعود له غداً")
   return false
  }
  val remaining = DailyBudget.remaining(apps[appKey], day, task.permissions.dailyCap)
  val wantsSend = task.permissions.send && plan.fullControl && tpl.allowSend && !rehearsal
  if (wantsSend && remaining == 0) {
   if (skipped.add("$day:cap:${tpl.id}")) log(JournalEntry.GUARD, "تخطيت «${tpl.name}»: بلغ $appKey حده اليومي (${task.permissions.dailyCap} رسالة) حمايةً للحساب")
   return false
  }
  _ui.value = _ui.value.copy(active = true, task = tpl.name, now = null, issue = null)
  log(JournalEntry.TASK, (if (rehearsal) "بروفة دون إرسال: «${tpl.name}» لمدة دقيقتين" else "بدأ «${tpl.name}» لمدة ${task.minutes} دقيقة"))
  val minutes = if (rehearsal) 2 else task.minutes
  val limits = ShiftLimits(task.permissions.typing, wantsSend, task.permissions.maxSends.coerceAtMost(remaining.coerceAtLeast(0)), minutes) { o, before -> askPay(o, before, ar) }
  val terminal = setOf(RunPhase.DONE, RunPhase.FAILED, RunPhase.STOPPED)
  withContext(Dispatchers.Main) { graph.templates.start(tpl, tpl.params + task.params.filterValues { it.isNotBlank() }, 0, limits) }
  val watch = graph.scope.launch { graph.templates.run.collect { r -> _ui.value = _ui.value.copy(now = r.now) } }
  val end = withTimeoutOrNull(minutes * 60_000L + 60_000L) { graph.templates.run.first { it.phase in terminal && it.template?.id == tpl.id } }
   ?: run { graph.templates.stop(); graph.templates.run.value }
  watch.cancel()
  apps = apps + (appKey to DailyBudget.after(apps[appKey], day, end.sends, end.blocked))
  runCatching { app.shiftStore.edit { it[appsKey] = json.encodeToString(appsCodec, apps) } }
  if (end.blocked) {
   val why = "$appKey أظهر تقييداً أو طلب تحقق. أوقفت مهامه حتى الغد ولم أحاول تجاوزه."
   log(JournalEntry.GUARD, why, shot()); alert(why)
   return true
  }
  val problem = if (rehearsal) end.reason?.takeIf { end.phase == RunPhase.FAILED } else record(task, tpl, end, ar)
  if (rehearsal && problem == null) log(JournalEntry.DONE, "انتهت البروفة: «${tpl.name}». شاهدت ما كتبه دون أن يرسل شيئاً")
  if (problem != null) {
   val why = "«${tpl.name}» توقف: " + problem
   log(JournalEntry.FAILED, why, shot())
   alert(why)
  }
  return true
 }

 /** يسجّل الإنجاز ويعيد سبب التوقف إن فشلت المهمة. */
 private fun record(task: ShiftTask, tpl: TaskTemplate, r: TemplateRun, ar: Boolean): String? {
  val done = r.stages.count { it == StageStatus.DONE }
  val parts = buildList {
   if (r.sends > 0) add(if (ar) "أرسل ${r.sends} رداً" else "sent ${r.sends} replies")
   if (done > 0 && r.sends == 0) add(if (ar) "أنهى $done من ${r.stages.size} مراحل" else "finished $done of ${r.stages.size} stages")
   r.answer?.lineSequence()?.firstOrNull { it.isNotBlank() }?.let { add(it.take(140)) }
  }
  val failure = (r.reason ?: r.failure?.lineSequence()?.firstOrNull())?.takeIf { r.phase == RunPhase.FAILED }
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

 /** موافقة واحدة على جهة ومبلغ محددين، من الإشعار أو من التطبيق. دفعة سابقة مثلها تُذكر بحالتها. */
 suspend fun askPay(o: ai.mirsad.agent.PayOrder, before: ai.mirsad.agent.PayStatus?, ar: Boolean): Boolean {
  val warn = when (before) {
   ai.mirsad.agent.PayStatus.SENT -> if (ar) ". أُرسلت دفعة مثلها سابقاً ولم تُعرف نتيجتها؛ تأكد من حسابك أنها لم تُخصم قبل أن توافق" else ". A payment like this was sent before and its result is unknown; check your account before you approve"
   ai.mirsad.agent.PayStatus.PAID -> if (ar) ". دُفعت عملية مثلها سابقاً بنجاح" else ". A payment like this already went through before"
   else -> ""
  }
  val what = o.say(ar) + warn
  val id = box.open(what)
  if (_ui.value.armed) log(JournalEntry.PAY, "طلب موافقة: $what")
  _ui.value = _ui.value.copy(approvals = box.all())
  payNotice(id, what, ar)
  runCatching { graph.voice.say(if (ar) "أحتاج موافقتك على $what. أنتظرك خمس دقائق." else "I need your approval: $what. I'll wait five minutes.", graph.settings.settings.first()) }
  val ok = ApprovalCenter.ask(ai.mirsad.tools.PlannedStep(ai.mirsad.tools.AgentAction.Tap(ai.mirsad.tools.Selector(text = o.say(ar)))), "payment", what, box.timeoutMs)
  runCatching { app.getSystemService(android.app.NotificationManager::class.java)?.cancel(PAY_NOTE) }
  box.resolve(id, ok)
  _ui.value = _ui.value.copy(approvals = box.all())
  runCatching { graph.security.log("payment", (if (ok) "approved: " else "declined: ") + o.say(false)) }
  if (_ui.value.armed) log(JournalEntry.PAY, if (ok) "وافقت على ${o.say(true)}" else "أُلغي الدفع (لا موافقة خلال 5 دقائق أو رُفض) وأكملت الوردية")
  return ok
 }

 /** الموافقة من الإشعار دون مغادرة صفحة الدفع؛ على أندرويد 12 فأحدث لا تعمل والهاتف مقفل. */
 private fun payNotice(id: Long, what: String, ar: Boolean) {
  val nm = app.getSystemService(android.app.NotificationManager::class.java) ?: return
  if (!nm.areNotificationsEnabled()) return
  nm.createNotificationChannel(android.app.NotificationChannel("payments", if (ar) "موافقات الدفع" else "Payment approvals", android.app.NotificationManager.IMPORTANCE_HIGH))
  fun act(ok: Boolean, label: String): android.app.Notification.Action {
   val i = android.app.PendingIntent.getBroadcast(app, if (ok) 61 else 62, android.content.Intent(app, PayAnswerReceiver::class.java).putExtra("id", id).putExtra("ok", ok), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
   return android.app.Notification.Action.Builder(null, label, i).apply { if (android.os.Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true) }.build()
  }
  val n = android.app.Notification.Builder(app, "payments").setSmallIcon(R.drawable.ic_notification).setContentTitle(if (ar) "موافقتك على الدفع" else "Approve this payment")
   .setContentText(what).setStyle(android.app.Notification.BigTextStyle().bigText(what)).setOngoing(true)
   .addAction(act(true, if (ar) "أوافق" else "Approve")).addAction(act(false, if (ar) "أرفض" else "Decline")).build()
  runCatching { nm.notify(PAY_NOTE, n) }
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

 /** بروفة دقيقتين دون إرسال لقالب واحد، خارج دوران الوردية. */
 fun rehearse(templateId: String) = graph.scope.launch {
  if (_ui.value.task != null) { log(JournalEntry.GUARD, "البروفة تنتظر انتهاء المهمة الحالية"); return@launch }
  val tpl = template(templateId) ?: return@launch
  val task = _ui.value.plan.tasks.firstOrNull { it.templateId == templateId } ?: ShiftLibrary.find(templateId)?.let { ShiftTask(it.template.id, it.category, it.minutes) } ?: return@launch
  runTask(_ui.value.plan, task, tpl, rehearsal = true)
  _ui.value = _ui.value.copy(task = null, now = null)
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
  return runCatching { graph.brains.text(graph.settings.settings.first(), "shift summary", system, lines, 300) }.getOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: quick
 }

 fun respond(id: Long, ok: Boolean) { ApprovalCenter.request.value?.takeIf { it.reason == "payment" }?.let { ApprovalCenter.respond(it.id, ok) }; box.resolve(id, ok); _ui.value = _ui.value.copy(approvals = box.all()) }

 @Suppress("DEPRECATION")
 private fun awake(minutes: Int) {
  if (lock?.isHeld == true) return
  val pm = app.getSystemService(PowerManager::class.java) ?: return
  lock = pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "mirsad:shift").apply { acquire(minutes.coerceAtLeast(1) * 60_000L) }
 }

 private fun release() { runCatching { lock?.takeIf { it.isHeld }?.release() }; lock = null }

 private companion object { const val PAY_NOTE = 53 }
}
