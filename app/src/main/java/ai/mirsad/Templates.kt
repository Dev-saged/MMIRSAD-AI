package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.BrainDown
import ai.mirsad.agent.ClearScreen
import ai.mirsad.agent.Listening
import ai.mirsad.agent.LocalDriver
import ai.mirsad.agent.MissionBrain
import ai.mirsad.agent.MissionEngine
import ai.mirsad.agent.MissionPermit
import ai.mirsad.agent.MissionPhase
import ai.mirsad.agent.MissionPrompt
import ai.mirsad.agent.Obstacles
import ai.mirsad.agent.Path
import ai.mirsad.agent.PayGuard
import ai.mirsad.agent.PayOrder
import ai.mirsad.agent.PayStatus
import ai.mirsad.agent.PermitGate
import ai.mirsad.agent.ReadPrompt
import ai.mirsad.agent.Results
import ai.mirsad.agent.Relay
import ai.mirsad.agent.ScreenReader
import ai.mirsad.agent.Sending
import ai.mirsad.agent.Splitter
import ai.mirsad.agent.Stage
import ai.mirsad.agent.TaskTemplate
import ai.mirsad.agent.TemplatePrompt
import ai.mirsad.agent.Words
import ai.mirsad.common.TextSafety
import ai.mirsad.execution.AndroidActions
import ai.mirsad.execution.AndroidScreen
import ai.mirsad.planner.Act
import ai.mirsad.planner.Apps
import ai.mirsad.planner.Errands
import ai.mirsad.planner.Quick
import ai.mirsad.planner.RulePlanner
import ai.mirsad.planner.SearchLinks
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.ScreenState
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.templateStore by preferencesDataStore("templates")

enum class StageStatus { WAITING, RUNNING, DONE, FAILED, SKIPPED }

enum class RunPhase { IDLE, COMPILING, READY, RUNNING, SUMMARIZING, DONE, FAILED, STOPPED }

/** حالة تشغيل قالب كما تعرضها الواجهة: كل مرحلة بحالتها وسبب فشلها بلغة مفهومة. */
data class TemplateRun(
 val phase: RunPhase = RunPhase.IDLE,
 val template: TaskTemplate? = null,
 val stages: List<StageStatus> = emptyList(),
 val current: Int = -1,
 val now: String? = null,
 val answer: String? = null,
 val failure: String? = null,
 val failedAt: Int = -1,
 val sends: Int = 0,
 val reason: String? = null,
 val blocked: Boolean = false,
)

/** حدود مهمة داخل الوردية: صلاحياتها ومدتها ومن يوافق على الدفع. */
data class ShiftLimits(val typing: Boolean, val send: Boolean, val maxSends: Int, val minutes: Int, val pay: suspend (PayOrder, PayStatus?) -> Boolean)

/**
 * القوالب: تحويل الأوامر المركّبة إلى مراحل، وتنفيذ كل مرحلة بمحرك المهمات التفاعلي
 * الذي يرى الشاشة الحية، ثم تلخيص ما جُمع. وتخزين القوالب لإعادة استخدامها بمعاملات.
 */
class TemplateController(private val app: android.app.Application, private val graph: AppGraph) {
 private val _run = MutableStateFlow(TemplateRun())
 val run: StateFlow<TemplateRun> = _run
 val active get() = _run.value.phase == RunPhase.RUNNING || _run.value.phase == RunPhase.SUMMARIZING
 private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
 private val codec = ListSerializer(TaskTemplate.serializer())
 private val key = stringPreferencesKey("list")
 private var job: Job? = null
 private val actions = AndroidActions(app)
 private val screen = AndroidScreen(app) { st -> graph.vision.read(st) }

 /** الشاشة نفسها بعد تخطي الإعلانات وإغلاق نوافذ الترحيب والإشعارات. */
 private val clear = ClearScreen(screen, actions)

