package ai.mirsad

import ai.mirsad.ai.CloudVoice
import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelFiles
import ai.mirsad.voice.ArabicPhonemes
import ai.mirsad.voice.PcmPolish
import ai.mirsad.voice.Speech
import ai.mirsad.voice.SpokenText
import ai.mirsad.voice.Tashkeel
import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** صوت يعمل على الهاتف بلا إنترنت؛ [model] ملفاته في الكتالوج و[speaker] رقم المتحدث داخله. */
class OfflineVoice(val id: String, val model: String, val speaker: Int, val male: Boolean, val ar: String, val en: String, val traitAr: String, val traitEn: String)

/**
 * الأصوات العربية المحلية عبر sherpa-onnx. «كريم» خفيف ويقرأ أصواتاً يولّدها مرصاد من النص المشكَّل،
 * وأصوات Supertonic أوضح وتقرأ النص كما هو. محرك واحد في الذاكرة، ويُنطق الرد جملة جملة.
 */
class LocalVoice(private val ctx: Context) {
 companion object {
  const val ID = "piper-ar-kareem"
  const val NATURAL = "supertonic-3"
  /** اختيرت من عشرة بالقياس: أقل أخطاء سمع وأعلى طبيعية بالعربية. */
  val voices = listOf(
   OfflineVoice(ID, ID, 0, true, "كريم", "Kareem", "رجالي خفيف", "Light male"),
   OfflineVoice("natural-salim", NATURAL, 8, true, "سليم", "Salim", "رجالي طبيعي", "Natural male"),
   OfflineVoice("natural-faris", NATURAL, 9, true, "فارس", "Faris", "رجالي عميق", "Deep male"),
   OfflineVoice("natural-layan", NATURAL, 4, false, "ليان", "Layan", "نسائي واضح", "Clear female"),
   OfflineVoice("natural-hala", NATURAL, 2, false, "هالة", "Hala", "نسائي دافئ", "Warm female"),
  )
  fun byId(id: String) = voices.firstOrNull { it.id == id }
 }

 private val lock = Mutex()
 private var tts: OfflineTts? = null
 private var loaded: String? = null
 /** زمن التوليد إلى زمن الكلام في آخر مقطع: الهاتف السريع يأخذ جودة أعلى. */
 @Volatile private var load = 1f
 /** سبب آخر فشل كما قاله المحرك، يظهر في التشخيص وشاشة الصوت. */
 @Volatile var lastError: String? = null; private set
 private val cloud = CloudVoice()
 private val tashkeel by lazy { runCatching { Tashkeel(ctx.assets.open("tashkeel.bin")) }.getOrNull() }

 fun ready(model: String): Boolean {
  val m = ModelCatalog.byId(model) ?: return false
  return m.files.all { val f = ModelFiles.file(ctx, model, it.name); f.exists() && f.length() == it.size }
 }

 fun installed() = ready(ID) || ready(NATURAL)

 /** الصوت المطلوب إن كان على الهاتف، وإلا أقرب المتاح من جنسه، وإلا أي متاح. */
 fun pick(wanted: String): OfflineVoice? {
  val have = voices.filter { ready(it.model) }
  have.firstOrNull { it.id == wanted }?.let { return it }
  val male = byId(wanted)?.male ?: CloudVoice.voices.firstOrNull { it.id == wanted }?.male ?: true
  val same = have.filter { it.male == male }
  return same.firstOrNull { it.model == NATURAL } ?: same.firstOrNull() ?: have.firstOrNull()
 }

 private fun open(model: String): OfflineTts? {
  if (loaded == model) return tts
  close()
  return runCatching {
   val dir = ModelFiles.dir(ctx, model)
   fun f(name: String) = File(dir, name).path
   val cfg = OfflineTtsModelConfig().apply {
    numThreads = 2
    if (model == NATURAL) supertonic = OfflineTtsSupertonicModelConfig(
     durationPredictor = f("duration_predictor.int8.onnx"), textEncoder = f("text_encoder.int8.onnx"), vectorEstimator = f("vector_estimator.int8.onnx"),
     vocoder = f("vocoder.int8.onnx"), ttsJson = f("tts.json"), unicodeIndexer = f("unicode_indexer.bin"), voiceStyle = f("voice.bin"),
    ) else vits = OfflineTtsVitsModelConfig().apply { this.model = f("model.onnx"); tokens = f("tokens.txt"); noiseScale = 0.45f; noiseScaleW = 0.6f }
   }
   OfflineTts(null, OfflineTtsConfig().apply { this.model = cfg })
  }.onFailure { lastError = it.javaClass.simpleName + ": " + it.message.orEmpty().take(140) }.getOrNull()?.also { tts = it; loaded = model; lastError = null }
 }

 private fun close() { runCatching { tts?.release() }; tts = null; loaded = null }

 /** يحرر المحرك عند ضغط الذاكرة ما لم يكن ينطق. */
 fun release() { if (lock.tryLock()) try { close() } finally { lock.unlock() } }

 private fun say(e: OfflineTts, v: OfflineVoice, text: String, rate: Float): FloatArray {
  val cfg = GenerationConfig().apply { speed = rate.coerceIn(0.6f, 1.6f) }
  if (v.model == ID) {
   val sounds = ArabicPhonemes.of(tashkeel?.diacritize(text) ?: text)
   if (sounds.none { it.isLetter() }) return FloatArray(0)
   cfg.phonemeCodepoints = arrayOf(sounds.codePoints().toArray())
  } else {
   cfg.sid = v.speaker
   cfg.numSteps = if (load < 0.4f) 8 else 5
   cfg.extra = mapOf("lang" to if (arabic(text)) "ar" else "en")
  }
  val started = System.nanoTime()
  val out = e.generateWithConfig(text, cfg)
  if (out.samples.isEmpty()) lastError = "empty audio: $text".take(160)
  else load = (System.nanoTime() - started) / 1e9f / (out.samples.size.toFloat() / out.sampleRate)
  return out.samples
 }

 private fun arabic(t: String) = t.any { it in '\u0621'..'\u064a' }

 /** null إن لم يكن على الهاتف أي صوت أو فشل تحميله. */
 suspend fun speech(text: String, rate: Float, voice: String = ID): Speech? = speech(flowOf(text), rate, voice)

 /** كلام يصل جملة جملة فيُنطق أوله قبل أن يُكتب آخره. */
 suspend fun speech(text: Flow<String>, rate: Float, voice: String): Speech? {
  val v = pick(voice) ?: return null
  val hz = withContext(Dispatchers.Default) { lock.withLock { open(v.model)?.sampleRate() } } ?: return null
  return Speech(hz, flow {
   text.collect { t ->
    for (p in cloud.sentences(if (v.model == ID || arabic(t)) SpokenText.of(t) else t, 90)) {
     val pcm = lock.withLock { open(v.model)?.let { say(it, v, p, rate) } } ?: continue
     if (pcm.isNotEmpty()) emit(PcmPolish.polish(pcm, hz))
    }
   }
  })
 }
}
