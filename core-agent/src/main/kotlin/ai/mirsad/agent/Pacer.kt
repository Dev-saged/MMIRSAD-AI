package ai.mirsad.agent

/**
 * محرك الإيقاع: يتعلم سرعة هذا الجهاز وهذا التطبيق من زمن استقرار الشاشة بعد كل فعل،
 * فيسرع على الجهاز السريع ويتمهل على البطيء أو مع الإنترنت الضعيف.
 */
class Pacer(private val minQuietMs: Long = 140, private val maxQuietMs: Long = 900) {
 private val settle = HashMap<String, Double>()
 private var gap = 220.0

 /** نافذة السكون المطلوبة: الشاشة مستقرة إذا لم يصل حدث تغيير خلالها. */
 fun quietWindow(): Long = (gap * 1.6).toLong().coerceIn(minQuietMs, maxQuietMs)

 /** أقصى انتظار لفعل معيّن، مع مضاعفته حين تظهر علامات تحميل. */
 fun deadline(kind: String, loading: Boolean): Long {
  val base = (settle[kind] ?: 900.0) * 3
  return (if (loading) base * 3 else base).toLong().coerceIn(1_200, if (loading) 15_000 else 6_000)
 }

 /** يسجّل زمن الاستقرار الفعلي ومتوسط الفجوة بين الأحداث (متوسط متحرك أسّي). */
 fun record(kind: String, settledMs: Long, meanGapMs: Long?) {
  val prev = settle[kind]
  settle[kind] = if (prev == null) settledMs.toDouble() else prev * 0.75 + settledMs * 0.25
  meanGapMs?.takeIf { it in 10..2000 }?.let { gap = gap * 0.8 + it * 0.2 }
 }

 fun expected(kind: String): Long = (settle[kind] ?: 900.0).toLong()

 /** فاصل بين أفعال الإرسال يشبه الإيقاع البشري: عشوائي ضمن نطاق، ويطول كلما زاد العدد. */
 fun humanGap(sent: Int, random: () -> Double = Math::random): Long {
  val base = 9_000 + (sent / 5) * 3_000
  return (base + random() * 14_000).toLong().coerceAtMost(90_000)
 }
}
