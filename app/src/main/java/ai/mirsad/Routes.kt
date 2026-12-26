package ai.mirsad

import ai.mirsad.feature.settings.PermissionItem
import ai.mirsad.feature.settings.PermissionsScreen
import ai.mirsad.memory.AppSettings
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.NavRow
import ai.mirsad.ui.ScreenHeader
import ai.mirsad.ui.SectionCard
import ai.mirsad.ui.StatusChip
import ai.mirsad.ui.Tone
import ai.mirsad.ui.ltr
import ai.mirsad.ui.t
import kotlinx.coroutines.flow.first
import android.Manifest
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun PermissionsRoute(activity: MainActivity, arabic: Boolean, onBack: () -> Unit) {
 var tick by remember { mutableIntStateOf(0) }
 val owner = LocalLifecycleOwner.current
 DisposableEffect(owner) {
  val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
  owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
 }
 val items = remember(tick, arabic) { Permissions.items(activity, arabic) }
 PermissionsScreen(items, onBack) { id -> Permissions.open(activity, id) }
}

object Permissions {
 fun items(ctx: Context, ar: Boolean): List<PermissionItem> {
  fun tx(a: String, b: String) = if (ar) a else b
  val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
  val notes = ctx.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true
  return listOf(
   PermissionItem("mic", MirsadIcons.Mic, tx("الميكروفون", "Microphone"), tx("لسماع أوامرك عند الضغط على زر الميكروفون. لا تسجيل في الخلفية.", "To hear commands when you tap the mic. No background recording."), mic, tx("إدارة", "Manage")),
   PermissionItem("accessibility", MirsadIcons.Screen, tx("خدمة إمكانية الوصول", "Accessibility service"), tx("لقراءة عناصر الشاشة والتحقق من النتائج وتنفيذ الخطوات المعتمدة. يمكن إيقافها في أي وقت من إعدادات النظام.", "To read on-screen elements, verify results and perform approved steps. Turn it off any time in system settings."), ai.mirsad.accessibility.AccessibilityHub.connected, tx("فتح الإعدادات", "Open settings")),
   PermissionItem("notifications", MirsadIcons.Pip, tx("الإشعارات", "Notifications"), tx("لعرض حالة المهمة وزر الإيقاف أثناء العمل في الخلفية.", "To show task status and a stop button while working in the background."), notes, tx("إدارة", "Manage")),
   PermissionItem("notes", MirsadIcons.Bell, tx("قراءة الإشعارات", "Notification access"), tx("ليقرأ رسائلك ويرد عليها حين تطلب، ولأوامر «لما توصل رسالة». لا تُحفظ الرسائل، ورموز التحقق والبنوك لا تُقرأ.", "To read and answer your messages when you ask, and for “when a message arrives”. Messages aren't stored; codes and bank notices aren't read."), (ctx.applicationContext as MirsadApp).graph.notes.allowed(), tx("إدارة", "Manage")),
   PermissionItem("assistant", MirsadIcons.Sparkle, tx("مساعد الهاتف", "Phone assistant"), tx("اختره في «تطبيق المساعد الرقمي» ليظهر مرصاد بضغطة مطوّلة على زر التشغيل أو بالسحب من الزاوية.", "Pick it under “Digital assistant app” so Mirsad appears with a long press on the power button or a corner swipe."), isAssistant(ctx), tx("اختر مرصاد", "Choose Mirsad")),
   PermissionItem("brightness", MirsadIcons.Bolt, tx("إعدادات النظام", "System settings"), tx("لتغيير سطوع الشاشة حين تطلب. بدونه يحرّك مرصاد شريط السطوع بخدمة الوصول.", "To change screen brightness when you ask. Without it Mirsad moves the brightness slider through accessibility."), Settings.System.canWrite(ctx), tx("إدارة", "Manage")),
   PermissionItem("capture", MirsadIcons.Screen, tx("التقاط الشاشة", "Screen capture"), tx("يُطلب فقط عندما لا تكفي عناصر الواجهة، وبموافقة Android في كل جلسة.", "Requested only when UI elements are not enough, with Android consent each session."), null, null),
   PermissionItem("internet", MirsadIcons.Globe, tx("الإنترنت", "Internet"), tx("لمزوديك وتنزيل النماذج فقط. في الوضع المحلي لا يُرسل شيء.", "Only for your providers and model downloads. Local mode sends nothing."), true, null),
  )
 }