 private companion object {
  const val LOCAL = "local-"
  /** ما يتسع له النموذج المحلي مع تعليماته. */
  const val SUMMARY_CHARS = 6_000
  private val appError = Regex("problem with the server|something went wrong|you.?re offline|no (?:internet )?connection|couldn.?t connect|check your (?:internet )?connection|حدث خطا|حدثت مشكله|لا يوجد اتصال|انت غير متصل|تعذر الاتصال|تحقق من اتصالك|^update youtube|^update available|old version of|تحديث متوفر|^(?:حدث|تحديث) (?:تطبيق )?يوتيوب")
  private val chats = setOf("whatsapp", "telegram", "messages", "instagram", "facebook")
  /** هدف الخطوة للنموذج: بكلام صاحبه، والبحث في تطبيق محادثة معناه فتح المحادثة. */
  fun ownGoal(stage: Stage): String = when (stage.errand?.act) {
   Act.SEARCH -> if (stage.app in chats) "افتح محادثة " + stage.value.removePrefix("محادثة ").removePrefix("محادثه ") else "ابحث عن ${stage.value}"
   Act.PLAY -> "شغّل فيديو ${stage.topic}".trim()
   Act.QUALITY -> "${stage.goal} من إعدادات مشغّل الفيديو"
   else -> stage.goal
  }
  const val NOTE = 54
 }

 init { graph.scope.launch { _run.map { r -> if (r.phase == RunPhase.RUNNING && limits == null && (r.template?.stages?.size ?: 0) > 1) Triple(r.current + 1, r.template!!.stages.size, r.now ?: "") else null }.distinctUntilChanged().collect(::progress) } }

 /** إشعار هادئ بالخطوة الحالية وما يحدث فيها، لمن يراقب من داخل التطبيق الذي نعمل عليه. */
 private suspend fun progress(at: Triple<Int, Int, String>?) {
  val nm = app.getSystemService(android.app.NotificationManager::class.java) ?: return
  if (at == null) { nm.cancel(NOTE); return }
  if (!nm.areNotificationsEnabled()) return
  val ar = graph.settings.settings.first().arabic
  nm.createNotificationChannel(android.app.NotificationChannel("steps", if (ar) "خطوات الأمر الجاري" else "Running command", android.app.NotificationManager.IMPORTANCE_LOW))
  val halt = android.app.PendingIntent.getBroadcast(app, 63, android.content.Intent(app, StopReceiver::class.java).putExtra("steps", true), android.app.PendingIntent.FLAG_IMMUTABLE)
  val n = android.app.Notification.Builder(app, "steps").setSmallIcon(R.drawable.ic_notification).setContentTitle(if (ar) "الخطوة ${at.first} من ${at.second}" else "Step ${at.first} of ${at.second}")
   .setContentText(at.third).setStyle(android.app.Notification.BigTextStyle().bigText(at.third)).setProgress(at.second, at.first - 1, false).setOngoing(true).setOnlyAlertOnce(true)
   .addAction(android.app.Notification.Action.Builder(null, if (ar) "إيقاف" else "Stop", halt).build()).build()
  runCatching { nm.notify(NOTE, n) }
 }

 private val browsers = listOf("com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox", "com.microsoft.emmx", "com.opera.browser", "com.brave.browser", "com.duckduckgo.mobile.android", "com.google.android.googlequicksearchbox")

 val saved: Flow<List<TaskTemplate>> = app.templateStore.data.map { p -> p[key]?.let { runCatching { json.decodeFromString(codec, it) }.getOrNull() }.orEmpty() }

 suspend fun save(t: TaskTemplate) { val all = saved.first().filterNot { it.id == t.id } + t; app.templateStore.edit { it[key] = json.encodeToString(codec, all.takeLast(60)) } }
 suspend fun delete(id: String) { val all = saved.first().filterNot { it.id == id }; app.templateStore.edit { it[key] = json.encodeToString(codec, all) } }

 sealed interface Compile {
  data class Ok(val template: TaskTemplate) : Compile
  data class Failed(val reason: String) : Compile
 }

