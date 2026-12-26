package ai.mirsad.models

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import com.google.ai.edge.litertlm.Engine as Inference

/** نتيجة تجربة معالج الرسوميات على هذا الهاتف مع هذا النموذج. */
enum class GpuVerdict { UNTRIED, GOOD, SLOWER, FAILED, CRASHED }

data class GpuReport(val verdict: GpuVerdict = GpuVerdict.UNTRIED, val cpuMs: Long = 0, val gpuMs: Long = 0, val detail: String = "") {
 /** كم مرة أسرع من المعالج. */
 val times: Double get() = if (gpuMs > 0) cpuMs.toDouble() / gpuMs else 0.0
}

/** متى يُعتمد معالج الرسوميات: يجيب جواباً سليماً، وأسرع فعلاً من المعالج. */
object GpuRule {
 const val SYSTEM = "You control a phone. Reply with exactly one JSON line and nothing else: {\"do\":\"tap\",\"id\":<number from SCREEN>}"
 val ask = "GOAL: open Bluetooth\n<screen>\n" + listOf("Search settings", "Network & internet", "Connected devices", "Apps", "Notifications", "Battery", "Storage", "Sound & vibration", "Display", "Bluetooth", "Accessibility", "Security", "Location", "Google", "System").mapIndexed { i, n -> "#${i + 1} LIST_ITEM \"$n\"" }.joinToString("\n") + "\n</screen>"

 /** بعض المعالجات تعمل بلا خطأ وتكتب هراء؛ الجواب المعروف يكشفها. */
 fun sane(reply: String) = Regex("\"id\"\\s*:\\s*10\\b").containsMatchIn(reply)

 fun decide(cpuMs: Long, gpuMs: Long, gpuReply: String?, error: String?): GpuReport = when {
  error != null -> GpuReport(GpuVerdict.FAILED, cpuMs, 0, error.take(160))
  gpuReply == null || !sane(gpuReply) -> GpuReport(GpuVerdict.FAILED, cpuMs, gpuMs, "wrong answer: ${gpuReply.orEmpty().take(60)}")
  // فرق طفيف لا يستحق ذاكرة إضافية
  gpuMs * 10 >= cpuMs * 9 -> GpuReport(GpuVerdict.SLOWER, cpuMs, gpuMs)
  else -> GpuReport(GpuVerdict.GOOD, cpuMs, gpuMs)
 }

 /** أوزان النموذج تسكن ذاكرة الرسوميات ولا يحررها النظام كما يحرر الملف. */
 fun fits(bytes: Long, available: Long) = available > bytes * 6 / 10 + Limits.HEADROOM
}

/** يحفظ حكم كل نموذج على هذا الهاتف، ويعرف إن كان آخر استعمال أسقط التطبيق. */
class GpuStore(private val ctx: Context) {
 private val prefs = ctx.getSharedPreferences("gpu", Context.MODE_PRIVATE)

 /** يتغير المفتاح مع تحديث النظام أو المحرك، فتُعاد التجربة: التعريف الجديد قد يعمل. */
 fun key(path: String): String { val f = File(path); return "${f.parentFile?.name}|${f.length()}|$ENGINE|${Build.FINGERPRINT.hashCode()}" }

 fun get(path: String): GpuReport = prefs.getString(key(path), null)?.split('\u0001')?.let { p ->
  runCatching { GpuReport(GpuVerdict.valueOf(p[0]), p[1].toLong(), p[2].toLong(), p.getOrElse(3) { "" }) }.getOrNull()
 } ?: GpuReport()

 fun put(path: String, r: GpuReport) { prefs.edit().putString(key(path), listOf(r.verdict.name, r.cpuMs, r.gpuMs, r.detail.replace('\u0001', ' ')).joinToString("\u0001")).apply() }

 /** علامة أثناء الاستعمال؛ تبقى مكتوبة إن سقط التطبيق في الكود الأصلي. */
 @android.annotation.SuppressLint("ApplySharedPref")
 fun busy(path: String?) { if (path == null) prefs.edit().remove(BUSY).commit() else prefs.edit().putString(BUSY, path).commit() }

 /** يُستدعى مرة عند بدء التطبيق. */
 fun checkLastCrash() {
  val path = prefs.getString(BUSY, null) ?: return
  busy(null)
  if (Build.VERSION.SDK_INT < 30) return
  val last = runCatching { ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 4).firstOrNull { it.processName == ctx.packageName } }.getOrNull()
  if (last?.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) put(path, GpuReport(GpuVerdict.CRASHED, detail = "native crash"))
 }

 private companion object { const val BUSY = "busy"; const val ENGINE = "litertlm-0.21" }
}

