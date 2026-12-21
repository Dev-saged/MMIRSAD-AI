package ai.mirsad.agent

import ai.mirsad.planner.Apps
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Direction
import ai.mirsad.tools.Plan
import ai.mirsad.tools.Risk
import ai.mirsad.tools.Role
import ai.mirsad.tools.Selector

/** وصف بشري للأفعال والخطط بالعربية والإنجليزية. */
object Describe {
 private fun app(name: String, ar: Boolean) = Apps.find(name)?.let { if (ar) it.ar else it.en } ?: name

 fun target(s: Selector, ar: Boolean): String = when {
  s.text != null -> "«${s.text}»"
  s.desc != null -> "«${s.desc}»"
  s.role == Role.SEARCH -> if (ar) "حقل البحث" else "the search box"
  s.role == Role.INPUT -> if (ar) "حقل الكتابة" else "the text field"
  s.id != null -> if (ar) "العنصر رقم ${s.id}" else "element #${s.id}"
  s.resourceId != null -> s.resourceId!!.substringAfter('/')
  else -> if (ar) "العنصر" else "the element"
 }

 private fun dir(d: Direction, ar: Boolean) = when (d) {
  Direction.UP -> if (ar) "للأعلى" else "up"; Direction.DOWN -> if (ar) "للأسفل" else "down"
  Direction.LEFT -> if (ar) "لليسار" else "left"; Direction.RIGHT -> if (ar) "لليمين" else "right"
 }

 fun action(a: AgentAction, ar: Boolean): String = when (a) {
  is AgentAction.OpenApp -> if (ar) "افتح ${app(a.app, true)}" else "Open ${app(a.app, false)}"
  is AgentAction.Tap -> if (ar) "اضغط على ${target(a.target, true)}" else "Tap ${target(a.target, false)}"
  is AgentAction.LongPress -> if (ar) "اضغط مطولاً على ${target(a.target, true)}" else "Long-press ${target(a.target, false)}"
  is AgentAction.DoubleTap -> if (ar) "انقر مرتين على ${target(a.target, true)}" else "Double-tap ${target(a.target, false)}"
  is AgentAction.TypeText -> (if (ar) "اكتب «${a.text}» في ${target(a.target, true)}" else "Type “${a.text}” into ${target(a.target, false)}") +
   if (a.submit) (if (ar) " ثم نفّذ البحث" else " and submit") else ""
  is AgentAction.Scroll -> if (ar) "مرّر ${dir(a.direction, true)}" else "Scroll ${dir(a.direction, false)}"
  is AgentAction.Swipe -> if (ar) "اسحب ${dir(a.direction, true)}" else "Swipe ${dir(a.direction, false)}"
  is AgentAction.Drag -> if (ar) "اسحب ${target(a.from, true)} إلى ${target(a.to, true)}" else "Drag ${target(a.from, false)} to ${target(a.to, false)}"
  AgentAction.Back -> if (ar) "ارجع للخلف" else "Go back"
  AgentAction.Home -> if (ar) "اذهب للشاشة الرئيسية" else "Go home"
  AgentAction.Recents -> if (ar) "افتح التطبيقات الأخيرة" else "Open recent apps"
  is AgentAction.WaitFor -> if (ar) "انتظر ظهور ${target(a.target, true)}" else "Wait for ${target(a.target, false)}"
  is AgentAction.ReadScreen -> if (ar) "اقرأ الشاشة ولخّصها" else "Read and summarize the screen"
  is AgentAction.WebSearch -> if (ar) "ابحث في الويب عن «${a.query}»" else "Search the web for “${a.query}”"
  is AgentAction.McpCall -> if (ar) "استدعِ أداة «${a.tool}» من خادم «${a.server}»" else "Call tool “${a.tool}” on server “${a.server}”"
  is AgentAction.Done -> if (ar) "إنهاء" else "Finish"
 }

 fun risk(r: Risk, ar: Boolean) = when (r) { Risk.LOW -> if (ar) "منخفضة" else "low"; Risk.MEDIUM -> if (ar) "متوسطة" else "medium"; Risk.HIGH -> if (ar) "عالية" else "high" }
}

data class DryRunReport(val apps: List<String>, val reads: List<String>, val changes: List<String>, val approvals: List<String>)

/** المعاينة: ما الذي سيفعله الوكيل، وأي تطبيقات، وأي بيانات سيقرؤها، وما الذي سيغيّره، وما يحتاج موافقة. */
object DryRun {
 fun report(plan: Plan, ar: Boolean, directMode: Boolean): DryRunReport {
  val apps = (plan.steps.mapNotNull { (it.action as? AgentAction.OpenApp)?.app } + listOfNotNull(plan.scope))
   .distinct().map { Apps.find(it)?.let { a -> if (ar) a.ar else a.en } ?: it } +
   (if (plan.steps.any { it.action is AgentAction.WebSearch }) listOf("Chrome") else emptyList())
  val reads = buildList {
   add(if (ar) "عناصر الشاشة الظاهرة عبر خدمة الوصول (بدون حقول كلمات المرور)" else "Visible screen elements via Accessibility (no password fields)")
   if (plan.steps.any { it.action is AgentAction.ReadScreen }) add(if (ar) "النصوص الظاهرة لتلخيصها لك" else "Visible text to summarize for you")
  }
  val changes = plan.steps.filter { it.action is AgentAction.TypeText || it.action is AgentAction.Drag || it.risk != Risk.LOW }.map { Describe.action(it.action, ar) }
  val approvals = plan.steps.filter { it.risk == Risk.HIGH || (it.risk == Risk.MEDIUM && !directMode) }.map { Describe.action(it.action, ar) + " · " + Describe.risk(it.risk, ar) }
  return DryRunReport(apps.distinct(), reads, changes, approvals)
 }
}
