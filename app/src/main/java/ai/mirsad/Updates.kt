package ai.mirsad

import ai.mirsad.network.UpdatePolicy
import ai.mirsad.network.await
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface UpdateState {
 data object Idle : UpdateState
 data object Checking : UpdateState
 data object UpToDate : UpdateState
 data class Available(val version: String, val code: Int) : UpdateState
 data class Downloading(val done: Long, val total: Long) : UpdateState
 data object Installing : UpdateState
 data class Failed(val reason: String) : UpdateState
 data object Unsupported : UpdateState
}

/**
 * محدّث آمن: يقرأ version.json من إصدار latest-build، ينزّل الحزمة إلى مجلد updates في الذاكرة المؤقتة،
 * يتحقق أن موقّعها هو مفتاح المالك نفسه ثم يثبّتها عبر PackageInstaller، ويحذف الملف بعد التثبيت.
 */
class Updater(private val ctx: Context) {
 private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
 val state: StateFlow<UpdateState> = _state
 private val dir get() = File(ctx.cacheDir, "updates")
 private var lastCheck = 0L

 private val client = OkHttpClient.Builder()
  .followRedirects(true).followSslRedirects(false).retryOnConnectionFailure(true)
  .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
  .addNetworkInterceptor(Interceptor { chain ->
   val u = chain.request().url
   if (!UpdatePolicy.allowedHost(u.scheme, u.host)) throw IOException("host not allowed")
   chain.proceed(chain.request())
  }).build()

 private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

 @Suppress("DEPRECATION")
 private fun signers(info: android.content.pm.PackageInfo?): Set<String> =
  info?.signingInfo?.let { si -> (if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory)?.map { sha(it.toByteArray()) }?.toSet() }.orEmpty()

 private fun currentCode(): Long = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
 private fun installedSigners() = signers(ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES))

 /** يحذف ملفات التحديث القديمة؛ يُستدعى عند بدء التطبيق بعد التثبيت. */
 fun cleanup() { runCatching { dir.deleteRecursively() } }

 suspend fun check(force: Boolean = false) = withContext(Dispatchers.IO) {
  if (!force && System.currentTimeMillis() - lastCheck < 6 * 3600_000L) return@withContext
  if (UpdatePolicy.CERT_SHA256 !in installedSigners()) { _state.value = UpdateState.Unsupported; return@withContext }
  lastCheck = System.currentTimeMillis()
  _state.value = UpdateState.Checking
  _state.value = try {
   client.newCall(Request.Builder().url("${UpdatePolicy.BASE}/version.json").build()).await().use { r ->
    val remote = if (r.isSuccessful) UpdatePolicy.parse(r.body?.string().orEmpty()) else null
    when {
     remote == null -> UpdateState.Failed("bad response ${r.code}")
     UpdatePolicy.isNewer(remote, currentCode()) -> UpdateState.Available(remote.version, remote.code)
     else -> UpdateState.UpToDate
    }
   }
  } catch (e: IOException) { UpdateState.Failed("network") }
 }

 suspend fun downloadAndInstall() = withContext(Dispatchers.IO) {
  val target = _state.value as? UpdateState.Available ?: return@withContext
  dir.mkdirs()
  val apk = File(dir, "MIRSAD-AI-${target.code}.apk")
  try {
   client.newCall(Request.Builder().url("${UpdatePolicy.BASE}/MIRSAD-AI-Release.apk").build()).await().use { r ->
    val body = r.body ?: throw IOException("empty")
    val total = body.contentLength()
    if (!r.isSuccessful || total > UpdatePolicy.MAX_BYTES) throw IOException("http ${r.code}")
    body.byteStream().use { input -> apk.outputStream().use { out ->
     val buf = ByteArray(64 * 1024); var done = 0L
     while (true) {
      val n = input.read(buf); if (n < 0) break
      out.write(buf, 0, n); done += n
      if (done > UpdatePolicy.MAX_BYTES) throw IOException("too large")
      _state.value = UpdateState.Downloading(done, total)
     }
    } }
   }
   @Suppress("DEPRECATION") val info = ctx.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES)
   when {
    info == null || info.packageName != ctx.packageName -> throw SecurityException("package")
    info.longVersionCode <= currentCode() -> throw SecurityException("version")
    !UpdatePolicy.signerOk(signers(info), installedSigners()) -> throw SecurityException("signature")
   }
   _state.value = UpdateState.Installing
   install(apk)
  } catch (e: SecurityException) { apk.delete(); _state.value = UpdateState.Failed("verify: " + e.message) }
  catch (e: IOException) { apk.delete(); _state.value = UpdateState.Failed("download") }
 }

 fun canInstall() = ctx.packageManager.canRequestPackageInstalls()

 private fun install(apk: File) {
  val pi = ctx.packageManager.packageInstaller
  val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
   setAppPackageName(ctx.packageName)
   if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
  }
  val id = pi.createSession(params)
  pi.openSession(id).use { s ->
   apk.inputStream().use { input -> s.openWrite("base.apk", 0, apk.length()).use { out -> input.copyTo(out); s.fsync(out) } }
   val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
   s.commit(PendingIntent.getBroadcast(ctx, 31, Intent(ctx, InstallReceiver::class.java).setPackage(ctx.packageName), flags).intentSender)
  }
  apk.delete()
 }

 internal fun onResult(status: Int, message: String?) {
  if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
   cleanup(); _state.value = UpdateState.Failed(message ?: "install $status")
  }
 }
}

/** يستقبل نتيجة جلسة التثبيت ويطلب تأكيد المستخدم حين يلزم. */
class InstallReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) {
  val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
  if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
   @Suppress("DEPRECATION") val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)
   confirm?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
  }
  (context.applicationContext as MirsadApp).graph.updater.onResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
 }
}
