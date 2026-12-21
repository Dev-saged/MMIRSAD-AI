package ai.mirsad

import ai.mirsad.ai.CloudVoice
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ai.VoiceTone
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * الصوت البشري: يحوّل الرد جملة جملة عبر Gemini TTS ويبدأ الكلام بعد أول جملة، ويحضّر التالية أثناء التشغيل.
 * العبارات المتكررة تُحفظ في ذاكرة مؤقتة فتُنطق فوراً بلا شبكة.
 */
class NeuralSpeaker(private val ctx: Context, private val scope: CoroutineScope, private val graph: () -> AppGraph) {
 private val cloud = CloudVoice()
 private var job: Job? = null
 private var track: AudioTrack? = null
 private var model: String? = null
 private val dir by lazy { File(ctx.cacheDir, "tts").apply { mkdirs() } }
 @Volatile var speaking = false; private set

 private suspend fun key(s: AppSettings): Pair<ai.mirsad.ai.ProviderConfig, String>? {
  if (s.aiMode == AiMode.LOCAL || s.voiceEngine == "device") return null
  val g = graph()
  val cfg = g.providers.enabled().firstOrNull { it.kind == ProviderKind.GEMINI } ?: return null
  val k = g.providers.keys(cfg.id).firstOrNull() ?: return null
  if (model == null) model = runCatching { cloud.pickModel(g.chat.models(cfg, k)) }.getOrDefault(CloudVoice.fallbackModels.first())
  return cfg to k
 }

 suspend fun available(s: AppSettings) = key(s) != null

 private fun cacheFile(voice: String, tone: VoiceTone, text: String): File {
  val h = MessageDigest.getInstance("SHA-256").digest("$voice|${tone.name}|$text".toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
  return File(dir, "$h.pcm")
 }

 private fun prune() {
  val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
  var total = files.sumOf { it.length() }
  for (f in files) { if (total < 40L * 1024 * 1024) break; total -= f.length(); f.delete() }
 }

 private suspend fun pcm(k: String, voice: String, tone: VoiceTone, text: String): ByteArray? {
  val f = cacheFile(voice, tone, text)
  if (f.exists()) { f.setLastModified(System.currentTimeMillis()); return f.readBytes() }
  var m = model ?: CloudVoice.fallbackModels.first()
  val out = runCatching { cloud.synth(k, m, voice, text, tone) }.recoverCatching {
   // النموذج المختار قد يُسحب؛ نجرّب البدائل المعروفة
   CloudVoice.fallbackModels.filter { it != m }.firstNotNullOf { alt -> runCatching { cloud.synth(k, alt, voice, text, tone) }.getOrNull()?.also { m = alt; model = alt } }
  }.getOrNull() ?: return null
  if (text.length <= 120) runCatching { f.writeBytes(out); prune() }
  return out
 }

 /** يعيد false فوراً إن لم يتوفر الصوت البشري، ليتولى صوت الجهاز. */
 suspend fun speak(text: String, s: AppSettings): Boolean {
  val (_, k) = key(s) ?: return false
  val tone = runCatching { VoiceTone.valueOf(s.voiceTone.uppercase()) }.getOrDefault(VoiceTone.WARM)
  val voice = s.neuralVoice.ifBlank { "Charon" }
  val parts = cloud.sentences(text)
  if (parts.isEmpty()) return true
  val first = withContext(Dispatchers.IO) { pcm(k, voice, tone, parts[0]) } ?: return false
  stop()
  job = scope.launch(Dispatchers.IO) {
   val t = AudioTrack.Builder()
    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
    .setAudioFormat(AudioFormat.Builder().setSampleRate(CloudVoice.SAMPLE_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
    .setTransferMode(AudioTrack.MODE_STREAM)
    .setBufferSizeInBytes(AudioTrack.getMinBufferSize(CloudVoice.SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4).build()
   track = t; speaking = true
   try {
    t.play()
    var cur: ByteArray? = first
    for (i in parts.indices) {
     val next = if (i + 1 < parts.size) async { pcm(k, voice, tone, parts[i + 1]) } else null
     cur?.let { t.write(it, 0, it.size) }
     if (!isActive) break
     cur = next?.await()
    }
    // انتظر حتى ينتهي ما في المخزن قبل الإغلاق
    val frames = t.playbackHeadPosition
    var waited = 0
    while (isActive && t.playState == AudioTrack.PLAYSTATE_PLAYING && waited < 3000 && t.playbackHeadPosition >= frames) { kotlinx.coroutines.delay(100); waited += 100 }
   } finally { speaking = false; runCatching { t.stop(); t.release() }; if (track === t) track = null }
  }
  return true
 }

 /** معاينة صوت في شاشة الاختيار. */
 suspend fun preview(voice: String, tone: VoiceTone, arabic: Boolean, s: AppSettings): Boolean =
  speak(if (arabic) "أهلاً، أنا مرصاد. هذا صوتي، وأنا جاهز لأي مهمة تطلبها." else "Hi, I'm Mirsad. This is my voice, ready for whatever you need.", s.copy(neuralVoice = voice, voiceTone = tone.name.lowercase()))

 fun stop() { job?.cancel(); job = null; runCatching { track?.pause(); track?.flush() }; speaking = false }
}
