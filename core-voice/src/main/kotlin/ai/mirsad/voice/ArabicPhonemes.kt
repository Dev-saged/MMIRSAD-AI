package ai.mirsad.voice

/**
 * يحوّل النص العربي المشكَّل إلى الأصوات التي دُرّب عليها صوت «كريم».
 * محرك sherpa-onnx منذ 2.0 لا يحوّل النص إلى أصوات بنفسه، وبدون هذا التحويل يعيد صوتاً فارغاً.
 */
object ArabicPhonemes {
 private const val FATHA = '\u064e'
 private const val DAMMA = '\u064f'
 private const val KASRA = '\u0650'
 private const val SHADDA = '\u0651'
 private const val SUKUN = '\u0652'
 private val vowels = mapOf(FATHA to 'a', DAMMA to 'u', KASRA to 'i')
 private val tanween = mapOf('\u064b' to 'a', '\u064c' to 'u', '\u064d' to 'i')
 private val sounds = mapOf(
  'ب' to "b", 'ت' to "t", 'ث' to "θ", 'ج' to "dʒ", 'ح' to "ħ", 'خ' to "χ", 'د' to "d", 'ذ' to "ð", 'ر' to "r", 'ز' to "z", 'س' to "s", 'ش' to "ʃ",
  'ص' to "s̪", 'ض' to "dˤ", 'ط' to "t̪", 'ظ' to "ð", 'ع' to "ʕ", 'غ' to "ɣ", 'ف' to "f", 'ق' to "q", 'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n",
  'ه' to "h", 'ة' to "t", 'ء' to "ʔ", 'أ' to "ʔ", 'إ' to "ʔ", 'ؤ' to "ʔ", 'ئ' to "ʔ", 'و' to "w", 'ي' to "j", 'پ' to "p", 'ڤ' to "v", 'گ' to "g", 'چ' to "tʃ",
 )
 private const val EMPHATIC = "صضطظ"
 private const val SUN = "تثدذرزسشصضطظلن"
 private const val LENGTHENED = "بتدصطكقج"
 private const val LONG = 'ː'
 private val pauses = mapOf('،' to ',', ',' to ',', '؛' to ';', ';' to ';', ':' to ':', '.' to '.', '…' to '.', '؟' to '?', '?' to '?', '!' to '!')

 private class Letter(val c: Char) {
  val marks = StringBuilder(2)
  val shadda get() = SHADDA in marks
  val vowel get() = marks.firstNotNullOfOrNull { vowels[it] }
  val nunation get() = marks.firstNotNullOfOrNull { tanween[it] }
  /** بلا حركة ولا سكون: ألف المد وألف الوصل ولام التعريف. */
  val plain get() = marks.all { it == SUKUN }
  val silentAlef get() = (c == 'ا' || c == 'ى') && marks.isEmpty()
 }

 /** الجملة كاملة، مع وقفات علامات الترقيم. */
 fun of(text: String): String = text.split(Regex("\\s+")).mapNotNull { token ->
  val body = token.filter { it in sounds || it in "اآى" || it in '\u064b'..'\u0652' }
  val pause = token.lastOrNull()?.let(pauses::get)
  val said = stress(word(body))
  (said + (pause ?: "")).ifEmpty { null }
 }.joinToString(" ")

