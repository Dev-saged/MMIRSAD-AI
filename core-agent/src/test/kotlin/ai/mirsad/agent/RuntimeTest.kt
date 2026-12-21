package ai.mirsad.agent

import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RuntimeTest {
 private fun el(id: Int, text: String = "", role: Role = Role.BUTTON, editable: Boolean = false, hint: String = "", password: Boolean = false) =
  UiElement(id, role, text = text, hint = hint, bounds = Bounds(0, id * 100, 100, id * 100 + 80), clickable = true, editable = editable, password = password)

 /** جهاز وهمي: الشاشة تتغير بحسب الأفعال المنفذة. */
 private class FakeDevice(var screen: ScreenState?) : ScreenPort, ActionPort {
  val performed = mutableListOf<AgentAction>()
  var onPerform: (AgentAction, UiElement?) -> Unit = { _, _ -> }
  var locked = false
  override suspend fun observe() = screen
  override fun unlocked() = !locked
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean { performed += action; onPerform(action, target); return true }
  override fun packagesFor(app: String) = ai.mirsad.planner.Apps.find(app)?.packages?.toSet() ?: setOf(app)
 }

 private class Approvals(val answer: Boolean) : ApprovalPort {
  var asked = 0
  override suspend fun approve(step: PlannedStep, reason: String, targetLabel: String?): Boolean { asked++; return answer }
 }

 private fun TestScope.runtime(d: FakeDevice, a: ApprovalPort = Approvals(true)) =
  AgentRuntime(this, d, d, a, clock = { currentTime }, config = RuntimeConfig(pollMs = 50, settleMs = 50))

 @Test fun opensAppAndVerifiesForeground() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("launcher", 1, elements = listOf(el(1, "Home"))))
  d.onPerform = { a, _ -> if (a is AgentAction.OpenApp) d.screen = ScreenState("com.google.android.apps.maps", 2, elements = listOf(el(1, "Search here"))) }
  val r = runtime(d)
  r.start(RulePlanner.plan("افتح الخرائط")!!, "افتح الخرائط", directMode = true)
  advanceUntilIdle()
  assertEquals(AgentPhase.COMPLETED, r.state.value.phase)
 }

 @Test fun wrongAppIsUnverifiedNotSuccess() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("launcher", 1, elements = listOf(el(1, "Home"))))
  d.onPerform = { _, _ -> d.screen = ScreenState("com.other", 3, elements = listOf(el(1, "x"))) }
  val r = runtime(d)
  r.start(RulePlanner.plan("افتح الخرائط")!!, "x", true)
  advanceUntilIdle()
  assertEquals(AgentPhase.UNVERIFIED, r.state.value.phase)
 }

 @Test fun searchInAppTypesAndVerifies() = runTest(StandardTestDispatcher()) {
  val yt = "com.google.android.youtube"
  val d = FakeDevice(ScreenState("launcher", 1, elements = listOf(el(1, "Home"))))
  d.onPerform = { a, t ->
   when (a) {
    is AgentAction.OpenApp -> d.screen = ScreenState(yt, 5, elements = listOf(el(1, "Search"), el(2, "Home")))
    is AgentAction.Tap -> d.screen = ScreenState(yt, 5, elements = listOf(el(3, role = Role.INPUT, editable = true, hint = "Search YouTube")))
    is AgentAction.TypeText -> d.screen = ScreenState(yt, 6, elements = listOf(el(4, "result: ${a.text}")))
    else -> Unit
   }
  }
  val r = runtime(d)
  r.start(RulePlanner.plan("افتح يوتيوب وابحث عن قطط")!!, "افتح يوتيوب وابحث عن قطط", directMode = true)
  advanceUntilIdle()
  assertEquals(r.state.value.message, AgentPhase.COMPLETED, r.state.value.phase)
  assertEquals(3, d.performed.size)
 }

 @Test fun highRiskNeedsApprovalAndDeclineCancels() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("com.whatsapp", 1, elements = listOf(el(1, "إرسال"))))
  val ap = Approvals(false)
  val r = runtime(d, ap)
  r.start(RulePlanner.plan("اضغط على إرسال")!!, "اضغط على إرسال", directMode = true)
  advanceUntilIdle()
  assertEquals(1, ap.asked); assertTrue(d.performed.isEmpty()); assertEquals(AgentPhase.CANCELLED, r.state.value.phase)
 }

 @Test fun highRiskNeverRetried() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("com.whatsapp", 1, elements = listOf(el(1, "Send"))))
  val r = runtime(d, Approvals(true))
  r.start(RulePlanner.plan("tap Send")!!, "tap Send", true)
  advanceUntilIdle()
  assertEquals(1, d.performed.size); assertEquals(AgentPhase.UNVERIFIED, r.state.value.phase)
 }

 @Test fun passwordFieldDenied() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("app", 1, elements = listOf(el(1, role = Role.INPUT, editable = true, hint = "كلمة المرور"))))
  val r = runtime(d)
  r.start(RulePlanner.plan("اكتب 1234 في كلمة المرور")!!, "x", true)
  advanceUntilIdle()
  assertEquals(AgentPhase.FAILED, r.state.value.phase); assertTrue(d.performed.isEmpty())
 }

 @Test fun lockedDeviceDenied() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("app", 1, elements = listOf(el(1, "Back")))).apply { locked = true }
  val r = runtime(d)
  r.start(RulePlanner.plan("ارجع")!!, "ارجع", true)
  advanceUntilIdle()
  assertEquals(AgentPhase.FAILED, r.state.value.phase)
 }

 @Test fun cancelStopsAndIgnoresLateWork() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("launcher", 1, elements = listOf(el(1, "x"))))
  val r = runtime(d)
  r.start(RulePlanner.plan("افتح الخرائط ثم افتح التقويم")!!, "x", true)
  r.cancel()
  advanceUntilIdle()
  assertTrue(d.performed.isEmpty())
  assertEquals(AgentPhase.CANCELLED, r.state.value.phase)
 }

 @Test fun userInterventionInterrupts() = runTest(StandardTestDispatcher()) {
  val d = FakeDevice(ScreenState("launcher", 1, elements = listOf(el(1, "x"))))
  val r = runtime(d)
  d.onPerform = { _, _ -> r.interrupt("user touch") }
  r.start(RulePlanner.plan("افتح الخرائط ثم افتح التقويم")!!, "x", true)
  advanceUntilIdle()
  assertEquals(1, d.performed.size); assertEquals(AgentPhase.CANCELLED, r.state.value.phase)
 }

 @Test fun missingOptionalStepSkipped() = runTest(StandardTestDispatcher()) {
  val yt = "com.google.android.youtube"
  val d = FakeDevice(ScreenState(yt, 1, elements = listOf(el(3, role = Role.INPUT, editable = true, hint = "Search"))))
  d.onPerform = { a, _ -> if (a is AgentAction.TypeText) d.screen = ScreenState(yt, 2, elements = listOf(el(4, "results"))) }
  val r = runtime(d)
  val plan = Plan("g", listOf(
   PlannedStep(AgentAction.Tap(Selector(text = "غير موجود")), optional = true),
   PlannedStep(AgentAction.TypeText(Selector(role = Role.SEARCH), "قطط", true), Expectation.ScreenChanged, Risk.MEDIUM)), PlanSource.RULES)
  r.start(plan, "ابحث عن قطط", true)
  advanceUntilIdle()
  assertEquals(AgentPhase.COMPLETED, r.state.value.phase)
 }

 @Test fun appScopeBlocksOtherApps() {
  val step = PlannedStep(AgentAction.Tap(Selector(text = "x")))
  val ctx = GateContext(true, PlanSource.RULES, "x", scope = "whatsapp", screen = ScreenState("com.other", 1, elements = emptyList()), target = null, directMode = true)
  assertTrue(SecurityGate.evaluate(step, ctx) is GateDecision.Deny)
 }

 @Test fun mediumNeedsApprovalUnlessDirect() {
  val step = PlannedStep(AgentAction.TypeText(Selector(role = Role.INPUT), "hi"), risk = Risk.MEDIUM)
  val ctx = GateContext(true, PlanSource.RULES, "type hi", null, null, null, directMode = false)
  assertTrue(SecurityGate.evaluate(step, ctx) is GateDecision.NeedsApproval)
  assertTrue(SecurityGate.evaluate(step, ctx.copy(directMode = true)) is GateDecision.Allow)
 }

 @Test fun readScreenSkipsPasswords() {
  val s = ScreenState("a", 1, elements = listOf(el(1, "Hello"), el(2, "secret", password = true), el(3, "World")))
  assertEquals("Hello\nWorld", ScreenReader.summarize(s))
 }

 @Test fun dryRunListsApprovals() {
  val rep = DryRun.report(RulePlanner.plan("افتح واتساب ثم اضغط على إرسال")!!, true, directMode = false)
  assertEquals(1, rep.approvals.size); assertTrue(rep.apps.contains("واتساب"))
 }
}
