package ai.mirsad.voice

import ai.mirsad.common.TextSafety
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class EngineId { ANDROID_ON_DEVICE, WHISPER_LOCAL, ANDROID_ONLINE }

/** طبقة موحدة للتعرف على الكلام؛ كل محرك قابل للاستبدال. */
interface Recognizer {
 val id: EngineId
 val offline: Boolean
 fun available(): Boolean
 suspend fun recognize(locale: String, onLevel: (Float) -> Unit = {}): String?
 fun cancel()
}

/** محرك Android: على الجهاز فقط، أو عبر خدمة النظام (قد تكون سحابية) بموافقة صريحة. */
class AndroidRecognizer(private val ctx: Context, private val onDevice: Boolean) : Recognizer {
 override val id = if (onDevice) EngineId.ANDROID_ON_DEVICE else EngineId.ANDROID_ONLINE
 override val offline = onDevice
 private var current: SpeechRecognizer? = null

 override fun available(): Boolean = if (onDevice) android.os.Build.VERSION.SDK_INT >= 31 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }.getOrDefault(false)
 else SpeechRecognizer.isRecognitionAvailable(ctx)

 override suspend fun recognize(locale: String, onLevel: (Float) -> Unit): String? = withContext(Dispatchers.Main) {
  if (!available()) return@withContext null
  val done = CompletableDeferred<String?>()
  val r = if (onDevice && android.os.Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else SpeechRecognizer.createSpeechRecognizer(ctx)
  current = r
  r.setRecognitionListener(object : RecognitionListener {
   override fun onResults(b: Bundle?) { done.complete(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()) }
   override fun onError(error: Int) { done.complete(null) }
   override fun onRmsChanged(rmsdB: Float) { onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
   override fun onReadyForSpeech(p: Bundle?) = Unit
   override fun onBeginningOfSpeech() = Unit
   override fun onEndOfSpeech() = Unit
   override fun onBufferReceived(b: ByteArray?) = Unit
   override fun onPartialResults(b: Bundle?) = Unit
   override fun onEvent(t: Int, p: Bundle?) = Unit
  })
  val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
   .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
   .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
   .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, onDevice)
  try {
   r.startListening(intent)
   withTimeoutOrNull(20_000) { done.await() }?.let { TextSafety.clean(it, 300) }
  } catch (e: RuntimeException) { null } finally { runCatching { r.destroy() }; if (current === r) current = null }
 }

 override fun cancel() { runCatching { current?.cancel(); current?.destroy() }; current = null }
}

/** يختار أول محرك متاح حسب التفضيل ووضع الخصوصية؛ المحرك السحابي لا يُستخدم في «محلي فقط». */
class VoiceRouter(private val engines: List<Recognizer>) {
 fun pick(preferred: EngineId?, allowOnline: Boolean): Recognizer? {
  val usable = engines.filter { (it.offline || allowOnline) && it.available() }
  return usable.firstOrNull { it.id == preferred } ?: usable.firstOrNull { it.offline } ?: usable.firstOrNull()
 }
 fun all() = engines
}

/** نطق محلي بصوت ولغة وسرعة قابلة للتعديل، مع مقاطعة فورية عند تكلّم المستخدم. */
class Speaker(private val ctx: Context) {
 private var tts: TextToSpeech? = null
 private var ready = CompletableDeferred<Boolean>()
 private var ok = false

 private suspend fun engine(): TextToSpeech? = withContext(Dispatchers.Main) {
  tts?.let { if (ok) return@withContext it }
  runCatching { tts?.shutdown() }
  ready = CompletableDeferred()
  val d = ready
  tts = TextToSpeech(ctx) { status -> d.complete(status == TextToSpeech.SUCCESS) }
  ok = withTimeoutOrNull(4000) { d.await() } == true
  if (ok) tts else null
 }

 suspend fun voices(arabic: Boolean): List<Voice> = engine()?.voices?.filter { it.locale.language == (if (arabic) "ar" else "en") && "notInstalled" !in it.features.orEmpty() }
  ?.sortedBy { it.isNetworkConnectionRequired }.orEmpty()

