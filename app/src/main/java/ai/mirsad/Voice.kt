package ai.mirsad

import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelFiles
import ai.mirsad.voice.AndroidRecognizer
import ai.mirsad.voice.AudioCapture
import ai.mirsad.voice.EngineId
import ai.mirsad.voice.Recognizer
import ai.mirsad.voice.SpeechPlayer
import ai.mirsad.voice.VoiceRouter
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineOmnilingualAsrCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Whisper محلي عبر sherpa-onnx: يقرأ ملفات النموذج المنزّلة ويُفرَّغ من الذاكرة بعد الخمول. */
class WhisperRecognizer(private val ctx: Context, private val scope: CoroutineScope) : Recognizer {
 companion object {
  const val OMNI = "omnilingual-300m-int8"
  /** صمت نهاية الجملة بعد الوقفة: 18 إطاراً ناقص 8، وإطاران احتياط. */
  private const val TAIL_FRAMES = 12
 }

 override val id = EngineId.WHISPER_LOCAL
 override val offline = true
 private val lock = Mutex()
 private var rec: OfflineRecognizer? = null
 private var loadedId: String? = null

 private var idle: Job? = null
 private var sileroTried = false
 private var silero: SileroVad? = null

 /** أفضل كاشف كلام متاح: Silero العصبي إن عمل، وإلا كاشف الطاقة (أو [fallback] المطلوب). */
 fun makeVad(fallback: () -> ai.mirsad.voice.Vad = { ai.mirsad.voice.EnergyVad() }): ai.mirsad.voice.Vad {
  if (!sileroTried) { sileroTried = true; silero = SileroVad.create(ctx) }
  return silero?.also { it.reset() } ?: fallback()
 }

 // الأدق أولاً: في قياس على 29 مقطعاً عربياً حقيقياً أخطأ Omnilingual في 6% من الحروف، وWhisper base في 31% مع قص آخر الجملة
 private fun model() = listOf(OMNI, "whisper-base-int8", "whisper-tiny-int8").mapNotNull { ModelCatalog.byId(it) }
  .firstOrNull { m -> m.files.all { val f = ModelFiles.file(ctx, m.id, it.name); f.exists() && f.length() == it.size } }

 private val abiOk get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "armeabi-v7a" }

 fun installed() = model() != null

 /** النموذج الذي يسمع به الآن، لسجل الفحص. */
 fun using() = model()?.id
 override fun available() = abiOk && installed()

 private fun open(lang: String): OfflineRecognizer? {
  val m = model() ?: return null
  if (rec != null && loadedId == m.id + lang) return rec
  rec?.release(); rec = null
  val f = { suffix: String -> ModelFiles.file(ctx, m.id, m.files.first { it.name.endsWith(suffix) }.name).absolutePath }
  val cfg = OfflineRecognizerConfig(
   featConfig = FeatureConfig(sampleRate = AudioCapture.RATE, featureDim = 80),
   modelConfig = if (m.id == OMNI) OfflineModelConfig(omnilingual = OfflineOmnilingualAsrCtcModelConfig(f("model.int8.onnx")), tokens = f("tokens.txt"), numThreads = 2, provider = "cpu")
   else OfflineModelConfig(
    whisper = OfflineWhisperModelConfig(encoder = f("encoder.int8.onnx"), decoder = f("decoder.int8.onnx"), language = lang, task = "transcribe"),
    tokens = f("tokens.txt"), numThreads = 2, provider = "cpu", modelType = "whisper",
   ),
  )
  return try { OfflineRecognizer(config = cfg).also { rec = it; loadedId = m.id + lang } } catch (e: Throwable) { null }
 }

 suspend fun transcribe(samples: FloatArray, locale: String): String? = lock.withLock {
  // المحرك ينهار على تسجيل فارغ.
  if (samples.size < AudioCapture.RATE / 5) return@withLock ""
  withContext(Dispatchers.Default) {
   val r = open(locale.substringBefore('-').ifBlank { "ar" }) ?: return@withContext null
   val stream = r.createStream()
   try {
    stream.acceptWaveform(samples, AudioCapture.RATE)
    // Whisper يقطع آخر كلمة حين ينتهي الصوت عندها؛ ثانية صمت بعدها تعيدها
    if (loadedId?.startsWith(OMNI) == false) stream.acceptWaveform(FloatArray(AudioCapture.RATE), AudioCapture.RATE)
    r.decode(stream)
    ai.mirsad.common.TextSafety.clean(r.getResult(stream).text, 300)
   } catch (e: RuntimeException) { null } finally { stream.release() }
  }.also { scheduleUnload() }
 }

 private fun scheduleUnload() {
  idle?.cancel()
  idle = scope.launch { delay(45_000); lock.withLock { rec?.release(); rec = null; loadedId = null } }
 }

 override suspend fun recognize(locale: String, onLevel: (Float) -> Unit, onPartial: (String, Boolean) -> Unit): String? {
  if (!available()) return null
  return live(locale, vad = makeVad(), onLevel = onLevel, onPartial = onPartial) ?: ""
 }

 /**
  * يسمع ويفهم معاً: عند كل وقفة قصيرة يبدأ تفريغ ما قيل، فإن كانت هي النهاية فالنص جاهز بلا انتظار،
  * وإن أكمل صاحبه كلامه فقد عرفنا أول الأمر. مرتان على الأكثر كي لا يتأخر التفريغ الأخير.
  */
 suspend fun live(locale: String, maxMs: Long = 12_000, waitMs: Long = 6_000, vad: ai.mirsad.voice.Vad = ai.mirsad.voice.EnergyVad(), onLevel: (Float) -> Unit = {}, onPartial: (String, Boolean) -> Unit = { _, _ -> }): String? = kotlinx.coroutines.coroutineScope {
  var ahead: Pair<Int, kotlinx.coroutines.Deferred<String?>>? = null; var tries = 0
  val samples = AudioCapture().utterance(maxMs, waitMs, vad, onLevel) { soFar ->
   if (ahead?.second?.isCompleted != false && tries++ < 2) ahead = soFar.size to async { transcribe(soFar, locale).also { if (!it.isNullOrBlank()) onPartial(it, false) } }
  } ?: run { ahead?.second?.cancel(); return@coroutineScope null }
  // لم يُقل شيء بعد الوقفة الأخيرة: تفريغها هو الجواب
  val done = ahead?.takeIf { samples.size - it.first <= AudioCapture.FRAME * TAIL_FRAMES }?.second?.await()
  if (!done.isNullOrBlank()) done else transcribe(samples, locale)
 }


 override fun cancel() = Unit
}

