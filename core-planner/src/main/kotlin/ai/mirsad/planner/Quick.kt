package ai.mirsad.planner

import ai.mirsad.common.TextSafety
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** أمر فوري ينفَّذ أو يُجاب في لحظته بلا نموذج ولا خطة: صوت، شبكات، كشاف، منبه، بطارية، وقت، حساب. */
sealed interface Quick {
 enum class Level { UP, DOWN, MUTE, UNMUTE, SET }
 enum class Gadget { WIFI, BLUETOOTH, TORCH, AIRPLANE }
 enum class Media { PLAY, PAUSE, NEXT, PREVIOUS }

 data class Volume(val level: Level, val percent: Int? = null) : Quick
 /** نسبة كما يراها في شريط السطوع، لا قيمة النظام الخام. */
 data class Brightness(val level: Level, val percent: Int? = null) : Quick
 data class AutoBrightness(val on: Boolean) : Quick
 data class Silent(val on: Boolean) : Quick
 data class Switch(val gadget: Gadget, val on: Boolean) : Quick
 data class Player(val key: Media) : Quick
 data class Timer(val seconds: Int, val label: String = "") : Quick
 data class Alarm(val hour: Int, val minute: Int) : Quick
 data class Math(val result: String) : Quick
 data object Battery : Quick
 data object Time : Quick
 data object Date : Quick

