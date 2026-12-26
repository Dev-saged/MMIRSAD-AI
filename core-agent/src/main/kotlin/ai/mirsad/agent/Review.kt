package ai.mirsad.agent

import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.ScreenState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * المحلي يقرر والسحابي يراجع: يُعرض عليه ما قرره المحلي مع السؤال نفسه، فإما يوافق أو يعطي أفضل منه.
 * غيابه أو بطؤه لا يوقف شيئاً؛ يُنفَّذ قرار المحلي كما هو.
 */
class Reviewer(
 private val timeoutMs: Long = 7_000,
 private val restMs: Long = 3 * 60_000L,
 private val clock: () -> Long = System::currentTimeMillis,
 private val ask: suspend (system: String, user: String, maxTokens: Int, json: Boolean) -> String?,
) {
 private var misses = 0
 private var restUntil = 0L
 /** لم يرد مرتين متتاليتين: لا يُنتظر عند كل خطوة، ويُجرَّب من جديد بعد دقائق. */
 val resting: Boolean @Synchronized get() = clock() < restUntil

 /** رد أفضل من [mine]، أو null حين يوافق المراجع أو يغيب. */
 suspend fun better(system: String, user: String, mine: String, maxTokens: Int, json: Boolean): String? {
  if (resting) return null
  val raw = try { withTimeoutOrNull(timeoutMs) { ask(Review.system(system, json), Review.user(user, mine), maxTokens, json) } } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
  synchronized(this) { if (raw.isNullOrBlank()) { if (++misses >= 2) { restUntil = clock() + restMs; misses = 0 } } else misses = 0 }
  return raw?.takeIf { it.isNotBlank() && !Review.agrees(it) }
 }
}

object Review {
 fun system(base: String, json: Boolean): String = base + "\n\n" + if (json) """
You are now the REVIEWER. The model on the phone already answered; its answer is in PROPOSED.
If PROPOSED is a reasonable next move for GOAL on this SCREEN, reply exactly {"ok":true}. Do not replace it only because you would word it differently.
If it is wrong, repeats a move that did nothing, sends something false or impolite, or claims a finish that SCREEN does not show, reply with the correct move in the JSON format above.
""".trim() else """
أنت الآن المراجع. النموذج الذي على الهاتف كتب رداً، وهو في PROPOSED.
إن كان صحيحاً ومفهوماً ومناسباً للسؤال فرد بكلمة واحدة فقط: OK. لا تستبدله لمجرد أن صياغتك مختلفة.
إن كان فيه خطأ في المعلومات أو لم يجب عن السؤال أو لغته ركيكة، فاكتب الرد الصحيح كاملاً وحده بلا شرح ولا إشارة إلى المراجعة.
""".trim()

 fun user(user: String, mine: String) = "$user\n\nPROPOSED: ${mine.trim().take(2_000)}"

 private val yes = Regex("^\\W*ok(?:ay)?\\W*$|\"ok\"\\s*:\\s*true", RegexOption.IGNORE_CASE)
 fun agrees(raw: String) = yes.containsMatchIn(raw.trim())

 /** شاشة كلمة مرور أو رمز بنك أو دفع لا تخرج من الهاتف للمراجعة. */
 fun mayShow(s: ScreenState) = !PayScreen.asksOwner(s) && s.elements.none { PermitGate.isPay(it.label) }

 /** قرار المحلي بلغة الشاشة التي يراها المراجع: الفعل واسم هدفه ورقمه. */
 fun describe(m: MissionMove, s: ScreenState): String? = when (m) {
  is MissionMove.Act -> (listOf(m.step) + m.then).joinToString(", then ") { p ->
   val a = p.action
   val e = when (a) { is AgentAction.Tap -> Resolver.resolve(a.target, s); is AgentAction.TypeText -> Resolver.resolveEditable(a.target, s); else -> null }
   Describe.action(a, false) + (e?.let { " (#${it.id} \"${it.label.take(40)}\")" } ?: "")
  }
  is MissionMove.Finish -> "finish: the goal is already reached. ${m.summary}".trim()
  else -> null
 }
}

/** عقل محلي يُعرض قراره على المراجع قبل التنفيذ. [check] يعيد رد المراجع إن خالفه. */
class Reviewed(private val brain: MissionBrain, private val check: suspend (MissionContext, String) -> String?) : MissionBrain {
 private var seen: Pair<Int, String>? = null
 override fun reached(ctx: MissionContext) = brain.reached(ctx)

 override suspend fun next(ctx: MissionContext): MissionMove? {
  val mine = brain.next(ctx) ?: return null
  if (!Review.mayShow(ctx.screen)) return mine
  val said = Review.describe(mine, ctx.screen) ?: return mine
  // القرار نفسه على الشاشة نفسها راجعه للتو
  if (seen == ctx.screen.signature to said) return mine
  val other = check(ctx, said)?.let { MissionPrompt.parse(it).move }
  seen = ctx.screen.signature to said
  return other ?: mine
 }
}
