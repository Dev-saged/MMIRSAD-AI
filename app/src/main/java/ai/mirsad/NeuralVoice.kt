package ai.mirsad

import ai.mirsad.ai.CloudVoice
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ai.VoiceTone
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.voice.PcmPolish
import ai.mirsad.voice.Speech
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest

/**
 * الصوت البشري: يحوّل الرد جملة جملة عبر Gemini TTS ويجهّز التالية أثناء نطق ما قبلها.
 * العبارات المتكررة تُحفظ في ذاكرة مؤقتة فتُنطق فوراً بلا شبكة.
 */
class NeuralSpeaker(private val ctx: Context, private val graph: () -> AppGraph) {
 private val cloud = CloudVoice()
 private var model: String? = null
 private val dir by lazy { File(ctx.cacheDir, "tts").apply { mkdirs() } }

 private suspend fun key(s: AppSettings): Pair<ai.mirsad.ai.ProviderConfig, String>? {
  if (s.aiMode == AiMode.LOCAL) return null
  val g = graph()
  val cfg = g.providers.enabled().firstOrNull { it.kind == ProviderKind.GEMINI } ?: return null
  val k = g.providers.keys(cfg.id).firstOrNull() ?: return null
  return cfg to k
 }

 /** مفتاح مربوط؛ لا يلمس الشبكة. */
 suspend fun available(s: AppSettings) = key(s) != null

 private suspend fun prepareModel(cfg: ai.mirsad.ai.ProviderConfig, k: String) {
  if (model == null) model = runCatching { cloud.pickModel(graph().chat.models(cfg, k)) }.getOrDefault(CloudVoice.fallbackModels.first())
 }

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

 private fun toneOf(s: AppSettings) = runCatching { VoiceTone.valueOf(s.voiceTone.uppercase()) }.getOrDefault(VoiceTone.WARM)

 /**
  * null فوراً حين لا يتوفر الصوت البشري فيتولى «كريم». بلا إنترنت يُنطق المحفوظ فقط، بلا أي محاولة اتصال.
  * [patience] أقصى انتظار لأول جملة قبل التحول للصوت المحلي.
  */
 suspend fun speech(text: String, s: AppSettings, online: Boolean, patience: Long? = null): Speech? {
  val tone = toneOf(s); val voice = s.neuralVoice
  if (CloudVoice.voices.none { it.id == voice }) return null
  val parts = cloud.sentences(text)
  if (parts.isEmpty()) return null
  if (!online && (s.aiMode == AiMode.LOCAL || parts.any { !cacheFile(voice, tone, it).exists() })) return null
  val link = if (online) (key(s) ?: return null) else null
  val k = link?.second.orEmpty()
  val load = suspend { withContext(Dispatchers.IO) { link?.let { prepareModel(it.first, k) }; pcm(k, voice, tone, parts[0]) } }
  val first = (if (patience == null) load() else withTimeoutOrNull(patience) { load() }) ?: return null
  var lost: String? = null
  return Speech(CloudVoice.SAMPLE_RATE, flow {
   emit(clean(first))
   for (i in 1 until parts.size) {
    val next = withContext(Dispatchers.IO) { pcm(k, voice, tone, parts[i]) }
    if (next == null) { lost = parts.drop(i).joinToString(" "); break }
    emit(clean(next))
   }
  }) { lost }
 }

 private fun clean(pcm: ByteArray) = PcmPolish.polish(PcmPolish.floats(pcm), CloudVoice.SAMPLE_RATE)

 /** هل جُرّب هذا الصوت من قبل فصار يُسمع بلا إنترنت؟ */
 fun kept(voice: String, tone: String, arabic: Boolean) = cloud.sentences(sample(arabic)).all { cacheFile(voice, toneOf(AppSettings(voiceTone = tone)), it).exists() }
}

/** جملة المعاينة؛ قصيرة لتُحفظ فتُسمع لاحقاً بلا إنترنت. */
fun sample(arabic: Boolean) = if (arabic) "أهلاً، أنا مرصاد. هذا صوتي، وأنا جاهز لأي مهمة تطلبها." else "Hi, I'm Mirsad. This is my voice, ready for whatever you need."
