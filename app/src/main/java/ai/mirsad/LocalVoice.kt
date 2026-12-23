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
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * صوت عربي بشري بلا إنترنت (Piper · كريم عبر sherpa-onnx). النص يُكتب كلمات، ثم يُشكَّل، ثم يُحوَّل إلى أصوات: المحرك منذ 2.0 لا يفعل ذلك بنفسه.
 * يُحمَّل المحرك عند أول نطق ويبقى في الذاكرة، ويُنطق الرد جملة جملة.
 */
class LocalVoice(private val ctx: Context) {
 companion object { const val ID = "piper-ar-kareem" }
 private val lock = Mutex()
 private var tts: OfflineTts? = null
 /** سبب آخر فشل كما قاله المحرك، يظهر في التشخيص وشاشة الصوت. */
 @Volatile var lastError: String? = null; private set
 private val cloud = CloudVoice()
 private val tashkeel by lazy { runCatching { Tashkeel(ctx.assets.open("tashkeel.bin")) }.getOrNull() }

 fun installed(): Boolean {
  val m = ModelCatalog.byId(ID) ?: return false
  return m.files.all { val f = ModelFiles.file(ctx, ID, it.name); f.exists() && f.length() == it.size }
 }

 private suspend fun engine(): OfflineTts? = lock.withLock {
  tts ?: runCatching {
   val dir = ModelFiles.dir(ctx, ID)
   val vits = OfflineTtsVitsModelConfig().apply {
    model = File(dir, "model.onnx").path
    tokens = File(dir, "tokens.txt").path
    noiseScale = 0.45f; noiseScaleW = 0.6f
   }
   val cfg = OfflineTtsConfig().apply { model = OfflineTtsModelConfig().apply { this.vits = vits; numThreads = 2 } }
   OfflineTts(null, cfg)
  }.onFailure { lastError = it.javaClass.simpleName + ": " + it.message.orEmpty().take(140) }.getOrNull().also { tts = it; if (it != null) lastError = null }
 }

 /** null إن لم يُنزَّل الصوت أو فشل تحميله. */
 suspend fun speech(text: String, rate: Float): Speech? {
  if (!installed()) return null
  val e = withContext(Dispatchers.Default) { engine() } ?: return null
  val parts = cloud.sentences(SpokenText.of(text), 90)
  val hz = e.sampleRate()
  return Speech(hz, flow {
   for (p in parts) {
    val sounds = ArabicPhonemes.of(tashkeel?.diacritize(p) ?: p)
    if (sounds.none { it.isLetter() }) continue
    val cfg = GenerationConfig().apply { speed = rate.coerceIn(0.6f, 1.6f); phonemeCodepoints = arrayOf(sounds.codePoints().toArray()) }
    val pcm = lock.withLock { e.generateWithConfig(p, cfg) }.samples
    if (pcm.isEmpty()) { lastError = "empty audio: $sounds".take(160); continue }
    emit(PcmPolish.polish(pcm, hz))
   }
  })
 }
}
