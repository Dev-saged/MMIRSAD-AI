package ai.mirsad

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * تصوير الشاشة على Android 10 حيث لا تتيح خدمة الوصول اللقطات: موافقة واحدة لكل جلسة عبر MediaProjection،
 * ثم شاشة افتراضية صغيرة تُقرأ منها آخر صورة عند الحاجة فقط. لا تُحفظ الصور ولا تُرسل.
 */
object ProjectionHub {
 private val _active = MutableStateFlow(false)
 val active: StateFlow<Boolean> = _active
 private var projection: MediaProjection? = null
 private var display: VirtualDisplay? = null
 private var reader: ImageReader? = null
 private var thread: HandlerThread? = null

 val needed get() = Build.VERSION.SDK_INT < 30

 fun consentIntent(ctx: Context): Intent = ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()

 internal fun begin(ctx: Context, code: Int, data: Intent) {
  stop()
  val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
  val p = runCatching { mpm.getMediaProjection(code, data) }.getOrNull() ?: return
  val m = ctx.resources.displayMetrics
  val scale = if (m.widthPixels > 1080) 1080f / m.widthPixels else 1f
  val w = (m.widthPixels * scale).toInt(); val h = (m.heightPixels * scale).toInt()
  val t = HandlerThread("mirsad-projection").apply { start() }
  val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
  p.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stop() } }, Handler(t.looper))
  display = p.createVirtualDisplay("mirsad", w, h, m.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, Handler(t.looper))
  projection = p; reader = r; thread = t
  _active.value = true
 }

 /** آخر إطار بمقياس الشاشة الحقيقية تقريباً؛ null إن لم تُمنح الموافقة. */
 fun capture(): Bitmap? {
  val r = reader ?: return null
  val img = runCatching { r.acquireLatestImage() }.getOrNull() ?: return null
  return try {
   val plane = img.planes[0]
   val padding = plane.rowStride - plane.pixelStride * img.width
   val bmp = Bitmap.createBitmap(img.width + padding / plane.pixelStride, img.height, Bitmap.Config.ARGB_8888)
   bmp.copyPixelsFromBuffer(plane.buffer)
   if (padding == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, img.width, img.height).also { bmp.recycle() }
  } catch (_: Throwable) { null } finally { img.close() }
 }

 fun stop() {
  runCatching { display?.release() }; runCatching { reader?.close() }; runCatching { projection?.stop() }; runCatching { thread?.quitSafely() }
  display = null; reader = null; projection = null; thread = null
  _active.value = false
 }
}

/** خدمة أمامية يشترطها النظام طوال التصوير؛ تتوقف بإيقاف المستخدم أو انتهاء الجلسة. */
class ProjectionService : Service() {
 override fun onBind(intent: Intent?): IBinder? = null

 override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
  if (intent?.action == "stop") { ProjectionHub.stop(); stopSelf(); return START_NOT_STICKY }
  val nm = getSystemService(NotificationManager::class.java)
  nm.createNotificationChannel(NotificationChannel("projection", "Screen reading", NotificationManager.IMPORTANCE_LOW))
  val ar = java.util.Locale.getDefault().language == "ar"
  val stop = android.app.PendingIntent.getService(this, 51, Intent(this, ProjectionService::class.java).setAction("stop"), android.app.PendingIntent.FLAG_IMMUTABLE)
  val n = Notification.Builder(this, "projection").setSmallIcon(R.drawable.ic_notification)
   .setContentTitle(if (ar) "مرصاد يستطيع قراءة صورة الشاشة" else "Mirsad can read the screen image")
   .setContentText(if (ar) "للتطبيقات التي تخفي عناصرها. الصور لا تُحفظ." else "For apps that hide their elements. Images are never stored.")
   .addAction(Notification.Action.Builder(null, if (ar) "إيقاف" else "Stop", stop).build())
   .setOngoing(true).build()
  if (Build.VERSION.SDK_INT >= 29) startForeground(52, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(52, n)
  val code = intent?.getIntExtra("code", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
  @Suppress("DEPRECATION") val data = intent?.getParcelableExtra<Intent>("data")
  if (code == Activity.RESULT_OK && data != null) ProjectionHub.begin(this, code, data) else { stopSelf() }
  return START_NOT_STICKY
 }

 override fun onDestroy() { ProjectionHub.stop(); super.onDestroy() }

 companion object {
  fun start(ctx: Context, code: Int, data: Intent) {
   ctx.startForegroundService(Intent(ctx, ProjectionService::class.java).putExtra("code", code).putExtra("data", data))
  }
 }
}
