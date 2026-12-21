package ai.mirsad.planner

import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.DemoEvent
import org.junit.Assert.*
import org.junit.Test

class DemonstrationTest {
 private val never: (String) -> Boolean = { false }

 @Test fun recordsStableSelectorsAndCoalescesTyping() {
  val r = Demonstration.build("بحث قهوة", listOf(
   DemoEvent.AppOpened("com.android.chrome"),
   DemoEvent.Clicked("", "", "com.android.chrome:id/search_box", "android.widget.EditText"),
   DemoEvent.Typed("Search", "com.android.chrome:id/search_box", "قه", false),
   DemoEvent.Typed("Search", "com.android.chrome:id/search_box", "قهوة", false),
   DemoEvent.Scrolled(true), DemoEvent.Scrolled(true),
   DemoEvent.Clicked("Coffee", "", null, "android.widget.TextView"),
  ), never)
  val p = r.plan!!
  assertEquals("chrome", (p.steps[0].action as AgentAction.OpenApp).app)
  val typed = p.steps[1].action as AgentAction.TypeText
  assertEquals("قهوة", typed.text); assertEquals("com.android.chrome:id/search_box", typed.target.resourceId)
  assertEquals(4, p.steps.size)
  assertEquals("Coffee", (p.steps[3].action as AgentAction.Tap).target.text)
 }

 @Test fun dropsPasswordsAndSensitiveValues() {
  val r = Demonstration.build("x", listOf(
   DemoEvent.AppOpened("com.example"),
   DemoEvent.Typed("Password", "id/pw", "secret", true),
   DemoEvent.Typed("Code", "id/otp", "123456", false),
  )) { it.all(Char::isDigit) }
  assertEquals(2, r.dropped)
  assertEquals(1, r.plan!!.steps.size)
 }

 @Test fun emptyDemonstrationHasNoPlan() {
  assertNull(Demonstration.build("x", listOf(DemoEvent.Scrolled(true)), never).plan)
 }
}
