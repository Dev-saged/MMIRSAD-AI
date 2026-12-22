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
 * تنزيل قابل للاستكمال عبر WorkManager: يكمل من حيث توقف بطلب Range، ويتحقق من SHA-256 لكل ملف،
 * ولا يعتمد النموذج إلا بعد مطابقة البصمة.
 */
class ModelDownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
 override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
  val id = inputData.getString(KEY_ID) ?: return@withContext Result.failure()
  val model = ModelCatalog.byId(id) ?: return@withContext Result.failure()
  val ctx = applicationContext
  val dir = ModelFiles.dir(ctx, id).apply { mkdirs() }
  val remaining = model.size - ModelFiles.partial(ctx, model)
  if (StatFs(dir.path).availableBytes < remaining + 200L * Limits.MiB) return@withContext Result.failure(workDataOf(KEY_ERROR to "storage"))
  // تتبع التحويلات عبر HTTPS فقط؛ سلامة الملف تضمنها البصمة المثبتة
  val http = Http.client(readSeconds = 60, callSeconds = 0).newBuilder().followRedirects(true).followSslRedirects(false)
   .addNetworkInterceptor { chain -> if (!chain.request().url.isHttps) throw java.io.IOException("insecure redirect"); chain.proceed(chain.request()) }.build()
  var done = ModelFiles.partial(ctx, model)
  try {
   for (f in model.files) {
    val target = ModelFiles.file(ctx, id, f.name)
    if (target.exists() && target.length() == f.size) continue
    target.parentFile?.mkdirs()
    val part = File(target.path + ".part")
    val have = if (part.exists()) part.length() else 0L
    val req = Request.Builder().url(f.url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
    http.newCall(req).await().use { res ->
     if (!res.isSuccessful) return@withContext if (res.code in 500..599 || res.code == 429) Result.retry() else Result.failure(workDataOf(KEY_ERROR to "http ${res.code}"))
     val append = res.code == 206 && have > 0
     if (!append) done -= have
     FileOutputStream(part, append).use { out ->
      val src = res.body!!.byteStream()
      val buf = ByteArray(256 * 1024)
      var last = 0L
      while (true) {
       ensureActive()
       val n = src.read(buf); if (n < 0) break
       out.write(buf, 0, n); done += n
       if (done - last > 4 * Limits.MiB) { last = done; setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to model.size)) }
      }
      out.fd.sync()
     }
    }
    setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to model.size, KEY_STAGE to "verify"))
    if (part.length() != f.size || !ModelFiles.sha256(part).equals(f.sha256, true)) {
     part.delete()
     return@withContext Result.failure(workDataOf(KEY_ERROR to "checksum"))
    }
    check(part.renameTo(target))
   }
  } catch (e: kotlinx.coroutines.CancellationException) {
   throw e
  } catch (e: Exception) {
   return@withContext if (runAttemptCount < 20) Result.retry() else Result.failure(workDataOf(KEY_ERROR to "network"))
  }
  Result.success()
 }

 companion object {
  const val KEY_ID = "id"; const val KEY_DONE = "done"; const val KEY_TOTAL = "total"; const val KEY_ERROR = "error"; const val KEY_STAGE = "stage"
  fun work(id: String) = "model-$id"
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
   .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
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
