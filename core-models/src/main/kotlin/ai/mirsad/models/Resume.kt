package ai.mirsad.models

/** قرار الاستكمال لملف جزئي: نكمل، أو نتحقق مباشرة، أو نبدأ من جديد؛ دون أن نخسر ما نزل بلا سبب. */
object ResumePlan {
 sealed interface Start {
  /** اطلب من البايت have. */
  data class From(val have: Long) : Start
  /** الملف الجزئي مكتمل الحجم: تحقق من البصمة ولا تطلب شيئاً. */
  data object Verify : Start
  /** الجزء أكبر من الحجم المتوقع: تالف، يُحذف ويبدأ من الصفر. */
  data object Restart : Start
 }

 fun start(have: Long, size: Long): Start = when {
  size > 0 && have == size -> Start.Verify
  size > 0 && have > size -> Start.Restart
  else -> Start.From(have.coerceAtLeast(0))
 }

 enum class Reply { APPEND, OVERWRITE, ALREADY_DONE, RETRY, FAIL }

 /** ماذا نفعل بردّ الخادم: 206 نكمل، 200 نبدأ من الصفر، 416 يعني اكتمل الجزء، والأخطاء المؤقتة تُعاد. */
 fun reply(code: Int, have: Long, contentRangeStart: Long?): Reply = when {
  code == 206 && have > 0 && contentRangeStart == have -> Reply.APPEND
  code == 206 && have > 0 -> Reply.OVERWRITE
  code in 200..299 -> Reply.OVERWRITE
  code == 416 && have > 0 -> Reply.ALREADY_DONE
  code in 500..599 || code in setOf(403, 408, 409, 425, 429) -> Reply.RETRY
  else -> Reply.FAIL
 }

 /** بداية المدى من ترويسة Content-Range: «bytes 100-199/200». */
 fun rangeStart(header: String?): Long? = header?.substringAfter("bytes ", "")?.substringBefore('-')?.trim()?.toLongOrNull()

 /** سرعة ووقت متبقٍ مقروءان. */
 fun eta(done: Long, total: Long, bytesPerSec: Double): Long? = if (bytesPerSec <= 1 || total <= done) null else ((total - done) / bytesPerSec).toLong()
}