 suspend fun compile(text: String): Compile {
  val ar = graph.settings.settings.first().arabic
  _run.value = TemplateRun(RunPhase.COMPILING)
  val settings = graph.settings.settings.first(); val clouds = graph.brains.clouds(settings)
  var why = if (clouds.isEmpty()) (if (ar) "لا مزود سحابياً متاحاً الآن" else "No cloud provider is available now") else ""
  val raw = clouds.firstNotNullOfOrNull { cfg ->
   try { graph.brains.ask(cfg, TemplatePrompt.system(ar), "REQUEST: " + text.take(1500), 3000, json = true) } catch (e: ai.mirsad.ai.ProviderException) { why = "${cfg.name}: ${graph.brains.why(cfg, e, ar)}"; graph.brains.trace.add("stages: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}"); null }
  }
  if (raw == null) {
   _run.value = TemplateRun(RunPhase.FAILED, failure = if (ar) "لم أستطع ترتيب الأمر في خطوات. $why." else "I couldn't arrange this into steps. $why.")
   return Compile.Failed(why)
  }
  return when (val r = TemplatePrompt.parse(raw, UUID.randomUUID().toString(), text)) {
   is TemplatePrompt.Result.Ok -> { _run.value = TemplateRun(RunPhase.READY, r.template, r.template.stages.map { StageStatus.WAITING }); Compile.Ok(r.template) }
   is TemplatePrompt.Result.Rejected -> {
    _run.value = TemplateRun(RunPhase.FAILED, failure = if (ar) "لم أستطع ترتيب الأمر في مراحل (${r.reason}). جرّب كتابة كل خطوة بجملة، أو افتحه في استوديو القوالب وعدّله." else "I couldn't arrange this into stages (${r.reason}). Try one sentence per step, or edit it in the template studio.")
    Compile.Failed(r.reason)
   }
  }
 }

 /**
  * يستلم أمراً لم تكفه القواعد ويقسمه إلى خطوات: الكود يعرف أفعاله، والنموذج المحلي يكمل ما لم يُفهم، والسحابي بعدهما.
  * يبدأ فوراً في الوضع المباشر ما لم يكن فيه حذف أو نشر، وإلا ينتظر الضغط على «تنفيذ». يعيد رسالة الخطأ إن تعذّر.
  */
 suspend fun take(command: String, note: String, direct: Boolean, done: List<String> = emptyList()): String? {
  carry = done.map { LocalDriver.EARLIER + it }
  val s = graph.settings.settings.first(); val ar = s.arabic
  _run.value = TemplateRun(RunPhase.COMPILING)
  fun installed(name: String) = actions.packagesFor(name).isNotEmpty()
  val it = Splitter.plan(command, ::installed, if (!graph.brains.hasLocal(s)) null else ({ sys, user -> try { graph.brains.local(s, sys, user) } catch (e: BrainDown) { graph.brains.trace.add("split: local down: ${e.reason}"); null } }))
  graph.brains.trace.add("split: sure=${it.sure} " + it.errands.joinToString(" > ") { e -> e.act.name + (e.app?.let { a -> "@$a" } ?: "") })
  val local = note == PlanningService.LOCAL_STEPS
  val t = when {
   // هدف حر داخل تطبيق: يقوده العقل كاملاً كما قاله صاحبه
   local && !Errands.hasPaths(it.errands) && !(it.sure && it.errands.all { e -> e.act == Act.OPEN || Errands.named(e.value) != null }) -> TaskTemplate(id = LOCAL + UUID.randomUUID(), name = command.take(80), stages = listOf(Stage(LocalDriver.firstApp(command, ::installed) ?: it.errands.firstNotNullOfOrNull { e -> e.app } ?: "any", command)), source = command, allowSend = LocalDriver.asksToSend(command))
   it.sure || local -> TaskTemplate(id = LOCAL + UUID.randomUUID(), name = command.take(80), stages = Stage.of(it.errands, ar), source = command, allowSend = LocalDriver.asksToSend(command))
   else -> when (val c = compile(command)) {
    is Compile.Ok -> c.template
    is Compile.Failed -> { val why = _run.value.failure; _run.value = TemplateRun(); return why ?: c.reason }
   }
  }
  prepare(t)
  // الإرسال وحده تكفيه مهلة الإلغاء قبل الضغطة؛ الحذف والنشر والحجز تنتظر «تنفيذ»
  if (direct && (!t.allowSend && (!RulePlanner.isSensitive(command) || PermitGate.onlyPay(command)) || Sending.only(command))) start(t)
  return null
 }

