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
 @Test fun composeLabelChildResolvesToItsField() {
  val field = UiElement(8, Role.INPUT, hint = "", bounds = Bounds(47, 875, 1033, 1025), editable = true, parent = 1)
  val inner = UiElement(21, Role.OTHER, desc = "بحث في الميدان", bounds = Bounds(47, 875, 1033, 1025), parent = 8)
  val label = UiElement(34, Role.TEXT, text = "بحث في الميدان", bounds = Bounds(741, 917, 991, 983), parent = 8)
  val s = ScreenState("p", 1, elements = listOf(field, inner, label))
  assertEquals(8, Resolver.resolveEditable(Selector(text = "بحث في الميدان"), s)?.id)
 }
}
