package ai.mirsad.screen

import org.junit.Assert.*
import org.junit.Test

class ChangeGateTest {
 @Test fun detectsChange() {
  val g = ChangeGate()
  assertTrue(g.changed(IntArray(10) { 10 }))
  assertFalse(g.changed(IntArray(10) { 11 }))
  assertTrue(g.changed(IntArray(10) { 40 }))
 }
 @Test fun rolesFromClassAndFlags() {
  fun f(edit: Boolean = false, click: Boolean = false, hint: String = "") = NodeMapper.NodeFlags(edit, click, false, hint, "", "")
  assertEquals(ai.mirsad.tools.Role.SEARCH, NodeMapper.roleOf("android.widget.EditText", f(edit = true, hint = "Search")))
  assertEquals(ai.mirsad.tools.Role.INPUT, NodeMapper.roleOf("android.widget.EditText", f(edit = true)))
  assertEquals(ai.mirsad.tools.Role.BUTTON, NodeMapper.roleOf("android.view.View", f(click = true)))
 }
}
