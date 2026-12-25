package ai.mirsad.ai

import ai.mirsad.common.ErrorCode
import ai.mirsad.network.EndpointPolicy
import ai.mirsad.network.Http
import ai.mirsad.network.await
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Base64
import java.util.concurrent.TimeUnit

data class Completion(val text: String, val latencyMs: Long, val toolCalled: Boolean = false)

/**
 * عميل موحد لمزودي OpenAI-المتوافقين وAnthropic Messages. المفاتيح لا تُسجَّل ولا تُضمَّن في الأخطاء،
 * ولا تُرسل لغير المزود الذي تخصه، ولا تتبع إعادة التوجيه.
 */
class ChatClient(private val http: OkHttpClient = defaultClient()) {
 companion object {
  const val MAX_BODY = 262_144L
  private val JSON = "application/json".toMediaType()
  fun defaultClient(): OkHttpClient = Http.client()
  /** صورة PNG حمراء 8×8 لاختبار دعم الرؤية. */
  val RED_PNG: ByteArray = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAgAAAAICAIAAABLbSncAAAAEklEQVR4nGP4z8CAFWEXHbQSACj/P8Fu7N9hAAAAAElFTkSuQmCC")
 }

 private fun url(cfg: ProviderConfig, path: String): HttpUrl {
  val base = EndpointPolicy.validate(cfg.baseUrl, cfg.connection) ?: throw ProviderException(ErrorCode.INVALID_INPUT, beforeResponse = true, message = "endpoint")
  return base.resolve(path) ?: throw ProviderException(ErrorCode.INVALID_INPUT, beforeResponse = true)
 }

