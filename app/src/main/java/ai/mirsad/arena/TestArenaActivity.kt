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
   val pass = results.count { it.passed }
   Log.i(TAG, "MIRSAD_E2E_SUMMARY pass=$pass fail=${results.size - pass}")
   running = false
  }
 }

 companion object { const val TAG = "MIRSAD_E2E" }
}