 suspend fun speak(text: String, arabic: Boolean, rate: Float, pitch: Float, voiceName: String?, allowNetworkVoice: Boolean): Boolean = withContext(Dispatchers.Main) {
  val e = engine() ?: return@withContext false
  val candidates = voices(arabic).filter { allowNetworkVoice || !it.isNetworkConnectionRequired }
  val v = candidates.firstOrNull { it.name == voiceName } ?: candidates.firstOrNull()
  if (v != null) e.voice = v else e.language = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
  e.setSpeechRate(rate); e.setPitch(pitch)
  e.speak(text.take(3900), TextToSpeech.QUEUE_FLUSH, null, "mirsad") == TextToSpeech.SUCCESS
 }

 val speaking get() = tts?.isSpeaking == true
 fun stop() { runCatching { tts?.stop() } }
 fun shutdown() { runCatching { tts?.shutdown() }; tts = null; ok = false }
}

/** مطابقة تقريبية لعبارة التنبيه بعد توحيد الحروف، تتحمل اختلاف النطق واللهجة. */
object WakeMatcher {
 fun distance(a: String, b: String): Int {
  val dp = IntArray(b.length + 1) { it }
  for (i in 1..a.length) {
   var prev = dp[0]; dp[0] = i
   for (j in 1..b.length) { val tmp = dp[j]; dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1); prev = tmp }
  }
  return dp[b.length]
 }

 /** يعيد بقية الكلام بعد العبارة إن وُجدت، أو null إذا لم تُذكر العبارة. */
 private val sameSound = mapOf('ص' to 'س', 'ز' to 'س', 'ث' to 'س', 'ش' to 'س', 'ط' to 'د', 'ت' to 'د', 'ض' to 'د', 'ذ' to 'د', 'ظ' to 'د', 'ق' to 'ك', 'غ' to 'خ', 'ح' to 'ه', 'ع' to 'ء')
 private const val soft = "اويهءaeiouy"

 /** هيكل الكلمة الصوتي: حروفها الساكنة مع توحيد المتشابه نطقاً وحذف «ال». */
 fun skeleton(word: String): String {
  var w = TextSafety.normalizeArabic(word).replace(Regex("[^\\p{L}]"), "")
  if (w.startsWith("ال") && w.length > 4) w = w.drop(2)
  return w.filter { it !in soft }.map { sameSound[it] ?: it }.joinToString("")
 }

 /**
  * مطابقة صوتية: Whisper يكتب الأسماء النادرة خطأً («مرصة»، «المرساتة») لكنه يحفظ حروفها الساكنة الأولى.
  * تُقبل كلمة من الكلمات الثلاث الأولى تبدأ بأول ثلاثة حروف ساكنة من الاسم، أو تطابق هيكلاً تعلّمه من صوت صاحبه.
  */
 fun phonetic(heard: String, name: String, learned: Collection<String> = emptyList()): String? {
  val words = TextSafety.normalizeArabic(heard).replace(Regex("[^\\p{L}\\p{N} ]"), " ").split(' ').filter { it.isNotBlank() }
  val key = skeleton(name).take(3)
  var seen = 0
  for ((i, w) in words.withIndex()) {
   val sk = skeleton(w)
   if (sk.isEmpty()) continue
   if ((key.length == 3 && sk.startsWith(key)) || learned.any { it.length >= 2 && sk == it }) return words.drop(i + 1).joinToString(" ")
   if (++seen >= 3) break
  }
  return null
 }

 fun match(heard: String, phrase: String, name: String, threshold: Float = 0.72f, learned: Collection<String> = emptyList()): String? {
  val h = TextSafety.normalizeArabic(heard).replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
  for (p in listOf(phrase, name).map { TextSafety.normalizeArabic(it).trim() }.filter { it.isNotBlank() }) {
   val words = h.split(' '); val n = p.split(' ').size
   for (i in 0..(words.size - n).coerceAtLeast(0)) {
    if (i + n > words.size) break
    val cand = words.subList(i, i + n).joinToString(" ")
    val sim = 1f - distance(cand, p).toFloat() / maxOf(cand.length, p.length)
    if (sim >= threshold) return words.drop(i + n).joinToString(" ")
   }
  }
  return phonetic(heard, name, learned)
 }
}
