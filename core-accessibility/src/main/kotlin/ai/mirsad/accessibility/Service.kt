package ai.mirsad.accessibility

import ai.mirsad.screen.NodeMapper
import ai.mirsad.screen.Snapshot
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * نقطة الوصول الوحيدة لخدمة الوصول. الوكيل يقرأ اللقطة وينفذ الأفعال عبرها،
 * ويُبلَّغ بتدخل المستخدم حين تقع أحداث لم يسببها الوكيل.
 */
object AccessibilityHub {
 private val _service = MutableStateFlow<MirsadAccessibilityService?>(null)
 val service: StateFlow<MirsadAccessibilityService?> = _service
 val connected get() = _service.value != null

 @Volatile var agentBusy: Boolean = false
 @Volatile private var expectUntil = 0L
 @Volatile var lastSnapshot: Snapshot? = null
  private set
 var onUserIntervention: ((String) -> Unit)? = null
 var onWindowChanged: ((String) -> Unit)? = null
 /** يُنادى قبل كل نقرة بموضعها، لتصل إليه نقطة الضوء قبل أن يضغط مرصاد. */
 @Volatile var beforeTap: (suspend (x: Float, y: Float) -> Unit)? = null
 /** أحداث استخدام المستخدم نفسه حين لا ينفذ الوكيل شيئاً، للتعلم في الخلفية. حقول كلمات المرور لا تمر أبداً. */
 var onUserEvent: ((pkg: String, type: Int, label: String, text: String?) -> Unit)? = null

 internal fun attach(s: MirsadAccessibilityService) { _service.value = s }
 internal fun detach(s: MirsadAccessibilityService) { if (_service.value === s) _service.value = null; lastSnapshot = null }

 /** يُستدعى قبل كل فعل؛ الأحداث خلال هذه النافذة الزمنية تُنسب للوكيل لا للمستخدم. */
 fun expectEvents(ms: Long = 1500) { expectUntil = SystemClock.uptimeMillis() + ms }
 internal fun expected() = SystemClock.uptimeMillis() < expectUntil
 internal fun store(s: Snapshot) { lastSnapshot = s }

 /** آخر حدث تغيير في الشاشة (بتوقيت uptime)، لقياس استقرار الواجهة بدل الانتظار الثابت. */
 @Volatile var lastChangeAt: Long = 0L
  private set
 internal fun changed() { lastChangeAt = SystemClock.uptimeMillis() }
}

class MirsadAccessibilityService : AccessibilityService() {
 private var ownPackages: Set<String> = emptySet()

 override fun onServiceConnected() {
  ownPackages = setOf(packageName)
  AccessibilityHub.attach(this)
 }

 override fun onAccessibilityEvent(event: AccessibilityEvent?) {
  event ?: return
  val pkg = event.packageName?.toString().orEmpty()
  if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) AccessibilityHub.onWindowChanged?.invoke(pkg)
  if (Recorder.active.value) Recorder.accept(event, ownPackages, pkg == "com.android.systemui")
  if (pkg !in ownPackages) when (event.eventType) {
   AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_VIEW_SCROLLED, AccessibilityEvent.TYPE_WINDOWS_CHANGED -> AccessibilityHub.changed()
  }
  if (!AccessibilityHub.agentBusy && pkg !in ownPackages && pkg != "android" && pkg != "com.android.systemui" && !event.isPassword) AccessibilityHub.onUserEvent?.let { listen ->
   when (event.eventType) {
    AccessibilityEvent.TYPE_VIEW_CLICKED, AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
     val label = (event.text?.joinToString(" ")?.takeIf { it.isNotBlank() } ?: event.contentDescription?.toString()).orEmpty().take(120)
     listen(pkg, event.eventType, label, if (event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) event.text?.joinToString(" ")?.take(400) else null)
    }
   }
  }
  if (!AccessibilityHub.agentBusy || pkg in ownPackages || pkg == "android" || AccessibilityHub.expected()) return
  val userLike = event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED || event.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED ||
   event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED || event.eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
  if (userLike) AccessibilityHub.onUserIntervention?.invoke("user input in $pkg")
 }

 override fun onInterrupt() = Unit

 override fun onUnbind(intent: Intent?): Boolean {
  AccessibilityHub.onUserIntervention?.invoke("service unbound")
  AccessibilityHub.detach(this)
  return super.onUnbind(intent)
 }

 override fun onDestroy() { AccessibilityHub.detach(this); super.onDestroy() }

 private fun metrics(): DisplayMetrics {
  val m = DisplayMetrics()
  @Suppress("DEPRECATION") getSystemService(WindowManager::class.java)?.defaultDisplay?.getRealMetrics(m)
  return m
 }

 /** لقطة النافذة النشطة. تُرجع null إذا لم تتوفر نافذة. */
 fun snapshot(): Snapshot? {
  val root = rootInActiveWindow ?: return null
  val m = metrics()
  val snap = NodeMapper.map(root, root.windowId, m.widthPixels, m.heightPixels, System.currentTimeMillis())
  AccessibilityHub.store(snap)
  return snap
 }

 fun global(action: Int): Boolean { AccessibilityHub.expectEvents(); return performGlobalAction(action) }

 /** إيماءة مسار واحد؛ تنتظر اكتمالها أو إلغاءها من النظام. */
 suspend fun gesture(path: Path, durationMs: Long, startMs: Long = 0): Boolean = suspendCancellableCoroutine { cont ->
  AccessibilityHub.expectEvents(durationMs + 1500)
  val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, startMs, durationMs.coerceIn(1, 59_000))).build()
  val ok = dispatchGesture(g, object : GestureResultCallback() {
   override fun onCompleted(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(true) }
   override fun onCancelled(gestureDescription: GestureDescription?) { if (cont.isActive) cont.resume(false) }
  }, null)
  if (!ok && cont.isActive) cont.resume(false)
 }

 fun screenSize(): Pair<Int, Int> = metrics().let { it.widthPixels to it.heightPixels }
}
