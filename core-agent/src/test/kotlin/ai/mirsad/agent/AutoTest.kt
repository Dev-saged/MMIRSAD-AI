package ai.mirsad.agent

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AutoTest {
 private fun p(s: String) = Auto.parse(s, "x")

 @Test fun timesInHisWords() {
  fun t(s: String, h: Int, m: Int, days: Set<Int>, once: Boolean, cmd: String) { val r = p(s); assertNotNull(s, r); val a = r!!.trigger as Trigger.At; assertEquals(s, listOf(h, m, days, once, cmd), listOf(a.hour, a.minute, a.days, a.once, r.command)) }
  val all = (1..7).toSet()
  t("كل يوم الساعة 8 الصبح شغل الواي فاي", 8, 0, all, false, "شغل الواي فاي")
  t("الساعة 9 ونص المسا كل يوم حط الهاتف على الصامت", 21, 30, all, false, "حط الهاتف على الصامت")
  t("كل جمعة الساعة 10 افتح يوتيوب ودور على تلاوة", 10, 0, setOf(5), false, "افتح يوتيوب ودور على تلاوة")
  t("كل يوم اثنين وخميس الساعة سبعة المسا اقرألي إشعاراتي", 19, 0, setOf(1, 4), false, "اقرألي إشعاراتي")
  t("الساعة 11 بالليل طفي الواي فاي", 23, 0, all, true, "طفي الواي فاي")
  t("شغل وضع الطيران الساعة 12 بالليل", 0, 0, all, true, "شغل وضع الطيران")
  t("شغل الواي فاي كل يوم الساعة 8", 8, 0, all, false, "شغل الواي فاي")
  t("every day at 8 am turn on wifi", 8, 0, all, false, "turn on wifi")
  t("بكرا الساعة 7 الصبح ابعث لأحمد صباح الخير", 7, 0, emptySet(), true, "ابعث لأحمد صباح الخير")
 }

 @Test fun notEveryHourIsASchedule() = listOf("ابعث لأحمد نلتقي الساعة 5", "منبه الساعة 7", "كم الساعة", "صحيني الساعة 6 ونص", "ذكرني بعد 10 دقائق", "افتح الساعة", "ابحث عن مباراة الساعة 9", "احجز موعد الساعة 5", "افتح واتساب", "شو رأيك بالساعة هاي").forEach { assertNull(it, p(it)) }

 @Test fun theCharger() {
  fun c(s: String, on: Boolean, cmd: String) { val r = p(s); assertNotNull(s, r); assertEquals(s, Trigger.Power(on) to cmd, r!!.trigger to r.command) }
  c("لما أشبك الشاحن حط الهاتف على الصامت", true, "حط الهاتف على الصامت")
  c("لما أفصل الشاحن شغل الواي فاي", false, "شغل الواي فاي")
  c("بس يشبك الهاتف على الشاحن طفي البلوتوث", true, "طفي البلوتوث")
  c("عندما أوصل الشاحن افتح الساعة", true, "افتح الساعة")
  c("when I plug in the charger turn on airplane mode", true, "turn on airplane mode")
  c("when I unplug the charger turn off airplane mode", false, "turn off airplane mode")
 }

 @Test fun messages() {
  fun n(s: String, app: String?, from: String?, cmd: String, reply: ReplyPlan?) { val r = p(s); assertNotNull(s, r); val t = r!!.trigger as Trigger.Note; assertEquals(s, listOf(app, from, cmd, reply), listOf(t.app, t.from, r.command, r.reply)) }
  n("لما توصل رسالة من أحمد على الواتساب اقرألي ياها", "whatsapp", "أحمد", Rule.READ, null)
  n("لما أحمد يبعثلي رسالة رد عليه وقله أنا بالاجتماع بحكيك بعدين", null, "أحمد", "", ReplyPlan("أنا بالاجتماع بحكيك بعدين", true))
  n("لما توصلني رسالة من أم محمد رد عليها", null, "أم محمد", "", ReplyPlan("", false))
  n("لما توصل رسالة على الواتساب رد عليها لحالك", "whatsapp", null, "", ReplyPlan("", true))
  n("إذا وصلت رسالة من المدير افتح واتساب", null, "المدير", "افتح واتساب", null)
  n("لما يراسلني سامي بالتلجرام خبرني", "telegram", "سامي", Rule.READ, null)
  n("when Ahmad messages me on whatsapp reply I'm driving", "whatsapp", "Ahmad", "", ReplyPlan("I'm driving", true))
  assertEquals("فاتورة", (p("لما توصل رسالة فيها كلمة فاتورة خبرني")!!.trigger as Trigger.Note).word)
 }

 @Test fun orders() {
  assertEquals(NoteOrder.Read(), NoteOrder.of("اقرأ إشعاراتي")); assertEquals(NoteOrder.Read(), NoteOrder.of("شو وصلني؟"))
  assertEquals(NoteOrder.Read("whatsapp"), NoteOrder.of("في رسائل جديدة على الواتساب؟")); assertEquals(NoteOrder.Read(null, "أحمد"), NoteOrder.of("شو وصلني من أحمد"))
  assertEquals(NoteOrder.Reply("أحمد", "أنا جاي"), NoteOrder.of("رد على أحمد وقله أنا جاي"))
  assertEquals(NoteOrder.Reply("أبو سامي", "تمام", "whatsapp"), NoteOrder.of("رد على أبو سامي بالواتساب وقله تمام"))
  assertEquals(NoteOrder.Reply(null, "وصلت"), NoteOrder.of("رد عليه قله وصلت")); assertEquals(NoteOrder.Reply("أحمد"), NoteOrder.of("رد على أحمد"))
  assertEquals(NoteOrder.Reply(null, "شكراً"), NoteOrder.of("رد على آخر رسالة شكراً")); assertEquals(NoteOrder.Reply("Ahmad", "on my way"), NoteOrder.of("reply to Ahmad saying on my way"))
  listOf("رد على رسائل الزبائن الجديدة", "افتح واتساب ورد على أحمد", "شو رأيك بالمشي", "رد", "اقرأ لي قصة").forEach { assertNull(it, NoteOrder.of(it)) }
 }

 @Test fun secretsStayQuiet() {
  fun note(t: String, app: String = "الرسائل", who: String = "x") = Note("k", "com.google.android.apps.messaging", app, who, t, 1)
  listOf(note("رمز التحقق الخاص بك 482913"), note("Your code is 123-456"), note("تم خصم 50 شيكل"), note("مرحبا", app = "بنك فلسطين"), note("hi", who = "Arab Bank")).forEach { assertTrue(it.text, NoteGuard.secret(it)) }
  listOf(note("بكم العطر؟"), note("نلتقي الساعة 5"), note("رقمي 0599123456")).forEach { assertFalse(it.text, NoteGuard.secret(it)) }
  val b = NoteBook(); b.add(note("رمز التحقق 482913")); b.add(note("وينك؟", "واتساب", "أحمد").copy(key = "2")); val said = b.say(b.all(), true)
  assertFalse(said, "482913" in said); assertTrue(said, "أحمد على واتساب: وينك؟" in said)
 }

 @Test fun namesMatchPeopleNotNeighbours() { assertTrue(People.same("احمد", "أحمد الأغا")); assertFalse(People.same("احمد", "محمد")); assertFalse(People.same("أحمد", "محمد أحمدي")) }

 @Test fun nextTime() {
  val z = ZoneId.of("Asia/Gaza"); fun at(d: Int, h: Int, m: Int) = LocalDateTime.of(2026, 12, d, h, m).atZone(z).toInstant().toEpochMilli()
  // 26/12/2026 سبت
  assertEquals(at(26, 21, 0), Auto.next(Trigger.At(21, 0), at(26, 9, 0), z)); assertEquals(at(27, 8, 0), Auto.next(Trigger.At(8, 0), at(26, 9, 0), z))
  assertEquals(at(27, 8, 0), Auto.next(Trigger.At(8, 0), at(26, 8, 0), z)); assertEquals(LocalDateTime.of(2027, 1, 1, 10, 0).atZone(z).toInstant().toEpochMilli(), Auto.next(Trigger.At(10, 0, setOf(5)), at(26, 9, 0), z))
  assertEquals(at(27, 7, 0), Auto.next(Trigger.At(7, 0, emptySet(), true), at(26, 5, 0), z))
 }

 @Test fun repliesDoNotLoop() {
  var now = 0L; val b = ReplyBrake { now }
  assertTrue(b.may("a")); b.sent("a"); assertFalse(b.may("a")); assertTrue(b.may("b")); now += 61_000; assertTrue(b.may("a"))
  repeat(5) { b.sent("a"); now += 61_000 }; assertFalse(b.may("a"))
 }

 @Test fun aReplyIsOnlyAReply() {
  assertEquals("أهلاً، بحكيك بعد شوي", ReplyPrompt.accept("«أهلاً، بحكيك بعد شوي»")); assertNull(ReplyPrompt.accept("رقمي 0599123456")); assertNull(ReplyPrompt.accept("{\"x\":1}")); assertNull(ReplyPrompt.accept(""))
 }
}
