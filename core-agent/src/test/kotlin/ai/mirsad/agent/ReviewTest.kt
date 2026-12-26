package ai.mirsad.agent

import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReviewTest {
 private fun el(id: Int, text: String, role: Role = Role.BUTTON, password: Boolean = false) = UiElement(id, role, text = text, bounds = Bounds(0, id * 100, 500, id * 100 + 80), clickable = true, password = password)
 private fun ctx(vararg e: UiElement) = MissionContext("ابعث لأحمد", ScreenState("com.whatsapp", 1, elements = e.toList(), width = 1000, height = 2200), emptyList(), MissionCounters(), MissionPermit(setOf("whatsapp")), 0)
 private val tapOne = MissionBrain { MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(id = 1)))) }

 @Test fun agreementInEveryShape() {
  listOf("OK", "ok.", " OK\n", "{\"ok\":true}", "```json\n{\"ok\": true}\n```", "«OK»").forEach { assertTrue(it, Review.agrees(it)) }
  listOf("{\"ok\":false}", "{\"move\":\"act\",\"steps\":[]}", "القاهرة عاصمة مصر", "Look here").forEach { assertFalse(it, Review.agrees(it)) }
 }

 @Test fun keepsMineWhenTheReviewerAgreesFailsOrIsSlow() = runTest {
  var mode = "OK"; var asked = 0
  val r = Reviewer(timeoutMs = 1_000, restMs = 60_000, clock = { currentTime }) { _, u, _, _ -> asked++; assertTrue("PROPOSED: جوابي" in u); when (mode) { "slow" -> { delay(5_000); "late" }; "boom" -> error("x"); else -> mode } }
  assertNull(r.better("s", "u", "جوابي", 100, false)); assertFalse(r.resting)
  mode = "الأصح"; assertEquals("الأصح", r.better("s", "u", "جوابي", 100, false))
  mode = "boom"; assertNull(r.better("s", "u", "جوابي", 100, false)); assertFalse(r.resting)
  mode = "slow"; val at = currentTime; assertNull(r.better("s", "u", "جوابي", 100, false)); assertEquals(1_000, currentTime - at)
  assertTrue(r.resting)
  // مزود لا يرد لا يُنتظر عند كل خطوة
  val before = asked; assertNull(r.better("s", "u", "جوابي", 100, false)); assertEquals(before, asked)
  testScheduler.advanceTimeBy(60_001); mode = "الأصح"; assertEquals("الأصح", r.better("s", "u", "جوابي", 100, false))
 }

 @Test fun aWrongStepIsReplacedAndAGoodOneIsAskedOnce() = runTest {
  val said = mutableListOf<String>(); var answer: String? = null
  val b = Reviewed(tapOne) { _, mine -> said += mine; answer }
  val c = ctx(el(1, "حذف المحادثة"), el(2, "أحمد"))
  assertEquals(1, ((b.next(c) as MissionMove.Act).step.action as AgentAction.Tap).target.id); assertTrue(said[0], "#1" in said[0] && "حذف المحادثة" in said[0])
  b.next(c); assertEquals(1, said.size)
  answer = """{"move":"act","why":"","steps":[{"verb":"tap","target":{"id":2}}]}"""
  val other = b.next(ctx(el(1, "الأرشيف"), el(2, "أحمد"))) as MissionMove.Act
  assertEquals(2, (other.step.action as AgentAction.Tap).target.id)
  // رد لا يُقرأ لا يبدّل القرار
  answer = "هراء"; assertEquals(1, (((b.next(ctx(el(1, "رجوع"))) as MissionMove.Act).step.action) as AgentAction.Tap).target.id)
 }

 @Test fun passwordAndPaymentScreensNeverLeave() = runTest {
  var asked = 0; val b = Reviewed(tapOne) { _, _ -> asked++; null }
  b.next(ctx(el(1, "متابعة"), el(2, "", Role.INPUT, password = true))); b.next(ctx(el(1, "ادفع الآن"))); b.next(ctx(el(1, "تأكيد"), el(2, "أدخل رمز التحقق")))
  assertEquals(0, asked)
 }
}
