package ai.mirsad.planner

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.DemoEvent
import ai.mirsad.tools.Direction
import ai.mirsad.tools.Expectation
import ai.mirsad.tools.Plan
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Risk
import ai.mirsad.tools.Selector

/** يحوّل عرضاً سجّله المستخدم إلى خطة بمحددات مستقرة (نص/وصف/معرّف) قابلة للتكرار. */
object Demonstration {
 const val MAX_STEPS = 24

 data class Result(val plan: Plan?, val dropped: Int, val reason: String?)

 private fun selector(text: String, desc: String, resourceId: String?): Selector? {
  val rid = resourceId?.takeIf { it.isNotBlank() && !it.startsWith("android:id/") }
  val t = TextSafety.clean(text, 80).takeIf { it.isNotBlank() }
  val d = TextSafety.clean(desc, 80).takeIf { it.isNotBlank() }
  if (t == null && d == null && rid == null) return null
  return Selector(text = t, desc = if (t == null) d else null, resourceId = rid)
 }

 /** [sensitive] يحدد القيم المكتوبة التي لا يجوز حفظها (كلمات مرور، رموز، بطاقات). */
 fun build(goal: String, events: List<DemoEvent>, sensitive: (String) -> Boolean): Result {
  val steps = ArrayList<PlannedStep>()
  var dropped = 0
  var app: String? = null
  var lastPkg: String? = null
  for (e in coalesce(events)) {
   when (e) {
    is DemoEvent.AppOpened -> {
     if (e.pkg == lastPkg) continue
     lastPkg = e.pkg
     val key = Apps.byPackage(e.pkg)?.key ?: e.pkg
     if (app == null) app = key
     steps += PlannedStep(AgentAction.OpenApp(key), Expectation.AppForeground(key))
    }
    is DemoEvent.Clicked -> {
     val sel = selector(e.text, e.desc, e.resourceId) ?: run { dropped++; null } ?: continue
     val action = if (e.long) AgentAction.LongPress(sel) else AgentAction.Tap(sel)
     steps += PlannedStep(action, Expectation.ScreenChanged, Risk.LOW)
    }
    is DemoEvent.Typed -> {
     if (e.password || sensitive(e.value)) { dropped++; continue }
     val sel = selector("", e.hint, e.resourceId) ?: run { dropped++; null } ?: continue
     val v = TextSafety.clean(e.value, 500)
     if (v.isBlank()) continue
     steps += PlannedStep(AgentAction.TypeText(sel, v), Expectation.FieldEquals(sel, v), Risk.MEDIUM)
    }
    is DemoEvent.Scrolled -> steps += PlannedStep(AgentAction.Scroll(if (e.down) Direction.DOWN else Direction.UP), Expectation.None, Risk.LOW, optional = true)
   }
   if (steps.size >= MAX_STEPS) break
  }
  while (steps.lastOrNull()?.action is AgentAction.Scroll) steps.removeAt(steps.lastIndex)
  if (steps.isEmpty()) return Result(null, dropped, "empty")
  return Result(Plan(TextSafety.clean(goal, 120), steps, PlanSource.SKILL, app = app), dropped, null)
 }

 /** يدمج الكتابة المتتالية في الحقل نفسه، والتمرير المتكرر، ويحذف النقر على حقل يتبعه كتابة فيه. */
 fun coalesce(events: List<DemoEvent>): List<DemoEvent> {
  val out = ArrayList<DemoEvent>()
  for (e in events) {
   val last = out.lastOrNull()
   when {
    e is DemoEvent.Typed && last is DemoEvent.Typed && last.resourceId == e.resourceId && last.hint == e.hint -> out[out.lastIndex] = e
    e is DemoEvent.Typed && last is DemoEvent.Clicked && last.className.contains("EditText") -> out[out.lastIndex] = e
    e is DemoEvent.Scrolled && last is DemoEvent.Scrolled && last.down == e.down -> Unit
    else -> out += e
   }
  }
  return out
 }
}
