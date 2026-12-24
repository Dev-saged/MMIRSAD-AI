package ai.mirsad.agent

import ai.mirsad.tools.Bounds
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwitchFinderTest {
 private fun el(id: Int, role: Role, text: String, y: Int, x: Int = 0) = UiElement(id, role, text = text, bounds = Bounds(x, y, x + 200, y + 80))
 private fun screen(vararg e: UiElement) = ScreenState("com.android.systemui", 1, elements = e.toList())

 @Test fun picksWifiNotMobileData() {
  val panel = screen(el(1, Role.TEXT, "الإنترنت", 0), el(2, Role.TEXT, "بيانات الجوّال", 200), el(3, Role.SWITCH, "", 200, 800), el(4, Role.TEXT, "Wi-Fi", 400), el(5, Role.SWITCH, "", 400, 800))
  assertEquals(5, SwitchFinder.find(panel, SwitchFinder.WIFI)?.id)
  assertEquals(2, SwitchFinder.find(screen(el(1, Role.SWITCH, "Mobile data", 0), el(2, Role.SWITCH, "Wi‑Fi", 100)), SwitchFinder.WIFI)?.id)
 }

 @Test fun acceptsTheOnlySwitchOnItsOwnPage() = assertEquals(2, SwitchFinder.find(screen(el(1, Role.TEXT, "البلوتوث", 0), el(2, Role.SWITCH, "", 300, 800)), SwitchFinder.BLUETOOTH)?.id)

 @Test fun findsTheQuickTile() {
  assertEquals(2, SwitchFinder.tile(screen(el(1, Role.BUTTON, "الإنترنت", 0), el(2, Role.BUTTON, "البلوتوث، مفعّل", 0, 500)), SwitchFinder.BLUETOOTH)?.id)
  assertNull(SwitchFinder.tile(screen(el(1, Role.TEXT, "البلوتوث", 0)), SwitchFinder.BLUETOOTH))
 }

 @Test fun refusesToGuess() {
  assertNull(SwitchFinder.find(screen(el(1, Role.TEXT, "الاتصالات", 0), el(2, Role.SWITCH, "", 300, 800)), SwitchFinder.WIFI))
  assertNull(SwitchFinder.find(screen(el(1, Role.TEXT, "Wi-Fi", 0), el(2, Role.SWITCH, "", 500, 800), el(3, Role.SWITCH, "", 900, 800)), SwitchFinder.WIFI))
 }
}
