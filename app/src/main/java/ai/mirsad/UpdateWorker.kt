package ai.mirsad

import ai.mirsad.models.ResumePlan
import ai.mirsad.network.UpdatePolicy
import ai.mirsad.network.await
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * تنزيل التحديث في الخلفية بالكامل: يعيش بعد إغلاق التطبيق، يكمل من حيث انقطع ولو بعد أيام،
 * ويعرض التقدم في إشعار. التحقق من التوقيع يبقى في Updater قبل أي تثبيت.
 */
class UpdateDownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
 private var shownAt = 0L

 override suspend fun getForegroundInfo(): ForegroundInfo = info(inputData.getString(KEY_VERSION).orEmpty(), 0, 0, null)

 private fun info(version: String, done: Long, total: Long, rate: Double?): ForegroundInfo {
  val ctx = applicationContext
  val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
  nm?.createNotificationChannel(android.app.NotificationChannel(CHANNEL, "تنزيل التحديث", android.app.NotificationManager.IMPORTANCE_LOW))
  val pct = if (total > 0) (done * 100 / total).toInt() else 0
  val mib = 1024 * 1024
  val text = buildString {
   if (total > 0) append("$pct% · ${done / mib} من ${total / mib} م.ب")
   if (rate != null && rate > 1) append(" · ${"%.1f".format(rate / mib)} م.ب/ث")
   ResumePlan.eta(done, total, rate ?: 0.0)?.let { append(" · " + if (it >= 60) "${it / 60} د" else "$it ث") }
  }
  val stop = WorkManager.getInstance(ctx).createCancelPendingIntent(id)
  val n = android.app.Notification.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notification)
   .setContentTitle("مرصاد $version يُنزَّل").setContentText(text.ifEmpty { "يبدأ…" }).setOnlyAlertOnce(true).setOngoing(true)
   .setProgress(100, pct, total <= 0).addAction(android.app.Notification.Action.Builder(null, "أوقف مؤقتاً", stop).build()).build()
  return ForegroundInfo(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
 }

 override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
  val version = inputData.getString(KEY_VERSION) ?: return@withContext Result.failure()
  val code = inputData.getInt(KEY_CODE, -1).takeIf { it > 0 } ?: return@withContext Result.failure()
  val ctx = applicationContext
  runCatching { setForeground(info(version, 0, 0, null)) }
  val dir = File(ctx.filesDir, "updates").apply { mkdirs() }
  val apk = File(dir, "MIRSAD-AI-$code.apk")
  if (apk.isFile) return@withContext Result.success()
  val part = File(dir, "MIRSAD-AI-$code.part")
  try {
   var have = if (part.exists()) part.length() else 0L
   if (have > UpdatePolicy.MAX_BYTES) { part.delete(); have = 0 }
   val req = Request.Builder().url(UpdatePolicy.apkUrl(version)).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
   Updater.http.newCall(req).await().use { res ->
    when (ResumePlan.reply(res.code, have, ResumePlan.rangeStart(res.header("Content-Range")))) {
     ResumePlan.Reply.RETRY -> return@withContext Result.retry()
     ResumePlan.Reply.FAIL -> return@withContext Result.failure(workDataOf(KEY_ERROR to "http ${res.code}"))
     ResumePlan.Reply.ALREADY_DONE -> Unit
     ResumePlan.Reply.APPEND, ResumePlan.Reply.OVERWRITE -> {
      val append = res.code == 206 && have > 0 && ResumePlan.rangeStart(res.header("Content-Range")) == have
      if (!append) have = 0
      val body = res.body ?: throw IOException("empty")
      val total = have + body.contentLength().coerceAtLeast(0)
      if (total > UpdatePolicy.MAX_BYTES) return@withContext Result.failure(workDataOf(KEY_ERROR to "too large"))
      FileOutputStream(part, append).use { out ->
       val src = body.byteStream(); val buf = ByteArray(128 * 1024)
       var done = have; var last = 0L; var t0 = System.nanoTime(); var b0 = done; var rate: Double? = null
       while (true) {
        ensureActive()
        val n = src.read(buf); if (n < 0) break
        out.write(buf, 0, n); done += n
        if (done > UpdatePolicy.MAX_BYTES) return@withContext Result.failure(workDataOf(KEY_ERROR to "too large"))
        if (done - last > 512 * 1024) {
         last = done
         val dt = (System.nanoTime() - t0) / 1e9
         if (dt >= 2) { rate = (done - b0) / dt; t0 = System.nanoTime(); b0 = done }
         setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
         val now = System.currentTimeMillis()
         if (now - shownAt > 1_500) { shownAt = now; runCatching { setForeground(info(version, done, total, rate)) } }
        }
       }
       out.fd.sync()
      }
     }
    }
   }
   if (!part.renameTo(apk)) return@withContext Result.retry()
  } catch (e: kotlinx.coroutines.CancellationException) {
   throw e
  } catch (e: IOException) {
   return@withContext Result.retry()
  }
  Result.success()
 }

 companion object {
  const val KEY_VERSION = "version"; const val KEY_CODE = "code"; const val KEY_DONE = "done"; const val KEY_TOTAL = "total"; const val KEY_ERROR = "error"
  const val WORK = "app-update"
  private const val CHANNEL = "update_download"

  fun enqueue(ctx: Context, version: String, code: Int) {
   val req = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
    .setInputData(workDataOf(KEY_VERSION to version, KEY_CODE to code))
    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
    .build()
   WorkManager.getInstance(ctx).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, req)
  }
 }
}
