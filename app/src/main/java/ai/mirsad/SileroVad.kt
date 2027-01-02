package ai.mirsad

import ai.mirsad.voice.Vad
import ai.mirsad.voice.VadEvent
import android.content.Context
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlin.math.sqrt
import com.k2fsa.sherpa.onnx.Vad as SherpaVad

/**
 * كشف نشاط صوتي عصبي (Silero v5) عبر sherpa-onnx: أدق بكثير من الطاقة في الضجيج،
 * ولا يقص آخر الكلام. النموذج محزوم في الأصول (رخصة MIT) فيعمل فوراً بلا تنزيل.
 * عند أي خلل يسقط تلقائياً إلى كاشف الطاقة كي لا يتعطل السماع المحلي.
 */
class SileroVad private constructor(private val sherpa: SherpaVad) : Vad {
 private var speechFrames = 0
 private var energyQuiet = 0
 private var noise = 0.008f
 private var speech = false
 private var broken = false
 private val fallback by lazy { ai.mirsad.voice.EnergyVad() }

 override val inSpeech: Boolean get() = if (broken) fallback.inSpeech else speech
 // وقفة وسط الكلام تُقاس بالطاقة كي يبدأ التفريغ المبكر قبل أن ينهي Silero الدور
 override val quiet: Int get() = if (broken) fallback.quiet else if (speech) energyQuiet else 0

 override fun rms(frame: FloatArray): Float { var s = 0.0; for (v in frame) s += v.toDouble() * v; return sqrt(s / frame.size).toFloat() }

 override fun accept(frame: FloatArray): VadEvent {
  if (broken) return fallback.accept(frame)
  val e = rms(frame)
  val sp = try { sherpa.acceptWaveform(frame); sherpa.isSpeechDetected() }
   catch (t: Throwable) { broken = true; speech = false; return fallback.accept(frame) }
  if (sp) {
   speechFrames++
   energyQuiet = if (e > maxOf(noise * 2.6f, 0.012f)) 0 else energyQuiet + 1
   return if (!speech) { speech = true; energyQuiet = 0; VadEvent.START } else VadEvent.NONE
  }
  noise = noise * 0.95f + e * 0.05f
  if (speech) {
   // Silero يطبّق مدة الصمت الدنيا داخلياً؛ فحين يعود false فالمقطع انتهى فعلاً
   val ok = speechFrames >= MIN_SPEECH_FRAMES
   speech = false; speechFrames = 0; energyQuiet = 0
   runCatching { while (!sherpa.empty()) sherpa.pop() }
   return if (ok) VadEvent.END else VadEvent.NONE
  }
  speechFrames = 0
  return VadEvent.NONE
 }

 override fun reset() {
  speechFrames = 0; energyQuiet = 0; speech = false
  if (!broken) runCatching { sherpa.reset(); sherpa.clear() }.onFailure { broken = true }
 }

 companion object {
  private const val MIN_SPEECH_FRAMES = 4

  /** يُنشئ كاشف Silero من الأصول المحزومة، أو null إن تعذّر (فيستعمل المتصل كاشف الطاقة). */
  fun create(ctx: Context): SileroVad? = runCatching {
   val cfg = VadModelConfig(
    sileroVadModelConfig = SileroVadModelConfig(
     model = "silero_vad.onnx",
     threshold = 0.5f,
     minSilenceDuration = 0.45f,
     minSpeechDuration = 0.20f,
     windowSize = 512,
     maxSpeechDuration = 14f,
    ),
    sampleRate = 16_000,
    numThreads = 1,
    provider = "cpu",
   )
   SileroVad(SherpaVad(assetManager = ctx.assets, config = cfg))
  }.getOrNull()
 }
}
