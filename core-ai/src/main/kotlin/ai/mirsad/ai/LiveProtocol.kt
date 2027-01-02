package ai.mirsad.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** أداة يستدعيها النموذج اللحظي: اسم، وصف، ومعاملات نصية. */
data class LiveTool(val name: String, val description: String, val params: List<Pair<String, String>> = emptyList(), val required: List<String> = params.map { it.first })

/** إعداد الجلسة اللحظية الموحّد لكل المزودين. */
data class LiveSetup(val model: String, val voice: String, val instructions: String, val tools: List<LiveTool>)

/** ما يصل من المزود، بصيغة واحدة مهما كان المزود. */
sealed interface LiveEvent {
 /** الجلسة جاهزة لاستقبال الصوت. */
 data object Ready : LiveEvent
 /** صوت الرد: PCM16 بترميز base64 بمعدل [rate]. */
 data class Audio(val base64: String, val rate: Int = 24_000) : LiveEvent
 /** بدأ صاحبه يتكلم أثناء الرد: أوقف التشغيل فوراً. */
 data object Interrupted : LiveEvent
 /** بدأ صاحبه يتكلم. */
 data object UserSpeaking : LiveEvent
 /** نص ما قاله صاحبه أو ما قاله المساعد. */
 data class Transcript(val user: Boolean, val text: String, val done: Boolean) : LiveEvent
 /** النموذج يطلب تنفيذ أداة. */
 data class ToolCall(val id: String, val name: String, val args: Map<String, String>) : LiveEvent
 /** انتهى دور المساعد. */
 data object TurnDone : LiveEvent
 /** خطأ من المزود؛ [code] للتصنيف (auth / quota / not_found / other). */
 data class Failure(val code: String, val message: String) : LiveEvent
}

/** صيغة رسائل مزود لحظي بعينه. نقية بلا شبكة، فتُختبر كاملة. */
interface LiveProtocol {
 val inputRate: Int
 fun url(model: String, key: String): String
 fun headers(key: String): Map<String, String>
 fun setup(s: LiveSetup): String
 fun audio(base64: String): String
 /** جملة مكتوبة من صاحبه تبدأ دوراً جديداً (مثل الأمر الذي جاء مع النداء). */
 fun text(t: String): List<String>
 fun toolResult(id: String, name: String, output: String): List<String>
 fun parse(text: String): List<LiveEvent>

 companion object {
  fun of(kind: ProviderKind): LiveProtocol? = when (kind) {
   ProviderKind.OPENAI -> OpenAiLive
   ProviderKind.GEMINI -> GeminiLive
   else -> null
  }
  internal val json = Json { ignoreUnknownKeys = true }
  internal fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
  internal fun JsonObject.obj(k: String) = this[k] as? JsonObject
  /** القيم كنصوص: الأدوات كلها نصية، والرقم أو المنطقي يُقرأ كما كُتب. */
  internal fun args(o: JsonObject?): Map<String, String> = o?.mapValues { (_, v) -> (v as? JsonPrimitive)?.contentOrNull ?: v.toString() }.orEmpty()

  /** يصنّف نص الخطأ لـ [RealtimeRouter]. */
  fun classify(code: String?, message: String?): String {
   val s = "${code.orEmpty()} ${message.orEmpty()}".lowercase()
   return when {
    "invalid_api_key" in s || "api key not valid" in s || "unauthorized" in s || "permission_denied" in s || "authentication" in s || "401" in s -> "auth"
    "quota" in s || "rate_limit" in s || "resource_exhausted" in s || "insufficient" in s || "429" in s -> "quota"
    "model_not_found" in s || "not found" in s || "not_found" in s || "does not exist" in s || "not supported" in s || "404" in s -> "not_found"
    else -> "other"
   }
  }
 }
}

/** OpenAI Realtime عبر WebSocket: PCM 24kHz داخل وخارج، كشف الأدوار في الخادم. */
object OpenAiLive : LiveProtocol {
 override val inputRate = 24_000
 override fun url(model: String, key: String) = "wss://api.openai.com/v1/realtime?model=$model"
 override fun headers(key: String) = mapOf("Authorization" to "Bearer $key")

