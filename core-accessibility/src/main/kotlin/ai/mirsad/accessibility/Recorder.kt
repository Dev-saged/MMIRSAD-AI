package ai.mirsad.accessibility

import ai.mirsad.tools.DemoEvent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * مسجّل «علّمني»: يعمل فقط بطلب صريح من المستخدم وينتهي عند العودة إلى مرصاد.
 * يحفظ وصف العناصر لا الإحداثيات، ولا يقرأ محتوى حقول كلمات المرور.
 */
object Recorder {
 private const val MAX = 60
 private val _active = MutableStateFlow(false)
 val active: StateFlow<Boolean> = _active
 private val _count = MutableStateFlow(0)
 val count: StateFlow<Int> = _count
 private val events = ArrayList<DemoEvent>()
 private var lastPkg: String? = null
 @Volatile private var armedAt = 0L
 var onFinished: ((List<DemoEvent>) -> Unit)? = null

 @Synchronized fun start() { events.clear(); lastPkg = null; _count.value = 0; armedAt = System.currentTimeMillis(); _active.value = true }

 @Synchronized fun stop(): List<DemoEvent> {
  if (!_active.value) return emptyList()
  _active.value = false
  val out = events.toList(); events.clear()
  onFinished?.invoke(out)
  return out
 }

 /** يُستدعى عند عودة واجهة مرصاد؛ يتجاهل العودة الفورية بعد البدء. */
 fun finishOnReturn() { if (_active.value && System.currentTimeMillis() - armedAt > 1500) stop() }

 @Synchronized fun cancel() { _active.value = false; events.clear(); _count.value = 0 }

 private fun add(e: DemoEvent) { if (events.size < MAX) { events += e; _count.value = events.size } }

 @Synchronized internal fun accept(event: AccessibilityEvent, ownPackages: Set<String>, systemUi: Boolean) {
  if (!_active.value) return
  val pkg = event.packageName?.toString().orEmpty()
  if (pkg in ownPackages) { if (System.currentTimeMillis() - armedAt > 1500) stop(); return }
  if (systemUi || pkg.isBlank()) return
  if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
   if (pkg != lastPkg) { lastPkg = pkg; add(DemoEvent.AppOpened(pkg)) }
   return
  }
  val src = event.source
  try {
   when (event.eventType) {
    AccessibilityEvent.TYPE_VIEW_CLICKED, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> {
     if (src?.isPassword == true) return
     val text = src?.text?.toString() ?: event.text.joinToString(" ")
     add(DemoEvent.Clicked(text.take(80), src?.contentDescription?.toString().orEmpty().take(80), src?.viewIdResourceName, src?.className?.toString().orEmpty(),
      long = event.eventType == AccessibilityEvent.TYPE_VIEW_LONG_CLICKED))
    }
    AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
     val pw = event.isPassword || src?.isPassword == true
     val hint = src?.hintText?.toString() ?: src?.contentDescription?.toString().orEmpty()
     add(DemoEvent.Typed(hint.take(80), src?.viewIdResourceName, if (pw) "" else event.text.joinToString("").take(500), pw))
    }
    AccessibilityEvent.TYPE_VIEW_SCROLLED -> add(DemoEvent.Scrolled(event.scrollDeltaY >= 0))
   }
  } finally { @Suppress("DEPRECATION") src?.recycle() }
 }
}
