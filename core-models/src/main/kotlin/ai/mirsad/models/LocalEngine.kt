package ai.mirsad.models

import ai.mirsad.ai.TextModel
import android.app.ActivityManager
import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EngineConfig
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

data class EngineStatus(val loaded: String? = null, val lastLatencyMs: Long? = null, val busy: Boolean = false, val error: String? = null)

/**
 * محرك LiteRT-LM على المعالج: يُحمَّل عند الحاجة، ويُفرَّغ بعد دقيقة خمول أو عند ضغط الذاكرة،
 * ولا يعمل نموذجان معاً. الإلغاء يوقف التوليد فوراً.
 */
class LocalEngine(private val ctx: Context, private val scope: CoroutineScope) : TextModel {
 private val lock = Mutex()
 private var engine: Inference? = null
 private var loadedPath: String? = null
 private var idle: Job? = null
 private val _status = MutableStateFlow(EngineStatus())
 val status: StateFlow<EngineStatus> = _status
 @Volatile var activePath: String? = null
 @Volatile var lowMemory: Boolean = false

 fun memory(): ActivityManager.MemoryInfo = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(it) }

 private fun ensureLoaded(path: String): Inference {
  engine?.let { if (loadedPath == path) return it }
  unloadNow()
  val f = File(path)
  require(f.isFile && f.length() > 0) { "model missing" }
  val am = ctx.getSystemService(ActivityManager::class.java)
  val mem = memory()
  require(!mem.lowMemory && Limits.fits(f.length(), mem.availMem, am?.isLowRamDevice == true)) { "not enough memory" }
  require(android.os.Process.is64Bit()) { "64-bit required" }
  val cfg = EngineConfig(modelPath = path, backend = Backend.CPU(if (lowMemory) 1 else 2), maxNumTokens = if (lowMemory) 1024 else 4096)
  val e = Inference(cfg)
  e.initialize()
  engine = e; loadedPath = path
  _status.value = _status.value.copy(loaded = f.parentFile?.name ?: f.name, error = null)
  return e
 }

 override suspend fun generate(system: String, user: String): String = withContext(Dispatchers.Default) {
  val path = activePath ?: throw IllegalStateException("no local model")
  lock.withLock {
   idle?.cancel()
   _status.value = _status.value.copy(busy = true)
   val started = System.nanoTime()
   try {
    val e = ensureLoaded(path)
    val out = StringBuilder()
    e.createConversation().use { conv ->
     try {
      withTimeout(60_000) {
       conv.sendMessageAsync("$system\n\n$user").collect { chunk -> out.append(chunk.toString()); if (out.length > 6000) throw IllegalStateException("too long") }
      }
     } catch (t: Throwable) { runCatching { conv.cancelProcess() }; if (out.isEmpty() || t is kotlinx.coroutines.CancellationException) throw t }
    }
    ensureActive()
    _status.value = _status.value.copy(lastLatencyMs = (System.nanoTime() - started) / 1_000_000, error = null)
    out.toString()
   } catch (t: Throwable) {
    _status.value = _status.value.copy(error = t.javaClass.simpleName)
    if (t is OutOfMemoryError) unloadNow()
    throw t
   } finally {
    _status.value = _status.value.copy(busy = false)
    idle = scope.launch { delay(if (lowMemory) 5_000 else 60_000); lock.withLock { unloadNow() } }
   }
  }
 }

 fun unloadNow() {
  runCatching { engine?.close() }
  engine = null; loadedPath = null
  _status.value = _status.value.copy(loaded = null)
 }

 /** يُستدعى من onTrimMemory: يفرغ النموذج فوراً عند ضغط الذاكرة. */
 fun onMemoryPressure() { if (!_status.value.busy) unloadNow() }
}
