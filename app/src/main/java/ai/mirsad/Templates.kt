package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.LocalDriver
import ai.mirsad.agent.MissionBrain
import ai.mirsad.agent.MissionEngine
import ai.mirsad.agent.MissionPermit
import ai.mirsad.agent.MissionPhase
import ai.mirsad.agent.MissionPrompt
import ai.mirsad.agent.Stage
import ai.mirsad.agent.TaskTemplate
import ai.mirsad.agent.TemplatePrompt
import ai.mirsad.common.TextSafety
import ai.mirsad.execution.AndroidActions
import ai.mirsad.execution.AndroidScreen
import ai.mirsad.planner.Apps
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.AgentAction
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
data class ShiftLimits(val typing: Boolean, val send: Boolean, val maxSends: Int, val minutes: Int, val pay: suspend (ai.mirsad.tools.PlannedStep, String) -> Boolean)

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

 private companion object { const val LOCAL = "local-" }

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
  val raw = cloudComplete(graph, TemplatePrompt.system(ar), "REQUEST: " + text.take(1500), 3000)
  if (raw == null) {
   _run.value = TemplateRun(RunPhase.FAILED, failure = if (ar) "الأوامر المركّبة تحتاج مزوداً سحابياً يعمل. تأكد من المفتاح من تبويب «الذكاء» ← المزودون، ومن أن الوضع هجين أو سحابي." else "Multi-stage commands need a working cloud provider. Check your key under AI → Providers and use Hybrid or Cloud mode.")
   return Compile.Failed("no provider")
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
  * يستلم أمراً لم تكفه القواعد: يرتّبه السحابي في مراحل، أو يقوده النموذج المحلي شاشة بشاشة.
  * يبدأ فوراً في الوضع المباشر ما لم يكن فيه حذف أو إرسال أو دفع، وإلا ينتظر الضغط على «تنفيذ». يعيد رسالة الخطأ إن تعذّر.
  */
 suspend fun take(command: String, note: String, direct: Boolean, done: List<String> = emptyList()): String? {
  carry = done.map { LocalDriver.EARLIER + it }
  val t = if (note == PlanningService.STAGED) when (val c = compile(command)) {
   is Compile.Ok -> c.template
   is Compile.Failed -> { val why = _run.value.failure; _run.value = TemplateRun(); return why ?: c.reason }
  } else {
   val app = LocalDriver.firstApp(command) { actions.packagesFor(it).isNotEmpty() }
   TaskTemplate(id = LOCAL + UUID.randomUUID(), name = command.take(80), stages = listOf(Stage(app ?: "any", command)), source = command, allowSend = LocalDriver.asksToSend(command)).also { prepare(it) }
  }
  if (direct && !RulePlanner.isSensitive(command) && !t.allowSend) start(t)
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

 fun start(template: TaskTemplate, values: Map<String, String> = template.params, from: Int = 0, shift: ShiftLimits? = null) {
  job?.cancel(); engine?.stop("replaced")
  limits = shift; lastSummary = null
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
   val collected = ArrayList<String>()
   for ((i, stage) in t.stages.withIndex()) {
    if (i < from) continue
    statuses[i] = StageStatus.RUNNING
    _run.value = _run.value.copy(stages = statuses.toList(), current = i, now = stage.goal)
    val ok = runStage(i, t, stage, ar, collected)
    statuses[i] = if (ok) StageStatus.DONE else StageStatus.FAILED
    _run.value = _run.value.copy(stages = statuses.toList())
    if (!ok) return@launch
   }
   if (t.summarize && collected.isNotEmpty()) {
    _run.value = _run.value.copy(phase = RunPhase.SUMMARIZING, now = if (ar) "يلخّص ما جمعه…" else "Summarizing…")
    val summary = cloudComplete(graph, TemplatePrompt.summarySystem(ar), TemplatePrompt.summaryUser(t.summaryHint.ifBlank { t.name }, collected), 1200)
    _run.value = _run.value.copy(phase = RunPhase.DONE, answer = summary?.trim() ?: collected.joinToString("\n\n").take(3000), now = null)
   } else _run.value = _run.value.copy(phase = RunPhase.DONE, now = null, answer = if (t.summarize) (if (ar) "لم أجد نصاً أجمعه من الشاشات." else "Nothing was collected from the screens.") else lastSummary)
   runCatching { graph.security.log("template", "done: ${t.name}") }
  }
 }

 private suspend fun runStage(i: Int, t: TaskTemplate, stage: Stage, ar: Boolean, collected: MutableList<String>): Boolean {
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
  val brain = if (local) LocalDriver(stage.goal, stage.app.takeIf { it != "any" }) { sys, user -> localComplete(graph, sys, user) } else MissionBrain { ctx ->
   val raw = brainComplete(graph, MissionPrompt.system(ar), MissionPrompt.user(ctx, "", emptyList(), graph.atlas.atlas.styleSamples()), 500) ?: return@MissionBrain null
   MissionPrompt.parse(raw).move
  }
  val lim = limits
  val e = MissionEngine(graph.scope, screen, actions, brain, pacer = graph.agent.runtime.pacer, atlas = graph.atlas.atlas, payApproval = lim?.pay, stopOnBlock = lim != null, needsNetwork = !local && graph.planner.localPath(graph.settings.settings.first()) == null, brainTimeoutMs = 180_000)
  engine = e
  val permit = if (lim == null) MissionPermit(apps = allowed, allowTyping = true, allowSend = t.allowSend, maxSends = 5, maxMinutes = if (local) 12 else 8, maxDecisions = if (local) 30 else 60, request = t.source + " " + stage.goal)
  else MissionPermit(apps = pkgs, allowTyping = lim.typing, allowSend = t.allowSend && lim.send, maxSends = lim.maxSends, maxMinutes = lim.minutes, maxDecisions = lim.minutes * 40, request = t.source + " " + stage.goal)
  val before = carry; carry = emptyList()
  e.start("stage-$i", if (local) stage.goal else goal, permit, resume = before.takeIf { it.isNotEmpty() }?.let { ai.mirsad.agent.MissionState("stage-$i", goal, MissionPhase.RUNNING, startedAt = System.currentTimeMillis(), log = it) })
  e.state.first { st -> _run.value = _run.value.copy(now = st.last ?: stage.goal); st.phase != MissionPhase.IDLE && !st.active }
  val end = e.state.value
  collected += end.collected
  _run.value = _run.value.copy(sends = _run.value.sends + end.counters.sends)
  pace = "${(System.currentTimeMillis() - end.startedAt) / 100 / 10.0}s, decisions=${end.counters.decisions}, actions=${end.counters.actions}, failures=${end.counters.failures}"
  // في الوردية انتهاء الوقت المخصص نهاية طبيعية للمهمة لا فشل
  if (end.phase == MissionPhase.FINISHED && (lim != null || (end.message != "time limit" && end.message != "decision budget"))) { if (local) lastSummary = end.message?.ifBlank { null } ?: if (ar) "تم." else "Done."; return true }
  val why = when {
   end.message == ai.mirsad.agent.AccountSafety.MESSAGE && end.phase == MissionPhase.FAILED -> if (ar) "المنصة أظهرت تقييداً أو طلب تحقق، فتوقفت ولم أحاول تجاوزه." else "The platform showed a restriction or a verification, so I stopped and didn't try to get past it."
   end.message == "brain unavailable" && local -> graph.engine.status.value.problem?.let { ai.mirsad.feature.models.engineProblem(it, graph.engine.status.value.detail, ar) } ?: if (ar) "النموذج المحلي لم يعرف الخطوة التالية في هذه الشاشة." else "The local model couldn't tell the next step on this screen."
   end.message == "brain unavailable" -> if (ar) "المزود السحابي لم يرد. تحقق من المفتاح أو جرّب مزوداً آخر." else "The cloud provider didn't answer. Check the key or try another provider."
   end.message == "too many failed steps" -> if (ar) "تعثّر عدة مرات في هذه الشاشة." else "It stumbled several times on this screen."
   end.message == "time limit" || end.message == "decision budget" -> if (ar) "استغرقت المرحلة وقتاً أطول من المسموح." else "The stage took longer than allowed."
   end.phase == MissionPhase.STOPPED -> if (ar) "أوقفتَ المهمة." else "You stopped the task."
   else -> end.message ?: if (ar) "لم تكتمل المرحلة." else "The stage did not complete."
  }
  _run.value = _run.value.copy(phase = RunPhase.FAILED, failedAt = i, reason = why, blocked = end.message == ai.mirsad.agent.AccountSafety.MESSAGE && end.phase == MissionPhase.FAILED, failure = (if (ar) "توقّف في المرحلة ${i + 1}: «${stage.goal}». " else "Stopped at stage ${i + 1}: “${stage.goal}”. ") + why +
   (end.log.lastOrNull()?.let { (if (ar) "\nآخر محاولة: " else "\nLast attempt: ") + it } ?: ""), now = null)
  return false
 }
}
