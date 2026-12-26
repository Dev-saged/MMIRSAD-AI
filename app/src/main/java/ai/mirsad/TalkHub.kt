package ai.mirsad

import ai.mirsad.agent.Talk
import ai.mirsad.agent.TalkLine
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.MemoryType
import ai.mirsad.security.Keys
import ai.mirsad.security.SecretBox
import android.app.Application
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar

/** ما يُرى من المحادثة: ما قيل، وما يُكتب الآن. */
data class TalkState(val lines: List<TalkLine> = emptyList(), val writing: String? = null, val thinking: Boolean = false, val saved: String? = null)

/**
 * المحادثة الحرة. النموذج المحلي يرد أولاً، ومزودك يراجع رده حين يوجد إنترنت، ويرد عنه إن لم يكن محلي أو عجز.
 * تُحفظ على الهاتف مشفّرة ما دام سجل المهام مفعّلاً.
 */
class TalkHub(private val app: Application, private val graph: AppGraph) {
 sealed interface Reply {
  data class Said(val text: String) : Reply
  /** الكلام طلب فعل على الهاتف. */
  data object Order : Reply
  data class Failed(val why: String) : Reply
  /** لا مزود متاح ولا نموذج محلي. */
  data object NoBrain : Reply
 }

 private val _state = MutableStateFlow(TalkState())
 val state: StateFlow<TalkState> = _state
 private val lock = Mutex()
 private val file = File(app.noBackupFilesDir, "talk.bin")
 private val box = SecretBox(Keys.HISTORY)
 private val codec = ListSerializer(TalkLine.serializer())
 @Volatile private var restored = false

 private suspend fun restore() = withContext(Dispatchers.IO) {
  if (restored) return@withContext
  restored = true
  if (_state.value.lines.isNotEmpty() || !file.isFile) return@withContext
  runCatching { Json.decodeFromString(codec, String(box.open(file.readText(), "talk"))) }.onSuccess { old -> _state.value = _state.value.copy(lines = old) }
 }

 fun load() { graph.scope.launch { lock.withLock { restore() } } }

 private suspend fun keep(vararg add: TalkLine) {
  _state.value = _state.value.copy(lines = (_state.value.lines + add).takeLast(80))
  if (graph.settings.settings.first().historyEnabled) withContext(Dispatchers.IO) { runCatching { file.writeText(box.seal(Json.encodeToString(codec, _state.value.lines).toByteArray(), "talk")) } }
  else file.delete()
 }

 fun clear() { graph.scope.launch { lock.withLock { _state.value = TalkState(); file.delete(); graph.engine.endTalk() } } }

 fun undoSaved() { graph.scope.launch { runCatching { graph.keeper.undo() }; _state.value = _state.value.copy(saved = null) } }

 /** يسجل أمراً ونتيجته في المحادثة ليبقى السياق متصلاً. */
 suspend fun note(user: String, reply: String) = lock.withLock { restore(); keep(TalkLine(true, user, System.currentTimeMillis()), TalkLine(false, reply, System.currentTimeMillis())) }

