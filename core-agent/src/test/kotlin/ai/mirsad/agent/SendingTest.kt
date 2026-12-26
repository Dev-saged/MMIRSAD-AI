package ai.mirsad.agent

import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SendingTest {
 @Test fun onlySendingIsEnoughForTheCountdown() {
  listOf("ابعث لأحمد على الواتساب وقله أنا جاي", "ابعث لأحمد وقله اطلب البيتزا واحجز", "send Ahmad a message on whatsapp saying hi").forEach { assertTrue(it, Sending.only(it)) }
  listOf("ابعث لأحمد واحذف المحادثة", "ادفع الفاتورة وابعث الوصل", "انشر الصورة على فيسبوك", "احجز موعد وارسل تأكيد", "افتح واتساب").forEach { assertFalse(it, Sending.only(it)) }
 }

 private class Phone(var typed: String = "أنا جاي") : ScreenPort, ActionPort {
  var sent = 0
  override suspend fun observe() = ScreenState("com.whatsapp", 1, elements = listOf(UiElement(1, Role.INPUT, text = typed, hint = "Message", bounds = Bounds(0, 900, 800, 980), editable = true, clickable = true), UiElement(2, Role.BUTTON, text = "Send", bounds = Bounds(820, 900, 1000, 980), clickable = true)), width = 1000, height = 2000)
  override fun unlocked() = true
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean { if (target?.label == "Send") { sent++; typed = "" }; return true }
  override fun packagesFor(app: String) = setOf(app)
 }

 private fun TestScope.go(phone: Phone, answer: suspend (HeldSend) -> Boolean): MissionState {
  val m = MissionEngine(backgroundScope, phone, phone, { c -> if (c.counters.sends > 0) MissionMove.Finish("") else MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(text = "Send")))) }, clock = { currentTime }, needsNetwork = false, hold = answer)
  m.start("s", "ابعث", MissionPermit(setOf("com.whatsapp"), allowSend = true)); advanceTimeBy(60_000); return m.state.value
 }

 @Test fun showsTheTextThenSends() = runTest(StandardTestDispatcher()) {
  val p = Phone(); var held: HeldSend? = null
  val end = go(p) { held = it; delay(3_000); true }
  assertEquals("أنا جاي", held!!.text); assertEquals(1, p.sent); assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase)
 }

 @Test fun cancelMeansNothingWasSent() = runTest(StandardTestDispatcher()) {
  val p = Phone(); val end = go(p) { false }
  assertEquals(0, p.sent); assertEquals(HeldSend.CANCELLED, end.message)
 }
}