 private fun Request.Builder.auth(cfg: ProviderConfig, key: String?): Request.Builder = apply {
  if (key.isNullOrBlank()) return@apply
  if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) header("x-api-key", key).header("anthropic-version", "2023-06-01")
  else header("Authorization", "Bearer $key")
  if (cfg.kind == ProviderKind.OPENROUTER) header("X-Title", "MIRSAD AI")
 }

 private suspend fun exec(req: Request): JsonObject {
  val res = http.newCall(req).await()
  res.use { r ->
   val body = r.body ?: throw ProviderException(ErrorCode.UNKNOWN, r.code)
   val src = body.source()
   if (src.request(MAX_BODY + 1)) throw ProviderException(ErrorCode.UNKNOWN, r.code, message = "response too large")
   val text = src.buffer.readUtf8()
   if (!r.isSuccessful) throw refusal(r.code, text)
   return runCatching { Json.parseToJsonElement(text).jsonObject }.getOrElse { throw ProviderException(ErrorCode.UNKNOWN, r.code, message = "invalid json") }
  }
 }

 /** سبب الرفض كما كتبه المزود، بلا مفاتيح. نموذج موقوف يُصنَّف «غير موجود» ولو جاء برمز 400. */
 private fun refusal(http: Int, body: String): ProviderException {
  val e = runCatching { Json.parseToJsonElement(body).let { if (it is JsonArray) it.first() else it }.jsonObject["error"] }.getOrNull()
  val said = when (e) { is JsonObject -> listOfNotNull(e["code"], e["message"]).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(": "); is JsonPrimitive -> e.contentOrNull.orEmpty(); else -> "" }
  val gone = http in setOf(400, 404) && Regex("decommissioned|no longer (?:available|supported)|model.{0,60}(?:not found|does not exist|not exist)|model_not_found", RegexOption.IGNORE_CASE).containsMatchIn(said)
  return ProviderException(if (gone) ErrorCode.NOT_FOUND else Http.codeOf(http), http, message = ai.mirsad.common.Redact.text(said).replace(Regex("\\s+"), " ").take(160))
 }

 /** نماذج تفكّر قبل الرد: تفكيرها يُحسب من حد الرد، فيُخفَّض ويُترك له متسع حتى لا يعود الرد فارغاً. */
 private fun thinks(cfg: ProviderConfig) = cfg.modelId.contains("gpt-oss") && cfg.kind in setOf(ProviderKind.GROQ, ProviderKind.CEREBRAS) || cfg.kind == ProviderKind.GEMINI && Regex("gemini-(?:[3-9]|\\d{2})").containsMatchIn(cfg.modelId)

 private fun userContent(cfg: ProviderConfig, text: String, image: ByteArray?): JsonElement {
  if (image == null) return JsonPrimitive(text)
  val b64 = Base64.getEncoder().encodeToString(image)
  return if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) buildJsonArray {
   add(buildJsonObject { put("type", "image"); putJsonObject("source") { put("type", "base64"); put("media_type", "image/png"); put("data", b64) } })
   add(buildJsonObject { put("type", "text"); put("text", text) })
  } else buildJsonArray {
   add(buildJsonObject { put("type", "text"); put("text", text) })
   add(buildJsonObject { put("type", "image_url"); putJsonObject("image_url") { put("url", "data:image/png;base64,$b64") } })
  }
 }

 suspend fun complete(cfg: ProviderConfig, key: String?, system: String, user: String, maxTokens: Int = 1500, image: ByteArray? = null, withTool: Boolean = false, json: Boolean = false): Completion {
  val started = System.nanoTime()
  val body = if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) buildJsonObject {
   put("model", cfg.modelId); put("max_tokens", maxTokens); put("system", system); put("temperature", 0)
   putJsonArray("messages") { add(buildJsonObject { put("role", "user"); put("content", userContent(cfg, user, image)) }) }
   if (withTool) putJsonArray("tools") { add(buildJsonObject { put("name", "ping"); put("description", "Connectivity check"); putJsonObject("input_schema") { put("type", "object"); putJsonObject("properties") {} } }) }
  } else buildJsonObject {
   put("model", cfg.modelId); put("max_tokens", if (thinks(cfg)) maxTokens + 1500 else maxTokens)
   // جوجل أوقفت temperature في نماذجها الحالية، وسترفض الطلب الذي يحملها
   if (cfg.kind != ProviderKind.GEMINI) put("temperature", 0)
   if (thinks(cfg)) put("reasoning_effort", "low")
   if (json && cfg.kind in setOf(ProviderKind.GEMINI, ProviderKind.GROQ, ProviderKind.CEREBRAS)) putJsonObject("response_format") { put("type", "json_object") }
   putJsonArray("messages") {
    add(buildJsonObject { put("role", "system"); put("content", system) })
    add(buildJsonObject { put("role", "user"); put("content", userContent(cfg, user, image)) })
   }
   if (withTool) putJsonArray("tools") { add(buildJsonObject { put("type", "function"); putJsonObject("function") { put("name", "ping"); put("description", "Connectivity check"); putJsonObject("parameters") { put("type", "object"); putJsonObject("properties") {} } } }) }
  }
  val path = if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) "messages" else "chat/completions"
  val reply = exec(Request.Builder().url(url(cfg, path)).auth(cfg, key).post(body.toString().toRequestBody(JSON)).build())
  val ms = (System.nanoTime() - started) / 1_000_000
  return if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) {
   val blocks = reply["content"]?.jsonArray.orEmpty()
   Completion(blocks.filter { it.jsonObject["type"]?.jsonPrimitive?.content == "text" }.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.content.orEmpty() }, ms,
    blocks.any { it.jsonObject["type"]?.jsonPrimitive?.content == "tool_use" })
  } else {
   val msg = reply["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject
   Completion(msg?.get("content")?.let { if (it is JsonNull) "" else it.jsonPrimitive.content }.orEmpty(), ms, (msg?.get("tool_calls") as? JsonArray)?.isNotEmpty() == true)
  }
 }

 suspend fun models(cfg: ProviderConfig, key: String?): List<String> {
  val json = exec(Request.Builder().url(url(cfg, "models")).auth(cfg, key).get().build())
  return json["data"]?.jsonArray?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }.orEmpty().take(500)
 }

 /** يتحقق من دعم البث بقراءة أول حدث SSE ثم يغلق الاتصال. */
 suspend fun streams(cfg: ProviderConfig, key: String?): Boolean {
  val body = if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) buildJsonObject {
   put("model", cfg.modelId); put("max_tokens", 8); put("stream", true)
   putJsonArray("messages") { add(buildJsonObject { put("role", "user"); put("content", "Reply OK") }) }
  } else buildJsonObject {
   put("model", cfg.modelId); put("max_tokens", 8); put("stream", true)
   putJsonArray("messages") { add(buildJsonObject { put("role", "user"); put("content", "Reply OK") }) }
  }
  val path = if (cfg.kind.protocol == Protocol.ANTHROPIC_MESSAGES) "messages" else "chat/completions"
  val res = http.newCall(Request.Builder().url(url(cfg, path)).auth(cfg, key).post(body.toString().toRequestBody(JSON)).build()).await()
  res.use { r ->
   if (!r.isSuccessful) throw ProviderException(Http.codeOf(r.code), r.code)
   val src = r.body?.source() ?: return false
   repeat(20) {
    val line = src.readUtf8Line() ?: return false
    if (line.startsWith("data:") || line.startsWith("event:")) return true
   }
   return false
  }
 }

 suspend fun reachable(cfg: ProviderConfig): Boolean {
  val res = http.newCall(Request.Builder().url(url(cfg, "")).get().build()).await()
  res.close()
  return true
 }
}
