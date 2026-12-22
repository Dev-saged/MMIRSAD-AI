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
class AtlasTest {
 private fun el(id: Int, text: String, role: Role = Role.BUTTON, res: String? = null) = UiElement(id, role, text = text, resourceId = res, bounds = Bounds(0, id * 100, 300, id * 100 + 80), clickable = role != Role.TEXT)
 private fun screen(vararg e: UiElement) = ScreenState("com.instagram.android", 1, elements = e.toList())

 @Test fun signatureIgnoresChangingContent() {
  val a = screen(el(1, "Home", Role.TAB), el(2, "Search", Role.TAB), el(3, "منشور جديد من سارة", Role.TEXT))
  val b = screen(el(1, "Home", Role.TAB), el(2, "Search", Role.TAB), el(3, "منشور آخر تماماً", Role.TEXT))
  val c = screen(el(1, "Home", Role.TAB), el(2, "Reels", Role.TAB))
  assertEquals(AppAtlas.signature(a), AppAtlas.signature(b))
  assertNotEquals(AppAtlas.signature(a), AppAtlas.signature(c))
  assertEquals(AppAtlas.signature(screen(el(1, "12 likes"))), AppAtlas.signature(screen(el(1, "13 likes"))))
 }

 @Test fun routesNeedRepeatedSuccess() {
  val atlas = AppAtlas(clock = { 1L })
  atlas.learn("شاهد القصص", "s1", "{tap}", ok = true)
  assertEquals("{tap}", atlas.route("شاهد  القصص", "s1"))
  atlas.learn("شاهد القصص", "s1", "{tap}", ok = false)
  assertNull(atlas.route("شاهد القصص", "s1"))
  atlas.learn("شاهد القصص", "s1", "{tap}", ok = true); atlas.learn("شاهد القصص", "s1", "{tap}", ok = true)
  assertEquals("{tap}", atlas.route("شاهد القصص", "s1"))
  val copy = AppAtlas(AppAtlas.decode(atlas.encode()))
  assertEquals("{tap}", copy.route("شاهد القصص", "s1"))
 }

 @Test fun edgesAndSamples() {
  val atlas = AppAtlas(clock = { 5L })
  atlas.edge("a", "Messages", "b"); atlas.edge("a", "Messages", "b")
  assertEquals("b", atlas.next("a", "Messages"))
  repeat(210) { atlas.sample("رد رقم $it") }
  assertEquals(AppAtlas.MAX_SAMPLES, atlas.snapshot().samples.size)
 }

 @Test fun engineReplaysKnownStepWithoutBrain() = runTest(StandardTestDispatcher()) {
  val pkg = "com.instagram.android"
  val view = ScreenState(pkg, 1, elements = listOf(el(1, "Next story", Role.BUTTON)))
  val atlas = AppAtlas(clock = { currentTime })
  val step = PlannedStep(AgentAction.Tap(Selector(text = "Next story")), Expectation.None)
  val json = kotlinx.serialization.json.Json.encodeToString(PlannedStep.serializer(), step)
  atlas.learn("goal", AppAtlas.signature(view), json, true)
  val port = object : ScreenPort, ActionPort {
   override suspend fun observe() = view
   override fun unlocked() = true
   override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?) = true
   override fun packagesFor(app: String) = setOf(app)
  }
  var brainCalls = 0
  val brain = MissionBrain { brainCalls++; MissionMove.Finish("done") }
  val m = MissionEngine(this, port, port, brain, clock = { currentTime }, atlas = atlas)
  m.start("s", "goal", MissionPermit(apps = setOf(pkg), maxMinutes = 5))
  advanceTimeBy(60_000)
  assertEquals(MissionPhase.FINISHED, m.state.value.phase)
  assertEquals(1, brainCalls)
  assertTrue(m.state.value.log.any { it.contains("atlas") })
 }
}
