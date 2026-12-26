package ai.mirsad.models

import ai.mirsad.ai.TextModel
import android.app.ActivityManager
import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.Engine as Inference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

/** سبب فشل المحرك المحلي، تعرضه الواجهة بلغة مفهومة. */
enum class EngineProblem { MEMORY, MISSING, DEVICE, OPEN, SLOW, OTHER }

class EngineException(val problem: EngineProblem, val detail: String = "", cause: Throwable? = null) : Exception("$problem $detail", cause)

data class EngineStatus(val loaded: String? = null, val lastLatencyMs: Long? = null, val busy: Boolean = false, val problem: EngineProblem? = null, val detail: String = "", val gpu: Boolean = false)

/**
 * محرك LiteRT-LM على معالج الرسوميات حين تثبت التجربة أنه أسرع وسليم، وإلا على المعالج: يُحمَّل عند الحاجة، ويُفرَّغ بعد دقيقة خمول أو عند ضغط الذاكرة،
 * ولا يعمل نموذجان معاً. الإلغاء يوقف التوليد فوراً.
 */
class LocalEngine(private val ctx: Context, private val scope: CoroutineScope) : TextModel {
 private val lock = Mutex()
 private var engine: Inference? = null
 private var loadedPath: String? = null
 private var idle: Job? = null
 /** المحادثة الجارية تبقى مفتوحة فلا يعيد النموذج قراءة ما سبق مع كل جملة. */
 private var talk: Conversation? = null
 private var talkKey: String? = null
 private var talkChars = 0
 private val _status = MutableStateFlow(EngineStatus())
 val status: StateFlow<EngineStatus> = _status
 @Volatile var activePath: String? = null
 @Volatile var lowMemory: Boolean = false
 /** إذن صاحب الهاتف باستعمال معالج الرسوميات. */
 @Volatile var gpuAllowed: Boolean = true
 val gpuStore = GpuStore(ctx)
 val probe = GpuProbe(ctx, gpuStore)
 private var onGpu = false

 fun threads() = if (lowMemory) 2 else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

 /** يجرّب الرسوميات لهذا النموذج إن لم يُجرَّب، والمحرك فارغ لا يعمل. */
 suspend fun tryGpu(path: String): GpuReport? {
  if (!gpuAllowed || lowMemory || !File(path).isFile || gpuStore.get(path).verdict != GpuVerdict.UNTRIED) return null
  lock.withLock { unloadNow() }
  return probe.run(path, threads()).also { r -> if (r?.verdict == GpuVerdict.GOOD) unload() }
 }

