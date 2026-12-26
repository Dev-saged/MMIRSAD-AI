package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.HeldSend
import ai.mirsad.feature.screencontrol.HoldCard
import ai.mirsad.feature.screencontrol.HoldOverlay
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** مهلة قصيرة قبل كل إرسال طلبه صاحب الهاتف: يرى النص فوق أي تطبيق ويلغيه بضغطة أو بكلمة «توقف». */
class SendHold(private val app: Application, private val graph: AppGraph) {
 private val lock = Mutex()
 private val _card = MutableStateFlow<HoldCard?>(null)
 /** لشاشة مرصاد نفسها حين لا تكون خدمة الوصول مفعّلة. */
 val card: StateFlow<HoldCard?> = _card
 @Volatile private var cancelled = false

 fun cancel() { cancelled = true }

 /** true إن مضت المهلة دون إلغاء. */
 suspend fun ask(h: HeldSend): Boolean = lock.withLock {
  cancelled = false
  val ar = graph.settings.settings.first().arabic
  val title = (if (ar) "يرسل" else "Sending") + (h.to?.let { if (ar) " إلى $it" else " to $it" } ?: "") + (if (ar) " على ${h.app}" else " on ${h.app}")
  val service = AccessibilityHub.service.value
  val overlay = service?.let { HoldOverlay(it, ar) }
  notice(title, h.text, ar)
  try {
   var left = MS
   while (left > 0 && !cancelled) {
    val c = HoldCard(title, h.text, left, MS)
    _card.value = c
    withContext(Dispatchers.Main) { overlay?.show(c, ::cancel) }
    delay(TICK); left -= TICK
   }
   !cancelled
  } finally {
   _card.value = null
   withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { overlay?.hide() }
   runCatching { app.getSystemService(NotificationManager::class.java)?.cancel(NOTE) }
  }
 }

 private fun notice(title: String, text: String, ar: Boolean) {
  val nm = app.getSystemService(NotificationManager::class.java) ?: return
  if (!nm.areNotificationsEnabled()) return
  nm.createNotificationChannel(NotificationChannel(CHANNEL, if (ar) "مهلة الإرسال" else "Before sending", if (AccessibilityHub.connected) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH))
  val stop = PendingIntent.getBroadcast(app, 64, Intent(app, HoldCancelReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
  runCatching { nm.notify(NOTE, Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text).setTimeoutAfter(MS + 1_000)
   .addAction(Notification.Action.Builder(null, if (ar) "ألغِ" else "Cancel", stop).build()).build()) }
 }

 private companion object { const val MS = 3_000L; const val TICK = 100L; const val NOTE = 55; const val CHANNEL = "hold" }
}

class HoldCancelReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) { (context.applicationContext as MirsadApp).graph.hold.cancel() }
}
