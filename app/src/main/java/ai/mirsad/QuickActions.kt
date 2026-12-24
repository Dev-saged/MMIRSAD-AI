package ai.mirsad

import ai.mirsad.tools.Direction
import ai.mirsad.tools.UiElement
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.Role
import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.SwitchFinder
import ai.mirsad.execution.AndroidActions
import ai.mirsad.execution.AndroidScreen
import ai.mirsad.planner.Brightness
import ai.mirsad.planner.Quick
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Selector
import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * ينفذ الأوامر الفورية مباشرة ويعيد ما حدث فعلاً بعد التحقق منه، لا ما طُلب.
 * أندرويد يمنع التطبيقات من قلب الواي فاي والبلوتوث، فيفتح مرصاد لوحة النظام ويضغط المفتاح بخدمة الوصول.
 */
class QuickActions(private val app: Application, private val graph: AppGraph) {
 private val audio = app.getSystemService(AudioManager::class.java)
 private val actions = AndroidActions(app)
 private val screen = AndroidScreen(app)

 /** ما رآه في آخر لوحة نظام لم يجد فيها المفتاح، للتشخيص. */
 @Volatile var seen: String = ""; private set

 suspend fun run(q: Quick, ar: Boolean): String {
  fun say(a: String, e: String) = if (ar) a else e
  val failed = say("لم يسمح الهاتف بهذا الآن.", "The phone didn't allow that just now.")
  return runCatching {
   when (q) {
    is Quick.Volume -> volume(q, ar)
    is Quick.Brightness -> brightness(q, ar)
    is Quick.AutoBrightness -> autoBrightness(q.on, ar)
    is Quick.Silent -> {
     audio.ringerMode = if (q.on) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
     if (q.on) say("حوّلت الهاتف إلى الاهتزاز.", "Switched to vibrate.") else say("رجّعت الرنين.", "Ringer is back on.")
    }
    is Quick.Switch -> when (q.gadget) {
     Quick.Gadget.TORCH -> if (torch(q.on)) (if (q.on) say("شغّلت الكشاف.", "Torch on.") else say("أطفأت الكشاف.", "Torch off.")) else say("لا يوجد فلاش في هذا الهاتف.", "This phone has no flash.")
     Quick.Gadget.AIRPLANE -> radio(q.on, ar, say("وضع الطيران", "Airplane mode"), Settings.ACTION_AIRPLANE_MODE_SETTINGS, SwitchFinder.AIRPLANE) { Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1 }
      .let { if (q.on && Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1) it + say(" المكالمات متوقفة حتى تطفئه.", " Calls are off until you turn it off.") else it }
     Quick.Gadget.WIFI -> radio(q.on, ar, say("الواي فاي", "Wi-Fi"), Settings.Panel.ACTION_WIFI, SwitchFinder.WIFI) { app.getSystemService(WifiManager::class.java)?.isWifiEnabled }
     Quick.Gadget.BLUETOOTH -> radio(q.on, ar, say("البلوتوث", "Bluetooth"), Settings.ACTION_BLUETOOTH_SETTINGS, SwitchFinder.BLUETOOTH) { app.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }
    }
    is Quick.Player -> {
     val key = when (q.key) { Quick.Media.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY; Quick.Media.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE; Quick.Media.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT; Quick.Media.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS }
     for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) audio.dispatchMediaKeyEvent(KeyEvent(a, key))
     say("حاضر.", "Done.")
    }
    is Quick.Timer -> {
     val i = Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, q.seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, true).putExtra(AlarmClock.EXTRA_MESSAGE, q.label.ifBlank { graph.agent.let { say("مؤقت مرصاد", "Mirsad timer") } })
     if (start(i)) say("بدأ المؤقت: ", "Timer started: ") + span(q.seconds, ar) + "." else say("لا يوجد تطبيق ساعة يقبل المؤقت.", "No clock app accepts timers.")
    }
    is Quick.Alarm -> {
     val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, q.hour).putExtra(AlarmClock.EXTRA_MINUTES, q.minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
     if (start(i)) say("ضبطت المنبه على ", "Alarm set for ") + clock(q.hour, q.minute, ar) + "." else say("لا يوجد تطبيق ساعة يقبل المنبه.", "No clock app accepts alarms.")
    }
    Quick.Battery -> battery(ar)
    Quick.Time -> java.util.Calendar.getInstance().let { say("الساعة ", "It's ") + clock(it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE), ar) + "." }
    Quick.Date -> say("اليوم ", "Today is ") + today(ar) + "."
    is Quick.Math -> say("الناتج ", "That's ") + q.result + "."
   }
  }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it; failed }
 }

 fun batteryLevel(): Int? = app.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }

 fun today(ar: Boolean): String = SimpleDateFormat(if (ar) "EEEE d MMMM yyyy" else "EEEE, MMMM d, yyyy", if (ar) Locale.forLanguageTag("ar-PS-u-nu-latn") else Locale.ENGLISH).format(Date())

 fun clock(h: Int, m: Int, ar: Boolean): String {
  val part = if (ar) when (h) { in 0..3 -> "ليلاً"; in 4..11 -> "صباحاً"; in 12..15 -> "ظهراً"; in 16..18 -> "عصراً"; else -> "مساءً" } else if (h < 12) "AM" else "PM"
  return "%d:%02d %s".format(Locale.ENGLISH, if (h % 12 == 0) 12 else h % 12, m, part)
 }

 private fun span(s: Int, ar: Boolean): String {
  val n = listOf(s / 3600, s % 3600 / 60, s % 60)
  if (!ar) return n.zip(listOf("h", "min", "sec")).filter { it.first > 0 }.joinToString(" ") { "${it.first} ${it.second}" }
  return n.zip(listOf(Triple("ساعة", "ساعتان", "ساعات"), Triple("دقيقة", "دقيقتان", "دقائق"), Triple("ثانية", "ثانيتان", "ثوانٍ"))).filter { it.first > 0 }
   .joinToString(" و") { (c, w) -> when (c) { 1 -> w.first; 2 -> w.second; in 3..10 -> "$c ${w.third}"; else -> "$c ${w.first}" } }
 }

 private fun battery(ar: Boolean): String {
  val n = batteryLevel() ?: return if (ar) "لم أستطع قراءة البطارية." else "I couldn't read the battery."
  val charging = app.getSystemService(BatteryManager::class.java)?.isCharging == true
  return if (ar) "البطارية $n%" + (if (charging) "، والهاتف يشحن." else if (n <= 20) "، اشحنه قريباً." else ".") else "Battery is at $n%" + if (charging) ", charging." else "."
 }

 private fun volume(q: Quick.Volume, ar: Boolean): String {
  val s = AudioManager.STREAM_MUSIC
  val max = audio.getStreamMaxVolume(s).coerceAtLeast(1)
  val step = maxOf(1, max * 15 / 100)
  when (q.level) {
   Quick.Level.MUTE -> audio.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
   Quick.Level.UNMUTE -> { audio.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI); if (audio.getStreamVolume(s) == 0) audio.setStreamVolume(s, max / 2, 0) }
   Quick.Level.UP -> audio.setStreamVolume(s, (audio.getStreamVolume(s) + step).coerceAtMost(max), AudioManager.FLAG_SHOW_UI)
   Quick.Level.DOWN -> audio.setStreamVolume(s, (audio.getStreamVolume(s) - step).coerceAtLeast(0), AudioManager.FLAG_SHOW_UI)
   Quick.Level.SET -> audio.setStreamVolume(s, Math.round(max * (q.percent ?: 50) / 100f), AudioManager.FLAG_SHOW_UI)
  }
  // الهاتف يقرّب النسبة إلى أقرب درجة عنده؛ يُقال ما طُلب
  val real = audio.getStreamVolume(s) * 100 / max
  val now = if (q.level == Quick.Level.SET && real > 0) q.percent ?: real else real
  return if (audio.isStreamMute(s) || now == 0) (if (ar) "كتمت الصوت." else "Muted.") else if (ar) "الصوت الآن على $now%." else "Volume is now $now%."
 }

 private val linear = android.os.Build.MANUFACTURER.equals("samsung", ignoreCase = true)

 fun brightnessLevel(): Int = Brightness.toPercent(Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128), linear)

 private fun openBrightnessPermission(ar: Boolean): String {
  start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:${app.packageName}")))
  return if (ar) "اسمح لمرصاد بتغيير إعدادات النظام من هذه الشاشة، ثم أعد طلبك." else "Allow Mirsad to change system settings on this screen, then ask again."
 }

 /** بالإذن يتغير السطوع مباشرة؛ وبدونه تحرّك خدمة الوصول شريط النظام نفسه. */
 private suspend fun brightness(q: Quick.Brightness, ar: Boolean): String {
  val now = brightnessLevel()
  val to = when (q.level) { Quick.Level.UP -> now + 20; Quick.Level.DOWN -> now - 20; else -> q.percent ?: 50 }.coerceIn(1, 100)
  val done = if (ar) "السطوع الآن على $to%." else "Brightness is now $to%."
  val r = app.contentResolver
  if (Settings.System.canWrite(app)) {
   Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
   return if (Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, Brightness.toSetting(to, linear))) done else openBrightnessPermission(ar)
  }
  val service = AccessibilityHub.service.value ?: return openBrightnessPermission(ar)
  if (!service.global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) return openBrightnessPermission(ar)
  screen.settle(350, 3_000)
  fun near() = kotlin.math.abs(brightnessLevel() - to) <= 8
  seen = ""
  for (i in 0..3) {
   actions.slide(listOf("سطوع", "brightness"), to / 100f, byFinger = i % 2 == 1)
   delay(700)
   seen += " [slider $i] ${actions.lastSlide} level=${brightnessLevel()}"
   if (near()) break
  }
  val ok = near() || brightnessLevel() != now
  repeat(2) { actions.perform(AgentAction.Back, null, null, null); delay(250) }
  val real = brightnessLevel()
  return if (!ok) openBrightnessPermission(ar) else if (near()) done else if (ar) "السطوع الآن على $real%." else "Brightness is now $real%."
 }

 private fun autoBrightness(on: Boolean, ar: Boolean): String {
  if (!Settings.System.canWrite(app)) return openBrightnessPermission(ar)
  Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
  return if (ar) (if (on) "صار السطوع تلقائياً." else "أوقفت السطوع التلقائي.") else if (on) "Brightness is automatic now." else "Automatic brightness is off."
 }

 private fun torch(on: Boolean): Boolean {
  val cm = app.getSystemService(CameraManager::class.java) ?: return false
  val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } ?: return false
  cm.setTorchMode(id, on)
  return true
 }

 private fun start(i: Intent): Boolean {
  val host: Context = AccessibilityHub.service.value ?: app
  return runCatching { host.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
 }

 private suspend fun radio(on: Boolean, ar: Boolean, name: String, panel: String, words: List<String>, state: () -> Boolean?): String {
  fun done(before: Boolean) = when {
   ar && before -> "$name ${if (on) "شغّال" else "مطفأ"} أصلاً."
   ar -> if (on) "شغّلت $name." else "أطفأت $name."
   before -> "$name is already ${if (on) "on" else "off"}."
   else -> "$name is ${if (on) "on" else "off"} now."
  }
  val was = state() ?: return if (ar) "$name غير متوفر في هذا الهاتف." else "This phone has no $name."
  if (was == on) return done(true)
  seen = ""
  if (!start(Intent(panel))) return if (ar) "لم أستطع فتح إعدادات $name." else "I couldn't open the $name settings."
  if (AccessibilityHub.service.value == null) return if (ar) "فتحت لك $name، اضغط المفتاح. فعّل خدمة الوصول لأضغطه عنك." else "I opened $name; tap the switch. Turn on the accessibility service and I'll tap it for you."
  screen.settle(350, 3_500)
  repeat(8) {
   val view = screen.observe()
   val target = view?.let { SwitchFinder.find(it, words) }
   if (target != null) {
    var now: ScreenState = view; var switch: UiElement? = target
    // الضغطة الأولى قد تضيع واللوحة ما زالت تُحمّل: نعيدها فقط إن بقي المفتاح على حاله القديم
    repeat(4) {
     switch?.takeIf { s -> s.checked != on }?.let { s -> actions.perform(AgentAction.Tap(Selector(id = s.id)), s, null, now) }
     repeat(8) {
      delay(250)
      if (state() == on) { delay(300); actions.perform(AgentAction.Back, null, null, null); return done(false) }
     }
     screen.observe()?.let { v -> now = v; switch = SwitchFinder.find(v, words) }
    }
    note("tapped", now, switch)
    return if (ar) "ضغطت مفتاح $name لكنه لم يتغير. قد يكون الهاتف يمنع ذلك الآن." else "I tapped the $name switch but it didn't change. The phone may be blocking it."
   }
   if (it == 7 && view != null) note("panel", view, null)
   delay(400)
  }
  if (tile(words, on, state)) return done(false)
  start(Intent(panel))
  return if (ar) "فتحت $name ولم أجد مفتاحه، اضغطه أنت." else "I opened $name but couldn't find its switch; please tap it."
 }

 private fun note(step: String, view: ScreenState, target: UiElement?) {
  seen = seen.takeLast(1_500) + " [$step] ${view.pkg} target=${target?.role}/${target?.label}/${target?.checked}: " + view.elements.filter { it.label.isNotBlank() || it.role == Role.SWITCH }.take(40).joinToString(" | ") { "${it.role}:${it.label.take(24)}" }
 }

 /** المسار الثاني: بلاطة لوحة الإعدادات السريعة، ومعها مفتاح النافذة التي قد تفتحها. */
 private suspend fun tile(words: List<String>, on: Boolean, state: () -> Boolean?): Boolean {
  val service = AccessibilityHub.service.value ?: return false
  if (!service.global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)) return false
  screen.settle(350, 3_000)
  suspend fun changed(): Boolean { repeat(12) { delay(250); if (state() == on) return true }; return false }
  var ok = false
  var taps = 0
  var dir = Direction.LEFT
  val pages = HashSet<String>()
  var last = ""
  // اللوحة تفتح على آخر صفحة زارها صاحب الهاتف: نرجع إلى أولها ثم نتقدم حتى نجد البلاطة
  for (step in 1..14) {
   val view = screen.observe()
   if (view == null) { delay(300); continue }
   val target = SwitchFinder.find(view, words)?.takeIf { it.checked != on } ?: SwitchFinder.tile(view, words)
   if (target != null) {
    if (++taps > 3) break
    note("tile", view, target)
    actions.perform(AgentAction.Tap(Selector(id = target.id)), target, null, view)
    ok = changed(); if (ok) break
    continue
   }
   val pager = view.elements.filter { it.scrollable }.maxByOrNull { it.bounds.area }
   val page = view.elements.filter { it.role != Role.TEXT }.joinToString("|") { it.label }
   if (pager == null || page == last && dir == Direction.RIGHT) { note("tiles", view, null); if (pager != null || step > 3) break; delay(400); continue }
   if (!pages.add(page)) dir = Direction.RIGHT
   last = page
   actions.perform(AgentAction.Scroll(dir), pager, null, view)
   delay(600)
  }
  repeat(2) { actions.perform(AgentAction.Back, null, null, null); delay(250) }
  return ok
 }
}
