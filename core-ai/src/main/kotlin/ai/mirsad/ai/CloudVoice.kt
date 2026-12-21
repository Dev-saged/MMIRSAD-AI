package ai.mirsad.ai

import ai.mirsad.common.ErrorCode
import ai.mirsad.network.Http
import ai.mirsad.network.await
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64

/** صوت جاهز من أصوات Gemini: الاسم، الجنس، وطابعه. */
data class NeuralVoice(val id: String, val male: Boolean, val ar: String, val en: String)

/** نبرة تُرسل كتعليمات أداء قبل النص. */
enum class VoiceTone(val ar: String, val en: String, val direction: String) {
 WARM("دافئ", "Warm", "Speak warmly and naturally, like a close, confident assistant."),
 CONFIDENT("واثق", "Confident", "Speak with calm confidence and clear articulation."),
 CALM("هادئ", "Calm", "Speak slowly and softly in a relaxed, soothing tone."),
 EXCITED("متحمس", "Excited", "Speak with energy and enthusiasm, smiling."),
}

/**
 * تحويل النص إلى صوت بشري عبر Gemini TTS: 30 صوتاً رجالياً ونسائياً، عربي وإنجليزي، بنبرة قابلة للتوجيه.
 * يعيد PCM خام 24kHz أحادي 16-بت. اسم النموذج يُكتشف من قائمة النماذج الحية.
 */
class CloudVoice(private val http: OkHttpClient = Http.client()) {
 companion object {
  const val SAMPLE_RATE = 24_000
  val fallbackModels = listOf("gemini-3.8-flash-tts", "gemini-3.1-flash-tts-preview", "gemini-2.5-flash-preview-tts")
  val voices = listOf(
   NeuralVoice("Charon", true, "شارون — رجالي رزين", "Charon — informative male"),
   NeuralVoice("Orus", true, "أوروس — رجالي حازم", "Orus — firm male"),
   NeuralVoice("Iapetus", true, "إيابيتوس — رجالي واضح", "Iapetus — clear male"),
   NeuralVoice("Algieba", true, "الجيبا — رجالي ناعم", "Algieba — smooth male"),
   NeuralVoice("Achird", true, "أشيرد — رجالي ودود", "Achird — friendly male"),
   NeuralVoice("Sadaltager", true, "سعد الطاجر — رجالي خبير", "Sadaltager — knowledgeable male"),
   NeuralVoice("Puck", true, "باك — رجالي مرح", "Puck — upbeat male"),
   NeuralVoice("Fenrir", true, "فنرير — رجالي متحمس", "Fenrir — excitable male"),
   NeuralVoice("Algenib", true, "الجنيب — رجالي أجش", "Algenib — gravelly male"),
   NeuralVoice("Schedar", true, "شيدار — رجالي متزن", "Schedar — even male"),
   NeuralVoice("Kore", false, "كوري — نسائي حازم", "Kore — firm female"),
   NeuralVoice("Sulafat", false, "سُلافة — نسائي دافئ", "Sulafat — warm female"),
   NeuralVoice("Despina", false, "ديسبينا — نسائي ناعم", "Despina — smooth female"),
   NeuralVoice("Erinome", false, "إرينومي — نسائي واضح", "Erinome — clear female"),
   NeuralVoice("Aoede", false, "إيدي — نسائي منساب", "Aoede — breezy female"),
   NeuralVoice("Achernar", false, "آخر النهر — نسائي هادئ", "Achernar — soft female"),
   NeuralVoice("Vindemiatrix", false, "فينديمياتريكس — نسائي لطيف", "Vindemiatrix — gentle female"),
   NeuralVoice("Gacrux", false, "غاكروكس — نسائي ناضج", "Gacrux — mature female"),
   NeuralVoice("Leda", false, "ليدا — نسائي شاب", "Leda — youthful female"),
   NeuralVoice("Zephyr", false, "زفير — نسائي مشرق", "Zephyr — bright female"),
  )
  private val JSON = "application/json".toMediaType()
 }

 fun pickModel(listed: List<String>): String =
  listed.map { it.removePrefix("models/") }.filter { it.contains("tts") && !it.contains("live") }
   .sortedWith(compareByDescending<String> { Regex("(\\d+(?:\\.\\d+)?)").find(it)?.value?.toDoubleOrNull() ?: 0.0 }.thenBy { it.contains("lite") }.thenBy { it.contains("preview") })
   .firstOrNull() ?: fallbackModels.first()

 suspend fun synth(key: String, model: String, voice: String, text: String, tone: VoiceTone): ByteArray {
  val body = buildJsonObject {
   putJsonArray("contents") { add(buildJsonObject { putJsonArray("parts") { add(buildJsonObject { put("text", tone.direction + "\n" + text.take(1500)) }) } }) }
   putJsonObject("generationConfig") {
    putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
    putJsonObject("speechConfig") { putJsonObject("voiceConfig") { putJsonObject("prebuiltVoiceConfig") { put("voiceName", voice) } } }
   }
  }.toString()
  val req = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
   .header("x-goog-api-key", key).post(body.toRequestBody(JSON)).build()
  val res = http.newCall(req).await()
  res.use { r ->
   val text = r.body?.string() ?: throw ProviderException(ErrorCode.UNKNOWN, r.code)
   if (!r.isSuccessful) throw ProviderException(Http.codeOf(r.code), r.code)
   val data = runCatching {
    Json.parseToJsonElement(text).jsonObject["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray
     .firstNotNullOf { it.jsonObject["inlineData"]?.jsonObject?.get("data")?.jsonPrimitive?.content }
   }.getOrNull() ?: throw ProviderException(ErrorCode.UNKNOWN, r.code, message = "no audio")
   return Base64.getDecoder().decode(data)
  }
 }

 /** يقسم الرد إلى جمل قصيرة ليبدأ الكلام بعد أول جملة بدل انتظار النص كله. */
 fun sentences(text: String, max: Int = 220): List<String> {
  val parts = text.replace(Regex("\\s+"), " ").trim().split(Regex("(?<=[.!?؟۔\\n])\\s+|(?<=[،,؛;])\\s+(?=.{60,})"))
  val out = mutableListOf<String>(); val cur = StringBuilder()
  for (p in parts) {
   if (cur.length + p.length > max && cur.isNotEmpty()) { out += cur.toString().trim(); cur.clear() }
   cur.append(p).append(' ')
  }
  if (cur.isNotBlank()) out += cur.toString().trim()
  return out.filter { it.isNotBlank() }.take(40)
 }
}
