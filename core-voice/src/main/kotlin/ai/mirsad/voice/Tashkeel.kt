package ai.mirsad.voice

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * تشكيل النص العربي قبل النطق: صوت «كريم» دُرّب على نص مشكَّل، وبلا تشكيل يبلع الحركات فيخرج الكلام مشوهاً.
 * شبكة libtashkeel (رخصة MIT) مكتوبة هنا بـKotlin خالص فلا تحتاج مكتبة أصلية ولا إنترنت، وأوزانها ضمن التطبيق.
 */
class Tashkeel(input: InputStream) {
 private val w = Weights(input)
 private val chars = w.next(54 * D)
 private val hints = w.next(16 * D)
 private val hintScale = w.next(1)[0]
 private val dense = listOf(Linear(w, D, 256), Linear(w, 256, 128), Linear(w, 128, D))
 private val convs = listOf(1, 3, 5, 7).map { Conv(w, it) }
 private val posScale = w.next(1)[0]
 private val blocks = List(3) { Block(w) }
 private val norm = Norm(w)
 private val out = Linear(w, D, CLASSES)

 init { require(w.finished()) { "tashkeel weights" } }

 /** رقم الحركة المتوقعة لكل حرف. */
 fun predict(ids: IntArray, hintIds: IntArray = IntArray(ids.size) { NO_MARK }): IntArray {
  val t = ids.size
  if (t == 0) return IntArray(0)
  var x = FloatArray(t * D)
  for (i in 0 until t) for (d in 0 until D) x[i * D + d] = 16f * chars[ids[i] * D + d] + 16f * hintScale * hints[hintIds[i] * D + d]
  for (l in dense) x = l(x, t)
  for (c in convs) x = c(x, t)
  val pos = FloatArray(t * D)
  for (i in 0 until t) for (k in 0 until D / 2) {
   val a = i * Math.pow(10000.0, -k / (D / 2.0))
   pos[i * D + k] = sin(a).toFloat() * posScale; pos[i * D + D / 2 + k] = cos(a).toFloat() * posScale
  }
  var y = x
  for (b in blocks) y = b(y, pos, t)
  for (i in y.indices) y[i] += x[i]
  val logits = out(norm(y, t), t)
  return IntArray(t) { i -> var best = 0; for (c in 1 until CLASSES) if (logits[i * CLASSES + c] > logits[i * CLASSES + best]) best = c; best }
 }

 /** يشكّل النص للنطق؛ ما شكّله صاحبه يبقى كما هو، وما ليس عربياً يمر دون تغيير. */
 fun diacritize(text: String): String {
  val sb = StringBuilder()
  // تنوين الفتح يُكتب عادة على الألف ومكانه الصحيح الحرف قبلها
  for (part in text.replace("ا\u064B", "\u064Bا").split(BREAK)) sb.append(chunk(part))
  return sb.toString()
 }

 private fun chunk(text: String): String {
  if (text.none { it in LETTERS }) return text
  val base = StringBuilder(); val given = ArrayList<String>()
  for (c in text) if (c in MARKS) { if (given.isNotEmpty()) given[given.size - 1] = (given.last() + c).toCharArray().sortedDescending().joinToString("") } else { base.append(c); given += "" }
  val ids = ArrayList<Int>(); val at = ArrayList<Int>(); val known = ArrayList<Int>()
  base.forEachIndexed { i, c ->
   val id = if (c.isDigit()) ALPHABET.indexOf('#') + 1 else ALPHABET.indexOf(c) + 1
   if (id > 0) { ids += id; at += i; known += TARGETS.lastIndexOf(given[i]).coerceAtLeast(NO_MARK) }
  }
  val marks = arrayOfNulls<String>(base.length)
  val labels = predict(ids.toIntArray(), known.toIntArray())
  at.forEachIndexed { k, i -> marks[i] = TARGETS[labels[k]] }
  // الوقف: آخر الكلمة قبل السكوت بلا حركة، والتاء المربوطة هاء
  for (i in base.indices) if (base[i] in LETTERS && (i + 1..base.lastIndex).firstOrNull { base[it] != ' ' }.let { it == null || base[it] in STOPS }) {
   marks[i] = marks[i]?.filter { it == SHADDA }
   if (base[i] == 'ة') base[i] = 'ه'
  }
  val sb = StringBuilder()
  base.forEachIndexed { i, c -> sb.append(c); sb.append(given[i].ifEmpty { if (c in LETTERS) marks[i].orEmpty() else "" }) }
  return sb.toString()
 }

