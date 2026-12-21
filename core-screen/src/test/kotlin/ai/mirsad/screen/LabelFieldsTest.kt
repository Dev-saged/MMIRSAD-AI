package ai.mirsad.screen

import ai.mirsad.tools.Bounds
import ai.mirsad.tools.Role
import ai.mirsad.tools.UiElement
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelFieldsTest {
 @Test fun fieldTakesLabelFromOverlappingOrAboveText() {
  val field = UiElement(2, Role.INPUT, bounds = Bounds(0, 200, 600, 280), editable = true, parent = 1)
  val inner = UiElement(3, Role.TEXT, text = "الاسم", bounds = Bounds(20, 210, 200, 240), parent = 2)
  val other = UiElement(4, Role.INPUT, bounds = Bounds(0, 400, 600, 480), editable = true, parent = 1)
  val caption = UiElement(5, Role.TEXT, text = "المدينة", bounds = Bounds(0, 340, 300, 380), parent = 1)
  val out = labelFields(listOf(field, inner, other, caption))
  assertEquals("الاسم", out[0].hint)
  assertEquals("المدينة", out[2].hint)
 }
}
