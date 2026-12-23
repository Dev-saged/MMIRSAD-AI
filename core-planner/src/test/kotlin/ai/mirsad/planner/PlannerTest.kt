package ai.mirsad.planner

import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Expectation
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.Risk
import ai.mirsad.tools.Role
import org.junit.Assert.*
import org.junit.Test

class PlannerTest {
 private fun actions(s: String) = RulePlanner.plan(s)?.steps?.map { it.action }

 @Test fun opensAppsInDialects() {
  for (s in listOf("افتح الخرائط", "لو سمحت شغل الخرائط", "افتحلي الخرائط", "please open Maps", "روح على الخرائط"))
   assertEquals(s, listOf(AgentAction.OpenApp("maps")), actions(s))
 }
 @Test fun searchInsideApp() {
  val a = actions("افتح يوتيوب وابحث عن سورة البقرة")!!
  assertEquals(AgentAction.OpenApp("youtube"), a[0])
  assertEquals(AgentAction.TypeText(ai.mirsad.tools.Selector(role = Role.SEARCH), "سورة البقرة", submit = true), a[2])
  assertTrue(RulePlanner.plan("افتح يوتيوب وابحث عن سورة البقرة")!!.steps[1].optional)
 }
 @Test fun searchInAppVariants() {
  assertEquals(AgentAction.OpenApp("whatsapp"), actions("ابحث في واتساب عن أحمد")!![0])
  assertEquals(AgentAction.OpenApp("youtube"), actions("search for cats on YouTube")!![0])
 }
 @Test fun webSearchWhenNoApp() {
  assertEquals(listOf(AgentAction.WebSearch("مطعم في غزة")), actions("دور على مطعم في غزة"))
  assertEquals(listOf(AgentAction.WebSearch("الطقس")), actions("ابحث في جوجل عن الطقس"))
 }
 @Test fun contextualSearchAfterOpen() {
  val a = actions("افتح يوتيوب ثم ابحث عن القرآن")!!
  assertEquals(AgentAction.OpenApp("youtube"), a[0]); assertTrue(a.last() is AgentAction.TypeText)
 }
 @Test fun multiStepSequence() {
  assertEquals(listOf(AgentAction.OpenApp("maps"), AgentAction.OpenApp("calendar")), actions("افتح الخرائط ثم افتح التقويم"))
  assertEquals(3, actions("open settings then scroll down then go back")!!.size)
 }
 @Test fun fillFormWithoutSubmit() {
  val p = RulePlanner.plan("املأ النموذج: الاسم: ساجد، المدينة: غزة")!!
  assertEquals(2, p.steps.size)
  assertTrue(p.steps.all { (it.action as AgentAction.TypeText).submit.not() && it.risk == Risk.MEDIUM })
  assertTrue(p.steps[0].expect is Expectation.FieldEquals)
 }
 @Test fun sensitiveTapIsHigh() {
  assertEquals(Risk.HIGH, RulePlanner.plan("اضغط على إرسال")!!.steps[0].risk)
  assertEquals(Risk.HIGH, RulePlanner.plan("tap Pay now")!!.steps[0].risk)
  assertEquals(Risk.LOW, RulePlanner.plan("اضغط على الإعدادات")!!.steps[0].risk)
 }
 @Test fun navigationAndReading() {
  assertEquals(listOf(AgentAction.Back), actions("ارجع"))
  assertEquals(listOf(AgentAction.Home), actions("الشاشة الرئيسية"))
  assertTrue(actions("لخص الشاشة")!![0] is AgentAction.ReadScreen)
  assertEquals(AgentAction.Scroll(ai.mirsad.tools.Direction.UP), actions("مرر لفوق")!![0])
 }
 @Test fun unknownNeedsModel() {
  assertNull(RulePlanner.plan("رتب لي يومي بشكل ذكي"))
  assertTrue(RulePlanner.understand("رتب لي يومي بشكل ذكي").needsModel)
 }
 @Test fun preservesOriginalText() = assertEquals(AgentAction.WebSearch("Kotlin Coroutines"), actions("search for Kotlin Coroutines")!![0])

 @Test fun parserAcceptsValidPlan() {
  val raw = """Sure! {"goal":"g","steps":[{"verb":"open_app","app":"YouTube"},{"verb":"tap","target":{"id":3}},{"verb":"done"}]}"""
  val r = ActionParser.parse(raw, PlanSource.CLOUD_MODEL, "open youtube")
  assertTrue(r is ParseResult.Ok); assertEquals(2, (r as ParseResult.Ok).plan.steps.size)
 }
 @Test fun parserTidiesSmallModelShapes() {
  val r = ActionParser.parse("""{"goal":"g","app":null,"steps":[{"verb":"tap","target":"محمد"},{"verb":"scroll","direction":"down","target":null}]}""", PlanSource.LOCAL_MODEL, "x")
  assertEquals(listOf(AgentAction.Tap(ai.mirsad.tools.Selector(text = "محمد")), AgentAction.Scroll(ai.mirsad.tools.Direction.DOWN)), (r as ParseResult.Ok).plan.steps.map { it.action })
 }
 @Test fun knowsSamsungFilesByItsArabicName() = assertEquals(listOf(AgentAction.OpenApp("files")), actions("افتح ملفاتي"))
 /** أمران في جملة واحدة: لا تفتح القواعد التطبيق وتنسى الباقي. */
 @Test fun joinedCommandsGoToTheModel() {
  for (t in listOf("افتح ملفاتي وادخل علي سله المحذوفات وقم بحذف اي شيء فيها وافراغها", "افتح الإعدادات وادخل على Battery", "افتح واتساب ورد على سارة", "open settings and tap battery")) {
   assertNull(t, RulePlanner.plan(t))
   assertTrue(t, RulePlanner.understand(t).needsModel || RulePlanner.understand(t).risk == Risk.HIGH)
  }
  assertEquals("files", RulePlanner.understand("افتح ملفاتي وادخل على التنزيلات").app)
  assertNotNull(RulePlanner.plan("افتح يوتيوب وابحث عن وصفات"))
 }
 @Test fun parserRejectsUnknownVerbsAndInjection() {
  for (raw in listOf("""{"steps":[{"verb":"shell","cmd":"rm"}]}""", """{"steps":[{"verb":"type","target":{"id":1},"text":"a\u202eb"}]}""", "no json here", """{"steps":[]}"""))
   assertTrue(raw, ActionParser.parse(raw, PlanSource.CLOUD_MODEL, "x") is ParseResult.Rejected)
 }
 @Test fun modelTypedTextNotFromUserIsHigh() {
  val r = ActionParser.parse("""{"steps":[{"verb":"type","target":{"id":1},"text":"transfer 500"}]}""", PlanSource.CLOUD_MODEL, "open bank") as ParseResult.Ok
  assertEquals(Risk.HIGH, r.plan.steps[0].risk)
 }
 @Test fun promptMarksScreenUntrusted() = assertTrue(PromptBuilder.system(true).contains("untrusted"))
}
