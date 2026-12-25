package ai.mirsad.agent

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** عقل لا يستطيع الرد الآن؛ [reason] سببه كما يُعرض لصاحب الهاتف. إعادة سؤاله لا تفيد. */
class BrainDown(val reason: String) : Exception(reason)

/** منفّذ في السلسلة: النموذج المحلي أو مزود سحابي. */
class Rung(val name: String, val timeoutMs: Long, val brain: MissionBrain)

/**
 * سلسلة المنفذين لخطوة واحدة: المسار الجاهز أولاً، ثم النموذج المحلي، ثم السحابي، ثم مزود بديل.
 * ينتقل بعد فشلين متتاليين في الخطوة نفسها أو انتهاء المهلة، ويكمل من الشاشة والسجل كما هما، لا من البداية.
 */
class Relay(
 private val path: MissionBrain?,
 private val rungs: List<Rung>,
 private val maxFails: Int = 2,
 /** كم قراراً متتالياً لمنفذ واحد قبل أن يُعدّ دائراً في مكانه. */
 private val maxTurns: Int = 16,
 /** التطبيق الذي تجري فيه الخطوة: إن خرجنا منه بالرجوع أو قاطعنا غيره، يُفتح من جديد. */
 private val home: String? = null,
 private val onSwitch: (from: String, reason: String, to: String?) -> Unit = { _, _, _ -> },
) : MissionBrain {
 private var at = 0
 private var turns = 0
 private var failsBefore = 0
 private var returns = 0
 private val reasons = LinkedHashMap<String, String>()
 /** من يقود الآن، للعرض والتقرير. */
 val driver: String? get() = rungs.getOrNull(at)?.name

 override fun reached(ctx: MissionContext): Boolean = path?.reached(ctx) == true || rungs.getOrNull(at)?.brain?.reached(ctx) == true

 private fun leave(reason: String) {
  val from = rungs[at]; reasons[from.name] = reason
  at++; turns = 0
  onSwitch(from.name, reason, rungs.getOrNull(at)?.name)
 }

 override suspend fun next(ctx: MissionContext): MissionMove? {
  val pkgs = ctx.permit.packages()
  if (home != null && ctx.screen.pkg !in pkgs && ctx.screen.pkg != "ai.mirsad" && returns < 3) { returns++; return MissionMove.Act(ai.mirsad.tools.PlannedStep(ai.mirsad.tools.AgentAction.OpenApp(home), ai.mirsad.tools.Expectation.AppForeground(home), note = "return")) }
  val fails = trailing(ctx.recent)
  if (fails < 1) path?.next(ctx)?.let { return it }
  if (fails == 0) failsBefore = 0
  if (rungs.isNotEmpty() && at < rungs.size && fails - failsBefore >= maxFails) { failsBefore = fails; leave("فشلت خطوتان متتاليتان: " + ctx.recent.last().substringAfter(": ").take(80)) }
  if (at < rungs.size && turns >= maxTurns) leave("دار حول الشاشة نفسها دون أن يصل")
  while (at < rungs.size) {
   val rung = rungs[at]
   var why = "لم يعرف الخطوة التالية في هذه الشاشة"
   for (attempt in 1..maxFails) {
    val r = try { withTimeoutOrNull(rung.timeoutMs) { Got(rung.brain.next(ctx)) } } catch (e: BrainDown) { why = e.reason; break } catch (e: CancellationException) { throw e }
    if (r == null) { why = "لم يرد خلال ${rung.timeoutMs / 1000} ثانية"; break }
    r.move?.let { turns++; return it }
   }
   leave(why)
  }
  return MissionMove.GiveUp(reasons.entries.joinToString("، ثم ") { "${it.key}: ${it.value}" }.ifBlank { "لا يوجد عقل متاح: نزّل نموذجاً محلياً أو اربط مزوداً من تبويب «العقل»" })
 }

 private class Got(val move: MissionMove?)

 companion object {
  private val SCROLL = "no effect: " + Describe.action(ai.mirsad.tools.AgentAction.Scroll(ai.mirsad.tools.Direction.DOWN), true).substringBefore(' ')
  /** كم خطوة فاشلة في آخر السجل دون نجاح بينها. البحث بالتمرير والانتظار ليسا فشلاً. */
  fun trailing(recent: List<String>): Int {
   var n = 0
   for (l in recent.asReversed()) {
    if (l.startsWith("wait") || l.startsWith("atlas:") || l.startsWith("screen moved") || l.startsWith(SCROLL) || l.startsWith(LocalDriver.EARLIER)) continue
    if (LocalDriver.did(l)) return n
    n++
   }
   return n
  }
 }
}
