package ai.mirsad

import ai.mirsad.agent.SheetOrder
import ai.mirsad.agent.SheetOutcome
import ai.mirsad.agent.Sheets
import ai.mirsad.common.TextSafety
import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** ملفات صاحب الهاتف: يجد ملف الجداول الذي يقصده، ويحسب فيه مباشرة دون لمس الشاشة. */
class FilesHub(private val app: Application) {
 private val roots get() = Environment.getExternalStorageDirectory().let { sd ->
  listOf("Download", "Documents", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents", "WhatsApp/Media/WhatsApp Documents", "Telegram/Telegram Documents", "Android/media/org.telegram.messenger/Telegram/Telegram Documents", "Desktop", "").map { File(sd, it) }
 }

 fun allowed(): Boolean = if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
 else app.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

 /** شاشة «الوصول إلى كل الملفات» لمرصاد؛ لا يمنحه التطبيق لنفسه. */
 fun openAccess(ctx: Context) {
  val i = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + app.packageName))
  else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName))
  runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
 }

 /** ملفات الجداول، الأحدث أولاً. [hint] جزء من الاسم إن ذكره. */
 fun sheets(hint: String?): List<File> {
  val seen = HashSet<String>(); val out = ArrayList<File>()
  for (r in roots) r.walkTopDown().maxDepth(if (r.path == Environment.getExternalStorageDirectory().path) 1 else 3)
   .onEnter { !it.name.startsWith(".") && it.name != "Android" || it == r }
   .filter { it.isFile && it.extension.lowercase() in EXT && !it.name.startsWith(".") && seen.add(it.canonicalPath) }.forEach { out += it }
  val sorted = out.sortedByDescending { it.lastModified() }
  if (hint.isNullOrBlank()) return sorted
  val h = TextSafety.normalizeArabic(hint)
  return sorted.filter { f -> TextSafety.normalizeArabic(f.nameWithoutExtension).let { it.contains(h) || h.contains(it) || h.split(' ').all { w -> it.contains(w.removePrefix("ال")) } } }
 }

 suspend fun run(f: File, o: SheetOrder, overwrite: Boolean): SheetOutcome = withContext(Dispatchers.IO) { Sheets.run(f, o, overwrite) }

 /** يفتحه في تطبيق الجداول إن وُجد، ليرى النتيجة. */
 fun show(f: File): Boolean {
  val uri = runCatching { FileProvider.getUriForFile(app, app.packageName + ".files", f) }.getOrNull() ?: return false
  val type = if (f.extension.equals("csv", true)) "text/csv" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
  val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
  if (app.packageManager.queryIntentActivities(i, 0).isEmpty()) return false
  return runCatching { app.startActivity(i); true }.getOrDefault(false)
 }

 companion object { val EXT = setOf("xlsx", "xlsm", "csv", "xls") }
}