 private fun isAssistant(ctx: Context) = Settings.Secure.getString(ctx.contentResolver, "assistant").orEmpty().startsWith(ctx.packageName + "/")

 fun open(activity: MainActivity, id: String) {
  if (id == "notes") { (activity.application as MirsadApp).graph.notes.openAccess(activity); return }
  val intent = when (id) {
   "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
   "assistant" -> Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
   "brightness" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}"))
   "notifications" -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
   else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${activity.packageName}"))
  }
  runCatching { activity.startActivity(intent) }
 }
}

/** قيم يقرأها النظام فعلياً؛ لا أرقام تقديرية. */
object Diagnostics {
 fun read(ctx: Context, s: AppSettings): List<Pair<String, String>> {
  val ar = s.arabic
  fun tx(a: String, b: String) = if (ar) a else b
  val am = ctx.getSystemService(ActivityManager::class.java)
  val mem = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
  val rt = Runtime.getRuntime()
  val cm = ctx.getSystemService(ConnectivityManager::class.java)
  val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
  val net = when {
   caps == null -> tx("غير متصل", "Offline")
   caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
   caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> tx("بيانات الجوال", "Cellular")
   else -> tx("متصل", "Connected")
  }
  val onDevice = if (Build.VERSION.SDK_INT >= 31) runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }.getOrDefault(false) else false
  val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
  fun mib(b: Long) = ltr("${b / 1_048_576} MiB")
  return listOf(
   tx("الإصدار", "Version") to ltr(version),
   "Android" to ltr("${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"),
   tx("الجهاز", "Device") to ltr("${Build.MANUFACTURER} ${Build.MODEL}"),
   tx("ذاكرة الجهاز", "Device RAM") to ltr("${mem.availMem / 1_048_576} / ${mem.totalMem / 1_048_576} MiB"),
   tx("ضغط الذاكرة", "Memory pressure") to if (mem.lowMemory) tx("مرتفع", "High") else tx("طبيعي", "Normal"),
   tx("جهاز منخفض الذاكرة", "Low-RAM device") to if (am?.isLowRamDevice == true) tx("نعم", "Yes") else tx("لا", "No"),
   tx("ذاكرة التطبيق", "App heap") to mib(rt.totalMemory() - rt.freeMemory()),
   tx("المعالج", "CPU") to ltr("${Build.SUPPORTED_ABIS.firstOrNull() ?: "?"} · ${rt.availableProcessors()} cores"),
   tx("الشبكة", "Network") to net,
   tx("وضع الذكاء", "AI mode") to s.aiMode.name,
   tx("النموذج المحلي", "Local model") to s.localModel.ifBlank { tx("غير مفعّل", "Not active") },
   tx("التعرف على الكلام على الجهاز", "On-device speech") to if (onDevice) tx("متاح", "Available") else tx("غير متاح", "Unavailable"),
   tx("خدمة الوصول", "Accessibility") to if (ai.mirsad.accessibility.AccessibilityHub.connected) tx("متصلة", "Connected") else tx("غير متصلة", "Disconnected"),
  )
 }
}