 private class Weights(input: InputStream) {
  private val b = ByteBuffer.wrap(input.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
  fun next(n: Int) = FloatArray(n) { half(b.get().toInt()) }
  fun finished() = !b.hasRemaining()
  private fun half(h: Int): Float {
   val s = if (h and 0x8000 != 0) -1f else 1f; val e = (h shr 10) and 0x1f; val m = h and 0x3ff
   return if (e == 0) s * m * 5.9604645e-8f else Float.fromBits(((e + 112) shl 23) or (m shl 13)) * s
  }
 }

 private class Linear(w: Weights, val n: Int, val m: Int, bias: Boolean = true) {
  val k = w.next(n * m); val b = if (bias) w.next(m) else FloatArray(m)
  operator fun invoke(x: FloatArray, t: Int): FloatArray {
   val y = FloatArray(t * m)
   for (i in 0 until t) {
    val o = i * m
    for (j in 0 until m) y[o + j] = b[j]
    for (a in 0 until n) { val v = x[i * n + a]; val r = a * m; for (j in 0 until m) y[o + j] += v * k[r + j] }
   }
   return y
  }
 }

 private class Conv(w: Weights, val size: Int) {
  val k = w.next(D * D * size); val b = w.next(D)
  operator fun invoke(x: FloatArray, t: Int): FloatArray {
   val y = FloatArray(t * D); val pad = size / 2
   for (i in 0 until t) for (o in 0 until D) {
    var s = b[o]
    for (q in 0 until size) { val p = i + q - pad; if (p in 0 until t) for (c in 0 until D) s += k[(o * D + c) * size + q] * x[p * D + c] }
    y[i * D + o] = s
   }
   return y
  }
 }

 private class Norm(w: Weights) {
  val g = w.next(D); val b = w.next(D)
  operator fun invoke(x: FloatArray, t: Int): FloatArray {
   val y = FloatArray(t * D)
   for (i in 0 until t) {
    var mean = 0f; for (d in 0 until D) mean += x[i * D + d]; mean /= D
    var v = 0f; for (d in 0 until D) { val e = x[i * D + d] - mean; v += e * e }
    val s = 1f / sqrt(v / D + 1e-5f)
    for (d in 0 until D) y[i * D + d] = (x[i * D + d] - mean) * s * g[d] + b[d]
   }
   return y
  }
 }

 private class Feed(w: Weights) {
  val norm = Norm(w); val up = Linear(w, D, D * 4); val down = Linear(w, D * 4, D)
  operator fun invoke(x: FloatArray, t: Int): FloatArray { val h = up(norm(x, t), t); for (i in h.indices) h[i] *= sigmoid(h[i]); return down(h, t) }
 }

 private class Attention(w: Weights) {
  val norm = Norm(w)
  val q = Linear(w, D, D, false); val k = Linear(w, D, D, false); val v = Linear(w, D, D, false); val o = Linear(w, D, D, false)
  operator fun invoke(x: FloatArray, pos: FloatArray, t: Int): FloatArray {
   val h = norm(x, t); for (i in h.indices) h[i] += pos[i]
   val qs = q(h, t); val ks = k(h, t); val vs = v(h, t); val y = FloatArray(t * D); val a = FloatArray(t); val scale = 1f / sqrt(HEAD.toFloat())
   for (n in 0 until D / HEAD) for (i in 0 until t) {
    val off = n * HEAD; var max = Float.NEGATIVE_INFINITY
    for (j in 0 until t) { var s = 0f; for (d in 0 until HEAD) s += qs[i * D + off + d] * ks[j * D + off + d]; a[j] = s * scale; if (a[j] > max) max = a[j] }
    var sum = 0f; for (j in 0 until t) { a[j] = exp(a[j] - max); sum += a[j] }
    for (j in 0 until t) { val p = a[j] / sum; for (d in 0 until HEAD) y[i * D + off + d] += p * vs[j * D + off + d] }
   }
   return o(y, t)
  }
 }

