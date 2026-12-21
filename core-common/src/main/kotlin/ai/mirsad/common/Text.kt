package ai.mirsad.common

/** تنقية النصوص القادمة من المستخدم أو الشاشة أو النماذج قبل أي استخدام. */
object TextSafety {
 fun safe(s: String) = s.isNotBlank() && s.none { it.isISOControl() || it.category == CharCategory.FORMAT }

 fun clean(s: String, max: Int): String =
  s.filterNot { (it.isISOControl() && it != ' ') || it.category == CharCategory.FORMAT }
   .replace(Regex("\\s+"), " ").trim().take(max)

 /** يوحّد الحروف العربية الشائعة للمطابقة التقريبية. */
 fun normalizeArabic(s: String): String = s.lowercase()
  .replace(Regex("[\u064B-\u0652\u0640]"), "")
  .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
  .replace('ة', 'ه').replace('ى', 'ي')
  .replace(Regex("\\s+"), " ").trim()
}

/** يخفي الأسرار قبل أي تسجيل أو عرض للخطأ. */
object Redact {
 private val patterns = listOf(
  Regex("(?i)bearer\\s+[A-Za-z0-9._\\-]{8,}"),
  Regex("\\b(sk|rk|pk|gsk|xai|AIza)[-_A-Za-z0-9]{12,}"),
  Regex("(?i)(api[_-]?key|token|secret|password)\\s*[=:]\\s*\\S+"),
  Regex("\\b[A-Za-z0-9+/_\\-]{32,}={0,2}\\b"),
 )
 fun text(s: String): String = patterns.fold(s) { acc, r -> r.replace(acc, "[redacted]") }
}

enum class ErrorCode { NETWORK, TIMEOUT, AUTH, QUOTA, NOT_FOUND, INVALID_INPUT, PERMISSION, UNSUPPORTED, CANCELLED, STORAGE, MEMORY, UNKNOWN }

sealed interface Outcome<out T> {
 data class Ok<T>(val value: T) : Outcome<T>
 data class Err(val code: ErrorCode, val detail: String = "") : Outcome<Nothing>
}

inline fun <T> outcome(block: () -> T): Outcome<T> = try {
 Outcome.Ok(block())
} catch (e: java.util.concurrent.CancellationException) {
 throw e
} catch (e: java.net.SocketTimeoutException) {
 Outcome.Err(ErrorCode.TIMEOUT)
} catch (e: java.io.IOException) {
 Outcome.Err(ErrorCode.NETWORK, Redact.text(e.message.orEmpty()))
} catch (e: IllegalArgumentException) {
 Outcome.Err(ErrorCode.INVALID_INPUT, Redact.text(e.message.orEmpty()))
} catch (e: OutOfMemoryError) {
 Outcome.Err(ErrorCode.MEMORY)
} catch (e: Exception) {
 Outcome.Err(ErrorCode.UNKNOWN, Redact.text(e.message.orEmpty()))
}

/** رسائل عربية وإنجليزية موحدة للمستخدم بلا تتبع مكدس. */
object ErrorText {
 fun of(code: ErrorCode, ar: Boolean): String = when (code) {
  ErrorCode.NETWORK -> if (ar) "تعذر الاتصال. تحقق من الشبكة." else "Connection failed. Check the network."
  ErrorCode.TIMEOUT -> if (ar) "انتهت المهلة قبل الرد." else "The request timed out."
  ErrorCode.AUTH -> if (ar) "المفتاح غير صالح أو لا يملك صلاحية." else "The key is invalid or lacks access."
  ErrorCode.QUOTA -> if (ar) "بلغت حد الاستخدام. انتظر أو راجع حصتك." else "Rate limit reached. Wait or check your quota."
  ErrorCode.NOT_FOUND -> if (ar) "العنوان أو النموذج غير موجود." else "Endpoint or model not found."
  ErrorCode.INVALID_INPUT -> if (ar) "المدخلات غير صالحة." else "Invalid input."
  ErrorCode.PERMISSION -> if (ar) "هذه الميزة تحتاج إذناً لم يُمنح." else "This feature needs a permission that is not granted."
  ErrorCode.UNSUPPORTED -> if (ar) "غير مدعوم على هذا الجهاز أو المزود." else "Not supported on this device or provider."
  ErrorCode.CANCELLED -> if (ar) "أُلغيت العملية." else "Cancelled."
  ErrorCode.STORAGE -> if (ar) "تعذر الحفظ أو القراءة من التخزين." else "Storage read or write failed."
  ErrorCode.MEMORY -> if (ar) "الذاكرة المتاحة لا تكفي." else "Not enough free memory."
  ErrorCode.UNKNOWN -> if (ar) "حدث خطأ غير متوقع." else "Unexpected error."
 }
}
