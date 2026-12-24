package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Apps
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Risk
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.ToolRegistry
import ai.mirsad.tools.UiElement

/** سياق القرار الأمني لخطوة واحدة. */
data class GateContext(
 val unlocked: Boolean,
 val source: PlanSource,
 val userCommand: String,
 val scope: String?,
 val screen: ScreenState?,
 val target: UiElement?,
 val directMode: Boolean,
 val selfPackage: String = "ai.mirsad",
)

sealed interface GateDecision {
 data class Allow(val risk: Risk) : GateDecision
 data class NeedsApproval(val risk: Risk, val reason: String) : GateDecision
 data class Deny(val reason: String) : GateDecision
}

/**
 * بوابة الأمان المركزية: كل خطوة من القواعد أو النموذج المحلي أو السحابي أو المهارات تمر من هنا.
 * لا يوجد مسار تنفيذ يتجاوزها.
 */
object SecurityGate {
 private val blockedPackages = setOf("com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.vending.billing")
 /** «password» تُطابق ولو التصقت بغيرها؛ أما القصيرة فكلمة كاملة، فـ«pin» ليست في «Shipping». */
 private val sensitiveAnywhere = listOf("password", "passcode", "passwd")
 private val sensitiveFieldWords = Words.phrases("pin", "otp", "cvv", "cvc", "pwd", "باسورد", "كلمه السر", "كلمه المرور", "رمز التحقق", "رمز السري", "رقم السري", "رقم البطاقه", "one time code", "verification code")
 private val composerHints = Words.phrases("message", "رساله", "رسالتك", "reply", "رد", "ردك", "comment", "تعليق", "تعليقك", "tweet", "post", "منشور", "منشورك")

 fun evaluate(step: PlannedStep, ctx: GateContext): GateDecision {
  val a = step.action
  if (!ctx.unlocked) return GateDecision.Deny("device locked")
  val spec = ToolRegistry.of(a)
  // التنفيذ داخل نطاق تطبيق محدد فقط عند تفعيل وضع النطاق
  if (ctx.scope != null && ctx.screen != null && a !is AgentAction.OpenApp && a !is AgentAction.Done && a !is AgentAction.ReadScreen && a !is AgentAction.McpCall) {
   val pkg = ctx.screen.pkg
   val scopePkgs = Apps.find(ctx.scope)?.packages ?: listOf(ctx.scope)
   if (pkg !in scopePkgs && pkg != ctx.selfPackage) return GateDecision.Deny("outside app scope")
  }
  if (a is AgentAction.OpenApp && Apps.find(a.app)?.packages.orEmpty().any { it in blockedPackages }) return GateDecision.Deny("blocked app")
  val target = ctx.target
  if (target != null) {
   if (target.password) return GateDecision.Deny("password field")
   val hay = TextSafety.normalizeArabic(listOf(target.text, target.desc, target.hint, target.resourceId.orEmpty()).joinToString(" "))
   if (a is AgentAction.TypeText && (sensitiveAnywhere.any { hay.contains(it) } || Words.has(Words.of(listOf(target.text, target.desc, target.hint, target.resourceId?.substringAfter('/').orEmpty()).joinToString(" ")), sensitiveFieldWords))) return GateDecision.Deny("sensitive field")
  }
  var risk = maxOf(step.risk, spec.baseRisk)
  val label = target?.label ?: when (a) { is AgentAction.Tap -> a.target.text; is AgentAction.LongPress -> a.target.text; is AgentAction.DoubleTap -> a.target.text; else -> null }
  if (label != null && (a is AgentAction.Tap || a is AgentAction.LongPress || a is AgentAction.DoubleTap) && RulePlanner.isSensitive(label)) risk = Risk.HIGH
  if (a is AgentAction.TypeText) {
   val hint = Words.of(listOfNotNull(target?.hint, target?.desc, target?.resourceId?.substringAfter('/')).joinToString(" "))
   if (a.submit && !Words.isSearchField(target) && Words.has(hint, composerHints)) risk = Risk.HIGH
   if (ctx.source != PlanSource.RULES && ctx.source != PlanSource.SKILL && !TextSafety.normalizeArabic(ctx.userCommand).contains(TextSafety.normalizeArabic(a.text))) risk = Risk.HIGH
  }
  return when {
   risk == Risk.HIGH -> GateDecision.NeedsApproval(risk, "irreversible or external action")
   risk == Risk.MEDIUM && !ctx.directMode -> GateDecision.NeedsApproval(risk, "changes content")
   else -> GateDecision.Allow(risk)
  }
 }
}
