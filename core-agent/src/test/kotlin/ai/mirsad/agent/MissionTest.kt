package ai.mirsad.agent

import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MissionTest {
 private val ig = "com.instagram.android"
 private fun el(id: Int, text: String, editable: Boolean = false) = UiElement(id, if (editable) Role.INPUT else Role.BUTTON, text = text, bounds = Bounds(0, id * 100, 400, id * 100 + 80), clickable = true, editable = editable)
 private fun screen(vararg e: UiElement, pkg: String = ig) = ScreenState(pkg, 1, elements = e.toList())

 private class Device(var view: ScreenState) : ScreenPort, ActionPort {
  val done = mutableListOf<AgentAction>()
  override suspend fun observe() = view
  override fun unlocked() = true
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean { done += action; return true }
  override fun packagesFor(app: String) = ai.mirsad.planner.Apps.find(app)?.packages?.toSet() ?: setOf(app)
 }

 private val permit = MissionPermit(apps = setOf("instagram"), allowSend = true, maxSends = 2, maxMinutes = 30)

 @Test fun permitBlocksForbiddenAndCapsSends() {
  val v = screen(el(1, "Send"), el(2, "Delete chat"))
  val send = PlannedStep(AgentAction.Tap(Selector(text = "Send")), Expectation.None, Risk.HIGH)
  val del = PlannedStep(AgentAction.Tap(Selector(text = "Delete chat")), Expectation.None, Risk.HIGH)
  assertEquals(PermitGate.Verdict.Go(true), PermitGate.check(send, v, v.elements[0], permit, MissionCounters(), "ai.mirsad"))
  assertTrue(PermitGate.check(del, v, v.elements[1], permit, MissionCounters(), "ai.mirsad") is PermitGate.Verdict.No)
  assertTrue(PermitGate.check(send, v, v.elements[0], permit, MissionCounters(sends = 2), "ai.mirsad") is PermitGate.Verdict.No)
  val other = screen(el(1, "Send"), pkg = "com.whatsapp")
  assertTrue(PermitGate.check(send, other, other.elements[0], permit, MissionCounters(), "ai.mirsad") is PermitGate.Verdict.No)
  assertEquals("link", PermitGate.needsReview("زورنا على www.shop.com"))
  assertNull(PermitGate.needsReview("أهلاً، السعر 120 درهم مع التوصيل"))
 }

 @Test fun loopRunsWithoutApprovalsUntilFinish() = runTest(StandardTestDispatcher()) {
  val d = Device(screen(el(1, "Search"), el(2, "Send")))
  var n = 0
  val brain = MissionBrain {
   n++
   when (n) {
    1 -> MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(text = "Search")), Expectation.None))
    2 -> MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(text = "Send")), Expectation.None, Risk.HIGH))
    else -> MissionMove.Finish("done")
   }
  }
  val m = MissionEngine(this, d, d, brain, clock = { currentTime })
  m.start("m1", "goal", permit)
  advanceTimeBy(10 * 60_000)
  assertEquals(MissionPhase.FINISHED, m.state.value.phase)
  assertEquals(2, d.done.size)
  assertEquals(1, m.state.value.counters.sends)
 }

 @Test fun circuitBreakerPausesOnPlatformLimit() = runTest(StandardTestDispatcher()) {
  val d = Device(screen(el(1, "Try again later")))
  val m = MissionEngine(this, d, d, { MissionMove.Finish("x") }, clock = { currentTime })
  m.start("m2", "goal", permit)
  advanceTimeBy(5_000)
  assertEquals(MissionPhase.PAUSED_BLOCKED, m.state.value.phase)
  m.stop()
  assertEquals(MissionPhase.STOPPED, m.state.value.phase)
 }

 @Test fun shiftStopsOnPlatformLimitWithoutRetrying() = runTest(StandardTestDispatcher()) {
  val d = Device(screen(el(1, "Action Blocked")))
  val m = MissionEngine(this, d, d, { MissionMove.Finish("x") }, clock = { currentTime }, stopOnBlock = true)
  m.start("m3", "goal", permit)
  advanceTimeBy(5_000)
  assertEquals(MissionPhase.FAILED, m.state.value.phase)
  assertEquals(AccountSafety.MESSAGE, m.state.value.message)
 }

 @Test fun sourceRuleAllowsOnlyWhatTheUserAsked() {
  assertTrue(PermitGate.userAsked("Delete chat", "احذف المحادثة مع سارة"))
  assertFalse(PermitGate.userAsked("Delete chat", "رد على الرسائل"))
  assertFalse(PermitGate.userAsked("Pay now", "ادفع الفاتورة"))
  val v = screen(el(2, "Delete chat"))
  val del = PlannedStep(AgentAction.Tap(Selector(text = "Delete chat")), Expectation.None, Risk.HIGH)
  assertTrue(PermitGate.check(del, v, v.elements[0], permit.copy(request = "احذف كل المحادثات القديمة"), MissionCounters(), "ai.mirsad") is PermitGate.Verdict.Go)
  val pay = screen(el(1, "Checkout"))
  assertTrue(PermitGate.check(PlannedStep(AgentAction.Tap(Selector(text = "Checkout")), Expectation.None), pay, pay.elements[0], permit.copy(request = "checkout"), MissionCounters(), "ai.mirsad") is PermitGate.Verdict.No)
 }

 @Test fun pacerAdaptsToSlowDevices() {
  val p = Pacer()
  repeat(10) { p.record("tap", 2_000, 400) }
  assertTrue(p.deadline("tap", false) >= 6_000 - 1)
  assertTrue(p.quietWindow() > 300)
  val fast = Pacer(); repeat(10) { fast.record("tap", 150, 40) }
  assertTrue(fast.deadline("tap", false) < 2_000)
 }
 @Test fun parsesBrainReplies() {
  val act = MissionPrompt.parse("""{"move":"act","why":"open profile","remember":"contacted @sara","steps":[{"verb":"tap","target":{"id":4}}]}""")
  assertTrue(act.move is MissionMove.Act); assertEquals("contacted @sara", act.remember)
  assertTrue(MissionPrompt.parse("""{"move":"wait","ms":600000,"why":"platform limit"}""").move is MissionMove.Wait)
  assertTrue(MissionPrompt.parse("""{"move":"finish","summary":"ok"}""").move is MissionMove.Finish)
  assertNull(MissionPrompt.parse("""{"move":"act","steps":[{"verb":"format_disk"}]}""").move)
  assertNull(MissionPrompt.parse("no json").move)
 }
}