/** تقرير تشخيص نصي يُشارك بنقرة: حالة الجهاز، آخر مهمة بخطواتها، المراحل والمهمة الطويلة، وسجل الأمان. لا مفاتيح ولا نصوص مشفرة. */
object DiagnosticReport {
 private fun time(at: Long) = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(at))

 suspend fun build(ctx: Context, graph: AppGraph, s: AppSettings): String = buildString {
  appendLine("MIRSAD AI diagnostic report — ${time(System.currentTimeMillis())}")
  appendLine("version=" + runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull())
  appendLine("device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
  appendLine("aiMode=${s.aiMode} trustAll=${s.trustAll} voiceEngine=${s.voiceEngine} stt=${s.sttEngine}")
  Diagnostics.read(ctx, s).forEach { (k, v) -> appendLine("$k: $v") }
  appendLine()
  appendLine("## Providers (no keys)")
  runCatching { graph.providers.enabled() }.getOrDefault(emptyList()).forEach { p ->
   appendLine("- ${p.kind} model=${p.modelId} status=${p.lastStatus} keys=${graph.providers.keys(p.id).size} cooling=${ai.mirsad.ai.Cooldown.cooling(p.id)}")
  }
  appendLine("working=${ai.mirsad.ai.Router.working.value}")
  if (graph.templates.pace.isNotEmpty()) appendLine("last mission: " + graph.templates.pace)
  if (graph.quick.seen.isNotEmpty()) appendLine("panel: " + graph.quick.seen.take(400))
  appendLine("voice: kareem=${graph.voice.local.ready(LocalVoice.ID)} natural=${graph.voice.local.ready(LocalVoice.NATURAL)} speaker=${graph.voice.local.pick(s.neuralVoice)?.id} voiceError=${graph.voice.local.lastError} last=${graph.voice.lastError}")
  appendLine("localEngine: ${graph.engine.status.value}")
  appendLine("localBench=${LocalBench.last.value ?: "(not measured)"}")
  appendLine("wakeHeard=${WakeStatus.heard.value} learned=${s.wakeLearned.size}")
  appendLine()
  val last = runCatching { graph.history.recent(1).first().firstOrNull() }.getOrNull()
  appendLine("## Last task")
  if (last == null) appendLine("(none)") else {
   appendLine("status=${last.status} stop=${last.stopReason} error=${last.error} model=${last.model} attempts=${last.attempts} app=${last.targetApp}")
   appendLine("started=${time(last.startedAt)} ended=${last.endedAt?.let(::time)}")
   runCatching { graph.history.steps(last.id).first() }.getOrDefault(emptyList()).takeLast(80).forEach { st ->
    appendLine("${time(st.at).takeLast(8)} ${st.phase} ${st.action.orEmpty()} risk=${st.risk.orEmpty()} verdict=${st.verdict.orEmpty()} ${st.detail.orEmpty()}".take(400))
   }
  }
  appendLine()
  val run = graph.templates.run.value
  appendLine("## Staged run")
  appendLine("phase=${run.phase} stage=${run.current + 1}/${run.template?.stages?.size ?: 0} failedAt=${run.failedAt}")
  run.template?.stages?.forEachIndexed { i, st -> appendLine("${i + 1}. [${run.stages.getOrNull(i)}] ${st.app}: ${st.goal}") }
  run.failure?.let { appendLine("failure=$it") }
  appendLine()
  appendLine("## Routing (who was asked, and why it moved on)")
  graph.brains.trace.all().takeLast(60).forEach { (at, line) -> appendLine("${time(at).takeLast(8)} $line") }
  appendLine()
  appendLine("## Mission")
  runCatching { graph.missions.state.value }.getOrNull()?.let { m ->
   appendLine("phase=${m.phase} message=${m.message} sends=${m.counters.sends} decisions=${m.counters.decisions}")
   m.log.takeLast(40).forEach { appendLine("- $it") }
  }
  appendLine()
  appendLine("## Shift")
  appendLine(runCatching { graph.shifts.report() }.getOrDefault("(unavailable)"))
  appendLine()
  appendLine("## Security log")
  runCatching { graph.security.recent(60).first() }.getOrDefault(emptyList()).forEach { e -> appendLine("${time(e.at)} ${e.kind}: ${e.detail}") }
 }.take(90_000)

 suspend fun share(ctx: Context, graph: AppGraph, s: AppSettings) = shareText(ctx, "MIRSAD AI diagnostic report", build(ctx, graph, s))

 fun shareText(ctx: Context, subject: String, text: String) {
  val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
   .putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
   .putExtra(android.content.Intent.EXTRA_TEXT, text)
  ctx.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
 }
}
