package ai.mirsad.models

import ai.mirsad.database.LocalModelEntity
import ai.mirsad.database.ModelDao
import ai.mirsad.network.Http
import ai.mirsad.network.await
import android.content.Context
import android.os.StatFs
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object ModelFiles {
 fun dir(ctx: Context, id: String) = File(ctx.noBackupFilesDir, "models/$id")
 fun file(ctx: Context, id: String, name: String) = File(dir(ctx, id), name)
 fun sha256(f: File): String {
  val md = MessageDigest.getInstance("SHA-256")
  f.inputStream().use { input -> val buf = ByteArray(256 * 1024); while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
  return md.digest().joinToString("") { "%02x".format(it) }
 }
 fun partial(ctx: Context, m: CatalogModel): Long = m.files.sumOf { f ->
  val done = file(ctx, m.id, f.name); val part = File(done.path + ".part")
  if (done.exists()) done.length() else if (part.exists()) part.length() else 0L
 }
}

/**
 * تنزيل قابل للاستكمال عبر WorkManager: يعمل كخدمة أمامية بإشعار تقدم فلا يوقفه النظام بعد عشر دقائق،
 * يكمل من حيث توقف بطلب Range ولو بعد أيام، ولا يحذف الجزء المنزّل إلا إن ثبت تلفه بالبصمة.
 */
class ModelDownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
 private var shownAt = 0L

 override suspend fun getForegroundInfo(): ForegroundInfo {
  val id = inputData.getString(KEY_ID).orEmpty()
  return info(ModelCatalog.byId(id)?.name ?: id, 0, 0, null)
 }

 private fun info(name: String, done: Long, total: Long, rate: Double?): ForegroundInfo {
  val ctx = applicationContext
  val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
  nm?.createNotificationChannel(android.app.NotificationChannel(CHANNEL, "تنزيل النماذج", android.app.NotificationManager.IMPORTANCE_LOW))
  val pct = if (total > 0) (done * 100 / total).toInt() else 0
  val eta = rate?.let { ResumePlan.eta(done, total, it) }
  val text = buildString {
   if (total > 0) append("$pct% · ${done / Limits.MiB} من ${total / Limits.MiB} م.ب")
   if (rate != null && rate > 1) append(" · ${"%.1f".format(rate / Limits.MiB)} م.ب/ث")
   if (eta != null) append(" · " + (if (eta >= 3600) "${eta / 3600} س ${(eta % 3600) / 60} د" else if (eta >= 60) "${eta / 60} د" else "$eta ث"))
  }
  val stop = WorkManager.getInstance(ctx).createCancelPendingIntent(getId())
  val n = android.app.Notification.Builder(ctx, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download)
   .setContentTitle("تنزيل $name").setContentText(text.ifEmpty { "يبدأ…" }).setOnlyAlertOnce(true).setOngoing(true)
   .setProgress(100, pct, total <= 0)
   .addAction(android.app.Notification.Action.Builder(null, "أوقف مؤقتاً", stop).build()).build()
  val nid = 7000 + (inputData.getString(KEY_ID).hashCode() and 0x3ff)
  return if (android.os.Build.VERSION.SDK_INT >= 29) ForegroundInfo(nid, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else ForegroundInfo(nid, n)
 }

 private suspend fun report(name: String, done: Long, total: Long, rate: Double?, stage: String? = null) {
  setProgress(if (stage == null) workDataOf(KEY_DONE to done, KEY_TOTAL to total) else workDataOf(KEY_DONE to done, KEY_TOTAL to total, KEY_STAGE to stage))
  val now = System.currentTimeMillis()
  if (now - shownAt > 1_500) { shownAt = now; runCatching { setForeground(info(name, done, total, rate)) } }
 }

 override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
  val id = inputData.getString(KEY_ID) ?: return@withContext Result.failure()
  val model = ModelCatalog.byId(id) ?: return@withContext Result.failure()
  val ctx = applicationContext
  // قد يمنع النظام الخدمة الأمامية إن بدأ العمل من الخلفية؛ يكمل التنزيل دونها
  runCatching { setForeground(info(model.name, ModelFiles.partial(ctx, model), model.size, null)) }
  val dir = ModelFiles.dir(ctx, id).apply { mkdirs() }
  val remaining = model.size - ModelFiles.partial(ctx, model)
  if (StatFs(dir.path).availableBytes < remaining + 200L * Limits.MiB) return@withContext Result.failure(workDataOf(KEY_ERROR to "storage"))
  // تتبع التحويلات عبر HTTPS فقط؛ سلامة الملف تضمنها البصمة المثبتة
  val http = Http.client(readSeconds = 45, callSeconds = 0).newBuilder().followRedirects(true).followSslRedirects(false).retryOnConnectionFailure(true)
   .addNetworkInterceptor { chain -> if (!chain.request().url.isHttps) throw java.io.IOException("insecure redirect"); chain.proceed(chain.request()) }.build()
  var done = ModelFiles.partial(ctx, model)
  try {
   for (f in model.files) {
    val target = ModelFiles.file(ctx, id, f.name)
    if (target.exists() && target.length() == f.size) continue
    target.parentFile?.mkdirs()
    val part = File(target.path + ".part")
    var have = if (part.exists()) part.length() else 0L
    var plan = ResumePlan.start(have, f.size)
    if (plan == ResumePlan.Start.Restart) { done -= have; part.delete(); have = 0; plan = ResumePlan.Start.From(0) }
    if (plan is ResumePlan.Start.From) {
     val req = Request.Builder().url(f.url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
     http.newCall(req).await().use { res ->
      when (ResumePlan.reply(res.code, have, ResumePlan.rangeStart(res.header("Content-Range")))) {
       ResumePlan.Reply.RETRY -> return@withContext Result.retry()
       ResumePlan.Reply.FAIL -> return@withContext Result.failure(workDataOf(KEY_ERROR to "http ${res.code}"))
       ResumePlan.Reply.ALREADY_DONE -> Unit
       ResumePlan.Reply.APPEND, ResumePlan.Reply.OVERWRITE -> {
        val append = res.code == 206 && ResumePlan.rangeStart(res.header("Content-Range")) == have && have > 0
        if (!append) { done -= have; have = 0 }
        FileOutputStream(part, append).use { out ->
         val src = res.body!!.byteStream()
         val buf = ByteArray(256 * 1024)
         var last = 0L; var t0 = System.nanoTime(); var b0 = done; var rate: Double? = null
         while (true) {
          ensureActive()
          val n = src.read(buf); if (n < 0) break
          out.write(buf, 0, n); done += n
          if (done - last > 2 * Limits.MiB) {
           last = done
           val dt = (System.nanoTime() - t0) / 1e9
           if (dt >= 2) { rate = (done - b0) / dt; t0 = System.nanoTime(); b0 = done }
           report(model.name, done, model.size, rate)
          }
         }
         out.fd.sync()
        }
       }
      }
     }
    }
    report(model.name, done, model.size, null, "verify")
    if (part.length() != f.size) return@withContext Result.retry()
    if (!ModelFiles.sha256(part).equals(f.sha256, true)) {
     part.delete()
     return@withContext Result.failure(workDataOf(KEY_ERROR to "checksum"))
    }
    check(part.renameTo(target))
   }
  } catch (e: kotlinx.coroutines.CancellationException) {
   throw e
  } catch (e: Exception) {
   // انقطاع الشبكة مؤقت دائماً: ينتظر عودتها ويكمل، مهما طال الانقطاع
   return@withContext Result.retry()
  }
  Result.success()
 }

 companion object {
  const val KEY_ID = "id"; const val KEY_DONE = "done"; const val KEY_TOTAL = "total"; const val KEY_ERROR = "error"; const val KEY_STAGE = "stage"
  private const val CHANNEL = "model_downloads"
  fun work(id: String) = "model-$id"
 }
}

/** مخلفات التنزيل: أجزاء لنماذج لم تعد في الكتالوج أو ملفات بلا أصحاب، تُعرض ثم تُنظَّف. */
object DownloadLeftovers {
 data class Leftover(val file: File, val bytes: Long, val model: String?, val resumable: Boolean)

 fun scan(ctx: Context, active: Set<String> = emptySet()): List<Leftover> {
  val root = File(ctx.noBackupFilesDir, "models")
  val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
  return dirs.flatMap { d ->
   val m = ModelCatalog.byId(d.name)
   val known = m?.files?.map { it.name }?.toSet().orEmpty()
   d.walkTopDown().filter { it.isFile }.mapNotNull { f ->
    val rel = f.relativeTo(d).path
    when {
     m == null -> Leftover(f, f.length(), null, false)
     f.name.endsWith(".part") && rel.removeSuffix(".part") in known -> if (d.name in active) null else Leftover(f, f.length(), d.name, true)
     rel !in known -> Leftover(f, f.length(), d.name, false)
     else -> null
    }
   }.toList()
  }
 }

 /** يحذف ما لا يمكن استكماله دائماً، والأجزاء القابلة للاستكمال فقط إن طُلب. */
 fun clean(ctx: Context, includeResumable: Boolean, active: Set<String> = emptySet()): Long {
  var freed = 0L
  scan(ctx, active).filter { includeResumable || !it.resumable }.forEach { l -> freed += l.bytes; l.file.delete() }
  File(ctx.noBackupFilesDir, "models").listFiles()?.filter { it.isDirectory && it.walkTopDown().none { f -> f.isFile } }?.forEach { it.deleteRecursively() }
  return freed
 }
}

enum class ModelState { NOT_DOWNLOADED, QUEUED, DOWNLOADING, PAUSED, VERIFYING, READY, FAILED }

data class ModelStatus(val model: CatalogModel, val state: ModelState, val done: Long, val error: String?)

/** إدارة النماذج: تنزيل، إيقاف مؤقت، استكمال، حذف، والتحقق من الاكتمال. */
class ModelStore(private val ctx: Context, private val dao: ModelDao) {
 private val wm get() = WorkManager.getInstance(ctx)

 fun download(id: String, wifiOnly: Boolean) {
  val req = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
   .setInputData(workDataOf(ModelDownloadWorker.KEY_ID to id))
   .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresStorageNotLow(true).build())
   .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
   .build()
  wm.enqueueUniqueWork(ModelDownloadWorker.work(id), ExistingWorkPolicy.KEEP, req)
 }

 /** الإيقاف المؤقت يلغي العمل ويحتفظ بالجزء المنزّل للاستكمال. */
 fun pause(id: String) { wm.cancelUniqueWork(ModelDownloadWorker.work(id)) }

 suspend fun delete(id: String) = withContext(Dispatchers.IO) {
  pause(id)
  ModelFiles.dir(ctx, id).deleteRecursively()
  dao.delete(id)
 }

 /** يتحقق من بصمة كل ملف منزّل؛ الملف التالف أو القديم يعني إعادة تنزيله. */
 fun verify(m: CatalogModel): Boolean = m.files.all { f -> val file = ModelFiles.file(ctx, m.id, f.name); file.exists() && file.length() == f.size && ModelFiles.sha256(file).equals(f.sha256, true) }

 /** يحذف الملفات التي لا تطابق بصمتها ويعيد تنزيلها، مبقياً على السليم منها. */
 fun repair(id: String, wifiOnly: Boolean) {
  val m = ModelCatalog.byId(id) ?: return
  m.files.forEach { f -> val file = ModelFiles.file(ctx, m.id, f.name); if (file.exists() && (file.length() != f.size || !ModelFiles.sha256(file).equals(f.sha256, true))) file.delete() }
  download(id, wifiOnly)
 }

 fun installed(m: CatalogModel) = m.files.all { val f = ModelFiles.file(ctx, m.id, it.name); f.exists() && f.length() == it.size }

 suspend fun register(m: CatalogModel) = withContext(Dispatchers.IO) {
  if (installed(m) && dao.get(m.id) == null) dao.upsert(LocalModelEntity(m.id, ModelFiles.dir(ctx, m.id).path, m.size, m.files.first().sha256, "READY", System.currentTimeMillis()))
 }

 fun status(id: String): Flow<ModelStatus> {
  val m = requireNotNull(ModelCatalog.byId(id))
  return wm.getWorkInfosForUniqueWorkFlow(ModelDownloadWorker.work(id)).map { infos ->
   val info = infos.firstOrNull()
   val done = info?.progress?.getLong(ModelDownloadWorker.KEY_DONE, -1)?.takeIf { it >= 0 } ?: ModelFiles.partial(ctx, m)
   val state = when {
    installed(m) -> ModelState.READY
    info == null -> if (done > 0) ModelState.PAUSED else ModelState.NOT_DOWNLOADED
    info.state == WorkInfo.State.RUNNING -> if (info.progress.getString(ModelDownloadWorker.KEY_STAGE) == "verify") ModelState.VERIFYING else ModelState.DOWNLOADING
    info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED -> ModelState.QUEUED
    info.state == WorkInfo.State.FAILED -> ModelState.FAILED
    info.state == WorkInfo.State.CANCELLED -> if (done > 0) ModelState.PAUSED else ModelState.NOT_DOWNLOADED
    else -> if (done > 0) ModelState.PAUSED else ModelState.NOT_DOWNLOADED
   }
   ModelStatus(m, state, done, info?.outputData?.getString(ModelDownloadWorker.KEY_ERROR))
  }
 }
}
