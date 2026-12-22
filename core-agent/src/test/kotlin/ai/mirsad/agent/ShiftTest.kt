package ai.mirsad.agent

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftTest {
 private val plan = ShiftPlan("p", "يومي", days = setOf(1, 2), start = "08:00", end = "15:00",
  tasks = listOf(ShiftTask("shift.ig.stories", TaskCategory.SOCIAL, 20), ShiftTask("shift.ig.dms", TaskCategory.MESSAGES, 30)))

 // الإثنين 2026-12-21
 private fun at(h: Int, m: Int, day: Int = 21) = LocalDateTime.of(2026, 12, day, h, m)

 @Test fun windowAndDays() {
  assertTrue(plan.activeAt(at(8, 0)))
  assertTrue(plan.activeAt(at(14, 59)))
  assertFalse(plan.activeAt(at(15, 0)))
  assertFalse(plan.activeAt(at(7, 59)))
  assertFalse(plan.activeAt(at(10, 0, day = 23)))
  assertEquals(30, plan.minutesLeft(at(14, 30)))
 }

 @Test fun overnightWindow() {
  val night = plan.copy(days = (1..7).toSet(), start = "22:00", end = "02:00")
  assertTrue(night.activeAt(at(23, 0)))
  assertTrue(night.activeAt(at(1, 0)))
  assertFalse(night.activeAt(at(12, 0)))
 }

 @Test fun rotationIsCappedByRemainingTime() {
  val (i, t) = plan.next(3, at(14, 50))!!
  assertEquals(1, i)
  assertEquals(10, t.minutes)
  assertNull(plan.next(0, at(16, 0)))
 }

 @Test fun ledgerSummaryUsesOnlyRecordedItems() {
  val l = Ledger()
  assertTrue(l.quickSummary(0, true).contains("لم أنجز"))
  l.add(Achievement(10, TaskCategory.MESSAGES, "رد على 4 رسائل"))
  l.add(Achievement(20, TaskCategory.MESSAGES, "رد على رسالتين"))
  l.add(Achievement(30, TaskCategory.SOCIAL, "شاهد القصص"))
  val s = l.quickSummary(0, true)
  assertTrue(s.contains("2 رسالة ورد") && s.contains("1 تفاعل") && s.contains("شاهد القصص"))
  assertEquals(1, l.since(25).size)
 }

 @Test fun approvalsExpireAfterFiveMinutes() {
  var now = 0L
  val box = ApprovalBox({ now })
  val a = box.open("Pay 10 USD")
  val b = box.open("Checkout")
  box.resolve(a, true)
  now = 5 * 60_000L
  box.resolve(b, true)
  val all = box.all()
  assertEquals(PendingApproval.APPROVED, all[0].state)
  assertEquals(PendingApproval.EXPIRED, all[1].state)
  assertTrue(box.waiting().isEmpty())
 }

 @Test fun companionIntents() {
  assertEquals(ShiftTalk.Intent.THANKS, ShiftTalk.intent("يعطيك العافية يا مرصاد"))
  assertEquals(ShiftTalk.Intent.PROGRESS, ShiftTalk.intent("شو أنجزت؟"))
  assertEquals(ShiftTalk.Intent.PAUSE, ShiftTalk.intent("استنى شوي"))
  assertEquals(ShiftTalk.Intent.NONE, ShiftTalk.intent("افتح يوتيوب"))
 }

 @Test fun libraryIdsAreUniqueAndKnown() {
  assertEquals(ShiftLibrary.all.size, ShiftLibrary.all.map { it.template.id }.toSet().size)
  assertNotNull(ShiftLibrary.find("shift.ig.stories"))
 }
}

class ShiftJournalTest {
 @Test fun keepsOrderCapAndLastProblem() {
  val j = ShiftJournal(max = 3)
  j.add(JournalEntry(1, JournalEntry.TASK, "قصص"))
  j.add(JournalEntry(2, JournalEntry.FAILED, "طلب تحقق"))
  j.add(JournalEntry(3, JournalEntry.TASK, "رسائل"))
  j.add(JournalEntry(4, JournalEntry.DONE, "رسائل: أرسل 3 ردود"))
  assertEquals(3, j.all().size)
  assertEquals("طلب تحقق", j.lastProblem()?.text)
  val r = j.render(3) { "t$it" }
  assertEquals("t3 TASK رسائل\nt4 DONE رسائل: أرسل 3 ردود", r)
 }
}

class ShiftGuardTest {
 @Test fun batteryWithHysteresis() {
  val n = ShiftGuard.Reason.NONE; val b = ShiftGuard.Reason.BATTERY
  assertEquals(b, ShiftGuard.check(19, false, 30f, n))
  assertEquals(n, ShiftGuard.check(19, true, 30f, n))
  assertEquals(b, ShiftGuard.check(22, false, 30f, b))
  assertEquals(n, ShiftGuard.check(25, false, 30f, b))
  assertEquals(n, ShiftGuard.check(22, false, 30f, n))
 }

 @Test fun heatWithHysteresis() {
  val n = ShiftGuard.Reason.NONE; val h = ShiftGuard.Reason.HEAT
  assertEquals(h, ShiftGuard.check(80, true, 43f, n))
  assertEquals(h, ShiftGuard.check(80, true, 41f, h))
  assertEquals(n, ShiftGuard.check(80, true, 39f, h))
  assertEquals(n, ShiftGuard.check(80, true, 41f, n))
 }
}

class AccountSafetyTest {
 @Test fun detectsRestrictionScreens() {
  assertEquals("action blocked", AccountSafety.restricted(listOf("Action Blocked", "OK")))
  assertNotNull(AccountSafety.restricted(listOf("نحن نقيد بعض الأنشطة لحماية مجتمعنا")))
  assertNotNull(AccountSafety.restricted(listOf("حاول مرة أخرى لاحقًا")))
  assertNull(AccountSafety.restricted(listOf("Reply", "Send", "Story")))
 }

 @Test fun budgetResetsDailyAndBlocksForTheDay() {
  var d: AppDay? = null
  d = DailyBudget.after(d, 100, 30, false)
  assertEquals(70, DailyBudget.remaining(d, 100, 100))
  d = DailyBudget.after(d, 100, 80, true)
  assertEquals(0, DailyBudget.remaining(d, 100, 100))
  assertTrue(DailyBudget.blocked(d, 100))
  assertFalse(DailyBudget.blocked(d, 101))
  assertEquals(100, DailyBudget.remaining(d, 101, 100))
  repeat(50) { val r = DailyBudget.rest(); assertTrue(r in 45..150) }
 }
}
