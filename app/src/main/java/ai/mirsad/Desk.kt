package ai.mirsad


import ai.mirsad.agent.Talk
import ai.mirsad.memory.AiMode
import ai.mirsad.ui.BrandConfig
import ai.mirsad.memory.AppSettings
import ai.mirsad.planner.Quick
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.Risk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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

 fun handle(text: String, from: String, s: AppSettings): Deferred<Result> {
  job?.cancel()
  return graph.scope.async(start = CoroutineStart.LAZY) { route(text, from, s) }.also { job = it; it.start() }
 }

 fun stop() { job?.cancel(); job = null }

 /** يفتح النموذج المحلي مع أول حرف أو لحظة بدء الكلام، إن كان هو من سيرد. */
 fun prepare(s: AppSettings) {
  graph.scope.launch {
   val cloud = s.aiMode != AiMode.LOCAL && graph.voice.online() && graph.providers.enabled().isNotEmpty()
   if (!cloud && s.aiMode != AiMode.CLOUD && graph.planner.prepareEngine(s)) graph.engine.prewarm()
  }
 }

 private suspend fun route(text: String, from: String, s: AppSettings): Result {
  val aloud = from == "voice"
  fun reply(words: String) { if (aloud) graph.voice.say(words, s) }
  fun fail(why: String): Result { reply(why); return Result.Failed(why) }

  Quick.parse(text)?.let { q ->
   val words = graph.quick.run(q, s.arabic)
   graph.talk.note(text, words); reply(words)
   return Result.Quickly(words)
  }
  graph.keeper.answer(text, s)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }
  Talk.maker(text, BrandConfig.MAKER, s.arabic)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }
  // أثناء الوردية: التحية والسؤال عن الإنجاز يجاب عنهما دون أن تتوقف المهمة
  graph.shifts.talk(text, s.arabic)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }

  val known = runCatching { graph.skills.find(text) }.getOrNull() != null || RulePlanner.plan(text)?.let { p -> p.steps.none { it.note == "sensitive" } } == true
  val order = known && !(Talk.isQuestion(text) && !RulePlanner.readsScreen(text)) || (Talk.isOrder(text) && !Talk.isQuestion(text))
  if (!order) when (val r = graph.talk.ask(text, s, aloud)) {
   is TalkHub.Reply.Said -> return Result.Talked(r.text)
   is TalkHub.Reply.Failed -> return fail(r.why)
   TalkHub.Reply.Order, TalkHub.Reply.NoBrain -> Unit
  }
  return act(text, from, s, ::reply, ::fail)
 }

 private suspend fun act(text: String, from: String, s: AppSettings, reply: (String) -> Unit, fail: (String) -> Result): Result {
  val ar = s.arabic; val direct = !s.dryRunFirst
  val review = if (ar) "جاهز. راجع الخطوات ثم اضغط تنفيذ." else "Ready. Review the steps, then tap Run."
  val ready = CompletableDeferred<ai.mirsad.tools.Plan?>()
  graph.agent.preview(text, from) { ready.complete(it) }
  val p = ready.await()
  val note = graph.agent.planNote.value
  return when {
   p == null && (note == PlanningService.STAGED || note == PlanningService.LOCAL_STEPS) -> {
    val why = graph.templates.take(text, note, direct)
    if (why != null) fail(why)
    else if (graph.templates.run.value.phase == RunPhase.READY) { reply(review); Result.Review }
    else { reply(if (ar) "حاضر." else "On it."); val end = graph.templates.outcome(); end?.let { graph.talk.note(text, it); reply(it) }; Result.Started(end) }
   }
   p == null -> fail(note ?: if (ar) "لم أفهم هذا بعد." else "I didn't understand that yet.")
   direct && p.steps.none { it.risk == Risk.HIGH } -> { graph.talk.note(text, if (ar) "حاضر." else "On it."); graph.agent.run(true); Result.Started(null) }
   else -> { reply(review); Result.Review }
  }
 }
}
