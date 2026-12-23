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
class LocalDriverTest {
 private val files = "com.sec.android.app.myfiles"
 private val command = "افتح ملفاتي وادخل علي سله المحذوفات وقم بحذف اي شيء فيها وافراغها"
 private fun el(id: Int, text: String, role: Role = Role.BUTTON, checked: Boolean = false) =
  UiElement(id, role, text = text, bounds = Bounds(0, id * 100, 400, id * 100 + 80), clickable = role != Role.TEXT, editable = role == Role.INPUT, checked = checked)
 private fun screen(vararg e: UiElement) = ScreenState(files, 1, elements = e.toList())
 private fun act(raw: String, s: ScreenState, recent: List<String> = emptyList(), c: String = command) = (LocalDriver.parse(raw, s, recent, c) as? MissionMove.Act)?.step?.action

 /** هاتف مصغّر: كل نقرة تنقل للشاشة التالية كما في ملفات سامسونج. */
 private inner class Phone(val screens: List<ScreenState>, val online: Boolean) : ScreenPort, ActionPort {
  var at = 0; val taps = mutableListOf<String>()
  override suspend fun observe() = screens[at]
  override fun unlocked() = true
  override fun online() = online
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean { if (action is AgentAction.Tap) { taps += target!!.label; at++ }; return true }
  override fun packagesFor(app: String) = ai.mirsad.planner.Apps.find(app)?.packages?.toSet() ?: setOf(app)
 }

 @Test fun emptiesTheTrashOfflineScreenByScreen() = runTest(StandardTestDispatcher()) {
  val phone = Phone(listOf(
   screen(el(1, "الصور"), el(2, "سلة المحذوفات")),
   screen(el(1, "تحرير"), el(2, "إفراغ"), el(3, "IMG_1.jpg")),
   screen(el(1, "هل تريد إفراغ سلة المحذوفات؟", Role.TEXT), el(2, "إلغاء"), el(3, "إفراغ")),
   screen(el(1, "لا توجد ملفات", Role.TEXT)),
  ), online = false)
  // ردود Gemma 4 E2B كما خرجت من النموذج نفسه على هذه الشاشات
  val replies = listOf("""{"do":"tap","id":2}""", """{"do":"tap","id":2}""", """{"do":"tap","id":3}""", """{"do":"finish","say":"تمت عملية التفريغ"}""")
  var n = 0
  val m = MissionEngine(this, phone, phone, LocalDriver(command, "ملفاتي") { _, _ -> replies[n++] }, clock = { currentTime }, needsNetwork = false)
  m.start("t", command, MissionPermit(apps = setOf("files"), request = command))
  advanceTimeBy(5 * 60_000)
  assertEquals(m.state.value.log.toString(), MissionPhase.FINISHED, m.state.value.phase)
  assertEquals(listOf("سلة المحذوفات", "إفراغ", "إفراغ"), phone.taps)
  assertEquals("تمت عملية التفريغ", m.state.value.message)
 }

 @Test fun rejectsInventedIdsAndUnknownMoves() {
  val s = screen(el(1, "الصور"))
  assertNull(act("""{"do":"tap","id":9}""", s)); assertNull(act("""{"do":"install","id":1}""", s)); assertNull(act("كلام بلا صيغة", s))
  assertEquals(AgentAction.Tap(Selector(text = "الصور")), act("""```json {"do":"tap","id":1} ```""", s))
 }

 @Test fun doesNotFlipASwitchBack() {
  val s = screen(el(1, "Wi-Fi", Role.SWITCH, checked = true))
  assertTrue(LocalDriver.parse("""{"do":"tap","id":1}""", s, listOf("ضغط على «Wi-Fi»"), "شغل الواي فاي") is MissionMove.Finish)
  assertTrue(LocalDriver.screen(s).contains("is on"))
 }

 @Test fun leavesSwitchesNobodyAskedFor() {
  val s = screen(el(1, "switch_widget", Role.SWITCH, checked = false))
  val tap = """{"do":"tap","id":1}"""
  assertTrue(LocalDriver.parse(tap, s, listOf("اضغط على «Battery»"), "افتح الإعدادات وادخل على Battery") is MissionMove.Finish)
  assertNull(LocalDriver.parse(tap, s, emptyList(), "افتح الإعدادات وادخل على Battery"))
  for (c in listOf("شغل الواي فاي", "أطفئ البلوتوث", "turn off wifi")) assertTrue(c, LocalDriver.parse(tap, s, emptyList(), c) is MissionMove.Act)
 }

 @Test fun reachesSwitchesThatHaveNoText() {
  val s = screen(UiElement(4, Role.SWITCH, resourceId = "android:id/switch_widget", bounds = Bounds(0, 0, 10, 10), clickable = true))
  assertEquals(AgentAction.Tap(Selector(id = 4)), (LocalDriver.parse("""{"do":"tap","id":4}""", s, emptyList(), "شغل الواي فاي") as MissionMove.Act).step.action)
  assertTrue(LocalDriver.parse("""{"do":"tap","id":4}""", s, listOf("اضغط على العنصر رقم 4"), "شغل الواي فاي") is MissionMove.Finish)
 }

 @Test fun findsTheAppTheOwnerNamed() {
  val known = { n: String -> n in setOf("ملفاتي", "الواتساب", "متجر بلاي") }
  assertEquals("ملفاتي", LocalDriver.firstApp(command, known))
  assertEquals("متجر بلاي", LocalDriver.firstApp("افتح متجر بلاي ونزل تيليجرام", known))
  assertNull(LocalDriver.firstApp("وطي الصوت شوي", known))
  assertTrue(LocalDriver.asksToSend("افتح الواتساب وابعت رسالة لمحمد")); assertFalse(LocalDriver.asksToSend(command))
 }
}