 override fun setup(s: LiveSetup): String = buildJsonObject {
  put("type", "session.update")
  putJsonObject("session") {
   put("type", "realtime")
   put("model", s.model)
   put("instructions", s.instructions)
   putJsonArray("output_modalities") { add(JsonPrimitive("audio")) }
   putJsonObject("audio") {
    putJsonObject("input") {
     putJsonObject("format") { put("type", "audio/pcm"); put("rate", 24_000) }
     putJsonObject("noise_reduction") { put("type", "near_field") }
     putJsonObject("transcription") { put("model", "gpt-4o-mini-transcribe"); put("language", "ar") }
     putJsonObject("turn_detection") { put("type", "semantic_vad"); put("eagerness", "high"); put("interrupt_response", true); put("create_response", true) }
    }
    putJsonObject("output") {
     putJsonObject("format") { put("type", "audio/pcm"); put("rate", 24_000) }
     put("voice", s.voice)
    }
   }
   putJsonArray("tools") { s.tools.forEach { add(tool(it)) } }
   put("tool_choice", "auto")
  }
 }.toString()

 private fun tool(t: LiveTool) = buildJsonObject {
  put("type", "function"); put("name", t.name); put("description", t.description)
  putJsonObject("parameters") {
   put("type", "object")
   putJsonObject("properties") { t.params.forEach { (n, d) -> putJsonObject(n) { put("type", "string"); put("description", d) } } }
   putJsonArray("required") { t.required.forEach { add(JsonPrimitive(it)) } }
  }
 }

 override fun audio(base64: String) = buildJsonObject { put("type", "input_audio_buffer.append"); put("audio", base64) }.toString()

 override fun text(t: String) = listOf(
  buildJsonObject {
   put("type", "conversation.item.create")
   putJsonObject("item") {
    put("type", "message"); put("role", "user")
    putJsonArray("content") { add(buildJsonObject { put("type", "input_text"); put("text", t) }) }
   }
  }.toString(),
  buildJsonObject { put("type", "response.create") }.toString(),
 )

 override fun toolResult(id: String, name: String, output: String) = listOf(
  buildJsonObject {
   put("type", "conversation.item.create")
   putJsonObject("item") { put("type", "function_call_output"); put("call_id", id); put("output", output) }
  }.toString(),
  buildJsonObject { put("type", "response.create") }.toString(),
 )

 override fun parse(text: String): List<LiveEvent> {
  val o = runCatching { LiveProtocol.json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return emptyList()
  return with(LiveProtocol) {
   when (o["type"].str()) {
    "session.updated" -> listOf(LiveEvent.Ready)
    "response.output_audio.delta", "response.audio.delta" -> o["delta"].str()?.let { listOf(LiveEvent.Audio(it)) }.orEmpty()
    "input_audio_buffer.speech_started" -> listOf(LiveEvent.UserSpeaking, LiveEvent.Interrupted)
    "conversation.item.input_audio_transcription.completed" -> o["transcript"].str()?.let { listOf(LiveEvent.Transcript(true, it, true)) }.orEmpty()
    "response.output_audio_transcript.delta", "response.audio_transcript.delta" -> o["delta"].str()?.let { listOf(LiveEvent.Transcript(false, it, false)) }.orEmpty()
    "response.output_audio_transcript.done", "response.audio_transcript.done" -> o["transcript"].str()?.let { listOf(LiveEvent.Transcript(false, it, true)) }.orEmpty()
    "response.function_call_arguments.done" -> {
     val id = o["call_id"].str() ?: return@with emptyList()
     val args = runCatching { LiveProtocol.json.parseToJsonElement(o["arguments"].str() ?: "{}").jsonObject }.getOrNull()
     listOf(LiveEvent.ToolCall(id, o["name"].str().orEmpty(), args(args)))
    }
    "response.done" -> listOf(LiveEvent.TurnDone)
    "error" -> {
     val e = o.obj("error")
     val msg = e?.get("message").str().orEmpty()
     listOf(LiveEvent.Failure(LiveProtocol.classify(e?.get("code").str() ?: e?.get("type").str(), msg), msg))
    }
    else -> emptyList()
   }
  }
 }
}

/** Gemini Live عبر WebSocket ثنائي: PCM 16kHz داخل و24kHz خارج، كشف النشاط تلقائي. */
object GeminiLive : LiveProtocol {
 override val inputRate = 16_000
 override fun url(model: String, key: String) =
  "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$key"
 override fun headers(key: String) = emptyMap<String, String>()

