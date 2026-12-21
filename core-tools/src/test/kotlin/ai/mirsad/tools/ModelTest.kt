package ai.mirsad.tools

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ModelTest {
 private val json = Json { classDiscriminator = "verb" }
 @Test fun everyActionHasSpec() {
  val samples = listOf(AgentAction.OpenApp("x"), AgentAction.Tap(Selector(id = 1)), AgentAction.LongPress(Selector(id = 1)),
   AgentAction.DoubleTap(Selector(id = 1)), AgentAction.TypeText(Selector(id = 1), "a"), AgentAction.Scroll(Direction.DOWN),
   AgentAction.Swipe(Direction.LEFT), AgentAction.Drag(Selector(id = 1), Selector(id = 2)), AgentAction.Back, AgentAction.Home,
   AgentAction.Recents, AgentAction.WaitFor(Selector(text = "x")), AgentAction.ReadScreen(), AgentAction.WebSearch("q"), AgentAction.McpCall("s", "t"), AgentAction.Done())
  assertEquals(ToolRegistry.all.size, samples.map { ToolRegistry.of(it).id }.toSet().size)
 }
 @Test fun roundTripsJson() {
  val a: AgentAction = AgentAction.TypeText(Selector(role = Role.SEARCH), "قهوة", submit = true)
  val s = json.encodeToString(AgentAction.serializer(), a)
  assertTrue(s.contains("\"verb\":\"type\""))
  assertEquals(a, json.decodeFromString(AgentAction.serializer(), s))
 }
 @Test fun signatureChangesWithContent() {
  val e = UiElement(1, Role.BUTTON, text = "A", bounds = Bounds(0, 0, 10, 10))
  val a = ScreenState("p", 1, elements = listOf(e))
  val b = a.copy(elements = listOf(e.copy(text = "B")))
  assertNotEquals(a.signature, b.signature)
  assertEquals(a.signature, a.copy(capturedAt = 5).signature)
 }
 @Test fun passwordLabelHidden() = assertEquals("", UiElement(1, Role.INPUT, text = "secret", password = true, bounds = Bounds(0, 0, 1, 1)).label)
}
