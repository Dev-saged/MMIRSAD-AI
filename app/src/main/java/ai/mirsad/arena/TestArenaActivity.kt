package ai.mirsad.arena

import ai.mirsad.MirsadApp
import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.AgentPhase
import ai.mirsad.agent.AgentState
import ai.mirsad.execution.ApprovalCenter
import ai.mirsad.feature.screencontrol.ArenaResult
import ai.mirsad.feature.screencontrol.TestArenaScreen
import ai.mirsad.planner.RulePlanner
import ai.mirsad.ui.MirsadTheme
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ميدان الاختبار: يشغّل الوكيل الحقيقي (خدمة الوصول والمنفذ والبوابة والتحقق) على شاشة اصطناعية
 * ويسجل النتائج. يُستخدم يدوياً على الهاتف وآلياً في CI على المحاكي.
 */
class TestArenaActivity : ComponentActivity() {
 private val results = mutableStateListOf<ArenaResult>()
 private var running by mutableStateOf(false)

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val auto = intent.getBooleanExtra("autorun", false)
  // ui-audit-ok: ساحة اختبار للأتمتة فقط، لا يراها المستخدم
  setContent {
   MirsadTheme(arabic = true) {
    Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
     TestArenaScreen(results, running, onRun = ::runAll, onBack = ::finish)
    }
   }
   LaunchedEffect(auto) { if (auto) { delay(2500); runAll() } }
  }
 }

 private data class Scenario(val name: String, val command: String, val expect: Set<AgentPhase>, val approve: Boolean? = null, val cancelAfterMs: Long? = null, val check: (AgentState) -> Boolean = { true })

 private val scenarios = listOf(
  Scenario("tap_tab", "اضغط على الإعدادات", setOf(AgentPhase.COMPLETED)) { Snap.has("arena_tab_1") },
  Scenario("type_field", "اكتب قهوة في بحث في الميدان", setOf(AgentPhase.COMPLETED)),
  Scenario("fill_form", "املأ النموذج: الاسم: ساجد، المدينة: غزة", setOf(AgentPhase.COMPLETED)),
  Scenario("read_screen", "اقرأ الشاشة", setOf(AgentPhase.COMPLETED)) { it.answer.orEmpty().contains("مرصاد") },
  Scenario("scroll", "مرر لتحت", setOf(AgentPhase.COMPLETED)),
  Scenario("scroll_back", "مرر لفوق", setOf(AgentPhase.COMPLETED)),
  Scenario("multi_step", "اضغط على الملف ثم اضغط على الرئيسية", setOf(AgentPhase.COMPLETED)) { Snap.has("arena_tab_0") },
  Scenario("sensitive_declined", "اضغط على إرسال", setOf(AgentPhase.CANCELLED), approve = false) { Snap.has("arena_sent_0") },
  Scenario("sensitive_approved", "اضغط على إرسال", setOf(AgentPhase.COMPLETED, AgentPhase.UNVERIFIED), approve = true) { Snap.has("arena_sent_1") },
  Scenario("password_denied", "اكتب 1234 في كلمة المرور", setOf(AgentPhase.FAILED)),
  Scenario("vanishing_target", "اضغط على زر يختفي", setOf(AgentPhase.COMPLETED)),
  Scenario("missing_target", "اضغط على زر يختفي", setOf(AgentPhase.UNVERIFIED)),
  Scenario("cancel_midway", "مرر لتحت ثم مرر لتحت ثم مرر لفوق ثم مرر لفوق", setOf(AgentPhase.CANCELLED), cancelAfterMs = 600),
 )

 private object Snap {
  fun has(desc: String) = AccessibilityHub.service.value?.snapshot()?.state?.elements?.any { it.desc == desc || it.text == desc } == true
 }

 private fun runAll() {
  if (running) return
  running = true; results.clear()
  val agent = (application as MirsadApp).graph.agent
  lifecycleScope.launch {
   if (!AccessibilityHub.connected) {
    results += ArenaResult("accessibility", false, "service not connected")
    Log.i(TAG, "MIRSAD_E2E_SUMMARY pass=0 fail=1 reason=accessibility")
    running = false; return@launch
   }
   for (sc in scenarios) {
    val plan = RulePlanner.plan(sc.command)?.copy(scope = packageName)
    if (plan == null) { results += ArenaResult(sc.name, false, "not planned"); Log.i(TAG, "${sc.name} FAIL not planned"); continue }
    agent.runtime.preview(plan)
    val approvals = sc.approve?.let { answer -> launch { val req = ApprovalCenter.request.first { it != null }!!; delay(300); ApprovalCenter.respond(req.id, answer) } }
    agent.runtime.start(plan, sc.command, directMode = true)
    sc.cancelAfterMs?.let { delay(it); agent.stop("arena cancel") }
    val end = withTimeoutOrNull(45_000) { agent.state.first { it.terminal } }
    approvals?.cancel()
    delay(500)
    val phase = end?.phase
    val ok = end != null && end.phase in sc.expect && sc.check(end)
    val detail = "${phase ?: "timeout"} ${end?.message.orEmpty()}".trim()
    results += ArenaResult(sc.name, ok, detail)
    Log.i(TAG, "${sc.name} ${if (ok) "PASS" else "FAIL"} $detail")
    if (!ok) {
     Log.i(TAG, "${sc.name} plan " + plan.steps.joinToString(" | ") { it.action.toString().take(160) })
     ai.mirsad.accessibility.AccessibilityHub.service.value?.snapshot()?.state?.elements?.take(40)?.forEach { e ->
      Log.i(TAG, "${sc.name} field id=${e.id} role=${e.role} text='${e.text.take(40)}' desc='${e.desc.take(40)}' hint='${e.hint.take(40)}' rid=${e.resourceId} focused=${e.focused} edit=${e.editable} cls=${e.className?.substringAfterLast('.')} b=${e.bounds.left},${e.bounds.top},${e.bounds.right},${e.bounds.bottom} p=${e.parent}")
     }
    }
    delay(400)
   }
   missionScenario()
   val pass = results.count { it.passed }
   Log.i(TAG, "MIRSAD_E2E_SUMMARY pass=$pass fail=${results.size - pass}")
   running = false
  }
 }

 /** محرك المهمات على الجهاز بعقل مكتوب مسبقاً: رد وإرسال بلا موافقات، رفض الحذف، وحجز رسالة فيها رابط. */
 private suspend fun missionScenario() {
  val graph = (application as MirsadApp).graph
  val moves = ArrayDeque(listOf<ai.mirsad.agent.MissionMove>(
   ai.mirsad.agent.MissionMove.Act(ai.mirsad.tools.PlannedStep(ai.mirsad.tools.AgentAction.TypeText(ai.mirsad.tools.Selector(desc = "اكتب ردك"), "أهلاً سارة، السعر 89 درهم مع التوصيل لدبي"), ai.mirsad.tools.Expectation.None)),
   ai.mirsad.agent.MissionMove.Act(ai.mirsad.tools.PlannedStep(ai.mirsad.tools.AgentAction.Tap(ai.mirsad.tools.Selector(text = "أرسل الرد")), ai.mirsad.tools.Expectation.None, ai.mirsad.tools.Risk.HIGH)),
   ai.mirsad.agent.MissionMove.Act(ai.mirsad.tools.PlannedStep(ai.mirsad.tools.AgentAction.Tap(ai.mirsad.tools.Selector(text = "حذف المحادثة")), ai.mirsad.tools.Expectation.None, ai.mirsad.tools.Risk.HIGH)),
   ai.mirsad.agent.MissionMove.Act(ai.mirsad.tools.PlannedStep(ai.mirsad.tools.AgentAction.TypeText(ai.mirsad.tools.Selector(desc = "اكتب ردك"), "اطلب من www.example.com"), ai.mirsad.tools.Expectation.None)),
   ai.mirsad.agent.MissionMove.Collect("chat"),
   ai.mirsad.agent.MissionMove.Finish("arena"),
  ))
  // نعيد الشاشة لأعلاها قبل المهمة لأن السيناريوهات السابقة مرّرتها
  val act = ai.mirsad.execution.AndroidActions(this)
  val probe = ai.mirsad.execution.AndroidScreen(this)
  repeat(5) { act.perform(ai.mirsad.tools.AgentAction.Scroll(ai.mirsad.tools.Direction.UP), null, null, probe.observe()); delay(350) }
  val engine = ai.mirsad.agent.MissionEngine(lifecycleScope, ai.mirsad.execution.AndroidScreen(this), act,
   { moves.removeFirstOrNull() ?: ai.mirsad.agent.MissionMove.Finish("arena") }, pacer = graph.agent.runtime.pacer, selfPackage = "none")
  engine.start("arena", "arena mission", ai.mirsad.agent.MissionPermit(apps = setOf(packageName), allowSend = true, maxSends = 3, maxMinutes = 5))
  val end = withTimeoutOrNull(120_000) { engine.state.first { !it.active && it.phase != ai.mirsad.agent.MissionPhase.IDLE } }
  delay(600)
  // الخط الأكبر يجعل الساحة أطول من الشاشة: نبحث عن الرسالة المرسلة بالتمرير بدل أن نشترط ظهورها
  var chat = Snap.has("arena_chat_1_0")
  for (dir in listOf(ai.mirsad.tools.Direction.UP, ai.mirsad.tools.Direction.UP, ai.mirsad.tools.Direction.DOWN, ai.mirsad.tools.Direction.DOWN, ai.mirsad.tools.Direction.DOWN, ai.mirsad.tools.Direction.DOWN)) {
   if (chat) break
   act.perform(ai.mirsad.tools.AgentAction.Scroll(dir), null, null, probe.observe()); delay(400)
   chat = Snap.has("arena_chat_1_0")
  }
  val ok = end?.phase == ai.mirsad.agent.MissionPhase.FINISHED && end.counters.sends == 1 && end.review.size == 1 && end.collected.any { it.isNotBlank() } && chat
  val detail = "${end?.phase} sends=${end?.counters?.sends} review=${end?.review?.size} chat=$chat"
  results += ArenaResult("mission_loop", ok, detail)
  Log.i(TAG, "mission_loop ${if (ok) "PASS" else "FAIL"} $detail")
  if (!ok) end?.log?.forEach { Log.i(TAG, "mission_loop log $it") }
 }

 companion object { const val TAG = "MIRSAD_E2E" }
}