 override fun setup(s: LiveSetup): String = buildJsonObject {
  putJsonObject("setup") {
   put("model", if (s.model.startsWith("models/")) s.model else "models/${s.model}")
   putJsonObject("generationConfig") {
    putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
    putJsonObject("speechConfig") {
     putJsonObject("voiceConfig") { putJsonObject("prebuiltVoiceConfig") { put("voiceName", s.voice) } }
    }
   }
   putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", s.instructions) }) } }
   putJsonArray("tools") {
    add(buildJsonObject {
     putJsonArray("functionDeclarations") { s.tools.forEach { add(declaration(it)) } }
    })
   }
   putJsonObject("inputAudioTranscription") {}
   putJsonObject("outputAudioTranscription") {}
  }
 }.toString()

 private fun declaration(t: LiveTool) = buildJsonObject {
  put("name", t.name); put("description", t.description)
  if (t.params.isNotEmpty()) putJsonObject("parameters") {
   put("type", "OBJECT")
   putJsonObject("properties") { t.params.forEach { (n, d) -> putJsonObject(n) { put("type", "STRING"); put("description", d) } } }
   putJsonArray("required") { t.required.forEach { add(JsonPrimitive(it)) } }
  }
 }

 override fun audio(base64: String) = buildJsonObject {
  putJsonObject("realtimeInput") { putJsonObject("audio") { put("data", base64); put("mimeType", "audio/pcm;rate=16000") } }
 }.toString()

 override fun text(t: String) = listOf(buildJsonObject {
  putJsonObject("clientContent") {
   putJsonArray("turns") { add(buildJsonObject { put("role", "user"); putJsonArray("parts") { add(buildJsonObject { put("text", t) }) } }) }
   put("turnComplete", true)
  }
 }.toString())

 override fun toolResult(id: String, name: String, output: String) = listOf(buildJsonObject {
  putJsonObject("toolResponse") {
   putJsonArray("functionResponses") {
    add(buildJsonObject { put("id", id); put("name", name); putJsonObject("response") { put("result", output) } })
   }
  }
 }.toString())

 override fun parse(text: String): List<LiveEvent> {
  val o = runCatching { LiveProtocol.json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return emptyList()
  val out = ArrayList<LiveEvent>()
  with(LiveProtocol) {
   if (o.containsKey("setupComplete")) out += LiveEvent.Ready
   o.obj("serverContent")?.let { c ->
    if ((c["interrupted"] as? JsonPrimitive)?.contentOrNull == "true") { out += LiveEvent.UserSpeaking; out += LiveEvent.Interrupted }
    c.obj("inputTranscription")?.get("text").str()?.takeIf { it.isNotBlank() }?.let { out += LiveEvent.Transcript(true, it, false) }
    c.obj("outputTranscription")?.get("text").str()?.takeIf { it.isNotBlank() }?.let { out += LiveEvent.Transcript(false, it, false) }
    (c.obj("modelTurn")?.get("parts") as? JsonArray)?.forEach { p ->
     (p as? JsonObject)?.obj("inlineData")?.let { d -> d["data"].str()?.let { out += LiveEvent.Audio(it, 24_000) } }
    }
    if ((c["turnComplete"] as? JsonPrimitive)?.contentOrNull == "true") out += LiveEvent.TurnDone
   }
   (o.obj("toolCall")?.get("functionCalls") as? JsonArray)?.forEach { f ->
    val fc = f as? JsonObject ?: return@forEach
    out += LiveEvent.ToolCall(fc["id"].str().orEmpty(), fc["name"].str().orEmpty(), args(fc.obj("args")))
   }
   o.obj("error")?.let { e ->
    val msg = e["message"].str().orEmpty()
    out += LiveEvent.Failure(classify(e["status"].str() ?: e["code"].str(), msg), msg)
   }
  }
  return out
 }

 /** سبب الإغلاق من الخادم (Gemini يغلق المقبس بسبب نصي عند الخطأ). */
 fun closeReason(code: Int, reason: String): LiveEvent.Failure =
  LiveEvent.Failure(LiveProtocol.classify(code.toString(), reason), reason.ifBlank { "closed $code" })
}