 /** GRU باتجاهين (linear_before_reset)، والناتج tanh لمجموع الاتجاهين. */
 private class Gru(w: Weights, val n: Int, val h: Int) {
  val wx = w.next(2 * 3 * h * n); val wh = w.next(2 * 3 * h * h); val b = w.next(2 * 6 * h)
  operator fun invoke(x: FloatArray, t: Int): FloatArray {
   val y = FloatArray(t * h); val g = FloatArray(3 * h); val r = FloatArray(3 * h)
   for (dir in 0..1) {
    val s = FloatArray(h); val bx = dir * 3 * h * n; val bh = dir * 3 * h * h; val bb = dir * 6 * h
    for (step in 0 until t) {
     val i = if (dir == 0) step else t - 1 - step
     for (o in 0 until 3 * h) {
      var a = b[bb + o]; val rx = bx + o * n; for (c in 0 until n) a += wx[rx + c] * x[i * n + c]
      var c2 = b[bb + 3 * h + o]; val rh = bh + o * h; for (c in 0 until h) c2 += wh[rh + c] * s[c]
      g[o] = a; r[o] = c2
     }
     for (o in 0 until h) {
      val z = sigmoid(g[o] + r[o]); val reset = sigmoid(g[h + o] + r[h + o]); val cand = tanh(g[2 * h + o] + reset * r[2 * h + o])
      s[o] = (1 - z) * cand + z * s[o]
     }
     for (o in 0 until h) y[i * h + o] += s[o]
    }
   }
   for (i in y.indices) y[i] = tanh(y[i])
   return y
  }
 }

 private class Block(w: Weights) {
  val ff1 = Feed(w); val att = Attention(w); val norm = Norm(w)
  val g1 = Gru(w, D, D * 2); val g2 = Gru(w, D, D * 2)
  val scale = w.next(D * 2); val shift = w.next(D * 2); val mean = w.next(D * 2); val dev = w.next(D * 2)
  val g3 = Gru(w, D * 2, D); val ff2 = Feed(w); val post = Norm(w)
  operator fun invoke(x: FloatArray, pos: FloatArray, t: Int): FloatArray {
   val y = x.copyOf()
   fun add(v: FloatArray, k: Float = 1f) { for (i in y.indices) y[i] += k * v[i] }
   add(ff1(y, t), 0.5f)
   add(att(y, pos, t))
   val a = g1(norm(y, t), t); val glu = FloatArray(t * D)
   for (i in 0 until t) for (d in 0 until D) glu[i * D + d] = a[i * 2 * D + d] * sigmoid(a[i * 2 * D + D + d])
   val c = g2(glu, t)
   for (i in 0 until t) for (d in 0 until 2 * D) { val v = (c[i * 2 * D + d] - mean[d]) / sqrt(dev[d] + 1e-5f) * scale[d] + shift[d]; c[i * 2 * D + d] = v * sigmoid(v) }
   add(g3(c, t))
   add(ff2(y, t), 0.5f)
   val r = post(y, t); for (i in r.indices) r[i] = tanh(r[i])
   return r
  }
 }

 companion object {
  private const val D = 56
  private const val HEAD = 7
  private const val CLASSES = 15
  private const val NO_MARK = 1
  /** ترتيب الحروف كما تعلّمه النموذج، وأولها الرقم 1. */
  const val ALPHABET = " #!\"()-./:[]«»،؛؟ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي"
  private val LETTERS = "ءآأؤإئابةتثجحخدذرزسشصضطظعغفقكلمنهوىي".toSet()
  val MARKS = ('\u064B'..'\u0652').toSet()
  /** الشدة قبل الحركة دائماً: محرك النطق يخطئ في الترتيب المعكوس. */
  val TARGETS = listOf("", "", "\u064B", "\u064C", "\u064D", "\u064E", "\u064F", "\u0650", "\u0651\u064B", "\u0651\u064C", "\u0651\u064D", "\u0651\u064E", "\u0651\u064F", "\u0651\u0650", "\u0652")
  private const val SHADDA = '\u0651'
  private const val STOPS = ".،؛؟!:\n"
  private val BREAK = Regex("(?<=\\n)")
  private fun sigmoid(v: Float) = 1f / (1f + exp(-v))
 }
}
