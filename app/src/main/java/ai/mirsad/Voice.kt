package ai.mirsad

import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelFiles
import ai.mirsad.voice.AndroidRecognizer
import ai.mirsad.voice.AudioCapture
import ai.mirsad.voice.EngineId
import ai.mirsad.voice.Recognizer
import ai.mirsad.voice.VoiceRouter
import android.content.Context
import android.os.Build
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Whisper محلي عبر sherpa-onnx: يقرأ ملفات النموذج المنزّلة ويُفرَّغ من الذاكرة بعد الخمول. */
class WhisperRecognizer(private val ctx: Context, private val scope: CoroutineScope) : Recognizer {
 override val id = EngineId.WHISPER_LOCAL
 override val offline = true
 private val lock = Mutex()
 private var rec: OfflineRecognizer? = null
 private var loadedId: String? = null
 private var idle: Job? = null

 private fun model() = listOf("whisper-base-int8", "whisper-tiny-int8").mapNotNull { ModelCatalog.byId(it) }
  .firstOrNull { m -> m.files.all { val f = ModelFiles.file(ctx, m.id, it.name); f.exists() && f.length() == it.size } }

 private val abiOk get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "armeabi-v7a" }

 fun installed() = model() != null
 override fun available() = abiOk && installed()

 private fun open(lang: String): OfflineRecognizer? {
  val m = model() ?: return null
  if (rec != null && loadedId == m.id + lang) return rec
  rec?.release(); rec = null
  val f = { suffix: String -> ModelFiles.file(ctx, m.id, m.files.first { it.name.endsWith(suffix) }.name).absolutePath }
  val cfg = OfflineRecognizerConfig(
   featConfig = FeatureConfig(sampleRate = AudioCapture.RATE, featureDim = 80),
   modelConfig = OfflineModelConfig(
    whisper = OfflineWhisperModelConfig(encoder = f("encoder.int8.onnx"), decoder = f("decoder.int8.onnx"), language = lang, task = "transcribe"),
    tokens = f("tokens.txt"), numThreads = 2, provider = "cpu", modelType = "whisper",
   ),
  )
  return try { OfflineRecognizer(config = cfg).also { rec = it; loadedId = m.id + lang } } catch (e: Throwable) { null }
 }

 suspend fun transcribe(samples: FloatArray, locale: String): String? = lock.withLock {
  withContext(Dispatchers.Default) {
   val r = open(locale.substringBefore('-').ifBlank { "ar" }) ?: return@withContext null
   val stream = r.createStream()
   try {
    stream.acceptWaveform(samples, AudioCapture.RATE)
    r.decode(stream)
    ai.mirsad.common.TextSafety.clean(r.getResult(stream).text, 300)
   } catch (e: RuntimeException) { null } finally { stream.release() }
  }.also { scheduleUnload() }
 }

 private fun scheduleUnload() {
  idle?.cancel()
  idle = scope.launch { delay(45_000); lock.withLock { rec?.release(); rec = null; loadedId = null } }
 }

 override suspend fun recognize(locale: String, onLevel: (Float) -> Unit): String? {
  if (!available()) return null
  val samples = AudioCapture().utterance(onLevel = onLevel) ?: return ""
  return transcribe(samples, locale)
 }

 override fun cancel() = Unit
}

/** مركز الصوت: يختار المحرك، ويحجز الميكروفون لمستخدم واحد، ويدير النطق والمقاطعة. */
class VoiceHub(private val ctx: Context, private val scope: CoroutineScope, private val graph: () -> AppGraph) {
 val neural = NeuralSpeaker(ctx, scope, graph)
 val local = LocalVoice(ctx, scope)
 /** صار true إذا اضطر لصوت الجهاز لغياب الصوت البشري. */
 val usedDeviceVoice = MutableStateFlow(false)
 val whisper = WhisperRecognizer(ctx, scope)
 private val androidLocal = AndroidRecognizer(ctx, onDevice = true)
 private val androidOnline = AndroidRecognizer(ctx, onDevice = false)
 private val router = VoiceRouter(listOf(whisper, androidLocal, androidOnline))
 private val _level = MutableStateFlow(0f)
 val level: StateFlow<Float> = _level
 private val _listening = MutableStateFlow(false)
 val listening: StateFlow<Boolean> = _listening
 private var job: Job? = null
 private var engine: Recognizer? = null

 private fun allowOnline(s: AppSettings) = s.onlineVoice && s.aiMode != AiMode.LOCAL
 private fun preferred(s: AppSettings) = when (s.sttEngine) { "whisper" -> EngineId.WHISPER_LOCAL; "android" -> EngineId.ANDROID_ON_DEVICE; "online" -> EngineId.ANDROID_ONLINE; else -> null }
 fun pick(s: AppSettings): Recognizer? = router.pick(preferred(s), allowOnline(s))
 fun engines() = router.all()

 /** يستمع لعبارة واحدة؛ النتيجة null عند الفشل و"" عند الصمت. */
 fun listen(s: AppSettings, result: (String?) -> Unit) {
  cancel(); neural.stop(); local.stop()
  val r = pick(s) ?: run { result(null); return }
  engine = r
  _listening.value = true
  job = scope.launch {
   val heard = runCatching { r.recognize(s.speechLocale) { _level.value = it } }.getOrNull()
   _listening.value = false; _level.value = 0f
   withContext(Dispatchers.Main) { result(heard) }
  }
 }

 /** يحجز الميكروفون لمهمة واحدة فيتنحى عنه الاستماع لكلمة التنبيه. */
 suspend fun <T> exclusive(block: suspend () -> T): T { cancel(); _listening.value = true; return try { block() } finally { _listening.value = false } }

 fun cancel() { engine?.cancel(); job?.cancel(); job = null; _listening.value = false; _level.value = 0f }

 /** صوت كريم غير جاهز بعد: يظهر الرد مكتوباً ويُنزَّل الصوت في الخلفية؛ لا صوت آلي من الجهاز أبداً. */
 val voicePending = MutableStateFlow(false)

 fun say(text: String, s: AppSettings, failed: () -> Unit = {}) {
  scope.launch {
   if (runCatching { neural.speak(text, s) }.getOrDefault(false)) { usedDeviceVoice.value = false; voicePending.value = false; return@launch }
   // بلا إنترنت أو بلا مفتاح: الصوت العربي المحلي «كريم»
   if (runCatching { local.speak(text, s.ttsRate) }.getOrDefault(false)) { usedDeviceVoice.value = false; voicePending.value = false; return@launch }
   usedDeviceVoice.value = false
   if (!local.installed()) { voicePending.value = true; ensureArabicVoice(s) }
   withContext(Dispatchers.Main) { failed() }
  }
 }

 /** ينزّل الصوت العربي في الخلفية إن لم يكن موجوداً؛ يكمل من حيث توقف. */
 fun ensureArabicVoice(s: AppSettings) { if (!local.installed()) runCatching { graph().models.download(LocalVoice.ID, false) } }

 fun stopSpeaking() { neural.stop(); local.stop() }
}