 /** ينتظر نهاية التشغيل الجاري ويعيد ما يقال لصاحبه. */
 suspend fun outcome(): String? = _run.first { it.phase == RunPhase.DONE || it.phase == RunPhase.FAILED || it.phase == RunPhase.STOPPED || it.phase == RunPhase.IDLE }.let { it.answer ?: it.reason ?: it.failure }

 fun prepare(t: TaskTemplate) { _run.value = TemplateRun(RunPhase.READY, t, t.stages.map { StageStatus.WAITING }) }

 fun clear() { if (_run.value.phase != RunPhase.RUNNING && _run.value.phase != RunPhase.SUMMARIZING) _run.value = TemplateRun() }

 fun stop() { job?.cancel(); engine?.stop("user"); _run.value = _run.value.copy(phase = RunPhase.STOPPED, now = null) }

 private var engine: MissionEngine? = null

 /** زمن آخر مرحلة وعدد قراراتها، للتشخيص والمقارنة بين الإصدارات. */
 @Volatile var pace: String = ""; private set

 private fun packagesFor(stage: Stage): Set<String> = when (stage.app) {
  "browser" -> browsers.toSet()
  "any" -> Apps.known.flatMap { it.packages }.toSet() + browsers
  else -> actions.packagesFor(stage.app).ifEmpty { setOf(stage.app) }
 }

 /** ما تم فعلاً قبل أن يصحح صاحبه الأمر؛ يُسلَّم لأول مرحلة فتكمل من حيث وصلت. */
 private var carry: List<String> = emptyList()

 /** خطوات المهمة الجارية التي نجحت، بلا محاولات فاشلة. */
 fun steps(): List<String> = engine?.state?.value?.log.orEmpty().filter(LocalDriver::did).takeLast(8)

 private var limits: ShiftLimits? = null
 private var lastSummary: String? = null
 /** ما قُرئ وأُجيب عنه، وما يجب أن يعرفه صاحبه عن خطوة نُفذت بغير ما طلب. */
 private val answers = ArrayList<String>()
 private val notes = ArrayList<String>()

 fun start(template: TaskTemplate, values: Map<String, String> = template.params, from: Int = 0, shift: ShiftLimits? = null) {
  job?.cancel(); engine?.stop("replaced")
  limits = shift; lastSummary = null; answers.clear(); notes.clear(); appSaid = null
  val t = template.fill(values)
  val statuses = MutableList(t.stages.size) { i -> if (i < from) StageStatus.DONE else StageStatus.WAITING }
  _run.value = TemplateRun(RunPhase.RUNNING, template, statuses.toList())
  job = graph.scope.launch {
   val ar = graph.settings.settings.first().arabic
   if (AccessibilityHub.service.value == null) {
    _run.value = _run.value.copy(phase = RunPhase.FAILED, failure = if (ar) "خدمة الوصول متوقفة. فعّلها من حبة الحالة ثم أعد المحاولة." else "The accessibility service is off. Turn it on from the status pill, then try again.")
    return@launch
   }
   graph.agent.stop("template")
   val pay = PayGuard(graph.payments) { o, before -> shift?.pay?.invoke(o, before) ?: graph.shifts.askPay(o, before, ar) }
   val collected = ArrayList<String>()
   for ((i, stage) in t.stages.withIndex()) {
    if (i < from) continue
    statuses[i] = StageStatus.RUNNING
    _run.value = _run.value.copy(stages = statuses.toList(), current = i, now = stage.goal)
    var ok = runStage(i, t, stage, ar, collected, pay)
    statuses[i] = if (ok) StageStatus.DONE else StageStatus.FAILED
    // الجودة تحسين لا يتوقف عليه ما بعدها: يُقال سبب تعذرها وتكمل البقية
    if (!ok && stage.errand?.act == Act.QUALITY && i < t.stages.lastIndex) { ok = true; notes += (if (ar) "لم أستطع ضبط الجودة: " else "I couldn't set the quality: ") + (_run.value.reason ?: ""); _run.value = _run.value.copy(phase = RunPhase.RUNNING, failure = null, reason = null, failedAt = -1) }
    _run.value = _run.value.copy(stages = statuses.toList())
    if (!ok) return@launch
   }
   if (t.summarize && collected.isNotEmpty()) {
    _run.value = _run.value.copy(phase = RunPhase.SUMMARIZING, now = if (ar) "يلخّص ما جمعه…" else "Summarizing…")
    val summary = graph.brains.text(graph.settings.settings.first(), "summary", TemplatePrompt.summarySystem(ar), TemplatePrompt.summaryUser(t.summaryHint.ifBlank { t.name }, collected).take(SUMMARY_CHARS), 1200)
    _run.value = _run.value.copy(phase = RunPhase.DONE, answer = summary?.trim() ?: collected.joinToString("\n\n").take(3000), now = null)
   } else _run.value = _run.value.copy(phase = RunPhase.DONE, now = null, answer = if (answers.isNotEmpty() || notes.isNotEmpty()) (answers + notes).joinToString("\n\n") else if (t.summarize) (if (ar) "لم أجد نصاً أجمعه من الشاشات." else "Nothing was collected from the screens.") else lastSummary)
   runCatching { graph.security.log("template", "done: ${t.name}") }
  }
 }

