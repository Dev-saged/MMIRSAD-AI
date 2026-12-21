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

/** تبويب الذكاء: مصدر التخطيط والمزودون والنموذج المحلي. */
@Composable
fun AiRoute(s: AppSettings, command: String, preview: (String) -> Unit) {
 var providers by remember { mutableStateOf(false) }
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  ScreenHeader(t("الذكاء", "AI"), t("المحلي أولاً، والسحابة بقرارك", "Local first, cloud by your choice"))
  SectionCard(t("مصدر التخطيط", "Planning source"), MirsadIcons.Layers) {
   Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    StatusChip(when (s.aiMode) { ai.mirsad.memory.AiMode.LOCAL -> t("محلي فقط", "Local only"); ai.mirsad.memory.AiMode.HYBRID -> t("هجين", "Hybrid"); ai.mirsad.memory.AiMode.CLOUD -> t("سحابي", "Cloud") }, MirsadIcons.Shield, Tone.GOOD)
   }
   Text(t("يُغيَّر الوضع من الإعدادات. المزودون يقترحون فقط، والتنفيذ يمر دائماً عبر بوابة الأمان.", "Change the mode in Settings. Providers only suggest; execution always passes the security gate."),
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   NavRow(t("المزودون ومفاتيح API", "Providers & API keys"), t("OpenAI وGemini وAnthropic وغيرها، مشفرة في Keystore", "OpenAI, Gemini, Anthropic and more, encrypted in Keystore"), MirsadIcons.Key) { providers = true }
  }
  SectionCard(t("النموذج المحلي", "Local model"), MirsadIcons.Chip) {
   ModelManager(s.arabic, command) { preview(it) }
  }
 }
 if (providers) ProvidersPanel(s.arabic, command, { providers = false }) { suggestion -> providers = false; preview(suggestion) }
}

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
   PermissionItem("capture", MirsadIcons.Screen, tx("التقاط الشاشة", "Screen capture"), tx("يُطلب فقط عندما لا تكفي عناصر الواجهة، وبموافقة Android في كل جلسة.", "Requested only when UI elements are not enough, with Android consent each session."), null, null),
   PermissionItem("internet", MirsadIcons.Globe, tx("الإنترنت", "Internet"), tx("لمزوديك وتنزيل النماذج فقط. في الوضع المحلي لا يُرسل شيء.", "Only for your providers and model downloads. Local mode sends nothing."), true, null),
  )
 }

 fun open(activity: MainActivity, id: String) {
  val intent = when (id) {
   "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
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
  val model = LocalModel.file(ctx)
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
   tx("النموذج المحلي", "Local model") to if (model.exists()) mib(model.length()) else tx("غير مثبت", "Not installed"),
   tx("التعرف على الكلام على الجهاز", "On-device speech") to if (onDevice) tx("متاح", "Available") else tx("غير متاح", "Unavailable"),
   tx("خدمة الوصول", "Accessibility") to if (ai.mirsad.accessibility.AccessibilityHub.connected) tx("متصلة", "Connected") else tx("غير متصلة", "Disconnected"),
  )
 }
}
