package ai.mirsad.network

import ai.mirsad.common.ErrorCode
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class Connection { HTTPS, LAN }

/** خطأ شبكي مصنّف دون أي تفاصيل حساسة. */
/** نوعها IOException عمداً: كل من يعالج انقطاع الشبكة يلتقطها، وإلا سقط التطبيق عند فتحه بلا إنترنت. */
class NetworkException(val code: ErrorCode, val http: Int = 0, val beforeResponse: Boolean = false, message: String = code.name) : IOException(message)

/**
 * سياسة العناوين: HTTPS إلزامي، وHTTP مسموح فقط لعناوين الشبكة المحلية الخاصة عند اختيار اتصال LAN صراحة.
 * لا بيانات اعتماد داخل العنوان، ولا استعلام أو جزء.
 */
object EndpointPolicy {
 private val privateV4 = Regex("^(10\\.\\d+|192\\.168|172\\.(1[6-9]|2\\d|3[01])|127\\.\\d+)\\.\\d+\\.\\d+$")

 fun isPrivateHost(host: String) = host == "localhost" || host.endsWith(".local") || privateV4.matches(host)

 fun validate(url: String, connection: Connection): HttpUrl? {
  val u = (url.trim().trimEnd('/') + "/").toHttpUrlOrNull() ?: return null
  if (u.username.isNotEmpty() || u.password.isNotEmpty() || u.query != null || u.fragment != null) return null
  return when {
   u.isHttps -> u
   connection == Connection.LAN && isPrivateHost(u.host) -> u
   else -> null
  }
 }

 fun validModel(id: String) = id.length in 1..160 && id.none { it.isISOControl() || it.isWhitespace() }
 fun validKey(k: String) = k.length in 1..512 && k.all { it.code in 33..126 }
}

object Http {
 /** عميل بلا إعادة توجيه ولا إعادة محاولة تلقائية، بمهلات محددة. */
 fun client(readSeconds: Long = 45, callSeconds: Long = 60): OkHttpClient = OkHttpClient.Builder()
  .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
  .connectTimeout(10, TimeUnit.SECONDS).readTimeout(readSeconds, TimeUnit.SECONDS).callTimeout(callSeconds, TimeUnit.SECONDS).build()

 fun codeOf(http: Int) = when (http) {
  401, 403 -> ErrorCode.AUTH
  404 -> ErrorCode.NOT_FOUND
  408 -> ErrorCode.TIMEOUT
  429 -> ErrorCode.QUOTA
  in 500..599 -> ErrorCode.NETWORK
  else -> ErrorCode.UNKNOWN
 }
}

/** استدعاء قابل للإلغاء: إلغاء الكوروتين يلغي الطلب الشبكي فوراً. */
suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
 cont.invokeOnCancellation { runCatching { cancel() } }
 enqueue(object : Callback {
  override fun onFailure(call: Call, e: IOException) {
   if (cont.isActive) cont.resumeWithException(NetworkException(if (e is java.net.SocketTimeoutException) ErrorCode.TIMEOUT else ErrorCode.NETWORK, beforeResponse = true))
  }
  override fun onResponse(call: Call, response: Response) { if (cont.isActive) cont.resume(response) else response.close() }
 })
}
