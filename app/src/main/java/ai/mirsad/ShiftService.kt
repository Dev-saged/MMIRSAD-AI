package ai.mirsad

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** خدمة أمامية تبقي عملية مرصاد حيّة طوال الوردية وتعرض ما يعمل الآن في إشعار دائم. */
class ShiftService : Service() {
 private var job: Job? = null

 override fun onBind(intent: Intent?): IBinder? = null

 override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
  val graph = (application as MirsadApp).graph
  if (intent?.action == STOP) { graph.shifts.arm(false); stopSelf(); return START_NOT_STICKY }
  val nm = getSystemService(NotificationManager::class.java)
  nm?.createNotificationChannel(NotificationChannel(CHANNEL, "الوردية", NotificationManager.IMPORTANCE_LOW))
  val first = note("بانتظار ساعات الوردية")
  runCatching { if (Build.VERSION.SDK_INT >= 34) startForeground(ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, first) }
   .onFailure { stopSelf(); return START_NOT_STICKY }
  job?.cancel()
  job = graph.scope.launch {
   graph.shifts.ui.map { u ->
    when {
     !u.armed -> null
     u.paused -> "متوقفة مؤقتاً"
     u.task != null -> "يعمل الآن: ${u.task} · إنجازات ${u.today.size}"
     else -> "بانتظار ساعات الوردية ${u.plan.start}–${u.plan.end} · إنجازات ${u.today.size}"
    }
   }.distinctUntilChanged().collect { text -> if (text == null) stopSelf() else runCatching { nm?.notify(ID, note(text)) } }
  }
  return START_STICKY
 }

 private fun note(text: String): Notification {
  val open = PendingIntent.getActivity(this, 61, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
  val stop = PendingIntent.getService(this, 62, Intent(this, ShiftService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
  return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle("الوردية").setContentText(text)
   .setOngoing(true).setContentIntent(open).addAction(Notification.Action.Builder(null, "أنهِ الوردية", stop).build()).build()
 }

 override fun onDestroy() { job?.cancel(); super.onDestroy() }

 companion object {
  private const val CHANNEL = "shift"
  private const val ID = 60
  private const val STOP = "ai.mirsad.shift.STOP"

  /** يعيد false إن منع النظام بدء الخدمة من الخلفية؛ تكمل الوردية دونها. */
  fun start(ctx: Context): Boolean = runCatching { ctx.startForegroundService(Intent(ctx, ShiftService::class.java)) }.isSuccess
  fun stop(ctx: Context) { runCatching { ctx.stopService(Intent(ctx, ShiftService::class.java)) } }
 }
}
