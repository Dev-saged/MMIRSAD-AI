package ai.mirsad


import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.Clarify
import ai.mirsad.agent.Correction
import ai.mirsad.agent.Early
import ai.mirsad.agent.Note
import ai.mirsad.agent.NoteOrder
import ai.mirsad.agent.Question
import ai.mirsad.agent.QuickTalk
import ai.mirsad.agent.SheetOrder
import ai.mirsad.agent.SheetOutcome
import ai.mirsad.common.TextSafety
import ai.mirsad.execution.AndroidActions
import ai.mirsad.planner.Apps
import ai.mirsad.tools.AgentAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
  /** ينقصه شيء ليكمل؛ الجملة التالية جوابه. */
  data class Asked(val ask: String, val options: List<String>) : Result
 }

 private class Pending(val q: Question, val at: Long, val act: (suspend (String) -> Result)? = null)
 @Volatile private var pending: Pending? = null
 private val _question = MutableStateFlow<Question?>(null)
 /** السؤال المعلّق الآن بخياراته. */
 val question: StateFlow<Question?> = _question
 private val actions by lazy { AndroidActions(graph.app) }
 @Volatile private var openedEarly = false

 fun dismiss() { pending = null; _question.value = null }

 /** جملة جديدة بدأت. */
 fun listening() { openedEarly = false }

 /** ما قاله حتى الآن وهو ما زال يتكلم: إن اكتمل اسم التطبيق يُفتح فوراً، ولا شيء غير الفتح. */
 fun early(partial: String, s: AppSettings) {
  if (openedEarly || !s.earlyStart || s.dryRunFirst || pending != null || graph.templates.active || graph.agent.state.value.busy || AccessibilityHub.service.value == null) return
  if (graph.app.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true) return
  val app = Early.app(partial, actions::installed) ?: return
  openedEarly = true
  graph.brains.trace.add("early: opened $app")
  graph.scope.launch { actions.perform(AgentAction.OpenApp(app), null, null, null) }
 }

 @Volatile private var job: Job? = null

 /** آخر أمر على الهاتف، ليُفهم «لا، قصدي…» بعده. */
 private data class Last(val text: String, val at: Long)
 @Volatile private var last: Last? = null

 fun handle(text: String, from: String, s: AppSettings): Deferred<Result> {
  job?.cancel()
  return graph.scope.async(start = CoroutineStart.LAZY) { route(text, from, s) }.also { job = it; it.start() }
 }

 fun stop() { job?.cancel(); job = null; dismiss() }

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

 private suspend fun route(heard: String, from: String, s: AppSettings): Result {
  // أمر تلقائي أو من تطبيق آخر: لا أحد ينتظر ليجيب سؤالاً، ولا يصحح أمراً قبله
  val mine = from == "voice" || from == "text"
  val aloud = from == "voice"
  var said = heard
  if (mine) pending?.let { p ->
   dismiss()
   if (System.currentTimeMillis() - p.at < ANSWER_MS) {
    if (DROP.matches(TextSafety.normalizeArabic(heard).trim())) { val w = if (s.arabic) "تمام، تركتها." else "OK, dropped."; if (aloud) graph.voice.say(w, s); return Result.Quickly(w) }
    if (p.act != null) { if (Clarify.answers(heard, p.q)) return p.act.invoke(heard) }
    else if (Clarify.answers(heard, p.q)) { if (p.q.options.isNotEmpty() && p.q.options == chats(s.arabic)) graph.settings.update { it.copy(chatApp = heard.trim()) }; said = p.q.join(heard.trim()) }
   }
  }
  val fix = if (mine) corrected(said) else null
  val given = if (fix == null) said else fix.text
  fun reply(words: String) { if (aloud) graph.voice.say(words, s) }
  fun fail(why: String): Result { reply(why); return Result.Failed(why) }
  if (given == null) return fail(if (s.arabic) "فهمت أنك تصحح الأمر، لكن لم أعرف أي جزء. قله كاملاً من جديد." else "I can tell you're correcting that, but not which part. Please say the whole command again.")
  var text: String = given

  // ردود لا تحتاج عقلاً تخرج فوراً، حتى والمهمة تعمل
  if (mine) QuickTalk.reply(text, s.arabic, s.assistantName, turn++)?.let { graph.talk.note(text, it); reply(it); return Result.Talked(it) }
  val working = graph.templates.active || graph.agent.state.value.busy
  if (mine && working && QuickTalk.asksStatus(text) && !graph.shifts.ui.value.armed) { val w = doing(s.arabic); reply(w); return Result.Talked(w) }

  Quick.parse(text)?.let { q ->
   val words = graph.quick.run(q, s.arabic)
   remember(text); graph.talk.note(said, words); reply(words)
   return Result.Quickly(words)
  }
  if (mine) {
   graph.auto.learn(text, s.arabic)?.let { graph.talk.note(text, it); reply(it); return Result.Quickly(it) }
   missing(text, s).let { (full, q) -> if (q != null) return ask(q, s, aloud); text = full }
  }
  NoteOrder.of(text)?.let { o -> notes(o, text, s, aloud, ::reply)?.let { return it } }
  SheetOrder.of(text)?.let { o -> return sheet(o, s, aloud, ::reply) }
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
  // أمر جديد والأول ما زال يعمل: لا يُلغى الأول دون أن يعرف
  if (mine && working && fix == null && (graph.templates.active || graph.agent.state.value.busy)) {
   val ar = s.arabic
   return ask(Question((if (ar) "أنا الآن ${doing(true).removePrefix("أنا الآن ").trimEnd('.')}. أوقفها وأبدأ طلبك الجديد؟" else "I'm busy with something. Stop it and start your new request?"), listOf(if (ar) "أوقفها وابدأ" else "Stop and start", if (ar) "كمّل الأولى" else "Keep going")) { it }, s, aloud) { said ->
    if (YES.matches(TextSafety.normalizeArabic(said).lowercase().trim()) || TextSafety.normalizeArabic(said).let { "اوقف" in it || "ابدا" in it || "stop" in it }) {
     if (graph.templates.active) graph.templates.stop(); if (graph.agent.state.value.busy) graph.agent.stop("replaced")
     act(text, from, s, emptyList(), ::reply, ::fail)
    } else { val w = if (ar) "تمام، أكمل." else "OK, carrying on."; reply(w); Result.Quickly(w) }
   }
  }
  return act(text, from, s, fix?.done.orEmpty(), ::reply, ::fail)
 }

 private var turn = 0

 /** ما يعمل عليه الآن، بجملة تقال. */
 private fun doing(ar: Boolean): String {
  val r = graph.templates.run.value
  val name = r.template?.name ?: graph.agent.state.value.plan?.goal
  val step = r.now
  val where = if (r.stages.isNotEmpty() && r.current >= 0) (if (ar) "، في الخطوة ${r.current + 1} من ${r.stages.size}" else ", step ${r.current + 1} of ${r.stages.size}") else ""
  return if (ar) "أنا الآن أعمل على «${name ?: "مهمتك"}»$where" + (step?.let { ": $it" } ?: "") + "." else "I'm working on “${name ?: "your task"}”$where" + (step?.let { ": $it" } ?: "") + "."
 }

 private fun chats(ar: Boolean) = listOf("whatsapp", "telegram", "messages").filter(actions::installed).mapNotNull { k -> Apps.find(k)?.let { if (ar) it.ar else it.en } }

 /** يكمل ما يعرفه بنفسه (تطبيق المراسلة المختار سابقاً)، ويعيد سؤالاً واحداً عما لا يعرفه. */
 private fun missing(text: String, s: AppSettings): Pair<String, Question?> {
  val chats = chats(s.arabic)
  val q = Clarify.gap(text, s.arabic, actions::labelsFor, chats) ?: return text to null
  if (q.options.isNotEmpty() && q.options == chats) chats.firstOrNull { it == s.chatApp }?.let { return q.join(it) to null }
  return text to q
 }

 private fun ask(q: Question, s: AppSettings, aloud: Boolean, act: (suspend (String) -> Result)? = null): Result {
  pending = Pending(q, System.currentTimeMillis(), act); _question.value = q
  if (aloud) graph.voice.say(q.ask + if (q.options.isEmpty() || act != null) "" else " " + q.options.joinToString(if (s.arabic) "، أو " else ", or "), s)
  return Result.Asked(q.ask, q.options)
 }

 /** قراءة الرسائل والرد عليها من إشعاراتها. null: لا إشعار يصلح، فيُكمَل من داخل التطبيق. */
 private suspend fun notes(o: NoteOrder, text: String, s: AppSettings, aloud: Boolean, reply: (String) -> Unit): Result? {
  val ar = s.arabic; val hub = graph.notes
  fun say(words: String): Result { reply(words); return Result.Quickly(words) }
  if (!hub.allowed()) {
   if (o is NoteOrder.Reply) return null
   hub.openAccess(graph.app)
   val why = if (ar) "أحتاج إذن قراءة الإشعارات مرة واحدة. فتحت لك شاشته: فعّل «MIRSAD AI» ثم أعد طلبك." else "I need notification access once. I opened its screen: turn on “MIRSAD AI”, then ask again."
   reply(why); return Result.Failed(why)
  }
  return when (o) {
   is NoteOrder.Read -> {
    val list = hub.book.find(o.app, o.from)
    // المحتوى يُقال ويُعرض ولا يدخل سجل المحادثة
    graph.talk.note(text, if (ar) "قرأت لك ${list.size} من الإشعارات." else "Read you ${list.size} notifications.")
    say(hub.book.say(list, ar))
   }
   is NoteOrder.Reply -> {
    val can = hub.book.find(o.app, o.to).filter { it.canReply }
    val people = can.map { it.who }.distinct()
    when {
     can.isEmpty() -> if (o.to == null) say(if (ar) "لا رسالة في الإشعارات أرد عليها." else "There's no message in the notifications to reply to.") else null
     o.to != null && people.size > 1 -> ask(Question(if (ar) "أي واحد تقصد؟" else "Which one do you mean?", people.take(4)) { it }, s, aloud) { who -> val n = can.firstOrNull { ai.mirsad.agent.People.same(who, it.who) } ?: can.first(); answer(n, o.text, s, aloud, reply) }
     else -> answer(can.first(), o.text, s, aloud, reply)
    }
   }
  }
 }

 private suspend fun answer(n: Note, text: String, s: AppSettings, aloud: Boolean, reply: (String) -> Unit): Result {
  val ar = s.arabic
  if (text.isNotEmpty()) return graph.notes.replyWithHold(n, text, ar).let { reply(it); Result.Quickly(it) }
  val d = graph.notes.draft(n, s) ?: return ask(Question(if (ar) "ماذا أكتب لـ${n.who}؟" else "What should I say to ${n.who}?") { it }, s, aloud) { said -> answer(n, said, s, aloud, reply) }
  return ask(Question(if (ar) "كتبت لـ${n.who}: «$d». أرسلها؟" else "I wrote to ${n.who}: “$d”. Send it?", listOf(if (ar) "أرسلها" else "Send it", if (ar) "لا" else "No")) { it }, s, aloud) { said ->
   if (YES.matches(TextSafety.normalizeArabic(said).lowercase().trim())) graph.notes.replyWithHold(n, d, ar).let { reply(it); Result.Quickly(it) }
   else { val w = if (ar) "تمام، لم أرسلها." else "OK, I didn't send it."; reply(w); Result.Quickly(w) }
  }
 }

 /** حساب بين عمودين في ملف جداول: يفتح الملف نفسه ويكتب فيه، ثم يعرضه. */
 private suspend fun sheet(o: SheetOrder, s: AppSettings, aloud: Boolean, reply: (String) -> Unit, chosen: java.io.File? = null, overwrite: Boolean = false): Result {
  val ar = s.arabic; val files = graph.files
  fun say(w: String): Result { reply(w); return Result.Quickly(w) }
  if (!files.allowed()) {
   files.openAccess(graph.app)
   val why = if (ar) "أحتاج إذن الوصول إلى الملفات مرة واحدة. فتحت لك شاشته: فعّل «MIRSAD AI» ثم أعد طلبك." else "I need file access once. I opened its screen: turn on “MIRSAD AI”, then ask again."
   reply(why); return Result.Failed(why)
  }
  val found = if (chosen != null) listOf(chosen) else files.sheets(o.file)
  val f = when {
   found.isEmpty() -> return say(if (ar) (if (o.file != null) "لم أجد ملف جداول اسمه «${o.file}» في التنزيلات أو المستندات أو ملفات واتساب." else "لم أجد ملف إكسل في التنزيلات أو المستندات أو ملفات واتساب.") else "I couldn't find a spreadsheet in Downloads, Documents or WhatsApp files.")
   // ملف واحد واضح، أو أحدثها بفارق كبير عما قبله
   found.size == 1 || found[0].lastModified() - found[1].lastModified() > 10 * 60_000L -> found[0]
   else -> { val pick = found.take(4); return ask(Question(if (ar) "أي ملف أقصد؟" else "Which file?", pick.map { it.name }) { it }, s, aloud) { said -> sheet(o, s, aloud, reply, pick.firstOrNull { it.name == said.trim() } ?: pick.firstOrNull { TextSafety.normalizeArabic(it.name).contains(TextSafety.normalizeArabic(said.trim())) } ?: pick.first()) } }
  }
  graph.brains.trace.add("sheet: ${o.op} on ${f.extension}")
  return when (val out = files.run(f, o, overwrite)) {
   is SheetOutcome.Done -> {
    val col = ai.mirsad.agent.Sheets.letters(out.out)
    val words = if (ar) "${o.op.ar} العمودين في ${out.rows} ${if (out.rows in 3..10) "صفوف" else "صفاً"}، والنتيجة في العمود $col من «${f.name}». مثلاً: ${out.example}." + (if (out.skipped > 0) " وتركت " + (when (out.skipped) { 1 -> "صفاً واحداً"; 2 -> "صفين"; in 3..10 -> "${out.skipped} صفوف"; else -> "${out.skipped} صفاً" }) + " فيه خانة فارغة أو ليست رقماً." else "")
    else "${o.op.en} the columns in ${out.rows} rows; results are in column $col of “${f.name}”. For example: ${out.example}." + (if (out.skipped > 0) " Skipped ${out.skipped} with an empty or non-number cell." else "")
    files.show(f)
    say(words)
   }
   is SheetOutcome.Occupied -> ask(Question(if (ar) "العمود ${ai.mirsad.agent.Sheets.letters(out.out)} فيه بيانات في ${out.cells.size} من الخانات (${out.cells.take(3).joinToString("، ")}). أكتب فوقها؟" else "Column ${ai.mirsad.agent.Sheets.letters(out.out)} already has data in ${out.cells.size} cells. Write over them?",
    listOf(if (ar) "اكتب فوقها" else "Write over", if (ar) "لا" else "No")) { it }, s, aloud) { said ->
    if (YES.matches(TextSafety.normalizeArabic(said).lowercase().trim()) || TextSafety.normalizeArabic(said).contains("فوق")) sheet(o, s, aloud, reply, f, overwrite = true)
    else say(if (ar) "تمام، لم ألمس الملف." else "OK, I left the file alone.")
   }
   is SheetOutcome.Problem -> say(if (ar) out.ar else out.en)
  }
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
  const val ANSWER_MS = 90_000L
  val DROP = Regex("(?:لا|خلص|خلاص|بطل\\S*|الغ|الغي|الغيها|اترك\\S*|ولا شي|انسي|انس|cancel|never ?mind|no|stop)(?: .{0,12})?")
  val YES = Regex("(?:اه|ايوه|ايوا|نعم|تمام|ماشي|اوكي|ارسل\\S*|ابعث\\S*|ابعت\\S*|yes|ok|okay|send|sure)(?: .{0,16})?")
 }
}