 internal fun word(text: String): String {
  val u = ArrayList<Letter>(text.length)
  for (c in text) if (c in '\u064b'..'\u0652') u.lastOrNull()?.marks?.append(c) else u += Letter(c)
  // «لِلـ» قبل حرف شمسي: اللام الثانية تُدغم.
  if (u.size > 3 && u[0].c == 'ل' && u[1].c == 'ل' && u[0].vowel == 'i' && u[2].shadda && u[2].c in SUN) u.removeAt(1)
  val o = StringBuilder()
  var last = 0.toChar()
  var deep = false
  fun say(v: Char, long: Boolean = false) {
   o.append(v); if (deep) o.append('.'); if (long) o.append(LONG); last = v
  }
  fun nunation(l: Letter) { deep = false; say(l.nunation!!); o.append('n'); last = 0.toChar() }
  var i = article(u, o)
  while (i < u.size) {
   val l = u[i]
   val next = u.getOrNull(i + 1)
   val v = l.vowel
   val bare = v == null && l.nunation == null && !l.shadda
   when (l.c) {
    'آ' -> { o.append('ʔ'); deep = false; say('a', true); last = 0.toChar() }
    'ا', 'ى' -> when {
     l.nunation != null -> nunation(l)
     v != null -> { o.append('ʔ'); deep = false; say(v) }
     last == 'a' -> { o.append(LONG); last = 0.toChar() }
     i == 0 -> { o.append('a'); last = 0.toChar() }
     else -> { say('a', true); last = 0.toChar() }
    }
    'و', 'ي' -> {
     val glide = if (l.c == 'و') 'u' else 'i'
     if (bare) {
      when {
       i == 0 -> o.append(sounds[l.c])
       last == glide -> o.append(LONG)
       last != 0.toChar() && next?.silentAlef != true -> say(glide)
       last != 0.toChar() -> o.append(sounds[l.c])
       else -> say(glide, true)
      }
      last = 0.toChar()
     } else {
      when (last) { glide -> o.append(LONG); 0.toChar() -> o.append(sounds[l.c]); else -> say(glide, l.shadda) }
      deep = false
      when {
       l.nunation != null -> { nunation(l); if (next?.silentAlef == true) i++ }
       v != null -> say(v)
       else -> last = 0.toChar()
      }
     }
    }
    else -> sounds[l.c]?.let { s ->
     val p = if (l.c == 'ة' && bare) "h" else s
     o.append(p); if (l.shadda) if (l.c in LENGTHENED) o.append(LONG) else o.append(p)
     deep = l.c in EMPHATIC; last = 0.toChar()
     when {
      l.nunation != null -> { nunation(l); if (next?.silentAlef == true) i++ }
      v != null -> say(v)
     }
    }
   }
   i++
  }
  return o.toString()
 }

 /** «الـ» وما يسبقها من حرف جر أو عطف. يعيد موضع أول حرف بعدها. */
 private fun article(u: List<Letter>, o: StringBuilder): Int {
  val joined = u.size > 3 && u[0].c in "وفبك" && (u[0].vowel != null || u[0].c == 'و') && u[1].silentAlef && u[2].c == 'ل' && u[2].plain && (u.size > 4 || u[3].marks.isNotEmpty())
  val k = if (joined) 1 else 0
  if (u.size - k <= 2 || u[k].c != 'ا' || !u[k].plain || u[k + 1].c != 'ل') return 0
  val first = u[k + 2]
  if (!u[k + 1].plain && (first.c != 'ا' || u[k + 1].shadda)) return 0
  if (joined) o.append(sounds[u[0].c]).append(u[0].vowel ?: 'a')
  if (first.c in SUN && first.shadda) {
   if (!joined) { o.append("ʔa"); if (first.c !in "شط") o.append(sounds[first.c]) }
  } else o.append(if (joined) "l" else "ʔal")
  // «الاِتصال»: ألف وصل تُنطق كسرة.
  val after = u.getOrNull(k + 3)
  if (first.c == 'ا' && first.marks.isEmpty() && u.size - k > 4 && after != null && after.vowel == null && !after.shadda && after.c !in "اوي") { o.append('i'); return k + 3 }
  return k + 2
 }

 /** النبر كما تعلّمه الصوت: ثالث حركة من النهاية، ثم نبر خفيف كل حركتين. */
 internal fun stress(p: String): String {
  val at = p.indices.filter { p[it] in "aiu" }
  if (at.isEmpty()) return p
  if (at.size == 1 && LONG in p && p.length <= 4) return p
  val main = (at.size - 3).coerceAtLeast(0)
  val o = StringBuilder(p.length + 4)
  var n = 0
  p.forEach { c ->
   if (c in "aiu") { if (n == main) o.append('ˈ') else if ((n - main) % 2 == 0) o.append('ˌ'); n++ }
   o.append(c)
  }
  return o.toString()
 }
}
