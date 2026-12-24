package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import kotlin.math.abs

/** يجد مفتاح الواي فاي أو البلوتوث في لوحة النظام مهما كان اسم الشركة وترتيبها. */
object SwitchFinder {
 val WIFI = listOf("واي فاي", "wi-fi", "wifi", "wlan", "شبكه لاسلكيه")
 val AIRPLANE = listOf("وضع الطيران", "airplane mode", "aeroplane mode", "flight mode")
 val BLUETOOTH = listOf("بلوتوث", "bluetooth")

 private fun names(e: UiElement, words: List<String>): Boolean { val l = TextSafety.normalizeArabic(e.label.replace('‑', '-')); return words.any { l.contains(it) } }

 /** null حين لا يكون الاختيار مؤكداً: الضغط على مفتاح خاطئ أسوأ من ألا نضغط. */
 fun find(s: ScreenState, words: List<String>): UiElement? {
  val switches = s.elements.filter { it.role == Role.SWITCH && it.enabled }
  switches.filter { names(it, words) }.let { if (it.isNotEmpty()) return it.minBy { e -> e.bounds.top } }
  // المفتاح بلا اسم: يؤخذ من سطر كُتب فيه الاسم
  for (row in s.elements.filter { it.role != Role.SWITCH && names(it, words) }.sortedBy { it.bounds.top })
   switches.filter { abs(it.bounds.centerY - row.bounds.centerY) <= maxOf(row.bounds.bottom - row.bounds.top, it.bounds.bottom - it.bounds.top) }.minByOrNull { abs(it.bounds.centerY - row.bounds.centerY) }?.let { return it }
  // صفحة لهذا الشيء وحده وفيها مفتاح واحد
  return switches.singleOrNull()?.takeIf { s.elements.any { e -> names(e, words) } }
 }

 /** بلاطة قابلة للضغط باسمه في لوحة الإعدادات السريعة. */
 fun tile(s: ScreenState, words: List<String>): UiElement? =
  s.elements.filter { it.enabled && it.role != Role.TEXT && (it.clickable || it.role == Role.BUTTON || it.role == Role.SWITCH) && names(it, words) }.minByOrNull { it.label.length }
}
