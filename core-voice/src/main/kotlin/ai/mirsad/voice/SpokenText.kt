package ai.mirsad.voice

/** يجعل النص كله كلمات عربية قبل التشكيل: الأرقام والوقت والنِّسب والأسماء اللاتينية. */
object SpokenText {
 private val ones = listOf("صِفْرْ", "وَاحِدْ", "اِثْنَانْ", "ثَلَاثَهْ", "أَرْبَعَهْ", "خَمْسَهْ", "سِتَّهْ", "سَبْعَهْ", "ثَمَانِيَهْ", "تِسْعَهْ", "عَشَرَهْ", "أَحَدَ عَشَرْ", "اِثْنَا عَشَرْ", "ثَلَاثَةَ عَشَرْ", "أَرْبَعَةَ عَشَرْ", "خَمْسَةَ عَشَرْ", "سِتَّةَ عَشَرْ", "سَبْعَةَ عَشَرْ", "ثَمَانِيَةَ عَشَرْ", "تِسْعَةَ عَشَرْ")
 private val tens = listOf("", "", "عِشْرُونْ", "ثَلَاثُونْ", "أَرْبَعُونْ", "خَمْسُونْ", "سِتُّونْ", "سَبْعُونْ", "ثَمَانُونْ", "تِسْعُونْ")
 private val hundreds = listOf("", "مِئَهْ", "مِئَتَانْ", "ثَلَاثُمِئَهْ", "أَرْبَعُمِئَهْ", "خَمْسُمِئَهْ", "سِتُّمِئَهْ", "سَبْعُمِئَهْ", "ثَمَانُمِئَهْ", "تِسْعُمِئَهْ")
 private val hours = listOf("", "الوَاحِدَهْ", "الثَّانِيَهْ", "الثَّالِثَهْ", "الرَّابِعَهْ", "الخَامِسَهْ", "السَّادِسَهْ", "السَّابِعَهْ", "الثَّامِنَهْ", "التَّاسِعَهْ", "العَاشِرَهْ", "الحَادِيَةَ عَشْرَهْ", "الثَّانِيَةَ عَشْرَهْ")
 private const val AND = " وَ"
 private val names = mapOf(
  "whatsapp" to "وَاتْسَابْ", "instagram" to "إِنْسْتَغْرَامْ", "facebook" to "فَيْسْبُوكْ", "messenger" to "مَاسِنْجَرْ", "telegram" to "تِيلِيغْرَامْ", "youtube" to "يُوتْيُوبْ", "tiktok" to "تِيكْ تُوكْ",
  "google" to "غُوغِلْ", "chrome" to "كْرُومْ", "gmail" to "جِيمَيْلْ", "maps" to "مَابْسْ", "snapchat" to "سْنَابْ شَاتْ", "twitter" to "تْوِيتَرْ", "x" to "إِكْسْ", "gemini" to "جِيمِينَايْ", "gemma" to "جِيمَا",
  "openai" to "أُوبِنْ إِيهْ آيْ", "claude" to "كْلُودْ", "mirsad" to "مِرْصَاد", "wifi" to "وَايْ فَايْ", "wi-fi" to "وَايْ فَايْ", "bluetooth" to "بْلُوتُوثْ", "android" to "أَنْدْرُويدْ", "samsung" to "سَامْسُونْغْ", "xiaomi" to "شَاوْمِي", "ok" to "أُوكَيْ",
 )
 private val letters = mapOf(
  'a' to "إِيهْ", 'b' to "بِي", 'c' to "سِي", 'd' to "دِي", 'e' to "إِي", 'f' to "إِفْ", 'g' to "جِي", 'h' to "إِتْشْ", 'i' to "آيْ", 'j' to "جَايْ", 'k' to "كَيْ", 'l' to "إِلْ", 'm' to "إِمْ",
  'n' to "إِنْ", 'o' to "أُو", 'p' to "بِي", 'q' to "كْيُو", 'r' to "آرْ", 's' to "إِسْ", 't' to "تِي", 'u' to "يُو", 'v' to "فِي", 'w' to "دَبِلْيُو", 'x' to "إِكْسْ", 'y' to "وَايْ", 'z' to "زِدْ",
 )
 private val pairs = listOf(
  "sh" to "ش", "ch" to "تش", "th" to "ث", "ph" to "ف", "gh" to "غ", "kh" to "خ", "ck" to "ك", "oo" to "و", "ee" to "ي", "ou" to "او", "a" to "ا", "b" to "ب", "c" to "ك", "d" to "د", "e" to "ي", "f" to "ف",
  "g" to "غ", "h" to "ه", "i" to "ي", "j" to "ج", "k" to "ك", "l" to "ل", "m" to "م", "n" to "ن", "o" to "و", "p" to "ب", "q" to "ك", "r" to "ر", "s" to "س", "t" to "ت", "u" to "و", "v" to "ف", "w" to "و", "x" to "كس", "y" to "ي", "z" to "ز",
 )
 private val time = Regex("(?<![\\d:])(\\d{1,2}):(\\d{2})(?![\\d:])")
 private val decimal = Regex("(\\d+)[.٫](\\d+)")
 private val latin = Regex("[A-Za-z]+(?:-[A-Za-z]+)*")

