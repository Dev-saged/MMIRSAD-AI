package ai.mirsad

import ai.mirsad.feature.mission.ReadyItem
import ai.mirsad.feature.mission.ShiftActions
import ai.mirsad.feature.mission.ShiftScreen
import ai.mirsad.feature.mission.ShiftView
import ai.mirsad.memory.AppSettings
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

@Composable
fun ShiftRoute(graph: AppGraph, s: AppSettings, onBack: () -> Unit) {
 val u by graph.shifts.ui.collectAsState()
 val scope = rememberCoroutineScope()
 val shifts = graph.shifts
 val ctx = graph.app
 var tick by remember { mutableIntStateOf(0) }
 val owner = LocalLifecycleOwner.current
 DisposableEffect(owner) {
  val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
  owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
 }
 val ready = remember(tick, s.arabic) { ShiftReadiness.items(ctx, s.arabic) }
 ShiftScreen(
  ShiftView(u.plan, u.armed, u.active, u.paused, u.task, u.now, u.today, u.approvals, u.issue, shifts.library(), u.journal, u.guard, ready),
  ShiftActions(
   back = onBack,
   save = { shifts.save(it) },
   arm = { shifts.arm(it) },
   pause = { shifts.setPaused(it) },
   report = { scope.launch { graph.voice.say(shifts.summary(s.arabic), s) } },
   respond = { id, ok -> shifts.respond(id, ok) },
   rehearse = { shifts.rehearse(it) },
   export = { DiagnosticReport.shareText(ctx, "MIRSAD AI shift report", shifts.report()) },
  ),
 )
}

/** ما تحتاجه الوردية لتصمد ساعات: استثناء البطارية، الإشعارات، خدمة الوصول، والتشغيل التلقائي عند بعض الشركات. */
object ShiftReadiness {
 private val oem = Build.MANUFACTURER.lowercase()
 private val autostart = listOf(
  ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
  ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
  ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
  ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
  ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
  ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
 )

 private fun open(ctx: Context, i: Intent): Boolean = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

 fun items(ctx: Context, ar: Boolean): List<ReadyItem> {
  fun tx(a: String, b: String) = if (ar) a else b
  val pkg = ctx.packageName
  val pm = ctx.getSystemService(PowerManager::class.java)
  val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
  val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
  val list = mutableListOf(
   ReadyItem(tx("بلا قيود بطارية", "No battery limits"), tx("كي لا يوقفه النظام في منتصف الوردية", "So the system doesn't stop it mid-shift"), pm?.isIgnoringBatteryOptimizations(pkg) == true) {
    @Suppress("BatteryLife") val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg"))
    open(ctx, i) || open(ctx, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
   },
   ReadyItem(tx("الإشعارات", "Notifications"), tx("ليخبرك فور توقفه ولماذا", "To tell you right away when and why it stops"), nm?.areNotificationsEnabled() == true) {
    open(ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg))
   },
   ReadyItem(tx("خدمة الوصول", "Accessibility"), tx("بها يرى الشاشة ويتحكم", "How it sees and controls the screen"), ai.mirsad.accessibility.AccessibilityHub.connected) {
    open(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
   },
  )
  if (listOf("xiaomi", "redmi", "poco", "oppo", "realme", "oneplus", "vivo", "huawei", "honor", "samsung").any { oem.contains(it) }) {
   list += ReadyItem(tx("التشغيل التلقائي", "Autostart"), tx("هاتفك يغلق التطبيقات في الخلفية؛ اسمح لمرصاد بالتشغيل التلقائي", "Your phone closes background apps; allow Mirsad to autostart"), null) {
    autostart.any { c -> open(ctx, Intent().setComponent(c)) } || open(ctx, details)
   }
  }
  return list
 }
}
