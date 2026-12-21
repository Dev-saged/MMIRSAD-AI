package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Expectation
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Risk
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.ToolRegistry

enum class Verdict { PASS, FAIL, UNKNOWN }

enum class Recovery { RETRY, SCROLL_TO_FIND, REPLAN, STOP_UNVERIFIED, SKIP }

/**
 * محرك القرارات السريع: قرارات قصيرة حتمية أثناء التنفيذ دون استدعاء نموذج كبير.
 */
object DecisionEngine {
 fun changed(before: ScreenState?, after: ScreenState?): Boolean =
  before != null && after != null && (before.signature != after.signature || before.pkg != after.pkg || before.windowId != after.windowId)

 fun verify(expect: Expectation, before: ScreenState?, after: ScreenState?, packagesFor: (String) -> Set<String>): Verdict = when (expect) {
  is Expectation.AppForeground -> when {
   after == null -> Verdict.UNKNOWN
   after.pkg in packagesFor(expect.app) -> Verdict.PASS
   else -> Verdict.FAIL
  }
  is Expectation.Visible -> if (after == null) Verdict.UNKNOWN else if (Resolver.present(expect.target, after)) Verdict.PASS else Verdict.FAIL
  is Expectation.FieldEquals -> {
   val want = TextSafety.normalizeArabic(expect.text)
   // بعد الكتابة قد يتغير نص الحقل الذي حُدد به، لذا نقبل الحقل المطابق بالموضع السابق أو بالتركيز
   val prior = before?.let { Resolver.resolveEditable(expect.target, it) ?: Resolver.resolve(expect.target, it) }
   val candidates = after?.elements?.filter { it.editable && !it.password }.orEmpty()
   val field = after?.let { s -> Resolver.resolveEditable(expect.target, s) }
    ?: candidates.firstOrNull { prior != null && it.bounds == prior.bounds }
    ?: candidates.firstOrNull { it.focused }
   fun holds(e: ai.mirsad.tools.UiElement) = TextSafety.normalizeArabic(e.text).let { it == want || it.endsWith(" $want") || it.endsWith(",$want") }
   when {
    after == null -> Verdict.UNKNOWN
    field != null && holds(field) -> Verdict.PASS
    field == null && candidates.count { holds(it) } == 1 -> Verdict.PASS
    else -> Verdict.FAIL
   }
  }
  Expectation.ScreenChanged -> if (after == null) Verdict.UNKNOWN else if (changed(before, after)) Verdict.PASS else Verdict.FAIL
  Expectation.None -> Verdict.PASS
 }

 /** يقرر ماذا نفعل بعد فشل خطوة، ولا يكرر أبداً خطوة عالية الخطورة قد تكون نُفذت. */
 fun recover(step: PlannedStep, attempts: Int, maxAttempts: Int, targetMissing: Boolean, screenUnchanged: Boolean, canReplan: Boolean, scrollTries: Int): Recovery {
  if (step.risk == Risk.HIGH) return if (targetMissing && screenUnchanged) Recovery.STOP_UNVERIFIED else Recovery.STOP_UNVERIFIED
  if (targetMissing) {
   if (step.optional) return Recovery.SKIP
   if (scrollTries < 2) return Recovery.SCROLL_TO_FIND
   return if (canReplan) Recovery.REPLAN else Recovery.STOP_UNVERIFIED
  }
  val idempotent = ToolRegistry.of(step.action).idempotent
  if (attempts < maxAttempts && (idempotent || screenUnchanged)) return Recovery.RETRY
  return if (canReplan) Recovery.REPLAN else Recovery.STOP_UNVERIFIED
 }

 /** شجرة الوصول ناقصة إذا قلّت العناصر ذات التسمية؛ عندها يلزم الفحص البصري. */
 fun needsVision(screen: ScreenState?): Boolean = screen != null && screen.elements.count { it.label.isNotBlank() } < 3

 fun needsTarget(a: AgentAction) = a is AgentAction.Tap || a is AgentAction.LongPress || a is AgentAction.DoubleTap ||
  a is AgentAction.TypeText || a is AgentAction.WaitFor || a is AgentAction.Drag
}

/** ملخص استخراجي لما يظهر على الشاشة، دون حقول كلمات المرور. */
object ScreenReader {
 fun summarize(screen: ScreenState?, maxLines: Int = 14): String {
  if (screen == null) return ""
  val seen = HashSet<String>()
  return screen.elements.asSequence()
   .filter { !it.password && it.label.isNotBlank() }
   .map { TextSafety.clean(it.label, 160) }
   .filter { it.length >= 2 && seen.add(TextSafety.normalizeArabic(it)) }
   .take(maxLines).joinToString("\n")
 }
}