 private fun stop(i: Int, t: TaskTemplate, stage: Stage, cause: String, ar: Boolean, last: String? = null, blocked: Boolean = false): Boolean {
  // حين يعرض التطبيق نفسه خطأً فهو السبب الحقيقي، ويُنقل كما كُتب
  val shown = if (blocked) null else AccessibilityHub.lastSnapshot?.state?.takeIf { it.pkg in packagesFor(stage) }?.let(::errorOn) ?: appSaid?.takeIf { it.first in packagesFor(stage) }?.second
  val why = if (shown == null) cause else if (ar) "التطبيق يعرض: «$shown»" else "The app shows: “$shown”"
  graph.brains.trace.add("step ${i + 1} ${stage.act}@${stage.app} stopped: $why" + if (shown != null) " ($cause)" else "")
  // أسماء ما على الشاشة حين يتعثر مسار جاهز: بها يُصلح المسار من تقرير واحد
  if (stage.errand?.act in setOf(Act.SEARCH, Act.PLAY, Act.QUALITY)) AccessibilityHub.lastSnapshot?.state?.let { v -> graph.brains.trace.add("screen ${v.pkg}: " + v.elements.filter { it.label.isNotBlank() && !it.password }.take(40).joinToString(" | ") { "${it.resourceId?.substringAfter('/').orEmpty()}:${it.label.take(32)}" }, 2_400) }
  val before = t.stages.take(i).joinToString(if (ar) "، " else ", ") { it.goal }
  _run.value = _run.value.copy(phase = RunPhase.FAILED, failedAt = i, reason = why, blocked = blocked, now = null, failure = if (ar) "توقفت عند الخطوة ${i + 1} من ${t.stages.size}: «${stage.goal}».\nالسبب: ${why.trimEnd('.')}." + (if (before.isEmpty()) "" else "\nتم قبلها: $before.") + (last?.let { "\nآخر محاولة: $it" } ?: "")
   else "Stopped at step ${i + 1} of ${t.stages.size}: “${stage.goal}”.\nWhy: ${why.trimEnd('.')}." + (if (before.isEmpty()) "" else "\nDone before it: $before.") + (last?.let { "\nLast attempt: $it" } ?: ""))
  return false
 }

 private fun now(text: String) { _run.value = _run.value.copy(now = text) }

 /** خطأ عرضه التطبيق أثناء العمل عليه: قد يختفي قبل أن نتوقف، وهو أصدق سبب. */
 private var appSaid: Pair<String, String>? = null
 private fun errorOn(v: ScreenState): String? = v.elements.firstNotNullOfOrNull { e -> e.text.takeIf { it.length in 6..120 && appError.containsMatchIn(TextSafety.normalizeArabic(it)) } }