 companion object {
  private const val VOICE = "(?:مستوي\\s+)?(?:ال)?(?:صوت|فوليوم|volume|sound)"
  private const val WIFI = "(?:شبكه\\s+)?(?:ال)?(?:واي\\s?-?فاي|وايفاي|وأي فاي|wi\\s?-?fi)"
  private const val BLUE = "(?:ال)?(?:بلوتوث|بلوتوس|بلوتوت|bluetooth)"
  private const val TORCH = "(?:ال)?(?:كشاف|فلاش|مصباح|torch|flash\\s?light|flash)"
  private const val PLANE = "(?:وضع\\s+(?:ال)?(?:طيران|طياره)|الطيران|(?:airplane|aeroplane|flight)\\s+mode)"
  private const val LIGHT = "(?:(?:مستوي\\s+)?(?:ال)?(?:سطوع|اضاءه|اناره)(?:\\s+(?:ال)?(?:شاشه|هاتف|جوال|موبايل))?|(?:ضو|ضوء|نور)\\s+الشاشه|(?:screen\\s+)?brightness)"
  private const val PHONE = "(?:ال)?(?:هاتف|جوال|موبايل|تلفون|تليفون|جهاز|phone)"
  private const val ON = "(?:شغلي|شغل|افتحلي|افتح|فعل|ولع|ضوي|turn on|switch on|enable|open)"
  private const val OFF = "(?:اطف[يئا]|اطف|طفي|طف|سكر|اقفل|قفل|اغلق|عطل|وقف|اوقف|افصل|turn off|switch off|disable|close)"
  private const val TAIL = "(?:\\s+(?:الان|هلا|هلق|حالا|شوي|شويه|قليلا|كمان|now|a bit|a little|please))*"
  private const val TUNE = "(?:ال)?(?:موسيقي|موسيقا|اغنيه|اغاني|تلاوه|مقطع|فيديو|music|song|video|track)"

  private fun rx(p: String) = Regex("^(?:$p)$TAIL$")
  private val up = rx("(?:ارفع|رفع|علي|زيد|زد|كبر|raise|increase|turn up)\\s+(?:the\\s+)?$VOICE|turn\\s+(?:the\\s+)?$VOICE\\s+up|volume up|louder")
  private val down = rx("(?:اخفض|خفض|وطي|نزل|قلل|نقص|lower|decrease|reduce|turn down)\\s+(?:the\\s+)?$VOICE|turn\\s+(?:the\\s+)?$VOICE\\s+down|volume down|quieter")
  private val full = rx("(?:ارفع|علي|زيد|خلي|حط|raise|set)\\s+(?:the\\s+)?$VOICE\\s+(?:to\\s+)?(?:(?:ل|لل|عال|علي ال|الي ال|علي\\s+)?(?:اخر|اقصي|اعلي|ماكس|max|maximum|full)(?:\\s+(?:شي|شيء|حد|درجه))?)")
  private val mute = rx("(?:اكتم|سكت|كتم|$OFF|mute)\\s+(?:the\\s+)?$VOICE|mute")
  private val unmute = rx("(?:الغ|الغي)\\s+(?:ال)?كتم(?:\\s+$VOICE)?|(?:رجع|شغل|unmute)\\s+(?:the\\s+)?$VOICE|unmute")
  private val level = rx("(?:خلي|حط|اضبط|اجعل|ارفع|علي|وطي|نزل|اخفض|set|turn|put)\\s+(?:the\\s+)?$VOICE\\s+(?:علي|ع|الي|ل|to|at)?\\s*(\\d{1,3})\\s*(?:%|٪|بالميه|بالمئه|في الميه|في المئه|percent)?")
  private val half = rx("(?:خلي|حط|اضبط|اجعل|set)\\s+(?:the\\s+)?$VOICE\\s+(?:علي|ع|الي|لل|to)?\\s*(?:ال)?(?:نص|نصف|half)")
  private val silentOn = rx("(?:(?:خلي|حط|حول|اجعل|put|set)\\s+(?:my\\s+|the\\s+)?$PHONE\\s+(?:علي|ع|الي|on|to)?\\s*|$ON\\s+)(?:وضع\\s+)?(?:ال)?(?:صامت|صمت|هزاز|رجاج|اهتزاز|silent|vibrate)(?:\\s+mode)?")
  private val silentOff = rx("(?:$OFF|الغي)\\s+(?:وضع\\s+)?(?:ال)?(?:صامت|صمت|هزاز|رجاج|اهتزاز|silent|vibrate)(?:\\s+mode)?|(?:رجع|شغل)\\s+(?:ال)?(?:رنين|رنه)")
  private val gadgets = listOf(Gadget.WIFI to WIFI, Gadget.BLUETOOTH to BLUE, Gadget.TORCH to TORCH, Gadget.AIRPLANE to PLANE).map { (g, w) ->
   Triple(g, rx("$ON\\s+(?:the\\s+)?$w|turn\\s+(?:the\\s+)?$w\\s+on"), rx("$OFF\\s+(?:the\\s+)?$w|turn\\s+(?:the\\s+)?$w\\s+off"))
  }
  private val planeOn = rx("(?:خلي|حط|حول|put|set)\\s+(?:my\\s+|the\\s+)?$PHONE\\s+(?:علي|ع|الي|on|in|to)?\\s*$PLANE")
  private val planeOff = rx("(?:اطلع|اخرج)\\s+من\\s+$PLANE|(?:الغ|الغي)\\s+$PLANE")
  private val brighter = rx("(?:ارفع|علي|زيد|زد|كبر|قوي|raise|increase|turn up)\\s+(?:the\\s+)?$LIGHT|turn\\s+(?:the\\s+)?$LIGHT\\s+up|brighter")
  private val dimmer = rx("(?:اخفض|خفض|وطي|نزل|قلل|نقص|خفف|lower|decrease|reduce|turn down|dim)\\s+(?:the\\s+)?$LIGHT|turn\\s+(?:the\\s+)?$LIGHT\\s+down|dimmer|dim the screen")
  private const val TUNED = "(?:خلي|حط|اضبط|اجعل|ارفع|علي|زيد|وطي|نزل|اخفض|خفف|قلل|set|turn|put)\\s+(?:the\\s+)?$LIGHT\\s+(?:علي|ع|الي|لل|ل|to|at)?\\s*"
  private val brightest = rx("$TUNED(?:(?:ال)?(?:اخر|اقصي|اعلي|ماكس|max|maximum|full))(?:\\s+(?:شي|شيء|حد|درجه))?")
  private val dimmest = rx("$TUNED(?:(?:ال)?(?:اقل|ادني|اوطي|min|minimum|lowest))(?:\\s+(?:شي|شيء|حد|درجه))?")
  private val lightLevel = rx("$TUNED(\\d{1,3})\\s*(?:%|٪|بالميه|بالمئه|في الميه|في المئه|percent)?")
  private val lightHalf = rx("$TUNED(?:ال)?(?:نص|نصف|half)")
  private val lightAutoOn = rx("(?:$ON\\s+|خلي\\s+|حط\\s+|اجعل\\s+|set\\s+)(?:the\\s+)?(?:$LIGHT\\s+(?:علي\\s+|to\\s+)?(?:ال)?(?:تلقائي|تلقائيه|اوتوماتيك|auto|automatic)|(?:auto|automatic|adaptive)\\s+brightness)")
  private val lightAutoOff = rx("(?:$OFF|الغ|الغي)\\s+(?:the\\s+)?(?:$LIGHT\\s+(?:ال)?(?:تلقائي|تلقائيه|اوتوماتيك|auto|automatic)|(?:auto|automatic|adaptive)\\s+brightness)")
  private val pause = rx("(?:وقف|اوقف|pause|stop)\\s+(?:the\\s+)?$TUNE|pause")
  private val play = rx("(?:كمل|تابع|شغل|resume|play)\\s+(?:the\\s+)?$TUNE")
  private val next = rx("(?:شغل\\s+|حط\\s+)?(?:$TUNE\\s+)?(?:التاليه|التالي|اللي بعدها|الي بعدها)|next(?:\\s+$TUNE)?|skip")
  private val previous = rx("(?:شغل\\s+|حط\\s+)?(?:$TUNE\\s+)?(?:السابقه|السابق|اللي قبلها|الي قبلها)|previous(?:\\s+$TUNE)?")
  private val battery = rx("(?:(?:كم|قديش|قديه|شو|ما|ايش|هي|how much|how'?s|what'?s|what is)\\s+)*(?:باقي\\s+|نسبه\\s+|مستوي\\s+|وضع\\s+|my\\s+|the\\s+)*(?:ال)?(?:بطاريه|شحن|battery)(?:\\s+(?:level|left|كم|قديش))?")
  private val time = rx("(?:كم|قديش|شو|ما|ايش|what'?s|what)\\s+(?:صارت\\s+|هي\\s+|the\\s+)?(?:ال)?(?:ساعه|وقت|time)(?:\\s+(?:is it|معك))?|الساعه (?:كم|قديش)")
  private val date = rx("(?:شو|ما|ايش|كم|what'?s|what is)\\s+(?:هو\\s+)?(?:the\\s+|today'?s\\s+)?(?:ال)?(?:تاريخ|يوم|date)(?:\\s+(?:اليوم|today))?|(?:شو|ايش|اي يوم)\\s+(?:هو\\s+)?اليوم|اليوم (?:شو|ايش|كم)|what day is it(?: today)?")

  private const val COUNT = "(\\d{1,4}|نصف|نص|ربع|ثلث|a|an|half an|half a)"
  private const val UNIT = "(ثانيه|ثواني|ثوان|دقيقه|دقيقتين|دقائق|دقايق|دقيقتان|ساعه|ساعات|ساعتين|seconds?|minutes?|mins?|hours?)"
  private val timer = Regex("^(?:(?:اضبط|حط|شغل|اعمل|ابدا|set|start)\\s+(?:لي\\s+)?(?:an?\\s+)?)?(?:ال)?(?:مؤقت|موقت|تايمر|عداد|timer)\\s+(?:لمده\\s+|مدته\\s+|علي\\s+|ل|for\\s+)?$COUNT?\\s*$UNIT$")
  private val timerEn = Regex("^(?:set|start)\\s+an?\\s+$COUNT\\s*-?$UNIT\\s+timer$")
  private val remind = Regex("^(?:ذكرني|نبهني|remind me)\\s+(?:كمان|بعد|in)\\s+$COUNT?\\s*$UNIT(?:\\s+(?:اني|ان|انه|ب|to)?\\s*(.{2,60}))?$")
  private val alarm = Regex("^(?:(?:اضبط|حط|شغل|اعمل|set)\\s+(?:لي\\s+)?(?:an?\\s+)?(?:ال)?(?:منبه|منبها|alarm)|صحيني|فيقني|منبه|wake me(?: up)?)\\s+(?:(?:علي|ع|for|at|بكره|بكرا|غدا|tomorrow)\\s+)*(?:ال)?(?:ساعه\\s+)?(\\d{1,2})(?::(\\d{2}))?(?:\\s+(و\\s?نص|و\\s?نصف|و\\s?ربع|الا ربع|و\\s?ثلث|الا ثلث))?(?:\\s+(صباحا|الصبح|الصباح|فجرا|الفجر|am|ظهرا|الظهر|عصرا|العصر|مساء|المسا|المساء|ليلا|بالليل|الليل|pm))?(?:\\s+(?:بكره|بكرا|غدا|tomorrow))?$")

  private const val NUM = "(-?\\d+(?:\\.\\d+)?)"
  private const val ASK = "(?:(?:كم|قديش|شو|ما|احسب|احسبلي|حساب|ناتج|هو|يساوي|بساوي|بتساوي|calculate|what'?s|what is|how much is)\\s+)*"
  private const val EQ = "(?:\\s*(?:=|كم|قديش|يساوي|بساوي|بتساوي|تساوي|equals?)\\s*(?:كم|قديش)?)*"
  private val percentOf = Regex("^$ASK$NUM\\s*(?:%|٪|بالميه|بالمئه|بالمايه|في الميه|في المئه|في المايه|percent)\\s*(?:من|of)\\s*(?:ال)?\\s*$NUM$EQ$")
  private val binary = Regex("^$ASK$NUM\\s*(\\+|-|−|×|\\*|x|÷|/|زائد|زايد|جمع|ناقص|ضرب|في|علي|تقسيم|قسمه|مقسوم علي|plus|minus|times|multiplied by|divided by|over)\\s*$NUM$EQ$")

  private val words = listOf(
   "خمسه وعشرين" to 25, "خمس وعشرين" to 25, "خمسه واربعين" to 45, "خمسين" to 50, "عشرين" to 20, "ثلاثين" to 30, "تلاتين" to 30, "اربعين" to 40, "ستين" to 60, "سبعين" to 70, "ثمانين" to 80, "تمانين" to 80, "تسعين" to 90,
   "خمسه عشر" to 15, "خمسطعش" to 15, "خمستاشر" to 15, "اثنا عشر" to 12, "اثني عشر" to 12, "طنعش" to 12, "احد عشر" to 11, "احدعش" to 11,
   "ميه" to 100, "مئه" to 100, "عشره" to 10, "عشر" to 10, "تسعه" to 9, "تسع" to 9, "ثمانيه" to 8, "تمانيه" to 8, "ثماني" to 8, "تمن" to 8, "سبعه" to 7, "سبع" to 7, "سته" to 6, "ست" to 6, "خمسه" to 5, "خمس" to 5, "اربعه" to 4, "اربع" to 4,
   "ثلاثه" to 3, "تلاته" to 3, "ثلاث" to 3, "تلات" to 3, "ثنتين" to 2, "تنتين" to 2, "وحده" to 1, "واحده" to 1,
   "الواحده" to 1, "الثانيه" to 2, "الثالثه" to 3, "الرابعه" to 4, "الخامسه" to 5, "السادسه" to 6, "السابعه" to 7, "الثامنه" to 8, "التاسعه" to 9, "العاشره" to 10,
  ).map { (w, v) -> Regex("(?<![\\p{L}\\d])$w(?![\\p{L}\\d])") to v.toString() }

  private fun plain(text: String): String {
   val digits = RulePlanner.normalize(text).map { if (it in '٠'..'٩') '0' + (it - '٠') else if (it == '٫') '.' else it }.joinToString("")
   return TextSafety.normalizeArabic(digits).replace(Regex("(?<=\\d)[,٬](?=\\d{3})"), "").replace(Regex("^(?:ممكن|بتقدر|بدي|اريد|can you|could you)\\s+"), "").trim()
  }

  fun parse(text: String): Quick? {
   val raw = plain(text)
   if (raw.isEmpty() || raw.length > 90) return null
   val n = words.fold(raw) { s, (r, v) -> r.replace(s, v) }
   // «الثانيه» اسم ساعة وهي أيضاً وحدة زمن؛ المؤقت يُقرأ من النص قبل تبديلها
   fun <T> either(r: Regex, f: (MatchResult) -> T?): T? = r.matchEntire(n)?.let(f) ?: r.matchEntire(raw)?.let(f)
   return when {
    full.matches(n) -> Volume(Level.SET, 100)
    half.matches(n) -> Volume(Level.SET, 50)
    level.matches(n) -> level.matchEntire(n)!!.groupValues[1].toInt().takeIf { it in 0..100 }?.let { Volume(Level.SET, it) }
    lightAutoOn.matches(n) -> AutoBrightness(true)
    lightAutoOff.matches(n) -> AutoBrightness(false)
    brightest.matches(n) -> Brightness(Level.SET, 100)
    dimmest.matches(n) -> Brightness(Level.SET, 1)
    lightHalf.matches(n) -> Brightness(Level.SET, 50)
    lightLevel.matches(n) -> lightLevel.matchEntire(n)!!.groupValues[1].toInt().takeIf { it in 0..100 }?.let { Brightness(Level.SET, it) }
    brighter.matches(n) -> Brightness(Level.UP)
    dimmer.matches(n) -> Brightness(Level.DOWN)
    planeOn.matches(raw) -> Switch(Gadget.AIRPLANE, true)
    planeOff.matches(raw) -> Switch(Gadget.AIRPLANE, false)
    up.matches(n) -> Volume(Level.UP)
    down.matches(n) -> Volume(Level.DOWN)
    unmute.matches(n) -> Volume(Level.UNMUTE)
    mute.matches(n) -> Volume(Level.MUTE)
    silentOff.matches(n) -> Silent(false)
    silentOn.matches(n) -> Silent(true)
    pause.matches(n) -> Player(Media.PAUSE)
    play.matches(n) -> Player(Media.PLAY)
    next.matches(n) -> Player(Media.NEXT)
    previous.matches(n) -> Player(Media.PREVIOUS)
    battery.matches(raw) -> Battery
    time.matches(raw) -> Time
    date.matches(raw) -> Date
    else -> gadgets.firstNotNullOfOrNull { (g, on, off) -> if (on.matches(raw)) Switch(g, true) else if (off.matches(raw)) Switch(g, false) else null }
     ?: either(timer) { span(it.groupValues[1], it.groupValues[2])?.let { s -> Timer(s) } }
     ?: either(timerEn) { span(it.groupValues[1], it.groupValues[2])?.let { s -> Timer(s) } }
     ?: either(remind) { span(it.groupValues[1], it.groupValues[2])?.let { s -> Timer(s, it.groupValues[3].trim()) } }
     ?: either(alarm, ::alarmAt)
     ?: either(percentOf) { m -> number(m.groupValues[1]).multiply(number(m.groupValues[2])).divide(BigDecimal(100)).let(::Math) }
     ?: either(binary, ::calc)
   }
  }

  private fun span(count: String, unit: String): Int? {
   val one = when { unit.startsWith("ث") || unit.startsWith("sec") -> 1; unit.startsWith("د") || unit.startsWith("min") -> 60; else -> 3600 }
   if (unit in setOf("دقيقتين", "دقيقتان", "ساعتين")) return one * 2
   val s = when (count) { "", "a", "an" -> one; "نص", "نصف", "half an", "half a" -> one / 2; "ربع" -> one / 4; "ثلث" -> one / 3; else -> count.toIntOrNull()?.times(one) }
   return s?.takeIf { it in 1..86_400 }
  }

  private fun alarmAt(m: MatchResult): Alarm? {
   var h = m.groupValues[1].toInt(); var min = m.groupValues[2].toIntOrNull() ?: 0
   when (m.groupValues[3].replace(" ", "")) { "ونص", "ونصف" -> min = 30; "وربع" -> min = 15; "وثلث" -> min = 20; "الاربع" -> { h -= 1; min = 45 }; "الاثلث" -> { h -= 1; min = 40 } }
   val part = m.groupValues[4]
   if (h !in 0..23 || min !in 0..59) return null
   if (part in setOf("مساء", "المسا", "المساء", "ليلا", "بالليل", "الليل", "عصرا", "العصر", "pm") && h in 1..11) h += 12
   if (part in setOf("ظهرا", "الظهر") && h in 1..4) h += 12
   if (part in setOf("ليلا", "بالليل", "الليل", "am") && h == 12) h = 0
   return Alarm(h, min)
  }

  private fun number(s: String) = BigDecimal(s)
  private fun Math(v: BigDecimal): Quick = Math(v.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString())

  private fun calc(m: MatchResult): Quick? {
   val a = number(m.groupValues[1]); val b = number(m.groupValues[3])
   return when (m.groupValues[2]) {
    "+", "زائد", "زايد", "جمع", "plus" -> Math(a + b)
    "-", "−", "ناقص", "minus" -> Math(a - b)
    "×", "*", "x", "ضرب", "في", "times", "multiplied by" -> Math(a * b)
    else -> if (b.signum() == 0) null else Math(a.divide(b, MathContext.DECIMAL64))
   }
  }
 }
}
