package ai.mirsad.screen

import android.graphics.Bitmap

/** تصغير الإطار قبل أي معالجة أو إرسال لتوفير الذاكرة على أجهزة 4GB. */
object Frames {
 fun downscale(src: Bitmap, maxWidth: Int = 720): Bitmap {
  if (src.width <= maxWidth) return src
  val h = (src.height.toLong() * maxWidth / src.width).toInt().coerceAtLeast(1)
  return Bitmap.createScaledBitmap(src, maxWidth, h, true)
 }

 /** صورة رمادية 96×60 لبوابة التغيّر. */
 fun thumbnail(src: Bitmap): IntArray {
  val small = Bitmap.createScaledBitmap(src, 96, 60, true)
  val px = IntArray(96 * 60)
  small.getPixels(px, 0, 96, 0, 0, 96, 60)
  if (small !== src) small.recycle()
  return IntArray(px.size) { i -> val c = px[i]; (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100 }
 }
}