 /** ينتظر حتى يتحقق الشرط على الشاشة، ويزيل ما يعترضها في الطريق. */
 private suspend fun until(ms: Long, ok: (ScreenState) -> Boolean): Boolean {
  val end = System.currentTimeMillis() + ms
  while (System.currentTimeMillis() < end) { clear.observe()?.let { v -> errorOn(v)?.let { appSaid = v.pkg to it }; if (ok(v)) return true }; delay(500) }
  return false
 }

 /** لوحة الإشعارات المفتوحة تحجب أي تطبيق يُفتح تحتها. */
 private suspend fun closeShade() {
  if (screen.observe()?.pkg != "com.android.systemui") return
  actions.perform(AgentAction.Back, null, null, null); screen.settle(300, 2_000)
  if (screen.observe()?.pkg == "com.android.systemui") { actions.perform(AgentAction.Home, null, null, null); screen.settle(300, 2_000) }
 }

 private suspend fun openApp(stage: Stage): Boolean {
  val pkgs = packagesFor(stage)
  if (screen.observe()?.pkg in pkgs) return true
  closeShade()
  repeat(2) {
   if (!actions.perform(AgentAction.OpenApp(if (stage.app == "browser") "chrome" else stage.app), null, null, null)) return false
   if (until(10_000) { it.pkg in pkgs }) return true
  }
  return false
 }

 /** رابط البحث يفتح النتائج مباشرة في التطبيقات التي تدعمه؛ النجاح أن تظهر كلمات البحث نفسها فيها. */
 private suspend fun searchByLink(stage: Stage): Boolean {
  val pkgs = packagesFor(stage)
  closeShade()
  repeat(2) {
   if (!actions.perform(AgentAction.WebSearch(stage.value, stage.app), null, null, null)) return false
   val at = System.currentTimeMillis()
   if (until(14_000) { v -> v.pkg in pkgs && (Results.of(v, stage.value) || System.currentTimeMillis() - at > 6_000 && errorOn(v) == null && Results.filled(v, stage.value)) }) { screen.settle(graph.agent.runtime.pacer.quietWindow(), 4_000); return true }
  }
  return false
 }

 private suspend fun keepGoing(stage: Stage, ar: Boolean) {
  val l = Listening(stage.value.toIntOrNull() ?: 5); var ads = 0
  while (!l.done) {
   val at = System.currentTimeMillis()
   val ad = clear.observe()?.let(Obstacles::ad) == true
   now(if (ad) (if (ar) "إعلان، لا يُحسب وقته" else "An ad, its time isn't counted") else if (ar) "${l.heardMs / 1000} من ${l.seconds} ثانية" else "${l.heardMs / 1000} of ${l.seconds} seconds")
   delay(1_000)
   // إعلان لا ينتهي ولا يُتخطى لا يوقف المهمة كلها
   l.tick(System.currentTimeMillis() - at, ad && ads++ < 90)
  }
 }

 /** يقرأ ثلاث شاشات ثم يجيب صاحبه مما قرأ فقط. */
 private suspend fun readAndAnswer(stage: Stage, ar: Boolean): Boolean {
  val pages = ArrayList<String>()
  // الصفحة تُكتب بعد شريطها بثوانٍ: ننتظر نصاً حقيقياً لا العنوان والأزرار
  until(9_000) { v -> v.elements.count { !it.editable && maxOf(it.text.length, it.desc.length) > 25 } >= 3 }
  for (n in 0 until 3) {
   val v = clear.observe() ?: break
   ScreenReader.summarize(v.copy(elements = v.elements.filter { it.text.isNotBlank() || it.desc.isNotBlank() }), 70).takeIf { it.isNotBlank() && it !in pages }?.let { pages += it } ?: break
   if (n == 2 || v.elements.none { it.scrollable }) break
   actions.perform(AgentAction.Scroll(ai.mirsad.tools.Direction.DOWN), null, null, v)
   screen.settle(graph.agent.runtime.pacer.quietWindow(), 4_000)
  }
  if (pages.isEmpty()) return false
  now(if (ar) "يكتب لك الجواب مما قرأه…" else "Writing the answer from what it read…")
  val text = graph.brains.text(graph.settings.settings.first(), "read", ReadPrompt.system(ar), ReadPrompt.user(stage.goal, stage.topic, pages), 900)
  answers += text?.trim() ?: ((if (ar) "لم يستطع أي عقل تلخيصه، وهذا ما قرأته:\n" else "No brain could summarize it; this is what I read:\n") + pages.first().take(1500))
  return true
 }

