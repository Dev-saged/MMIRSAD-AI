package ai.mirsad.agent

import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BatchTest {
 private val app = "com.google.android.contacts"
 private fun el(id: Int, text: String, role: Role = Role.BUTTON, hint: String = "", top: Int = id * 100, checked: Boolean = false, rid: String? = null) =
  UiElement(id, role, text = text, hint = hint, resourceId = rid, bounds = Bounds(0, top, 400, top + 80), clickable = role != Role.TEXT, editable = role == Role.INPUT || role == Role.SEARCH, checked = checked)
 private fun screen(vararg e: UiElement, pkg: String = app) = ScreenState(pkg, 1, elements = e.toList())
 private val permit = MissionPermit(apps = setOf(app), request = "ضيف جهة")

 private class Phone(var view: ScreenState, val react: Phone.(AgentAction, UiElement?) -> Unit) : ScreenPort, ActionPort {
  val done = mutableListOf<String>()
  override suspend fun observe() = view
  override fun unlocked() = true
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean {
   done += when (action) { is AgentAction.Tap -> "tap ${target!!.label}"; is AgentAction.TypeText -> "type ${action.text} in ${target!!.hint}"; else -> action.toString() }
   react(action, target); return true
  }
  override fun packagesFor(app: String) = setOf(app)
  fun set(id: Int, change: (UiElement) -> UiElement) { view = view.copy(elements = view.elements.map { if (it.id == id) change(it) else it }) }
 }

 private val form = screen(el(1, "إلغاء"), el(2, "", Role.INPUT, "الاسم"), el(3, "", Role.INPUT, "رقم الهاتف"), el(5, "حفظ"))

 @Test fun fillsAFormFromOneDecision() = runTest(StandardTestDispatcher()) {
  val phone = Phone(form) { a, t ->
   if (a is AgentAction.TypeText) set(t!!.id) { it.copy(text = a.text) }
   if (a is AgentAction.Tap) view = this@BatchTest.screen(el(1, "سامي", Role.TEXT), el(2, "اتصال"))
  }
  var asked = 0
  val replies = listOf("{\"do\":\"type\",\"id\":2,\"text\":\"سامي\"}\n{\"do\":\"type\",\"id\":3,\"text\":\"0599123456\"}\n{\"do\":\"tap\",\"id\":5}", "{\"do\":\"finish\",\"say\":\"تم\"}")
  val m = MissionEngine(this, phone, phone, LocalDriver("ضيف جهة اسمها سامي ورقمها 0599123456", null) { _, _ -> replies[asked++] }, clock = { currentTime }, needsNetwork = false)
  m.start("b", "g", permit.copy(request = "ضيف جهة اسمها سامي ورقمها 0599123456")); advanceTimeBy(120_000)
  assertEquals(m.state.value.log.toString(), listOf("type سامي in الاسم", "type 0599123456 in رقم الهاتف", "tap حفظ"), phone.done)
  assertEquals(MissionPhase.FINISHED, m.state.value.phase); assertEquals(2, asked)
 }

 @Test fun holdsANumberHeNeverSaid() = runTest(StandardTestDispatcher()) {
  val phone = Phone(form) { a, t -> if (a is AgentAction.TypeText) set(t!!.id) { it.copy(text = a.text) } }
  var n = 0
  val m = MissionEngine(this, phone, phone, LocalDriver("رد عليه", null) { _, _ -> if (n++ == 0) "{\"do\":\"type\",\"id\":3,\"text\":\"0599123456\"}" else "{\"do\":\"finish\",\"say\":\"\"}" }, clock = { currentTime }, needsNetwork = false)
  m.start("b", "g", permit); advanceTimeBy(60_000)
  assertTrue(phone.done.isEmpty()); assertEquals(1, m.state.value.review.size)
 }

 @Test fun dropsTheRestWhenTheScreenBecomesAnother() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el(1, "أ"), el(2, "ب"), el(3, "ج"))) { a, t -> if (a is AgentAction.Tap && t!!.label == "أ") view = this@BatchTest.screen(el(1, "عنوان", Role.TEXT), el(2, "ب"), el(3, "س"), el(4, "ص")) }
  var n = 0
  val tap = { l: String -> PlannedStep(AgentAction.Tap(Selector(text = l)), Expectation.ScreenChanged) }
  val m = MissionEngine(this, phone, phone, { if (n++ == 0) MissionMove.Act(tap("أ"), "", listOf(tap("ب"))) else MissionMove.Finish("x") }, clock = { currentTime })
  m.start("b", "g", permit); advanceTimeBy(60_000)
  assertEquals(listOf("tap أ"), phone.done)
 }

 @Test fun neverSendsFromABatch() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el(1, "", Role.INPUT, "اكتب رسالة"), el(2, "إرسال"), el(3, "كاميرا"))) { a, t -> if (a is AgentAction.TypeText) set(t!!.id) { it.copy(text = a.text) } }
  var n = 0
  val m = MissionEngine(this, phone, phone, {
   if (n++ == 0) MissionMove.Act(PlannedStep(AgentAction.TypeText(Selector(id = 1), "جاي"), Expectation.FieldEquals(Selector(id = 1), "جاي")), "", listOf(PlannedStep(AgentAction.Tap(Selector(id = 2)), Expectation.ScreenChanged))) else MissionMove.Finish("x")
  }, clock = { currentTime })
  m.start("b", "g", permit.copy(allowSend = true)); advanceTimeBy(60_000)
  assertEquals(listOf("type جاي in اكتب رسالة"), phone.done)
 }

 @Test fun looksAgainWhenTheScreenMovedWhileThinking() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el(1, "سارة"), el(2, "محمد"))) { _, _ -> view = this@BatchTest.screen(el(1, "محادثة", Role.TEXT)) }
  var n = 0
  val m = MissionEngine(this, phone, phone, { ctx ->
   when (n++) {
    // وصلت رسالة جديدة أثناء التفكير فنزلت القائمة: يُضغط محمد في مكانه الجديد
    0 -> { delay(5_000); phone.view = screen(el(1, "علي", top = 100), el(2, "سارة", top = 200), el(3, "محمد", top = 300)); MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(id = 2)), Expectation.ScreenChanged)) }
    else -> MissionMove.Finish("x")
   }
  }, clock = { currentTime })
  m.start("b", "g", permit); advanceTimeBy(60_000)
  assertEquals(listOf("tap محمد"), phone.done)
 }

 @Test fun doesNotPressWhatReplacedTheTarget() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el(1, "سارة"), el(2, "محمد"))) { _, _ -> }
  var n = 0
  val m = MissionEngine(this, phone, phone, { if (n++ == 0) { delay(5_000); phone.view = screen(el(1, "إلغاء"), el(2, "حذف")); MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(id = 2)), Expectation.ScreenChanged)) } else MissionMove.Finish("x") }, clock = { currentTime })
  m.start("b", "g", permit); advanceTimeBy(60_000)
  assertTrue(phone.done.isEmpty()); assertEquals(0, m.state.value.counters.failures)
  assertTrue(m.state.value.log.any { it.startsWith("screen moved") })
 }

 @Test fun stopsPressingWhatDoesNothing() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el(1, "العروض"), el(2, "القائمة"))) { a, t -> if (a is AgentAction.Tap && t!!.label == "القائمة") view = this@BatchTest.screen(el(1, "كل العروض", Role.TEXT)) }
  val shown = mutableListOf<String>()
  val m = MissionEngine(this, phone, phone, LocalDriver("شوف العروض", null) { _, u -> shown += u; if ("#1 BUTTON" in u) "{\"do\":\"tap\",\"id\":1}" else if ("#2 BUTTON" in u) "{\"do\":\"tap\",\"id\":2}" else "{\"do\":\"finish\",\"say\":\"\"}" }, clock = { currentTime }, needsNetwork = false)
  m.start("b", "g", permit); advanceTimeBy(120_000)
  assertEquals(listOf("tap العروض", "tap العروض", "tap القائمة"), phone.done)
  assertTrue(shown[1].contains("no effect")); assertEquals(MissionPhase.FINISHED, m.state.value.phase)
 }

 @Test fun aSilentSendIsNeverRepeated() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el(1, "إرسال"), el(2, "رجوع"))) { _, _ -> }
  var n = 0
  val m = MissionEngine(this, phone, phone, { if (n++ < 3) MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(id = 1)), Expectation.ScreenChanged)) else MissionMove.Finish("x") }, clock = { currentTime })
  m.start("b", "g", permit.copy(allowSend = true)); advanceTimeBy(200_000)
  assertEquals(listOf("tap إرسال"), phone.done)
 }

 @Test fun finishesWithoutAskingWhenTheLastThingOpened() {
  val s = screen(el(1, "Battery", Role.TEXT), el(2, "Battery Saver"))
  val c = "افتح الإعدادات وادخل على Battery"
  assertTrue(LocalDriver.arrived(c, listOf("اضغط على «Battery»"), s))
  assertFalse(LocalDriver.arrived(c, listOf("no effect: اضغط على «Battery»"), s))
  assertFalse(LocalDriver.arrived(c, listOf("اضغط على «Network»"), s))
  assertFalse(LocalDriver.arrived("افتح ملفاتي وادخل على سلة المحذوفات وفرغها", listOf("اضغط على «سلة المحذوفات»"), s))
  assertFalse(LocalDriver.arrived("افتح ملفاتي واحذف Battery", listOf("اضغط على «Battery»"), s))
  assertTrue(LocalDriver.arrived("شغل Hotspot", listOf("اضغط على «Hotspot»"), screen(el(1, "Hotspot", Role.SWITCH, checked = true))))
  assertFalse(LocalDriver.arrived("شغل Hotspot", listOf("اضغط على «Hotspot»"), screen(el(1, "Hotspot", Role.SWITCH))))
 }

 @Test fun goesBackWhenThePageDoesNotHoldTheGoal() = runTest(StandardTestDispatcher()) {
  val root = screen(el(1, "Battery"), el(2, "Storage")); val battery = screen(el(1, "Battery usage"), el(2, "Battery Saver"))
  val phone = Phone(battery) { a, t -> if (a == AgentAction.Back) view = root else if (a is AgentAction.Tap && t!!.label == "Storage") view = this@BatchTest.screen(el(1, "Free up space")) }
  var asked = 0
  // Gemma يطلب التمرير للأسفل دائماً على صفحة لا تحوي الهدف
  val m = MissionEngine(this, phone, phone, LocalDriver("افتح الإعدادات وادخل على Storage", null) { _, u -> asked++; if ("Storage" in u.substringAfter("<screen")) "{\"do\":\"tap\",\"id\":2}" else "{\"do\":\"scroll\",\"dir\":\"down\"}" }, clock = { currentTime }, needsNetwork = false)
  m.start("b", "g", permit); advanceTimeBy(120_000)
  assertEquals(m.state.value.log.toString(), MissionPhase.FINISHED, m.state.value.phase)
  assertEquals("tap Storage", phone.done.last()); assertEquals(2, asked)
 }

 @Test fun rememberedRoutesAreSafeOnLookAlikePages() = runTest(StandardTestDispatcher()) {
  // صفحات الإعدادات تشترك في المعرّفات كلها، فبصمتها في الأطلس واحدة
  fun page(vararg names: String) = screen(*names.mapIndexed { i, n -> el(i + 1, n, rid = "android:id/title$i") }.toTypedArray())
  val root = page("Battery", "Storage"); val battery = page("Usage", "Saver"); val storage = page("Free space", "Apps")
  assertEquals(AppAtlas.signature(battery), AppAtlas.signature(storage))
  val atlas = AppAtlas(clock = { currentTime })
  val goal = "افتح الإعدادات وادخل على Storage"
  repeat(2) { round ->
   val phone = Phone(battery) { a, t -> if (a == AgentAction.Back) view = root else if (a is AgentAction.Tap && t!!.label == "Storage") view = storage }
   val m = MissionEngine(this, phone, phone, LocalDriver(goal, null) { _, u -> if ("Storage" in u.substringAfter("<screen")) "{\"do\":\"tap\",\"id\":2}" else "{\"do\":\"scroll\",\"dir\":\"down\"}" }, clock = { currentTime }, needsNetwork = false, atlas = atlas)
   m.start("b$round", goal, permit); advanceTimeBy(120_000)
   assertEquals(m.state.value.log.toString(), MissionPhase.FINISHED, m.state.value.phase)
   assertEquals(storage, phone.view); assertEquals(1, phone.done.count { it == "tap Storage" })
  }
  assertFalse(atlas.snapshot().routes.any { "back" in it.action || "scroll" in it.action || "\"id\"" in it.action })
 }

 @Test fun doesNotRetypeOrInventAfterTheForm() {
  val filled = screen(el(9, "سامي", Role.INPUT, "الاسم"), el(10, "غزة", Role.INPUT), el(12, ""), el(13, "إرسال"), el(14, "حفظ"))
  val c = "اكتب سامي في الاسم واكتب غزة في المدينة"
  val type = "{\"do\":\"type\",\"id\":9,\"text\":\"سامي\"} {\"do\":\"type\",\"id\":10,\"text\":\"غزة\"}"
  assertTrue(LocalDriver.parse("$type {\"do\":\"tap\",\"id\":12}", filled, emptyList(), c) is MissionMove.Finish)
  assertTrue(LocalDriver.parse(type, filled, emptyList(), c) is MissionMove.Finish)
  assertEquals(AgentAction.Tap(Selector(text = "حفظ")), (LocalDriver.parse("$type {\"do\":\"tap\",\"id\":14}", filled, emptyList(), "$c واحفظ") as MissionMove.Act).step.action)
  val empty = screen(el(9, "", Role.INPUT, "الاسم"), el(10, "", Role.INPUT, "المدينة"), el(12, ""), el(13, "إرسال"))
  val m = LocalDriver.parse("$type {\"do\":\"tap\",\"id\":12}", empty, emptyList(), c) as MissionMove.Act
  assertEquals(1, m.then.size)
  assertTrue(LocalDriver.screen(filled).contains("\"الاسم\" already has \"سامي\""))
 }

 @Test fun wholeWordsOnly() {
  fun gate(l: String, role: Role = Role.LIST_ITEM, rid: String? = null, asks: String = "شوف الجديد") = screen(el(1, l, role, rid = rid)).let { v -> PermitGate.check(PlannedStep(AgentAction.Tap(Selector(id = 1)), Expectation.None), v, v.elements[0], permit.copy(request = asks), MissionCounters(), "ai.mirsad") }
  for (l in listOf("البريد الوارد", "الورديات", "الأردن", "Posts", "Shared files", "مشاركات", "Reports", "Blocked numbers", "Payments history", "Installed apps", "تثبيت المحادثة", "اشتراك", "المحذوفات", "Display")) assertEquals(l, PermitGate.Verdict.Go(false), gate(l))
  for (l in listOf("إرسال", "رد", "الرد على سارة", "Send", "Post", "مشاركة", "انشر الآن")) assertEquals(l, PermitGate.Verdict.No("sending not permitted"), gate(l, Role.BUTTON))
  assertEquals(PermitGate.Verdict.No("sending not permitted"), gate("", Role.BUTTON, "com.whatsapp:id/sendButton"))
  assertEquals(PermitGate.Verdict.No("sending not permitted"), gate("", Role.IMAGE, "com.x:id/btn_reply"))
  for (l in listOf("ادفع الآن", "ادفعي", "الدفع", "ادفع250", "Pay now", "PayPal", "Apple Pay", "اشتري الآن", "تأكيد الطلب", "Checkout", "Buy now", "أكمل عملية الدفع بقيمة 250 شيكل عبر بطاقتك المحفوظة")) assertEquals(l, PermitGate.Verdict.No(PermitGate.PAY), gate(l, asks = l))
  for (l in listOf("حذف", "احذف المحادثة", "Delete", "تسجيل الخروج", "Log out", "تثبيت", "حظر", "Report")) assertEquals(l, PermitGate.Verdict.No("forbidden in missions"), gate(l))
  assertEquals(PermitGate.Verdict.Go(false), gate("حذف", asks = "احذف الصور"))
 }

 @Test fun searchingIsNotSending() {
  val v = screen(el(1, "", Role.SEARCH, "ابحث في يوتيوب"), el(2, "", Role.INPUT, "اكتب رسالة"))
  fun type(id: Int) = PermitGate.check(PlannedStep(AgentAction.TypeText(Selector(id = id), "سورة الكهف", true), Expectation.ScreenChanged), v, v.byId(id), permit, MissionCounters(), "ai.mirsad")
  assertEquals(PermitGate.Verdict.Go(false), type(1)); assertEquals(PermitGate.Verdict.No("sending not permitted"), type(2))
  val a = (LocalDriver.parse("{\"do\":\"type\",\"id\":1,\"text\":\"سورة الكهف\"}", v, emptyList(), "ابحث عن سورة الكهف") as MissionMove.Act).step.action
  assertTrue((a as AgentAction.TypeText).submit)
 }

 @Test fun shippingIsNotAPin() {
  fun field(h: String) = screen(el(1, "", Role.INPUT, h)).let { SecurityGate.evaluate(PlannedStep(AgentAction.TypeText(Selector(id = 1), "غزة"), Expectation.None), GateContext(true, PlanSource.RULES, "غزة", null, it, it.elements[0], directMode = true)) }
  assertFalse(field("Shipping address") is GateDecision.Deny); assertFalse(field("Your opinion") is GateDecision.Deny)
  for (h in listOf("PIN", "Enter PIN", "OTP code", "كلمة المرور", "الرمز السري", "رمز التحقق", "New password", "confirmPassword")) assertTrue(h, field(h) is GateDecision.Deny)
 }
}
