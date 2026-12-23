package ai.mirsad

import ai.mirsad.agent.AgentPhase
import ai.mirsad.tools.Risk
import ai.mirsad.voice.AudioCapture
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
  if (intent?.action == ACTION_STOP) { scope.launch { graph.settings.update { it.copy(wakeEnabled = false) } }; stopSelf(); return START_NOT_STICKY }
  // لا توقف صامت: السبب يظهر في الرئيسية وشاشة الصوت مع زر الإصلاح
  if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { WakeStatus.state.value = WakeStatus.Kind.NO_MIC; stopSelf(); return START_NOT_STICKY }
  if (!graph.voice.whisper.available()) { WakeStatus.state.value = WakeStatus.Kind.NO_MODEL; stopSelf(); return START_NOT_STICKY }
  val n = notification(listening = true)
  try {
   if (Build.VERSION.SDK_INT >= 30) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(ID, n)
  } catch (e: RuntimeException) { WakeStatus.state.value = WakeStatus.Kind.FAILED; stopSelf(); return START_NOT_STICKY }
  if (loop?.isActive != true) loop = scope.launch { run() }
  WakeStatus.state.value = WakeStatus.Kind.LISTENING
  _running.value = true
  return START_NOT_STICKY
 }

 private suspend fun run() {
  val hub = graph.voice
  while (scope.isActive) {
   if (hub.listening.value) { hub.listening.first { !it }; delay(400); continue }
   if (hub.speaking.value) { hub.quiet(); continue }
   val s = graph.settings.settings.first()
   if (!s.wakeEnabled) { WakeStatus.state.value = WakeStatus.Kind.OFF; stopSelf(); return }
   val heard = capture() ?: continue
   if (heard.isBlank()) continue
   val busy = graph.agent.state.value.phase in BUSY
   if (busy && StopWords.matches(heard, s.assistantName)) { withContext(Dispatchers.Main) { graph.agent.stop("voice stop") }; hub.say(if (s.arabic) "أوقفت المهمة." else "Task stopped.", s); continue }
   WakeStatus.heard.value = heard.trim().take(80)
   val rest = WakeMatcher.match(heard, s.wakePhrase, s.assistantName, s.wakeSensitivity, s.wakeLearned) ?: continue
   if (StopWords.matches(rest, s.assistantName)) { withContext(Dispatchers.Main) { graph.agent.stop("voice stop") }; continue }
   WakeStatus.state.value = WakeStatus.Kind.HEARD
   val command = rest.ifBlank {
    hub.say(if (s.arabic) "نعم؟ أنا أسمعك." else "Yes? I'm listening.", s); hub.quiet()
    capture().orEmpty()
   }.trim()
   WakeStatus.state.value = WakeStatus.Kind.LISTENING
   if (command.isBlank()) { hub.say(if (s.arabic) "لم أسمع شيئاً، نادني متى شئت." else "I didn't catch that. Call me anytime.", s); continue }
   if (rest.isNotBlank()) hub.say(if (s.arabic) "حاضر." else "On it.", s)
   handle(command, s)
  }
 }

 /** مقطع كلام واحد مُفرَّغ، ويُلغى فوراً إذا بدأ التطبيق الاستماع بنفسه أو تكلم مرصاد. */
 private suspend fun capture(): String? {
  val hub = graph.voice
  val s = graph.settings.settings.first()
  var result: String? = null
  val job = scope.launch {
   val samples = AudioCapture().utterance(maxMs = 8_000, waitMs = 20_000, vad = EnergyVad(sensitivity = 2.2f + (s.wakeSensitivity - 0.55f) * 3f)) ?: return@launch
   result = hub.whisper.transcribe(samples, s.speechLocale)
  }
  val guard = scope.launch { merge(hub.listening, hub.speaking).first { it }; job.cancel() }
  job.join(); guard.cancel()
  return result
 }

 private suspend fun handle(command: String, s: ai.mirsad.memory.AppSettings) = withContext(Dispatchers.Main) {
  // أثناء الوردية: التحية والسؤال عن الإنجاز يجاب عنهما دون أن تتوقف المهمة
  graph.shifts.talk(command, s.arabic)?.let { reply -> graph.voice.say(reply, s); return@withContext }
  val agent = graph.agent
  agent.preview(command, "voice") { p ->
   when {
    p == null && (agent.planNote.value == PlanningService.STAGED || agent.planNote.value == PlanningService.LOCAL_STEPS) -> { val note = agent.planNote.value.orEmpty(); scope.launch {
     val failed = graph.templates.take(command, note, !s.dryRunFirst)
     if (failed != null) graph.voice.say(failed, s)
     else if (graph.templates.run.value.phase == RunPhase.READY) planReady(s.arabic)
     else graph.templates.outcome()?.let { graph.voice.say(it, s) }
    } }
    p == null -> graph.voice.say(if (s.arabic) "لم أفهم الأمر." else "I didn't understand.", s)
    !s.dryRunFirst && p.steps.none { it.risk == Risk.HIGH } -> agent.run(true)
    else -> planReady(s.arabic)
   }
  }
 }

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
   .addAction(Notification.Action.Builder(null, if (ar) "إيقاف" else "Stop", stop).build())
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
     if (s.wakeEnabled) runCatching { ctx.startForegroundService(Intent(ctx, WakeService::class.java)) }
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
