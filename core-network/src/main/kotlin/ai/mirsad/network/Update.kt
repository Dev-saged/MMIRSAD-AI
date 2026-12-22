package ai.mirsad.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** قواعد التحديث الآمن: مصدر واحد معروف، HTTPS فقط، ونسخة أحدث بتوقيع المالك نفسه. */
object UpdatePolicy {
 const val REPO = "Dev-saged/MMIRSAD-AI"
 const val BASE = "https://github.com/$REPO/releases/latest/download"
 const val CERT_SHA256 = "0459747c235c5f14e2b077059c28e09e8a993ac7c82e8c9b7fe73588ce79ec2c"
 const val MAX_BYTES = 250L * 1024 * 1024

 /** رابط ثابت لإصدار محدد: الاستكمال لا يخلط بايتات إصدارين إن نُشر جديد أثناء التنزيل. */
 fun apkUrl(version: String) = "https://github.com/$REPO/releases/download/v$version/MIRSAD-AI-Release.apk"

 data class Remote(val version: String, val code: Int)

 fun allowedHost(scheme: String, host: String): Boolean = scheme == "https" &&
  (host == "github.com" || host == "objects.githubusercontent.com" || host == "release-assets.githubusercontent.com" || host.endsWith(".githubusercontent.com"))

 fun parse(body: String): Remote? = runCatching {
  val o = Json.parseToJsonElement(body.take(4096)).jsonObject
  val v = o["version"]!!.jsonPrimitive.content
  val c = o["versionCode"]!!.jsonPrimitive.intOrNull!!
  if (!v.matches(Regex("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")) || c <= 0) null else Remote(v, c)
 }.getOrNull()

 /** أبرز الإضافات من ملاحظات الإصدار: أول بنود قائمة «الإضافات» بلا تنسيق. */
 fun highlights(md: String, max: Int = 4): List<String> {
  val lines = md.lines()
  val start = lines.indexOfFirst { it.trim().startsWith("## ") && (it.contains("الإضافات") || it.contains("Added", true)) }
  val section = if (start >= 0) lines.drop(start + 1).takeWhile { !it.trim().startsWith("## ") } else lines
  return section.filter { it.trimStart().startsWith("- ") && !it.startsWith("  ") }
   .map { it.trim().removePrefix("- ").replace(Regex("\\*\\*|`"), "").replace(Regex("\\s*\\(.*?\\)"), "").substringBefore(":").trim() }
   .filter { it.isNotBlank() }.take(max)
 }

 fun isNewer(remote: Remote, currentCode: Long) = remote.code > currentCode

 /** يقبل الحزمة فقط إن طابق موقّعها المفتاح المثبّت وتوقيع النسخة المثبتة حالياً. */
 fun signerOk(archive: Set<String>, installed: Set<String>): Boolean =
  archive.isNotEmpty() && archive == installed && CERT_SHA256 in archive
}