/**
 * تجربة معالج الرسوميات في عملية منفصلة: إن أسقط التعريف الكود الأصلي سقطت هي وحدها وبقي مرصاد.
 * تقيس المعالج والرسوميات بالسؤال نفسه.
 */
class GpuProbeService : Service() {
 private val thread = HandlerThread("gpu-probe").apply { start() }
 private val inbox by lazy {
  Messenger(object : Handler(thread.looper) {
   override fun handleMessage(m: Message) {
    val path = m.data.getString("path") ?: return
    val out = measure(path, m.data.getInt("threads", 2))
    runCatching { m.replyTo?.send(Message.obtain(null, 1).apply { data = Bundle().apply { putString("verdict", out.verdict.name); putLong("cpu", out.cpuMs); putLong("gpu", out.gpuMs); putString("detail", out.detail) } }) }
   }
  })
 }

 private fun once(path: String, backend: Backend): Pair<Long, String> {
  val cache = File(cacheDir, "litertlm").apply { mkdirs() }
  return Inference(EngineConfig(modelPath = path, backend = backend, maxNumTokens = 1024, cacheDir = cache.path)).use { e ->
   e.initialize()
   val at = System.nanoTime()
   val reply = e.createConversation(ConversationConfig(systemInstruction = Contents.of(GpuRule.SYSTEM), samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0))).use { it.sendMessage(GpuRule.ask).toString() }
   (System.nanoTime() - at) / 1_000_000 to reply
  }
 }

 private fun measure(path: String, threads: Int): GpuReport {
  // الرسوميات أولاً: إن لم تعمل فلا داعي لقياس المعالج
  val gpu = try { once(path, Backend.GPU()) } catch (t: Throwable) { return GpuRule.decide(0, 0, null, (t.message ?: t.javaClass.simpleName).lineSequence().first()) }
  if (!GpuRule.sane(gpu.second)) return GpuRule.decide(0, gpu.first, gpu.second, null)
  val cpu = try { once(path, Backend.CPU(threads)) } catch (t: Throwable) { return GpuReport(GpuVerdict.GOOD, 0, gpu.first) }
  return GpuRule.decide(cpu.first, gpu.first, gpu.second, null)
 }

 override fun onBind(intent: Intent?): IBinder = inbox.binder
 // النموذج في ذاكرة هذه العملية؛ تنتهي معه
 override fun onUnbind(intent: Intent?): Boolean { stopSelf(); android.os.Process.killProcess(android.os.Process.myPid()); return false }

 companion object { const val PROCESS = ":probe" }
}

class GpuProbe(private val ctx: Context, private val store: GpuStore) {
 private val _running = MutableStateFlow(false)
 val running: StateFlow<Boolean> = _running
 @Volatile private var stop: CompletableDeferred<GpuReport?>? = null

 /** أمر وصل أثناء التجربة: الذاكرة لا تتسع لنموذجين، فتُترك التجربة لوقت آخر. */
 fun cancel() { stop?.complete(null) }

 /** يجرّب ويحفظ الحكم. null إن قوطع أو لم تتسع الذاكرة، فيُعاد لاحقاً. */
 suspend fun run(path: String, threads: Int): GpuReport? {
  if (_running.value) return null
  val am = ctx.getSystemService(ActivityManager::class.java)
  val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
  if (mem.lowMemory || !GpuRule.fits(File(path).length(), mem.availMem)) return null
  _running.value = true
  val done = CompletableDeferred<GpuReport?>(); stop = done
  val answer = Messenger(Handler(Looper.getMainLooper()) { m ->
   val b = m.data; done.complete(GpuReport(GpuVerdict.valueOf(b.getString("verdict")!!), b.getLong("cpu"), b.getLong("gpu"), b.getString("detail").orEmpty())); true
  })
  val link = object : ServiceConnection {
   override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
    runCatching { Messenger(b).send(Message.obtain(null, 0).apply { replyTo = answer; data = Bundle().apply { putString("path", path); putInt("threads", threads) } }) }.onFailure { done.complete(null) }
   }
   override fun onServiceDisconnected(n: ComponentName?) { done.complete(GpuReport(GpuVerdict.CRASHED, detail = "probe process died")) }
  }
  try {
   if (!ctx.bindService(Intent(ctx, GpuProbeService::class.java), link, Context.BIND_AUTO_CREATE)) return null
   // تجميع برامج الرسوميات أول مرة قد يطول
   val r = withTimeoutOrNull(4 * 60_000L) { done.await() ?: return@withTimeoutOrNull GpuReport() } ?: GpuReport(GpuVerdict.FAILED, detail = "no answer in 4 minutes")
   if (r.verdict == GpuVerdict.UNTRIED) return null
   store.put(path, r)
   return r
  } finally { runCatching { ctx.unbindService(link) }; stop = null; _running.value = false }
 }
}
