package ai.mirsad.voice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/**
 * تنظيف الصوت قبل السماعة: يزيل الانحياز والهدير تحت 50Hz، ويضبط القمة فلا يحدث قصّ، ويُدخل الجملة ويُخرجها
 * بتدرج 8ms فلا تُسمع طقطقة بين الجمل.
 */
object PcmPolish {
 private const val PEAK = 0.84f
 private const val MAX_GAIN = 1.5f

 fun polish(samples: FloatArray, rate: Int, gapMs: Int = 120): ShortArray {
  if (samples.isEmpty()) return ShortArray(0)
  val x = FloatArray(samples.size)
  val r = (1.0 - 2 * PI * 50 / rate).toFloat()
  var px = samples[0]; var py = 0f; var peak = 0f
  for (i in samples.indices) {
   val y = samples[i] - px + r * py
   px = samples[i]; py = y; x[i] = y
   if (abs(y) > peak) peak = abs(y)
  }
  val gain = if (peak < 1e-4f) 1f else (PEAK / peak).coerceAtMost(MAX_GAIN)
  val fade = (rate * 8 / 1000).coerceAtMost(x.size / 2)
  val out = ShortArray(x.size + rate * gapMs / 1000)
  for (i in x.indices) {
   val edge = minOf(i, x.size - 1 - i)
   val f = if (edge < fade) (0.5 - 0.5 * cos(PI * edge / fade)).toFloat() else 1f
   out[i] = (x[i] * gain * f * 32767f).toInt().toShort()
  }
  return out
 }

 /** PCM خام 16-بت مرتّب من الأصغر، كما يصل من الصوت السحابي. */
 fun floats(pcm: ByteArray) = FloatArray(pcm.size / 2) { i -> ((pcm[2 * i].toInt() and 0xff) or (pcm[2 * i + 1].toInt() shl 8)) / 32768f }
}