 fun memory(): ActivityManager.MemoryInfo = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }

 private fun ensureLoaded(path: String): Inference {
  engine?.let { if (loadedPath == path) return it }
  unloadNow()
  val f = File(path)
  if (!f.isFile || f.length() == 0L) throw EngineException(EngineProblem.MISSING)
  val am = ctx.getSystemService(ActivityManager::class.java)
  val mem = memory()
  if (mem.lowMemory || !Limits.fits(f.length(), mem.availMem, am?.isLowRamDevice == true))
   throw EngineException(EngineProblem.MEMORY, "${mem.availMem / Limits.MiB}/${Limits.needed(f.length()) / Limits.MiB}")
  if (!android.os.Process.is64Bit()) throw EngineException(EngineProblem.DEVICE)
  val cache = File(ctx.cacheDir, "litertlm").apply { mkdirs() }
  fun open(backend: Backend): Inference {
   val e = Inference(EngineConfig(modelPath = path, backend = backend, maxNumTokens = if (lowMemory) 2048 else 4096, cacheDir = cache.path))
   try { e.initialize() } catch (t: Throwable) { runCatching { e.close() }; throw t }
   return e
  }
  val fast = if (!gpuAllowed || lowMemory || gpuStore.get(path).verdict != GpuVerdict.GOOD || !GpuRule.fits(f.length(), mem.availMem)) null
  else try { gpuStore.busy(path); open(Backend.GPU()) } catch (t: Throwable) { gpuFailed(path, t); null }
  onGpu = fast != null
  val e = fast ?: try { open(Backend.CPU(threads())) } catch (t: Throwable) { throw EngineException(EngineProblem.OPEN, t.message.orEmpty().lineSequence().firstOrNull().orEmpty().take(120), t) }
  engine = e; loadedPath = path
  _status.value = _status.value.copy(loaded = f.parentFile?.name ?: f.name, problem = null, gpu = onGpu)
  return e
 }

 private fun gpuFailed(path: String, t: Throwable) { gpuStore.busy(null); gpuStore.put(path, GpuReport(GpuVerdict.FAILED, detail = (t.message ?: t.javaClass.simpleName).lineSequence().first().take(160))) }

 override suspend fun generate(system: String, user: String): String = session(60_000) { e ->
  // المحرك يخدم محادثة واحدة في كل وقت
  closeTalk()
  val out = StringBuilder()
  e.createConversation(ConversationConfig(systemInstruction = Contents.of(system), samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0))).use { conv ->
   collect(conv, user, 6000) { out.append(it) }
  }
  out.toString()
 }

 /**
  * رد في محادثة: يصل مقطعاً مقطعاً عبر [onText] ويُعاد كاملاً. [key] يعرّف حالة المحادثة قبل هذه الجملة، و[next] بعدها؛
  * إن طابقت المفتوحة أُكملت فوراً، وإلا تُبنى من [history] (صاحبه؟ ثم النص).
  */
 suspend fun chat(system: String, history: List<Pair<Boolean, String>>, user: String, key: String, next: (String) -> String, onText: suspend (String) -> Unit): String = session(150_000) { e ->
  val conv = talk?.takeIf { talkKey == key && it.isAlive && talkChars + user.length < MAX_TALK } ?: run {
   closeTalk()
   e.createConversation(ConversationConfig(
    systemInstruction = Contents.of(system),
    initialMessages = history.map { (mine, text) -> if (mine) Message.user(text) else Message.model(text) },
    samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.4),
   )).also { talk = it; talkChars = history.sumOf { h -> h.second.length } }
  }
  talkKey = null
  val out = StringBuilder()
  try { collect(conv, user, 4000) { out.append(it); onText(it) } } catch (t: Throwable) { closeTalk(); throw t }
  talkKey = next(out.toString()); talkChars += user.length + out.length
  out.toString()
 }

 /** يفتح النموذج مسبقاً حين يبدأ صاحبه الكتابة أو الكلام، فيكون جاهزاً عند الإرسال. */
 suspend fun prewarm() { if (engine == null && activePath != null) runCatching { session(60_000) { } } }

 fun endTalk() { scope.launch { lock.withLock { closeTalk() } } }

 private fun closeTalk() { runCatching { talk?.close() }; talk = null; talkKey = null }

 private suspend fun collect(conv: Conversation, user: String, max: Int, each: suspend (String) -> Unit) {
  var n = 0
  try {
   withTimeout(120_000) {
    conv.sendMessageAsync(user).collect { chunk -> val c = chunk.toString(); n += c.length; each(c); if (n > max) throw TooLong() }
   }
  } catch (t: Throwable) {
   runCatching { conv.cancelProcess() }
   // رد طويل يُقبل حتى حده، والانقطاع بعد بداية الرد يسلّم ما وصل
   if (n == 0 || t is kotlinx.coroutines.CancellationException) throw t
  }
 }

 private class TooLong : Exception()

 private companion object {
  /** حروف المحادثة المفتوحة قبل أن تُبنى من جديد بآخرها، فلا تمتلئ نافذة النموذج. */
  const val MAX_TALK = 5_500
 }

 private suspend fun <T> session(keepMs: Long, block: suspend (Inference) -> T): T = withContext(Dispatchers.Default) {
  val path = activePath ?: throw EngineException(EngineProblem.MISSING)
  probe.cancel()
  lock.withLock {
   idle?.cancel()
   _status.value = _status.value.copy(busy = true)
   val started = System.nanoTime()
   try {
    val out = try { val e = ensureLoaded(path); if (onGpu) gpuStore.busy(path); block(e) } catch (t: Exception) {
     // تعثّر معالج الرسوميات أثناء العمل: يُترك نهائياً ويُعاد السؤال نفسه على المعالج
     if (!onGpu || t is kotlinx.coroutines.CancellationException || t is EngineException) throw t
     gpuFailed(path, t); unloadNow(); block(ensureLoaded(path))
    }
    ensureActive()
    _status.value = _status.value.copy(lastLatencyMs = (System.nanoTime() - started) / 1_000_000, problem = null)
    out
   } catch (t: Throwable) {
    val known = t as? EngineException
    if (t is kotlinx.coroutines.TimeoutCancellationException) _status.value = _status.value.copy(problem = EngineProblem.SLOW, detail = "")
    else if (t !is kotlinx.coroutines.CancellationException) _status.value = _status.value.copy(problem = known?.problem ?: EngineProblem.OTHER, detail = known?.detail ?: t.javaClass.simpleName)
    if (t is OutOfMemoryError) unloadNow()
    throw t
   } finally {
    if (onGpu) gpuStore.busy(null)
    _status.value = _status.value.copy(busy = false)
    idle = scope.launch { delay(if (lowMemory) 5_000 else keepMs); lock.withLock { unloadNow() } }
   }
  }
 }

 private fun unloadNow() {
  closeTalk()
  runCatching { engine?.close() }
  engine = null; loadedPath = null; onGpu = false
  _status.value = _status.value.copy(loaded = null, gpu = false)
 }

 /** يفرغ النموذج بعد أن ينهي ما بيده؛ إغلاقه أثناء التوليد يُسقط التطبيق. */
 fun unload() { scope.launch { lock.withLock { unloadNow() } } }

 /** يُستدعى من onTrimMemory: يفرغ النموذج فوراً عند ضغط الذاكرة إن لم يكن يعمل. */
 fun onMemoryPressure() { if (lock.tryLock()) try { unloadNow() } finally { lock.unlock() } }
}
