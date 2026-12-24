package ai.mirsad.planner

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * النسبة التي يراها المستخدم في شريط السطوع مقابل قيمة النظام من 1 إلى 255.
 * أندرويد يرسم الشريط بمنحنى HLG كما تراه العين، فنصف الشريط قرابة 22 لا 128؛ وسامسونج ترسمه خطياً.
 */
object Brightness {
 private const val A = 0.17883277
 private const val B = 0.28466892
 private const val C = 0.55991073

 fun toSetting(percent: Int, linear: Boolean): Int {
  val p = percent.coerceIn(0, 100) / 100.0
  val x = if (linear) p else (if (p <= 0.5) (p / 0.5) * (p / 0.5) else exp((p - C) / A) + B).coerceIn(0.0, 12.0) / 12
  return (1 + 254 * x).roundToInt().coerceIn(1, 255)
 }

 fun toPercent(setting: Int, linear: Boolean): Int {
  val x = (setting.coerceIn(1, 255) - 1) / 254.0
  val p = if (linear) x else (x * 12).let { if (it <= 1) sqrt(it) * 0.5 else A * ln(it - B) + C }
  return (p * 100).roundToInt().coerceIn(0, 100)
 }
}
