package ai.mirsad

import ai.mirsad.agent.AgentPhase
import ai.mirsad.tools.Risk
import ai.mirsad.voice.EnergyVad
import ai.mirsad.voice.WakeMatcher
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * خدمة التنبيه بالصوت: خدمة أمامية من نوع ميكروفون بإشعار دائم، تقطّع الكلام بكاشف الطاقة
 * وتفرّغه بـ Whisper محلياً ثم تطابق العبارة. تتوقف مؤقتاً عند إطفاء الشاشة أو أثناء استماع التطبيق.
 * لا يُحفظ أي صوت.
 */
class WakeService : Service() {
 private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
 private var loop: Job? = null
 private val screenOn = MutableStateFlow(true)
 private val receiver = object : BroadcastReceiver() {
  override fun onReceive(c: Context?, i: Intent?) { screenOn.value = i?.action != Intent.ACTION_SCREEN_OFF }
 }
 private val graph get() = (application as MirsadApp).graph

 override fun onBind(intent: Intent?): IBinder? = null

 override fun onCreate() {
  super.onCreate()
  val f = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }
  if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_NOT_EXPORTED) else registerReceiver(receiver, f)
  screenOn.value = getSystemService(PowerManager::class.java)?.isInteractive != false
 }

 override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
  // زر «أوقف مرصاد» في الإشعار: لا يسمع ولا ينفذ شيئاً وحده حتى يشغّله صاحبه
  // أندرويد يغلق التطبيق كله إن بدأت الخدمة ولم تُظهر إشعارها، فالإشعار أولاً ثم الفحص
  val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
  val n = notification(listening = true)
  try {
   if (Build.VERSION.SDK_INT >= 30 && mic) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(ID, n)
  } catch (e: RuntimeException) { WakeStatus.state.value = if (mic) WakeStatus.Kind.FAILED else WakeStatus.Kind.NO_MIC; quit(); return START_NOT_STICKY }
  if (intent?.action == ACTION_STOP) { scope.launch { graph.sleep(true) }; quit(); return START_NOT_STICKY }
  // لا توقف صامت: السبب يظهر في الرئيسية وشاشة الصوت مع زر الإصلاح
  if (!mic) { WakeStatus.state.value = WakeStatus.Kind.NO_MIC; quit(); return START_NOT_STICKY }
  if (!graph.voice.whisper.available()) { WakeStatus.state.value = WakeStatus.Kind.NO_MODEL; quit(); return START_NOT_STICKY }
  if (loop?.isActive != true) loop = scope.launch { run() }
  WakeStatus.state.value = WakeStatus.Kind.LISTENING
  _running.value = true
  return START_NOT_STICKY
 }

 private fun quit() {
  if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
  stopSelf()
 }

 private suspend fun run() {
  val hub = graph.voice
  while (scope.isActive) {
   if (hub.listening.value) { hub.listening.first { !it }; delay(400); continue }
   // المحادثة اللحظية تملك الميكروفون؛ يعود للسماع حين تنتهي
   if (graph.live.active.value) { graph.live.active.first { !it }; delay(600); continue }
   if (hub.speaking.value) { hub.quiet(); continue }
   val s = graph.settings.settings.first()
   if (!s.wakeEnabled || s.asleep) { WakeStatus.state.value = WakeStatus.Kind.OFF; stopSelf(); return }
   val heard = capture() ?: continue
   if (heard.isBlank()) continue
   if (busy() && StopWords.matches(heard, s.assistantName)) { withContext(Dispatchers.Main) { graph.stopAll("voice stop") }; hub.say(if (s.arabic) "أوقفت المهمة." else "Task stopped.", s); continue }
   WakeStatus.heard.value = heard.trim().take(80)
   val rest = WakeMatcher.match(heard, s.wakePhrase, s.assistantName, s.wakeSensitivity, s.wakeLearned) ?: continue
   if (StopWords.matches(rest, s.assistantName)) { withContext(Dispatchers.Main) { graph.stopAll("voice stop") }; continue }
   WakeStatus.state.value = WakeStatus.Kind.HEARD
   // مع مفتاح لحظي: النداء يفتح المحادثة السحابية فوراً ومعها ما قاله بعد الاسم
   if (graph.live.ready(s)) {
    graph.live.start(s, rest.trim().ifBlank { if (s.arabic) "(ناداك صاحبك باسمك الآن. رد بكلمة قصيرة جداً مثل: نعم؟)" else "(The owner just called you. Reply with one short word like: Yes?)" })
    continue
   }
   val command = rest.ifBlank {
    hub.say(if (s.arabic) "نعم؟" else "Yes?", s); hub.quiet()
    capture(called = true).orEmpty()
   }.trim()
   WakeStatus.state.value = WakeStatus.Kind.LISTENING
   if (command.isBlank()) { hub.say(if (s.arabic) "لم أسمع شيئاً، نادني متى شئت." else "I didn't catch that. Call me anytime.", s); continue }
   var again = handle(command, s)
   // بعد الرد يبقى سامعاً قليلاً، فيكمل صاحبه الحديث دون أن يناديه من جديد
   var turns = 0
   while (again && turns++ < MAX_TURNS) {
    hub.speaking.first { !it }; delay(300)
    val more = capture(6_000, called = true).orEmpty().trim()
    if (more.isBlank() || StopWords.matches(more, s.assistantName)) break
    again = handle(WakeMatcher.match(more, s.wakePhrase, s.assistantName, s.wakeSensitivity, s.wakeLearned)?.ifBlank { more } ?: more, s)
   }
  }
 }

 /** مقطع كلام واحد مُفرَّغ، ويُلغى فوراً إذا بدأ التطبيق الاستماع بنفسه أو تكلم مرصاد. */
 private suspend fun capture(waitMs: Long = 20_000, called: Boolean = false): String? {
  val hub = graph.voice
  val s = graph.settings.settings.first()
  var result: String? = null
  val job = scope.launch {
   graph.desk.listening()
   result = hub.whisper.live(s.speechLocale, maxMs = 8_000, waitMs = waitMs, vad = hub.whisper.makeVad { EnergyVad(sensitivity = 2.2f + (s.wakeSensitivity - 0.55f) * 3f) }) { part, _ ->
    // قبل النداء باسمه لا يُنفَّذ شيء مما يُسمع في الغرفة
    (if (called) part else WakeMatcher.match(part, s.wakePhrase, s.assistantName, s.wakeSensitivity, s.wakeLearned))?.let { graph.desk.early(it, s) }
   }
  }
  val guard = scope.launch { merge(hub.listening, hub.speaking, graph.live.active).first { it }; job.cancel() }
  job.join(); guard.cancel()
  return result
 }

 /** يسلّم الكلام للمدخل الموحد؛ true إن كان الرد كلاماً انتهى فقد يكمل صاحبه بلا نداء. المهمة الطويلة لا تُنتظر كي يبقى سامعاً لكلمة «توقف». */
 private suspend fun handle(command: String, s: ai.mirsad.memory.AppSettings): Boolean {
  val answer = graph.desk.handle(command, "voice", s)
  while (!answer.isCompleted && !busy()) delay(100)
  if (!answer.isCompleted) return false
  val r = try { answer.await() } catch (e: kotlinx.coroutines.CancellationException) { return false }
  if (r == Desk.Result.Review) planReady(s.arabic)
  return r is Desk.Result.Talked || r is Desk.Result.Quickly || r is Desk.Result.Asked
 }

 private fun busy() = graph.agent.state.value.phase in BUSY || graph.templates.active

 private fun planReady(ar: Boolean) {
  val nm = getSystemService(NotificationManager::class.java) ?: return
  val open = PendingIntent.getActivity(this, 11, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
  nm.notify(ID + 1, Notification.Builder(this, channel(nm)).setSmallIcon(R.drawable.ic_notification)
   .setContentTitle(if (ar) "الخطة جاهزة للمراجعة" else "Plan ready to review")
   .setContentText(if (ar) "افتح مرصاد لتراجع الخطوات وتشغّلها" else "Open Mirsad to review and run the steps")
   .setContentIntent(open).setAutoCancel(true).build())
 }

 private fun channel(nm: NotificationManager): String {
  nm.createNotificationChannel(NotificationChannel(CHANNEL, "Mirsad wake", NotificationManager.IMPORTANCE_LOW))
  return CHANNEL
 }

 private fun notification(listening: Boolean): Notification {
  val nm = getSystemService(NotificationManager::class.java)!!
  val ar = java.util.Locale.getDefault().language == "ar"
  val stop = PendingIntent.getService(this, 12, Intent(this, WakeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
  val open = PendingIntent.getActivity(this, 13, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
  return Notification.Builder(this, channel(nm)).setSmallIcon(R.drawable.ic_notification).setOngoing(listening)
   .setContentTitle(if (ar) "مرصاد يستمع لعبارة التنبيه" else "Mirsad is listening for the wake phrase")
   .setContentText(if (ar) "يُعالج الصوت على الجهاز ولا يُحفظ" else "Audio is processed on the device and never stored")
   .setContentIntent(open)
   .addAction(Notification.Action.Builder(null, if (ar) "أوقف مرصاد" else "Turn Mirsad off", stop).build())
   .build()
 }

 override fun onDestroy() {
  _running.value = false
  if (WakeStatus.state.value == WakeStatus.Kind.LISTENING || WakeStatus.state.value == WakeStatus.Kind.HEARD) WakeStatus.state.value = WakeStatus.Kind.OFF
  runCatching { unregisterReceiver(receiver) }
  scope.cancel()
  super.onDestroy()
 }

 companion object {
  private val BUSY = setOf(AgentPhase.PLANNING, AgentPhase.WAITING_PERMISSION, AgentPhase.OBSERVING, AgentPhase.VALIDATING, AgentPhase.EXECUTING, AgentPhase.VERIFYING, AgentPhase.RECOVERING)
  private const val ID = 4207
  /** أقصى جمل متتابعة بلا نداء، كي لا يحادث التلفاز. */
  private const val MAX_TURNS = 8
  private const val CHANNEL = "mirsad.wake"
  private const val ACTION_STOP = "ai.mirsad.wake.STOP"
  private val _running = MutableStateFlow(false)
  val running: StateFlow<Boolean> = _running

  /** يُستدعى والتطبيق في الواجهة فقط، لأن خدمة الميكروفون لا يجوز بدؤها من الخلفية. */
  fun syncFromForeground(ctx: Context) {
   val graph = (ctx.applicationContext as MirsadApp).graph
   graph.scope.launch {
    val s = graph.settings.settings.first()
    withContext(Dispatchers.Main) {
     // لا تُبدأ الخدمة إلا وهي قادرة على السماع؛ وإلا يظهر السبب في الرئيسية دون إغلاق التطبيق
     val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
     if (s.wakeEnabled && !s.asleep && !mic) WakeStatus.state.value = WakeStatus.Kind.NO_MIC
     else if (s.wakeEnabled && !s.asleep && !graph.voice.whisper.available()) WakeStatus.state.value = WakeStatus.Kind.NO_MODEL
     else if (s.wakeEnabled && !s.asleep) runCatching { ctx.startForegroundService(Intent(ctx, WakeService::class.java)) }
     else if (_running.value) ctx.stopService(Intent(ctx, WakeService::class.java))
    }
   }
  }
 }
}

/** حالة عبارة التنبيه كما يراها المستخدم، مع سبب التوقف إن توقفت. */
object WakeStatus {
 enum class Kind { OFF, LISTENING, HEARD, NO_MIC, NO_MODEL, FAILED }
 val state = kotlinx.coroutines.flow.MutableStateFlow(Kind.OFF)
 /** آخر ما كتبه Whisper مما سمعه، ليرى صاحبه كيف يُسمع اسمه. */
 val heard = kotlinx.coroutines.flow.MutableStateFlow("")
}