 private suspend fun about(s: AppSettings, online: Boolean): Talk.About {
  val c = Calendar.getInstance()
  val useful = setOf(MemoryType.PREFERENCE, MemoryType.FACT, MemoryType.ROUTINE)
  val facts = runCatching { graph.memory.items.first().filter { it.type in useful }.sortedWith(compareByDescending<ai.mirsad.memory.MemoryItem> { it.pinned }.thenByDescending { it.updatedAt }).take(14).map { ai.mirsad.agent.Facts.line(it.label, it.value) } }.getOrDefault(emptyList())
  return Talk.About(s.assistantName, ai.mirsad.ui.BrandConfig.MAKER, graph.quick.today(s.arabic) + (if (s.arabic) "، الساعة " else ", ") + graph.quick.clock(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), s.arabic), graph.quick.batteryLevel(), facts, online, s.arabic)
 }

 /** [aloud] ينطق الرد جملة جملة وهو يُكتب. */
 suspend fun ask(text: String, s: AppSettings, aloud: Boolean): Reply = lock.withLock {
  restore()
  val cloud = s.aiMode != AiMode.LOCAL && graph.voice.online() && graph.providers.enabled().isNotEmpty()
  val local = s.aiMode != AiMode.CLOUD && graph.planner.prepareEngine(s)
  if (!cloud && !local) return@withLock Reply.NoBrain
  val before = _state.value.lines
  val mine = TalkLine(true, text.trim(), System.currentTimeMillis())
  _state.value = _state.value.copy(lines = before + mine, thinking = true, writing = null, saved = null)
  val spoken = Channel<String>(Channel.UNLIMITED)
  var speaking = false
  fun voice(part: String) { if (aloud) { if (!speaking) { speaking = true; graph.voice.sayAsWritten(spoken.receiveAsFlow(), s) }; spoken.trySend(part) } }
  try {
   val past = Talk.recent(before)
   fun sayAll(whole: String) { if (!Talk.isDo(whole)) { val cut = Talk.Sentences(); (cut.add(whole) + listOfNotNull(cut.rest())).forEach(::voice) } }
   // الرد الذي سيراجَع يُكتب أمامه فوراً ويُنطق بعد المراجعة، فلا يسمع خطأً ثم تصحيحه
   val check = local && graph.brains.reviews(s)
   val mineFirst = if (!local) null else try {
    val cut = Talk.Sentences(); val out = StringBuilder(); var held = true
    val known = about(s, false)
    graph.engine.chat(Talk.system(known), past.map { it.mine to it.text }, Talk.withFacts(text, known.facts), key(past), { reply -> key(Talk.recent(before + mine + TalkLine(false, Talk.clean(reply)))) }) { piece ->
     out.append(piece)
     if (held && Talk.mightBeDo(out.toString())) return@chat
     val fresh = if (held) out.toString() else piece
     held = false
     _state.value = _state.value.copy(thinking = false, writing = Talk.clean(out.toString()))
     if (!check) cut.add(fresh).forEach(::voice)
    }.also { whole -> if (!check && !Talk.isDo(whole)) cut.rest()?.let(::voice) }
   } catch (e: Exception) { if (!cloud || e is CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e; null }
   val raw = when {
    mineFirst != null && mineFirst.isNotBlank() -> if (!check) mineFirst else graph.brains.reviewed(s, "talk", Talk.system(about(s, true)), Talk.transcript(past, text), mineFirst, 900).also(::sayAll)
    cloud -> cloudComplete(graph, Talk.system(about(s, true)), Talk.transcript(past, text), 900)?.also(::sayAll)
    else -> null
   }
   val reply = raw?.let(Talk::clean).orEmpty()
   when {
    raw != null && Talk.isDo(raw) -> { graph.engine.endTalk(); _state.value = _state.value.copy(lines = before); Reply.Order }
    reply.isBlank() -> { _state.value = _state.value.copy(lines = before); Reply.Failed(why(s, local)) }
    else -> { _state.value = _state.value.copy(lines = before); keep(mine, TalkLine(false, reply, System.currentTimeMillis())); runCatching { graph.keeper.learn(text, s) }.getOrNull()?.let { _state.value = _state.value.copy(saved = it) }; Reply.Said(reply) }
   }
  } catch (e: CancellationException) {
   // ما كُتب قبل الإيقاف يبقى ظاهراً، ومهلة المحرك فشل له سبب لا إيقاف
   val partial = _state.value.writing
   _state.value = _state.value.copy(lines = before)
   if (e is kotlinx.coroutines.TimeoutCancellationException) Reply.Failed(why(s, local))
   else { if (!partial.isNullOrBlank()) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { keep(mine, TalkLine(false, "$partial…", System.currentTimeMillis())) }; throw e }
  } catch (e: Exception) {
   _state.value = _state.value.copy(lines = before)
   Reply.Failed(why(s, local))
  } finally {
   spoken.close()
   _state.value = _state.value.copy(thinking = false, writing = null)
  }
 }

 private fun key(lines: List<TalkLine>) = lines.joinToString("\u0001") { (if (it.mine) "u" else "m") + it.text }.hashCode().toString()

 private fun why(s: AppSettings, local: Boolean): String {
  val st = graph.engine.status.value
  return st.problem?.takeIf { local }?.let { ai.mirsad.feature.models.engineProblem(it, st.detail, s.arabic) } ?: if (s.arabic) "لم يصلني رد من المزود. جرّب مرة أخرى." else "The provider didn't answer. Try again."
 }
}
