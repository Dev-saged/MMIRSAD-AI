package ai.mirsad.agent

import ai.mirsad.planner.Act
import ai.mirsad.planner.Errand
import ai.mirsad.planner.Errands
import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RelayTest {
 private val yt = "com.google.android.youtube"
 private var next = 0
 private fun el(text: String, desc: String = "", role: Role = Role.BUTTON, rid: String? = null, top: Int = (next % 20) * 100, h: Int = 80, password: Boolean = false) =
  UiElement(next++, role, text = text, desc = desc, resourceId = rid?.let { "$yt:id/$it" }, bounds = Bounds(0, top, 1000, top + h), clickable = role != Role.TEXT, password = password)
 private fun screen(vararg e: UiElement, pkg: String = yt) = ScreenState(pkg, 1, elements = e.toList(), width = 1000, height = 2200)

 private class Phone(var view: ScreenState, val react: Phone.(AgentAction, UiElement?) -> Unit) : ScreenPort, ActionPort {
  val done = mutableListOf<String>()
  override suspend fun observe() = view
  override fun unlocked() = true
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean { done += if (action is AgentAction.Tap) target!!.label else action.toString(); react(action, target); return true }
  override fun packagesFor(app: String) = setOf(app)
 }

 private fun player(vararg more: UiElement) = screen(el("", "Video player", rid = "watch_player", top = 0, h = 600), *more)
 private val permit = MissionPermit(apps = setOf(yt), maxMinutes = 6, maxDecisions = 60)

 private fun TestScope.go(phone: Phone, brain: MissionBrain, goal: String = "g", pay: PayGuard? = null, p: MissionPermit = permit, min: Long = 10): MissionState {
  val m = MissionEngine(backgroundScope, phone, phone, brain, clock = { currentTime }, needsNetwork = false, brainTimeoutMs = 600_000, pay = pay)
  m.start("r", goal, p); advanceTimeBy(min * 60_000); return m.state.value
 }

 @Test fun playsHisVideoNotTheAd() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el("", "Sponsored - Delivery app - 30 seconds - play video"), el("", "تعلم الطبخ - 3 minutes, 20 seconds - Go to channel - مطبخ - play video"), el("", "play Short - ساجد العبادلة"), el("", "مونتاج بالذكاء - 2 دقيقة - ساجد العبادلة - تشغيل الفيديو"))) { _, t -> if (t!!.label.startsWith("مونتاج")) view = player() }
  val end = go(phone, Relay(Path(Errand(Act.PLAY, "youtube"), "ساجد العبادلة"), emptyList()))
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase); assertEquals(1, phone.done.size)
 }

 private fun qualityPhone(vararg levels: String) = Phone(player()) { _, t ->
  view = when (t?.label) {
   "Video player" -> player(el("", "More options", rid = "player_overflow_button", top = 20))
   "More options" -> player(el("Quality", "Quality • Auto (360p)", top = 1500), el("Captions", top = 1600))
   "Quality" -> player(el("Quality for current video • 360p", role = Role.TEXT, top = 1400), el("Auto (recommended)", top = 1500), el("Data saver", top = 1600), el("Advanced", top = 1700))
   "Advanced" -> player(*levels.mapIndexed { i, l -> el(l, top = 1300 + i * 100) }.toTypedArray())
   else -> player()
  }
 }

 @Test fun setsTheQualityHeAskedFor() = runTest(StandardTestDispatcher()) {
  val phone = qualityPhone("720p", "360p", "240p", "144p"); val path = Path(Errand(Act.QUALITY, "youtube", "144"))
  val end = go(phone, Relay(path, emptyList()))
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase); assertEquals("144p", phone.done.last()); assertNull(path.note)
 }

 @Test fun readsTheArabicPlayer() {
  val menu = player(el("\u200Eالجودة\u200E", "الجودة • تلقائية (‎٣٦٠p‎)", top = 1500))
  assertEquals("\u200Eالجودة\u200E", Player.qualityRow(menu)!!.text)
  assertEquals(listOf(720, 144), Player.levels(player(el("\u200E720p"), el("‎١٤٤p‎"))).map { it.first })
  assertNotNull(Player.advanced(player(el("متقدّمة"))))
  assertEquals(1, Player.videos(screen(el("", "شرح مونتاج - ٣ دقائق، ٢٠ ثانية - ساجد العبادلة - تشغيل الفيديو"), el("", "إعلان · تطبيق توصيل - ٣٠ ثانية - تشغيل الفيديو")), "ساجد").size)
  assertNotNull(Obstacles.skip(player(el("تخطّي")))); assertTrue(Obstacles.ad(player(el("إعلان ممول · ١ من ٢", role = Role.TEXT, top = 500))))
  assertEquals("SKIP", Obstacles.popup(screen(el("SKIP"), el("Make it your map", role = Role.TEXT), el("Sign in"), pkg = "com.google.android.apps.maps"))!!.text)
  assertNull(Obstacles.popup(screen(el("Skip"), el("Next track"), pkg = "com.music")))
  assertEquals("ليس الآن", Obstacles.popup(screen(el("تفعيل الإشعارات؟", role = Role.TEXT), el("تفعيل"), el("ليس الآن")))!!.text)
 }

 @Test fun scrollingToTheEndIsNotAFailure() {
  val s = "no effect: " + Describe.action(AgentAction.Scroll(Direction.DOWN), true)
  assertEquals(0, Relay.trailing(listOf("اضغط على «أ»", s, s))); assertEquals(2, Relay.trailing(listOf("اضغط على «أ»", "failed: اضغط", s, "no effect: اضغط على «ب»")))
 }

 @Test fun reopensTheAppWhenHeFallsOutOfIt() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el("Launcher"), pkg = "com.launcher")) { a, _ -> if (a is AgentAction.OpenApp) view = this@RelayTest.screen(el("الهدف")) }
  val end = go(phone, Relay(null, listOf(Rung("محلي", 60_000) { MissionMove.Finish("تم") }), home = yt))
  assertEquals("تم", end.message); assertEquals(1, phone.done.size)
 }

 @Test fun closesAWindowTheSystemHides() = runTest(StandardTestDispatcher()) {
  var hidden = true; val s = screen(el("الهدف")); var backs = 0
  val port = object : ScreenPort, ActionPort {
   override suspend fun observe() = if (hidden) null else s
   override fun unlocked() = true
   override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean { if (action == AgentAction.Back) { backs++; hidden = false }; return true }
   override fun packagesFor(app: String) = setOf(app)
  }
  val clear = ClearScreen(port, port)
  repeat(3) { assertNull(clear.observe()) }; assertEquals(s, clear.observe()); assertEquals(1, backs)
  hidden = true; repeat(9) { clear.look() }; assertEquals(1, backs)
 }

 @Test fun knowsHeArrivedInAnyDialect() {
  val s = screen(el("Battery usage"), pkg = "com.android.settings")
  for (c in listOf("ادخل على Battery", "تدخل على Battery", "تفوت على Battery", "بتفتح Battery")) assertTrue(c, LocalDriver.arrived(c, listOf("اضغط على «Battery»"), s))
  assertFalse(LocalDriver.arrived("تمسح Battery", listOf("اضغط على «Battery»"), s))
 }

 @Test fun reachesAnItemByItsNameWithoutAModel() = runTest(StandardTestDispatcher()) {
  val pages = listOf(listOf("Network & internet", "Apps", "Battery"), listOf("Storage", "Display & touch", "Sound"))
  var at = 0
  fun page() = screen(*pages[at].map { el(it) }.toTypedArray())
  val phone = Phone(page()) { a, t -> when { a is AgentAction.Scroll && a.direction == Direction.DOWN && at == 0 -> { at = 1; view = page() }; a is AgentAction.Tap -> view = this@RelayTest.screen(el(t!!.label, role = Role.TEXT), el("Brightness")) } }
  val end = go(phone, Relay(Path(Errand(Act.DO, "settings", "تدخل على Display", "")), emptyList()))
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase); assertEquals("Display & touch", phone.done.last())
 }

 @Test fun flipsOnlyTheSwitchHeNamed() = runTest(StandardTestDispatcher()) {
  fun sw(on: Boolean) = screen(el("Adaptive brightness", role = Role.SWITCH), UiElement(900, Role.SWITCH, text = "Dark theme", bounds = Bounds(0, 900, 1000, 980), clickable = true, checked = on))
  val phone = Phone(sw(false)) { _, t -> if (t!!.label == "Dark theme") view = sw(true) }
  assertEquals(MissionPhase.FINISHED, go(phone, Relay(Path(Errand(Act.DO, "settings", "شغل Dark theme", "")), emptyList())).phase); assertEquals(listOf("Dark theme"), phone.done)
  val already = Phone(sw(true)) { _, _ -> }
  assertEquals(MissionPhase.FINISHED, go(already, Relay(Path(Errand(Act.DO, "settings", "شغل Dark theme", "")), emptyList())).phase); assertTrue(already.done.isEmpty())
 }

 @Test fun handsOverWhatIsNotThereByName() = runTest(StandardTestDispatcher()) {
  val phone = Phone(screen(el("Display"), el("Sound"))) { _, _ -> }
  val end = go(phone, Relay(Path(Errand(Act.DO, "settings", "ادخل على الشاشة", "")), listOf(Rung("محلي", 60_000) { MissionMove.Finish("النموذج") })))
  assertEquals("النموذج", end.message); assertEquals(2, phone.done.size)
 }

 @Test fun searchesByHandInAnyApp() = runTest(StandardTestDispatcher()) {
  val app = "com.shop.app"
  val phone = Phone(screen(el("", "Search"), el("عروض"), pkg = app)) { a, t -> view = when {
   a is AgentAction.TypeText -> this@RelayTest.screen(UiElement(800, Role.SEARCH, text = a.text, hint = "Search", bounds = Bounds(0, 0, 900, 80), editable = true, clickable = true), el("سماعات لاسلكية"), pkg = app)
   t?.label == "Search" -> this@RelayTest.screen(UiElement(800, Role.SEARCH, hint = "Search", bounds = Bounds(0, 0, 900, 80), editable = true, clickable = true), pkg = app)
   else -> this@RelayTest.screen(el("سماعات لاسلكية بلوتوث 5.3"), el("سماعات لاسلكية رياضية"), pkg = app) } }
  val end = go(phone, Relay(Path(Errand(Act.SEARCH, "shop", "سماعات لاسلكية")), emptyList()), p = permit.copy(apps = setOf(app)))
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase); assertEquals("سماعات لاسلكية", phone.done.last())
 }

 @Test fun acceptsAPlaceWrittenInAnotherLanguage() {
  val maps = screen(el("", "مدينة القدس", role = Role.SEARCH), *listOf("Restaurants", "Attractions", "Hotels", "Parks", "Coffee", "Jerusalem", "Israel", "Directions to Jerusalem", "Voice search", "Back").map { el(it) }.toTypedArray(), pkg = "com.google.android.apps.maps")
  assertFalse(Results.of(maps, "مدينة القدس")); assertTrue(Results.filled(maps, "مدينة القدس"))
  assertFalse(Results.filled(screen(el("", "مدينة القدس", role = Role.SEARCH), el("Back")), "مدينة القدس"))
 }

 @Test fun openingTheSuggestionIsArriving() = runTest(StandardTestDispatcher()) {
  val app = "com.android.settings"; fun field(t: String) = UiElement(800, Role.SEARCH, text = t, hint = "Search settings", bounds = Bounds(0, 0, 900, 80), editable = true, clickable = true)
  val phone = Phone(screen(field(""), pkg = app)) { a, _ -> view = if (a is AgentAction.TypeText) this@RelayTest.screen(field(a.text), el("Bluetooth"), pkg = app) else this@RelayTest.screen(el("Connected devices", role = Role.TEXT), el("Pair"), pkg = app) }
  val end = go(phone, Relay(Path(Errand(Act.SEARCH, "settings", "Bluetooth")), emptyList()), p = permit.copy(apps = setOf(app)))
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase); assertEquals(2, phone.done.size)
 }

 @Test fun picksTheLowestAndSaysSo() = runTest(StandardTestDispatcher()) {
  val phone = qualityPhone("1080p60 HD", "480p", "240p"); val path = Path(Errand(Act.QUALITY, "youtube", "144"))
  go(phone, Relay(path, emptyList()))
  assertEquals("240p", phone.done.last()); assertTrue(path.note!!, path.note!!.contains("144") && path.note!!.contains("240"))
 }

 @Test fun skipsTheAdBeforeTheQuality() = runTest(StandardTestDispatcher()) {
  var ad = 2
  val phone = Phone(player(el("Sponsored · 1 of 2", role = Role.TEXT, top = 500))) { _, t -> if (t?.label == "Skip") view = player() }
  val path = Path(Errand(Act.QUALITY, "youtube", "144"))
  val wait = MissionBrain { ctx -> path.next(ctx).also { if (--ad == 0) phone.view = player(el("Skip", top = 500)) } }
  go(phone, wait, min = 1)
  assertEquals("Skip", phone.done.first())
 }

 @Test fun cloudTakesOverFromTheSameStep() = runTest(StandardTestDispatcher()) {
  val step = { l: String -> MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(text = l)), Expectation.ScreenChanged)) }
  val phone = Phone(screen(el("الأولى"), el("ميت"))) { _, t -> if (t!!.label == "الأولى") view = this@RelayTest.screen(el("الثانية"), el("ميت")); if (t.label == "الثانية") view = this@RelayTest.screen(el("النهاية")) }
  val moves = mutableListOf<String>(); var seen = emptyList<String>()
  val local = MissionBrain { ctx -> if (ctx.screen.elements[0].label == "الأولى") step("الأولى") else step("ميت") }
  val cloud = MissionBrain { ctx -> if (seen.isEmpty()) seen = ctx.recent; if (ctx.screen.elements[0].label == "الثانية") step("الثانية") else MissionMove.Finish("وصلت") }
  val end = go(phone, Relay(null, listOf(Rung("محلي", 60_000, local), Rung("Gemini", 60_000, cloud)), onSwitch = { a, r, b -> moves += "$a>$b: $r" }))
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase)
  assertEquals(listOf("الأولى", "ميت", "ميت", "الثانية"), phone.done)
  assertEquals(1, moves.size); assertTrue(moves[0], moves[0].startsWith("محلي>Gemini"))
  assertTrue(seen.toString(), seen.first().contains("الأولى"))
 }

 @Test fun movesOnWhenABrainIsDownOrSlow() = runTest(StandardTestDispatcher()) {
  val why = mutableListOf<String>()
  val phone = Phone(screen(el("x"))) { _, _ -> }
  val rungs = listOf(Rung("محلي", 60_000) { throw BrainDown("النموذج غير منزّل") }, Rung("Gemini", 20_000) { delay(90_000); null }, Rung("Groq", 20_000) { MissionMove.Finish("تم") })
  val end = go(phone, Relay(null, rungs, onSwitch = { a, r, _ -> why += "$a: $r" }))
  assertEquals("تم", end.message); assertEquals(listOf("محلي: النموذج غير منزّل", "Gemini: لم يرد خلال 20 ثانية"), why)
 }

 @Test fun saysWhyWhenNobodyIsLeft() = runTest(StandardTestDispatcher()) {
  val end = go(Phone(screen(el("x"))) { _, _ -> }, Relay(null, listOf(Rung("محلي", 60_000) { null }, Rung("Gemini", 60_000) { throw BrainDown("انتهى الحد المجاني") })))
  assertEquals(MissionPhase.FAILED, end.phase); assertTrue(end.message, end.message!!.contains("محلي") && end.message!!.contains("انتهى الحد المجاني"))
 }

 @Test fun repairsAReplyThatIsNotInTheSchema() = runTest(StandardTestDispatcher()) {
  val asks = mutableListOf<String>()
  val s = screen(el("الرسائل"), el("متابعة"))
  val replies = listOf("سأضغط على متابعة", "{\"do\":\"tap\",\"id\":${s.elements[1].id}}")
  val d = LocalDriver("اضغط متابعة", null) { _, u -> asks += u; replies[asks.size - 1] }
  val m = d.next(MissionContext("g", s, emptyList(), MissionCounters(), permit, 0))
  assertEquals("متابعة", ((m as MissionMove.Act).step.action as AgentAction.Tap).target.text); assertTrue(asks[1].contains("was not one of the JSON lines"))
  assertTrue(LocalDriver.parse("{\"do\":\"wait\",\"seconds\":15}", s, emptyList(), "") == MissionMove.Wait(15_000, "طلب الانتظار"))
  assertTrue(LocalDriver.parse("{\"do\":\"read\"}", s, emptyList(), "") is MissionMove.Collect)
 }

 @Test fun countsOnlyTheVideoNotTheAd() {
  val l = Listening(15); repeat(20) { l.tick(1000, ad = it < 8) }
  assertEquals(12_000, l.heardMs); assertFalse(l.done); repeat(3) { l.tick(1000, false) }; assertTrue(l.done)
 }

 @Test fun modelMayNotDropAStep() = runTest(StandardTestDispatcher()) {
  val said = "افتح اليوتيوب وابحث عن فيروز ثم زبط شغلة غريبة ثم اخرج"
  assertFalse(Errands.split(said).sure)
  val replies = mutableListOf(
   "{\"app\":\"YouTube\",\"do\":\"open\",\"value\":\"\"}\n{\"app\":\"YouTube\",\"do\":\"search\",\"value\":\"فيروز\"}\n{\"app\":\"YouTube\",\"do\":\"do\",\"value\":\"زبط شغلة غريبة\"}",
   "{\"app\":\"YouTube\",\"do\":\"open\",\"value\":\"\"}\n{\"app\":\"YouTube\",\"do\":\"search\",\"value\":\"فيروز\"}\n{\"app\":\"YouTube\",\"do\":\"do\",\"value\":\"زبط شغلة غريبة\"}\n{\"app\":\"YouTube\",\"do\":\"exit\",\"value\":\"\"}")
  val asks = mutableListOf<String>()
  val it = Splitter.plan(said, { false }) { _, u -> asks += u; replies.removeAt(0) }
  assertTrue(it.sure); assertEquals(listOf(Act.OPEN, Act.SEARCH, Act.DO, Act.EXIT), it.errands.map { e -> e.act }); assertTrue(asks[1].contains("exit"))
  assertNull(Splitter.parse("{\"app\":\"YouTube\",\"do\":\"search\",\"value\":\"محمد عبده\"}", said))
 }

 // الدفع
 private val shop = "com.shop"
 private fun payScreen(amount: String, to: String = "متجر النور", button: String = "ادفع الآن") = screen(el("إلى: $to", role = Role.TEXT), el("الإجمالي", role = Role.TEXT), el("$amount شيكل", role = Role.TEXT), el(button), pkg = shop)
 private val tapPay = MissionBrain { ctx -> ctx.screen.elements.firstOrNull { PermitGate.isPay(it.label) && it.role == Role.BUTTON }?.let { MissionMove.Act(PlannedStep(AgentAction.Tap(Selector(id = it.id)), Expectation.ScreenChanged)) } ?: MissionMove.Finish("انتهى") }
 private val shopping = permit.copy(apps = setOf(shop), request = "ادفع الفاتورة")

 @Test fun oneApprovalPaysThroughTheBankCode() = runTest(StandardTestDispatcher()) {
  val asked = mutableListOf<String>(); val ledger = MemoryPayLedger()
  val phone = Phone(payScreen("50", button = "متابعة الدفع")) { _, t ->
   view = if (t!!.label == "متابعة الدفع") payScreen("50") else screen(el("أدخل رمز التحقق", role = Role.TEXT), el("", role = Role.INPUT, password = true), pkg = "com.bank")
  }
  backgroundScope.launch { while (phone.view.pkg != "com.bank") delay(500); delay(60_000); phone.view = screen(el("تم الدفع بنجاح", role = Role.TEXT), pkg = shop) }
  val end = go(phone, tapPay, pay = PayGuard(ledger) { o, _ -> asked += o.say(true); true }, p = shopping)
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase)
  assertEquals(listOf("دفع 50 شيكل إلى «متجر النور»"), asked); assertEquals(listOf("متابعة الدفع", "ادفع الآن"), phone.done)
  assertEquals(PayStatus.PAID, ledger.find(PayOrder("متجر النور", "50", "شيكل").key))
 }

 @Test fun asksAgainWhenTheAmountChanges() = runTest(StandardTestDispatcher()) {
  val asked = mutableListOf<PayOrder>()
  val phone = Phone(payScreen("50", button = "متابعة الدفع")) { a, t -> if (a is AgentAction.Tap && t!!.label == "متابعة الدفع") view = payScreen("65") else if (a == AgentAction.Back) view = screen(el("السلة", role = Role.TEXT), pkg = shop) }
  go(phone, tapPay, pay = PayGuard(MemoryPayLedger()) { o, _ -> asked += o; asked.size == 1 }, p = shopping)
  assertEquals(listOf("50", "65"), asked.map { it.amount }); assertFalse("ادفع الآن" in phone.done)
 }

 @Test fun neverPaysTwiceWhenTheResultIsUnknown() = runTest(StandardTestDispatcher()) {
  val ledger = MemoryPayLedger(); val before = mutableListOf<PayStatus?>()
  val phone = Phone(payScreen("50")) { _, _ -> }
  val end = go(phone, tapPay, pay = PayGuard(ledger) { _, b -> before += b; true }, p = shopping)
  assertEquals(1, phone.done.size); assertEquals(MissionPhase.FAILED, end.phase); assertTrue(end.message, end.message!!.contains("مرتين"))
  // مهمة جديدة بعدها: يُسأل من جديد مع بيان أن الأولى لم تُعرف نتيجتها
  go(Phone(payScreen("50")) { _, _ -> }, tapPay, pay = PayGuard(ledger) { _, b -> before += b; false }, p = shopping)
  assertEquals(listOf(null, PayStatus.SENT), before)
 }

 @Test fun refusesPaymentWithoutAGuard() = runTest(StandardTestDispatcher()) {
  val phone = Phone(payScreen("50")) { _, _ -> }
  assertNotEquals(MissionPhase.FINISHED, go(phone, tapPay, p = shopping).phase); assertTrue(phone.done.isEmpty())
  assertTrue(PermitGate.onlyPay("ادفع فاتورة الكهرباء")); assertFalse(PermitGate.onlyPay("ادفع واحذف الرسالة"))
 }
}
