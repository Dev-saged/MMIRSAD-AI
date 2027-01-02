package ai.mirsad.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.sqrt

/** حدث كشف الكلام في إطار: لا شيء، أو بداية مقطع، أو نهايته. */
enum class VadEvent { NONE, START, END }

/** كاشف نشاط صوتي: يقطّع الكلام قبل التعرف. EnergyVad بالطاقة، وSileroVad بنموذج عصبي. */
interface Vad {
 /** داخل مقطع كلام الآن. */
 val inSpeech: Boolean
 /** عدد إطارات الصمت المتتالية داخل الكلام (لبدء التفريغ عند الوقفة). */
 val quiet: Int
 fun rms(frame: FloatArray): Float
 fun accept(frame: FloatArray): VadEvent
 fun reset()
}

/**
 * كاشف نشاط صوتي بالطاقة مع تكيّف مع ضجيج الخلفية: يبدأ المقطع عند تجاوز العتبة ويغلقه بعد صمت متصل.
 * لا نموذج ولا شبكة، ويكفي لتقطيع الكلام قبل التعرف.
 */
class EnergyVad(private val sensitivity: Float = 2.6f, private val hangoverFrames: Int = 18, private val minSpeechFrames: Int = 6) : Vad {
 private var noise = 0.008f
 private var speechFrames = 0
 private var silentFrames = 0
 override var inSpeech = false
  private set
 /** كم إطار صمت متتالٍ داخل الكلام. */
 override val quiet: Int get() = if (inSpeech) silentFrames else 0

 override fun rms(frame: FloatArray): Float { var s = 0.0; for (v in frame) s += v * v; return sqrt(s / frame.size).toFloat() }

 override fun accept(frame: FloatArray): VadEvent {
  val e = rms(frame)
  val speech = e > maxOf(noise * sensitivity, 0.012f)
  if (!inSpeech && !speech) noise = noise * 0.95f + e * 0.05f
  return if (speech) {
   silentFrames = 0; speechFrames++
   if (!inSpeech && speechFrames >= 2) { inSpeech = true; VadEvent.START } else VadEvent.NONE
  } else if (inSpeech) {
   silentFrames++
   if (silentFrames >= hangoverFrames) { val ok = speechFrames >= minSpeechFrames; inSpeech = false; speechFrames = 0; silentFrames = 0; if (ok) VadEvent.END else VadEvent.NONE } else VadEvent.NONE
  } else { speechFrames = 0; VadEvent.NONE }
 }

 override fun reset() { inSpeech = false; speechFrames = 0; silentFrames = 0 }
}

/** التقاط صوت 16kHz أحادي القناة. يتطلب إذن الميكروفون ممنوحاً مسبقاً. */
class AudioCapture {
 companion object { const val RATE = 16_000; const val FRAME = 480
  /** 240 ملّي صمت، و900 ملّي كلام على الأقل. */
  private const val PAUSE = 8; private const val MIN_SPEECH = 30 }

 /**
  * يسجل مقطع كلام واحداً حتى صمت النهاية أو الحد الأقصى، ويعيد العينات.
  * [onLevel] يعرض مستوى الصوت لمؤشر الميكروفون.
  */
 @SuppressLint("MissingPermission")
 suspend fun utterance(maxMs: Long = 12_000, waitMs: Long = 6_000, vad: Vad = EnergyVad(), onLevel: (Float) -> Unit = {}, onPause: ((FloatArray) -> Unit)? = null): FloatArray? = withContext(Dispatchers.IO) {
  val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
  val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, FRAME * 8))
  if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return@withContext null }
  val out = ArrayList<FloatArray>()
  val pre = ArrayDeque<FloatArray>()
  val buf = ShortArray(FRAME)
  var started = false
  val start = System.currentTimeMillis()
  try {
   rec.startRecording()
   while (true) {
    currentCoroutineContext().ensureActive()
    val n = rec.read(buf, 0, FRAME)
    if (n <= 0) break
    val f = FloatArray(n) { buf[it] / 32768f }
    onLevel(vad.rms(f))
    when (vad.accept(f)) {
     VadEvent.START -> { started = true; out.addAll(pre); pre.clear() }
     VadEvent.END -> { out += f; break }
     VadEvent.NONE -> {}
    }
    if (started) out += f else { pre += f; if (pre.size > 10) pre.removeFirst() }
    // وقفة قصيرة وسط الكلام: يُسلَّم ما قيل حتى الآن ليبدأ فهمه قبل أن ينتهي
    if (onPause != null && started && vad.quiet == PAUSE && out.size >= MIN_SPEECH) onPause(join(out))
    val elapsed = System.currentTimeMillis() - start
    if (!started && elapsed > waitMs) break
    if (elapsed > maxMs) break
   }
  } finally { runCatching { rec.stop() }; rec.release() }
  if (!started) return@withContext null
  join(out)
 }

 private fun join(out: List<FloatArray>) = FloatArray(out.sumOf { it.size }).also { var i = 0; for (c in out) { c.copyInto(it, i); i += c.size } }
}
