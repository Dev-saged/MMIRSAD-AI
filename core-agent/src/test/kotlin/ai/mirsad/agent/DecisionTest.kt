package ai.mirsad.agent

import ai.mirsad.tools.*
import org.junit.Assert.assertEquals
import org.junit.Test

class DecisionTest {
 private val b = Bounds(0, 100, 500, 160)
 private fun screen(text: String, hint: String) = ScreenState("p", 1, elements = listOf(UiElement(1, Role.SEARCH, text = text, hint = hint, bounds = b, editable = true)))

 @Test fun fieldVerifiedWhenItsLabelWasReplacedByValue() {
  val sel = Selector(text = "بحث")
  val v = DecisionEngine.verify(Expectation.FieldEquals(sel, "قهوة"), screen("بحث", ""), screen("قهوة", ""), { emptySet() })
  assertEquals(Verdict.PASS, v)
 }

 @Test fun wrongValueFails() {
  val sel = Selector(text = "بحث")
  assertEquals(Verdict.FAIL, DecisionEngine.verify(Expectation.FieldEquals(sel, "قهوة"), screen("بحث", ""), screen("شاي", ""), { emptySet() }))
 }
}