/** مركز الصوت: يختار المحرك، ويحجز الميكروفون لمستخدم واحد، ويدير النطق والمقاطعة. */
class VoiceHub(private val ctx: Context, private val scope: CoroutineScope, private val graph: () -> AppGraph) {
 val neural = NeuralSpeaker(ctx, graph)
 val local = LocalVoice(ctx)
 private val player = SpeechPlayer(ctx)
 private val cache = SpeechCache(ctx)
 private var talk: Job? = null
 @Volatile private var turn = 0
 private val _speaking = MutableStateFlow(false)
 /** يتكلم الآن أو يحضّر كلامه؛ الاستماع ينتظر انتهاءه كي لا يسمع مرصاد نفسه. */
 val speaking: StateFlow<Boolean> = _speaking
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
  cancel(); stopSpeaking()
  val r = pick(s) ?: run { result(null); return }
  engine = r
  _listening.value = true
  job = scope.launch {
   graph().desk.listening()
   // فتح تطبيق آخر يقطع ميكروفون مرصاد، إلا حين تعمل خدمة النداء؛ بدونها يُنتظر آخر كلمة
   val heard = runCatching { r.recognize(s.speechLocale, { _level.value = it }) { part, ended -> if (ended || WakeService.running.value) graph().desk.early(part, s) } }.getOrNull()
   _listening.value = false; _level.value = 0f
   withContext(Dispatchers.Main) { result(heard) }
  }
 }

 /** جملة واحدة مسموعة؛ null عند الفشل و"" عند الصمت. */
 suspend fun hear(s: AppSettings): String? = kotlinx.coroutines.suspendCancellableCoroutine { c ->
  c.invokeOnCancellation { cancel() }
  listen(s) { if (c.isActive) c.resumeWith(Result.success(it)) }
 }

 /** يحجز الميكروفون لمهمة واحدة فيتنحى عنه الاستماع لكلمة التنبيه. */
 suspend fun <T> exclusive(block: suspend () -> T): T { cancel(); _listening.value = true; return try { block() } finally { _listening.value = false } }

 fun cancel() { engine?.cancel(); job?.cancel(); job = null; _listening.value = false; _level.value = 0f }

 /** صوت كريم غير جاهز بعد: يظهر الرد مكتوباً ويُنزَّل الصوت في الخلفية؛ لا صوت آلي من الجهاز أبداً. */
 val voicePending = MutableStateFlow(false)

 /** اتصال حقيقي وصل الإنترنت فعلاً، لا مجرد شبكة. */
 fun online(): Boolean = runCatching {
  val cm = ctx.getSystemService(ConnectivityManager::class.java)
  cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
 }.getOrDefault(false)

 @Synchronized private fun begin(block: suspend () -> Unit) {
  player.mute(); talk?.cancel()
  val id = ++turn
  _speaking.value = true
  talk = scope.launch { try { block() } finally { if (id == turn) _speaking.value = false } }
 }

 fun say(text: String, s: AppSettings, failed: () -> Unit = {}) = begin {
  if (speak(text, s)) { voicePending.value = false; return@begin }
  if (!local.installed()) { voicePending.value = true; ensureArabicVoice(s) }
  withContext(Dispatchers.Main) { failed() }
 }

 /** الصوت السحابي إن كان مختاراً ومتاحاً، وإلا الصوت المحلي؛ وإن انقطع السحابي في المنتصف أكمل المحلي الباقي. */
 private suspend fun speak(text: String, s: AppSettings): Boolean {
  val ready = local.installed()
  // الجمل القصيرة المتكررة محفوظة بصوتها؛ تخرج بلا انتظار توليد ولا شبكة
  val short = cache.fits(text)
  val key = cache.key(text, s.neuralVoice, s.voiceTone, s.ttsRate)
  if (short) cache.get(key)?.let { saved -> if ((attempt { player.play(saved) } ?: 0L) > 0) return true }
  val cloud = attempt { neural.speech(text, s, online(), if (ready) 7_000 else null) }?.let { if (short) cache.keep(key, it) else it }
  var rest = text
  if (cloud != null) { attempt { player.play(cloud) }; rest = cloud.lost() ?: return true }
  val near = attempt { local.speech(rest, s.ttsRate, s.neuralVoice) }?.let { if (short && cloud == null) cache.keep(key, it) else it } ?: return cloud != null
  return (attempt { player.play(near) } ?: 0L) > 0 || cloud != null
 }

 /** يحضّر صوت الجمل المتكررة والهاتف خامل، بالصوت المحلي فقط كي لا يصرف إنترنت. */
 suspend fun warm(texts: List<String>, s: AppSettings) {
  if (!local.installed() || LocalVoice.byId(s.neuralVoice) == null && online() && attempt { neural.available(s) } == true) return
  for (t in texts) {
   val key = cache.key(t, s.neuralVoice, s.voiceTone, s.ttsRate)
   if (cache.has(key) || _speaking.value || _listening.value) continue
   attempt { local.speech(t, s.ttsRate, s.neuralVoice) }?.let { sp -> attempt { cache.keep(key, sp).chunks.collect { } } }
  }
 }

 /**
  * ينطق رداً ما زال يُكتب: الصوت المحلي يبدأ مع أول جملة، والسحابي ينتظر النص كاملاً لأن كل جملة طلب شبكة.
  */
 fun sayAsWritten(sentences: Flow<String>, s: AppSettings) = begin {
  val cloudVoice = online() && attempt { neural.available(s) } == true && LocalVoice.byId(s.neuralVoice) == null
  if (cloudVoice || !local.installed()) { val all = sentences.toList().joinToString(" "); if (all.isNotBlank()) speak(all, s) }
  else attempt { local.speech(sentences, s.ttsRate, s.neuralVoice) }?.let { attempt { player.play(it) } }
 }

 private suspend fun <T> attempt(block: suspend () -> T?): T? = try { block() } catch (e: CancellationException) { throw e } catch (e: Throwable) { lastError = e.javaClass.simpleName + ": " + e.message.orEmpty().take(140); null }

 /** آخر خطأ صوتي للتشخيص؛ لا فشل صامت. */
 @Volatile var lastError: String? = null; private set

 enum class Trial { PLAYED, MUTED, NEEDS_NET, FAILED }

 /** تجربة صوت من شاشة الاختيار، مع سبب واضح إن تعذّر. */
 fun preview(voice: String, tone: String, s: AppSettings, done: (Trial) -> Unit) {
  begin {
   var result = Trial.PLAYED
   try {
    val text = sample(s.arabic); val net = online()
    val near = LocalVoice.byId(voice) != null
    val speech = if (near) attempt { local.speech(text, s.ttsRate, voice) } else attempt { neural.speech(text, s.copy(neuralVoice = voice, voiceTone = tone), net) }
    result = when {
     speech == null -> if (!near && !net) Trial.NEEDS_NET else Trial.FAILED
     player.muted() -> Trial.MUTED
     (attempt { player.play(speech) } ?: 0L) > 0 -> Trial.PLAYED
     else -> Trial.FAILED
    }
   } finally { withContext(NonCancellable + Dispatchers.Main) { done(result) } }
  }
 }

 /** ينتظر حتى يسكت مرصاد ويهدأ صدى السماعة. */
 suspend fun quiet() { withTimeoutOrNull(60_000) { speaking.first { !it } }; delay(250) }

 /** ينزّل الصوت العربي في الخلفية إن لم يكن موجوداً؛ يكمل من حيث توقف. */
 fun ensureArabicVoice(s: AppSettings) { if (!local.installed()) runCatching { graph().models.download(LocalVoice.ID, false) } }

 @Synchronized fun stopSpeaking() { player.mute(); talk?.cancel(); talk = null; turn++; _speaking.value = false }
}