 fun of(text: String): String {
  var t = text.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")
  t = time.replace(t) { m ->
   val h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
   val past = when (min) { 0 -> ""; 15 -> AND + "الرُّبْع"; 20 -> AND + "الثُّلْث"; 30 -> AND + "النِّصْف"; else -> AND + number(min.toString()) + if (min in 3..10) " دَقَائِق" else " دَقِيقَه" }
   " " + (if (h in 1..12) hours[h] else number(h.toString())) + past + " "
  }
  t = decimal.replace(t) { " ${number(it.groupValues[1])} فَاصِلَه ${number(it.groupValues[2])} " }
  t = Regex("(\\d)[,٬](?=\\d{3})").replace(t, "$1")
  t = t.replace("%", " بِالمِئَه ").replace("٪", " بِالمِئَه ").replace("+", " زائد ").replace("&", " و ")
  t = Regex("\\d+").replace(t) { " " + number(it.value) + " " }
  t = latin.replace(t) { " " + foreign(it.value) + " " }
  return t.replace("مرصاد", "مِرْصَاد").replace(Regex("\\s+"), " ").replace(Regex(" (?=[،,.؛:؟?!])"), "").trim()
 }

 fun number(digits: String): String {
  if (digits.length > 9 || (digits.length > 1 && digits[0] == '0')) return digits.map { ones[it - '0'] }.joinToString(" ")
  val n = digits.toInt()
  if (n < 1000) return small(n)
  val parts = ArrayList<String>()
  val m = n / 1_000_000; val k = n / 1000 % 1000; val r = n % 1000
  if (m > 0) parts += scale(m, "مِلْيُون", "مِلْيُونَان", "مَلَايِين")
  if (k > 0) parts += scale(k, "أَلْف", "أَلْفَان", "آلَاف")
  if (r > 0) parts += small(r)
  return parts.joinToString(AND)
 }

 private fun scale(n: Int, one: String, two: String, few: String) = when (n) { 1 -> one; 2 -> two; in 3..10 -> small(n) + " " + few; else -> small(n) + " " + one }

 private fun small(n: Int): String {
  val parts = ArrayList<String>()
  if (n >= 100) parts += hundreds[n / 100]
  val r = n % 100
  if (r in 1..19 || n == 0) parts += ones[r]
  else if (r > 0) { if (r % 10 > 0) parts += ones[r % 10]; parts += tens[r / 10] }
  return parts.joinToString(AND)
 }

 private fun foreign(w: String): String {
  names[w.lowercase()]?.let { return it }
  if (w.length <= 4 && w.all { it.isUpperCase() }) return w.lowercase().mapNotNull(letters::get).joinToString(" ")
  if ('-' in w) return w.split('-').joinToString(" ") { foreign(it) }
  val s = w.lowercase(); val o = StringBuilder(); var i = 0
  while (i < s.length) { val p = pairs.firstOrNull { s.startsWith(it.first, i) }; if (p == null) i++ else { o.append(p.second); i += p.first.length } }
  return o.toString()
 }
}
