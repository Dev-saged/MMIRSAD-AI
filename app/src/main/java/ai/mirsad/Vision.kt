package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelFiles
import ai.mirsad.tools.Bounds
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * قراءة الشاشة بالصورة عند ضعف شجرة الوصول: لقطة عبر خدمة الوصول (Android 11+) أو MediaProjection (Android 10)
 * ثم OCR محلي بـ Tesseract (عربي + إنجليزي). الصورة تبقى في الذاكرة ولا تُحفظ ولا تُرسل.
 */
class VisionReader(private val ctx: Context) {
 private val lock = Mutex()
 private var api: TessBaseAPI? = null
 private val model get() = ModelCatalog.byId("tessdata")

 fun installed(): Boolean = model?.files?.all { f -> ModelFiles.file(ctx, "tessdata", f.name).let { it.exists() && it.length() == f.size } } == true
 fun available() = installed() && (Build.VERSION.SDK_INT >= 30 || ProjectionHub.active.value)

 internal suspend fun screenshot(): Bitmap? {
  if (Build.VERSION.SDK_INT < 30) return ProjectionHub.capture()
  val svc = AccessibilityHub.service.value ?: return null
  return withTimeoutOrNull(3000) {
   suspendCancellableCoroutine { cont ->
    svc.takeScreenshot(Display.DEFAULT_DISPLAY, ctx.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
     override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
      val bmp = runCatching { Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
      r.hardwareBuffer.close()
      if (cont.isActive) cont.resume(bmp)
     }
     override fun onFailure(errorCode: Int) { if (cont.isActive) cont.resume(null) }
    })
   }
  }
 }

 private fun engine(): TessBaseAPI? {
  api?.let { return it }
  val dataPath = ModelFiles.dir(ctx, "tessdata").parentFile?.absolutePath ?: return null
  val t = TessBaseAPI()
  return if (runCatching { t.init(dataPath, "ara+eng") }.getOrDefault(false)) t.also { api = it } else { t.recycle(); null }
 }

 /** عناصر نصية مستخرجة من الصورة؛ معرفاتها تبدأ من 10000 كي لا تتعارض مع عقد الوصول. */
 suspend fun read(screen: ScreenState): List<UiElement> = lock.withLock {
  if (!available()) return emptyList()
  val shot = screenshot() ?: return emptyList()
  withContext(Dispatchers.Default) {
   try {
    val scale = if (shot.width > 1080) 1080f / shot.width else 1f
    val img = if (scale < 1f) Bitmap.createScaledBitmap(shot, 1080, (shot.height * scale).toInt(), true) else shot
    val t = engine() ?: return@withContext emptyList()
    t.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT)
    t.setImage(img)
    t.getUTF8Text()
    val out = ArrayList<UiElement>()
    val it = t.getResultIterator() ?: return@withContext emptyList()
    try {
     it.begin()
     var id = 10_000
     do {
      val text = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)?.trim().orEmpty()
      val conf = it.confidence(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
      val r = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
      if (text.length >= 2 && conf >= 55f) {
       val inv = ctx.resources.displayMetrics.widthPixels.toFloat() / img.width
       out += UiElement(id++, Role.TEXT, text = ai.mirsad.common.TextSafety.clean(text, 120),
        bounds = Bounds((r.left * inv).toInt(), (r.top * inv).toInt(), (r.right * inv).toInt(), (r.bottom * inv).toInt()), clickable = true)
      }
     } while (out.size < 80 && it.next(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE))
    } finally { it.delete() }
    t.clear()
    if (img !== shot) img.recycle()
    out
   } finally { shot.recycle() }
  }
 }

 fun release() { api?.recycle(); api = null }
}
