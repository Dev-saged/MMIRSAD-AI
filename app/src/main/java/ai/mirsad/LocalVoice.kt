package ai.mirsad

import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelFiles
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * صوت عربي بشري بلا إنترنت (Piper · كريم عبر sherpa-onnx): يحل محل صوت الجهاز الآلي حين لا يتوفر الصوت السحابي.
 * يُحمَّل المحرك عند أول نطق ويبقى في الذاكرة، ويُنطق الرد جملة جملة.
 */
class LocalVoice(private val ctx: Context, private val scope: CoroutineScope) {
 companion object { const val ID = "piper-ar-kareem" }
 private val lock = Mutex()
 private var tts: OfflineTts? = null
 private var job: Job? = null
 private var track: AudioTrack? = null

 fun installed(): Boolean {
  val m = ModelCatalog.byId(ID) ?: return false
  return m.files.all { val f = ModelFiles.file(ctx, ID, it.name); f.exists() && f.length() == it.size }
 }

 private suspend fun engine(): OfflineTts? = lock.withLock {
  tts ?: runCatching {
   val dir = ModelFiles.dir(ctx, ID)
   val vits = OfflineTtsVitsModelConfig().apply {
    model = java.io.File(dir, "model.onnx").path
    tokens = java.io.File(dir, "tokens.txt").path
    dataDir = java.io.File(dir, "espeak-ng-data").path
   }
   val cfg = OfflineTtsConfig().apply { model = OfflineTtsModelConfig().apply { this.vits = vits; numThreads = 2 } }
   OfflineTts(null, cfg)
  }.getOrNull().also { tts = it }
 }

 /** يعيد false إن لم يُنزَّل الصوت أو فشل التحميل، فيتولى صوت الجهاز. */
 suspend fun speak(text: String, rate: Float): Boolean {
  if (!installed()) return false
  val e = withContext(Dispatchers.Default) { engine() } ?: return false
  val parts = ai.mirsad.ai.CloudVoice().sentences(text, 160)
  if (parts.isEmpty()) return true
  stop()
  job = scope.launch(Dispatchers.Default) {
   val rateHz = e.sampleRate()
   val t = AudioTrack.Builder()
    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
    .setAudioFormat(AudioFormat.Builder().setSampleRate(rateHz).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
    .setTransferMode(AudioTrack.MODE_STREAM)
    .setBufferSizeInBytes(AudioTrack.getMinBufferSize(rateHz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4).build()
   track = t
   try {
    t.play()
    for (p in parts) {
     if (!isActive) break
     val audio = lock.withLock { e.generate(p, 0, rate.coerceIn(0.6f, 1.6f)) }
     val pcm = ShortArray(audio.samples.size) { i -> (audio.samples[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort() }
     t.write(pcm, 0, pcm.size)
    }
    kotlinx.coroutines.delay(300)
   } finally { runCatching { t.stop(); t.release() }; if (track === t) track = null }
  }
  return true
 }

 fun stop() { job?.cancel(); job = null; runCatching { track?.pause(); track?.flush() } }
}
