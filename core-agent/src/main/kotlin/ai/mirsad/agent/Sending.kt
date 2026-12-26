package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement

/** ما على وشك أن يُرسل: لمن إن عُرف، ونصه، وأين. */
data class HeldSend(val text: String, val app: String, val to: String? = null) {
 companion object {
  const val CANCELLED = "ألغيت الإرسال."
  fun of(a: AgentAction, target: UiElement?, v: ScreenState, app: String): HeldSend {
   val text = (a as? AgentAction.TypeText)?.text ?: v.elements.firstOrNull { it.editable && !it.password && it.text.isNotBlank() && it.text != it.hint && !Words.isSearchField(it) }?.text ?: target?.label.orEmpty()
   return HeldSend(TextSafety.clean(text, 300), app)
  }
 }
}

object Sending {
 private val send = setOf("ارسل", "ارسال", "ابعث", "send").map { TextSafety.normalizeArabic(it) }.toSet()
 private val sensitive = RulePlanner.sensitiveWords.map { TextSafety.normalizeArabic(it).lowercase() }.toSet()

 /** لا حساس في الأمر إلا الإرسال نفسه: تكفيه مهلة الإلغاء. الحذف والدفع والنشر والحجز تبقى على مراجعتها. نص الرسالة لا يُحسب من الأمر. */
 fun only(command: String): Boolean {
  if (!LocalDriver.asksToSend(command)) return false
  val s = Said(command)
  val order = s.n.takeWhile { !NoteOrder.SAY.containsKey(it) && !NoteOrder.SAY.containsKey(it.removePrefix("و")) }.map { if (it.length > 3) it.removePrefix("و") else it }
  return order.none { w -> w in sensitive && w !in send } && !PermitGate.isHard(order.joinToString(" "))
 }
}
