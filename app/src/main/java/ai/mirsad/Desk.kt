package ai.mirsad


import ai.mirsad.agent.Correction
import ai.mirsad.agent.Talk
import ai.mirsad.memory.AiMode
import ai.mirsad.ui.BrandConfig
import ai.mirsad.memory.AppSettings
import ai.mirsad.planner.Errands
import ai.mirsad.planner.Quick
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.Risk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * المدخل الوحيد لكل ما يقوله صاحب الهاتف أو يكتبه، من أي شاشة أو من كلمة التنبيه:
 * أمر فوري ينفَّذ في لحظته، أو مهمة على الهاتف، أو كلام يُرد عليه.
 */
class Desk(private val graph: AppGraph) {
 sealed interface Result {
  /** أمر فوري تم؛ [words] ما حدث. */
  data class Quickly(val words: String) : Result
  data class Talked(val words: String) : Result
  /** مهمة بدأت، و[outcome] ما انتهت إليه إن كانت لنا. */
  data class Started(val outcome: String?) : Result
  /** خطة تنتظر مراجعته. */
  data object Review : Result
  data class Failed(val why: String) : Result
 }

 @Volatile private var job: Job? = null

 /** آخر أمر على الهاتف، ليُفهم «لا، قصدي…» بعده. */
 private data class Last(val text: String, val at: Long)
 @Volatile private var last: Last? = null

 fun handle(text: String, from: String, s: AppSettings): Deferred<Result> {
  job?.cancel()
  return graph.scope.async(start = CoroutineStart.LAZY) { route(text, from, s) }.also { job = it; it.start() }
 }

 fun stop() { job?.cancel(); job = null }

 /** يفتح النموذج المحلي مع أول حرف أو لحظة بدء الكلام، إن كان هو من سيرد. */
 fun prepare(s: AppSettings) {
  graph.scope.launch {
   if (s.aiMode != AiMode.CLOUD && graph.planner.prepareEngine(s)) graph.engine.prewarm()
  }
 }

 private fun remember(text: String) { last = Last(text, System.currentTimeMillis()) }

 /** أمر بعد تصحيحه وما كان قد تم منه؛ [text] فارغ حين يُفهم أنه تصحيح ولا يُعرف لأي جزء. */
 private data class Fix(val text: String?, val done: List<String>)

 /** يستبدل التصحيح بالأمر الكامل المصحَّح، ويوقف الأول إن كان ما زال يعمل. */
 private suspend fun corrected(said: String): Fix? {
  val before = last?.takeIf { graph.templates.active || graph.agent.state.value.busy || System.currentTimeMillis() - it.at < CORRECTION_MS } ?: return null
  val r = Correction.of(before.text, said) ?: return null
  val done = if (graph.templates.active) graph.templates.steps() else emptyList()
  if (graph.templates.active) graph.templates.stop()
  if (graph.agent.state.value.busy) graph.agent.stop("corrected")
  return when (r) {
   is Correction.Result.Command -> Fix(r.text, done)
   is Correction.Result.Rewrite -> Fix(Correction.accept(r, graph.brains.text(graph.settings.settings.first(), "correction", Correction.SYSTEM, Correction.user(r), 120)), done)
  }
 }

 private suspend fun route(said: String, from: String, s: AppSettings): Result {
  val fix = corrected(said)
  val text = if (fix == null) said else fix.text
  val aloud = from == "voice"
  fun reply(words: String) { if (aloud) graph.voice.say(words, s) }
  fun fail(why: String): Result { reply(why); return Result.Failed(why) }
  if (text == null) return fail(if (s.arabic) "فهمت أنك تصحح الأمر، لكن لم أعرف أي جزء. قله كاملاً من جديد." else "I can tell you're correcting that, but not which part. Please say the whole command again.")

  Quick.parse(text)?.let { q ->
   val words = graph.quick.run(q, s.arabic)
   remember(text); graph.talk.note(said, words); reply(words)
   return Result.Quickly(words)
  }
  graph.keeper.answer(text, s)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }
  Talk.maker(text, BrandConfig.MAKER, s.arabic)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }
  // أثناء الوردية: التحية والسؤال عن الإنجاز يجاب عنهما دون أن تتوقف المهمة
  graph.shifts.talk(text, s.arabic)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }

  val known = runCatching { graph.skills.find(text) }.getOrNull() != null || RulePlanner.plan(text)?.let { p -> p.steps.none { it.note == "sensitive" } } == true
  val order = known && !(Talk.isQuestion(text) && !RulePlanner.readsScreen(text)) || ((Talk.isOrder(text) || Errands.isPlan(text)) && !Talk.isQuestion(text))
  if (!order) when (val r = graph.talk.ask(text, s, aloud)) {
   is TalkHub.Reply.Said -> return Result.Talked(r.text)
   is TalkHub.Reply.Failed -> return fail(r.why)
   TalkHub.Reply.Order, TalkHub.Reply.NoBrain -> Unit
  }
  return act(text, from, s, fix?.done.orEmpty(), ::reply, ::fail)
 }

 private suspend fun act(text: String, from: String, s: AppSettings, done: List<String>, reply: (String) -> Unit, fail: (String) -> Result): Result {
  val ar = s.arabic; val direct = !s.dryRunFirst
  remember(text)
  val review = if (ar) "جاهز. راجع الخطوات ثم اضغط تنفيذ." else "Ready. Review the steps, then tap Run."
  val ready = CompletableDeferred<ai.mirsad.tools.Plan?>()
  graph.agent.preview(text, from) { ready.complete(it) }
  val p = ready.await()
  val note = graph.agent.planNote.value
  return when {
   p == null && (note == PlanningService.STAGED || note == PlanningService.LOCAL_STEPS) -> {
    val why = graph.templates.take(text, note, direct, done)
    if (why != null) fail(why)
    else if (graph.templates.run.value.phase == RunPhase.READY) { reply(review); Result.Review }
    else { reply(if (ar) "حاضر." else "On it."); val end = graph.templates.outcome(); if (last?.text == text) remember(text); end?.let { graph.talk.note(text, it); reply(it) }; Result.Started(end) }
   }
   p == null -> fail(note ?: if (ar) "لم أفهم هذا بعد." else "I didn't understand that yet.")
   direct && p.steps.none { it.risk == Risk.HIGH } -> { graph.talk.note(text, if (ar) "حاضر." else "On it."); graph.agent.run(true); Result.Started(null) }
   else -> { reply(review); Result.Review }
  }
 }

 private companion object {
  /** بعد انتهاء الأمر بهذا القدر لا يُعدّ الكلام تصحيحاً له. */
  const val CORRECTION_MS = 45_000L
 }
}