 private suspend fun runStage(i: Int, t: TaskTemplate, stage: Stage, ar: Boolean, collected: MutableList<String>, pay: PayGuard): Boolean {
  val lim = limits
  graph.brains.trace.add("step ${i + 1}/${t.stages.size} ${stage.act.ifEmpty { "GOAL" }}@${stage.app}")
  when (stage.errand?.act) {
   Act.OPEN -> return openApp(stage) || stop(i, t, stage, if (actions.packagesFor(stage.app).isEmpty()) (if (ar) "هذا التطبيق غير مثبت على هاتفك" else "This app isn't installed") else if (ar) "فتحته ولم يظهر على الشاشة" else "I opened it but it didn't come up", ar)
   Act.WAIT -> { keepGoing(stage, ar); return true }
   Act.READ -> return readAndAnswer(stage, ar) || stop(i, t, stage, if (ar) "لا نص مقروءاً على هذه الشاشة" else "There is no readable text on this screen", ar)
   Act.BACK -> { actions.perform(AgentAction.Back, null, null, null); screen.settle(graph.agent.runtime.pacer.quietWindow(), 3_000); return true }
   Act.SEARCH -> if (stage.app in SearchLinks.apps && searchByLink(stage)) return true else graph.brains.trace.add("search link did not show results, driving by hand")
   // «وطفي البلوتوث» وسط أمر مركّب: الأوامر الفورية تعرفها أينما كنا
   Act.DO -> (Quick.parse(stage.value) ?: Quick.parse(stage.value.removePrefix("ت")))?.let { q -> graph.quick.run(q, ar).let { words -> notes += words; now(words) }; return true }
   else -> Unit
  }
  if (stage.app == "home") {
   actions.perform(AgentAction.Home, null, null, null)
   screen.settle(graph.agent.runtime.pacer.quietWindow(), 3_000)
   return true
  }
  // افتح التطبيق مباشرة إن لم يكن ظاهراً: أسرع وأدق من أن يبحث عنه العقل
  val pkgs = packagesFor(stage)
  val shown = screen.observe()?.pkg
  if (stage.app != "any" && shown !in pkgs) {
   actions.perform(AgentAction.OpenApp(if (stage.app == "browser") "chrome" else stage.app), null, null, null)
   screen.settle(graph.agent.runtime.pacer.quietWindow(), 6_000)
  }
  val goal = buildString {
   appendLine("TASK: ${t.name} (stage ${i + 1} of ${t.stages.size})")
   appendLine("GOAL: ${stage.goal}")
   if (stage.done.isNotBlank()) appendLine("DONE: ${stage.done}")
   if (stage.collect) appendLine("COLLECT: yes — collect every screen with relevant information, then finish.")
  }
  val local = t.id.startsWith(LOCAL)
  // في الأمر المحلي قد يذكر صاحبه أكثر من تطبيق، فيُسمح بكل ما ذكره بالاسم
  val allowed = if (local) pkgs + Apps.known.filter { a -> a.names.any { n -> " ${TextSafety.normalizeArabic(stage.goal)} ".contains(" ${TextSafety.normalizeArabic(n)} ") } }.flatMap { it.packages } else pkgs
  val s = graph.settings.settings.first()
  // خارج الوردية: مسار جاهز، ثم المحلي، ثم السحابي، ثم بديله؛ كل منهم يكمل من الشاشة نفسها
  val path = stage.errand?.let { Path(it, stage.topic) }
  val relay = if (lim != null) null else Relay(path, graph.brains.rungs(s, stage, ownGoal(stage), goal), home = stage.app.takeIf { it != "any" }, onSwitch = { from, why, to ->
   graph.brains.trace.add("step ${i + 1}: $from gave up: $why; next: ${to ?: "nobody"}")
   if (to != null) now(if (ar) "$from: $why. يكمل الآن $to من الخطوة نفسها" else "$from: $why. $to continues from the same step")
  })
  val brain = relay ?: graph.brains.long(stage.goal, goal, "", { graph.atlas.atlas.styleSamples() }, { emptyList() }, {})
  val e = MissionEngine(graph.scope, if (lim == null) clear else screen, actions, brain, pacer = graph.agent.runtime.pacer, atlas = graph.atlas.atlas.takeIf { path == null || stage.errand?.act == Act.DO }, pay = pay, stopOnBlock = lim != null, needsNetwork = path == null && graph.planner.localPath(s) == null, brainTimeoutMs = 600_000,
   hold = if (lim != null) null else ({ h -> graph.hold.ask(h.copy(to = t.stages.firstOrNull { it.errand?.act == Act.SEARCH && it.app in chats }?.value)) }))
  engine = e
  val permit = if (lim == null) MissionPermit(apps = allowed, allowTyping = true, allowSend = t.allowSend && (stage.act.isEmpty() || LocalDriver.asksToSend(stage.goal)), maxSends = 5, maxMinutes = if (local) 12 else 8, maxDecisions = 60, request = t.source + " " + stage.goal)
  else MissionPermit(apps = pkgs, allowTyping = lim.typing, allowSend = t.allowSend && lim.send, maxSends = lim.maxSends, maxMinutes = lim.minutes, maxDecisions = lim.minutes * 40, request = t.source + " " + stage.goal)
  val before = carry; carry = emptyList()
  e.start("stage-$i", if (local) ownGoal(stage) else goal, permit, resume = before.takeIf { it.isNotEmpty() }?.let { ai.mirsad.agent.MissionState("stage-$i", goal, MissionPhase.RUNNING, startedAt = System.currentTimeMillis(), log = it) })
  e.state.first { st -> _run.value = _run.value.copy(now = st.last ?: stage.goal); st.phase != MissionPhase.IDLE && !st.active }
  val end = e.state.value
  collected += end.collected
  _run.value = _run.value.copy(sends = _run.value.sends + end.counters.sends)
  pace = "${(System.currentTimeMillis() - end.startedAt) / 100 / 10.0}s, decisions=${end.counters.decisions}, actions=${end.counters.actions}, failures=${end.counters.failures}"
  // في الوردية انتهاء الوقت المخصص نهاية طبيعية للمهمة لا فشل
  if (end.phase == MissionPhase.FINISHED && (lim != null || (end.message != "time limit" && end.message != "decision budget"))) { path?.note?.let { notes += it }; if (local) lastSummary = end.message?.ifBlank { null } ?: if (ar) "تم." else "Done."; return true }
  val why = when {
   end.message == ai.mirsad.agent.AccountSafety.MESSAGE && end.phase == MissionPhase.FAILED -> if (ar) "المنصة أظهرت تقييداً أو طلب تحقق، فتوقفت ولم أحاول تجاوزه." else "The platform showed a restriction or a verification, so I stopped and didn't try to get past it."
   end.message == "brain unavailable" -> if (ar) "لم يعرف أحد الخطوة التالية في هذه الشاشة" else "Nobody could tell the next step on this screen"
   end.message == "too many failed steps" -> if (ar) "تعثّر عدة مرات في هذه الشاشة." else "It stumbled several times on this screen."
   end.message == "time limit" || end.message == "decision budget" -> if (ar) "استغرقت المرحلة وقتاً أطول من المسموح." else "The stage took longer than allowed."
   end.phase == MissionPhase.STOPPED -> if (ar) "أوقفتَ المهمة." else "You stopped the task."
   else -> end.message ?: if (ar) "لم تكتمل المرحلة." else "The stage did not complete."
  }
  return stop(i, t, stage, why, ar, end.log.lastOrNull(), end.message == ai.mirsad.agent.AccountSafety.MESSAGE && end.phase == MissionPhase.FAILED)
 }
}
