package ai.mirsad.mcp

import ai.mirsad.common.ErrorCode
import ai.mirsad.network.Connection
import ai.mirsad.network.EndpointPolicy
import ai.mirsad.network.Http
import ai.mirsad.network.NetworkException
import ai.mirsad.network.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Serializable
data class McpServer(val id: String, val name: String, val url: String, val enabled: Boolean = true, val connection: Connection = Connection.HTTPS)

data class McpTool(val server: String, val name: String, val description: String, val readOnly: Boolean)

/**
 * عميل MCP عبر Streamable HTTP (JSON-RPC 2.0). نتائج الأدوات نص غير موثوق يُعرض للمستخدم،
 * ولا يُنفَّذ منه شيء. كل استدعاء يمر ببوابة الأمان بموافقة صريحة.
 */
class McpClient(private val http: OkHttpClient = Http.client(readSeconds = 30, callSeconds = 45)) {
 companion object {
  const val PROTOCOL = "2025-06-18"
  const val MAX_RESULT = 4000
  private val JSON = "application/json".toMediaType()
 }
 private val ids = AtomicLong(1)
 private val sessions = ConcurrentHashMap<String, String>()

 private fun check(s: McpServer) {
  if (EndpointPolicy.validate(s.url, s.connection) == null) throw NetworkException(ErrorCode.INVALID_INPUT, beforeResponse = true)
 }

 /** يستخرج رد JSON-RPC المطابق للمعرّف من JSON مباشر أو من تدفق أحداث SSE. */
 fun parseResponse(contentType: String?, body: String, id: Long): JsonObject? {
  val candidates = if (contentType?.contains("text/event-stream") == true)
   body.lineSequence().filter { it.startsWith("data:") }.map { it.removePrefix("data:").trim() }.toList()
  else listOf(body)
  for (c in candidates) {
   val el = runCatching { Json.parseToJsonElement(c) }.getOrNull() ?: continue
   val objs = if (el is JsonArray) el.mapNotNull { it as? JsonObject } else listOfNotNull(el as? JsonObject)
   objs.firstOrNull { it["id"]?.jsonPrimitive?.longOrNull == id }?.let { return it }
  }
  return null
 }

 private suspend fun rpc(s: McpServer, token: String?, method: String, params: JsonObject?, notify: Boolean = false): JsonObject? {
  check(s)
  val id = ids.getAndIncrement()
  val payload = buildJsonObject {
   put("jsonrpc", "2.0"); put("method", method)
   if (!notify) put("id", id)
   if (params != null) put("params", params)
  }
  val req = Request.Builder().url(s.url).post(payload.toString().toRequestBody(JSON))
   .header("Accept", "application/json, text/event-stream")
   .header("MCP-Protocol-Version", PROTOCOL)
   .apply { token?.takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }
   .apply { sessions[s.id]?.let { header("Mcp-Session-Id", it) } }
   .build()
  val res = try { http.newCall(req).await() } catch (e: IOException) { throw NetworkException(ErrorCode.NETWORK, beforeResponse = true) }
  res.use { r ->
   r.header("Mcp-Session-Id")?.takeIf { it.length in 1..200 }?.let { sessions[s.id] = it }
   if (r.code == 404 && sessions.remove(s.id) != null) throw NetworkException(ErrorCode.NOT_FOUND, 404)
   if (notify) return null
   if (!r.isSuccessful) throw NetworkException(Http.codeOf(r.code), r.code)
   val type = r.header("Content-Type")
   val src = r.body?.source() ?: throw NetworkException(ErrorCode.UNKNOWN, r.code)
   val msg = if (type?.contains("text/event-stream") == true) {
    // نقرأ الأحداث سطراً سطراً حتى يصل رد طلبنا، فلا ننتظر إغلاق التدفق
    var found: JsonObject? = null; var read = 0L
    while (found == null && read < 512L * 1024) {
     val line = src.readUtf8Line() ?: break
     read += line.length
     if (line.startsWith("data:")) found = parseResponse("text/event-stream", line, id)
    }
    found
   } else { src.request(512L * 1024); parseResponse(type, src.buffer.readUtf8(), id) }
   if (msg == null) throw NetworkException(ErrorCode.UNKNOWN, r.code)
   msg["error"]?.let { throw NetworkException(ErrorCode.UNKNOWN, r.code) }
   return msg["result"]?.jsonObject
  }
 }

 private suspend fun ensure(s: McpServer, token: String?) {
  if (sessions.containsKey(s.id)) return
  rpc(s, token, "initialize", buildJsonObject {
   put("protocolVersion", PROTOCOL)
   putJsonObject("capabilities") {}
   putJsonObject("clientInfo") { put("name", "MIRSAD AI"); put("version", "1.0") }
  })
  rpc(s, token, "notifications/initialized", null, notify = true)
 }

 private suspend fun <T> session(s: McpServer, token: String?, block: suspend () -> T): T {
  ensure(s, token)
  return try { block() } catch (e: NetworkException) {
   if (e.http != 404) throw e
   ensure(s, token); block()
  }
 }

 suspend fun tools(s: McpServer, token: String?): List<McpTool> = session(s, token) {
  val r = rpc(s, token, "tools/list", buildJsonObject { }) ?: return@session emptyList()
  r["tools"]?.jsonArray.orEmpty().mapNotNull { t ->
   val o = t as? JsonObject ?: return@mapNotNull null
   val name = o["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.matches(Regex("[A-Za-z0-9_.\\-]{1,80}")) } ?: return@mapNotNull null
   val desc = o["description"]?.jsonPrimitive?.contentOrNull.orEmpty().take(300)
   val ro = o["annotations"]?.jsonObject?.get("readOnlyHint")?.jsonPrimitive?.booleanOrNull == true
   McpTool(s.name, name, desc, ro)
  }.take(64)
 }

 suspend fun call(s: McpServer, token: String?, tool: String, args: String): String = session(s, token) {
  val a = Json.parseToJsonElement(args.take(2000)).jsonObject
  val r = rpc(s, token, "tools/call", buildJsonObject { put("name", tool); put("arguments", a) }) ?: return@session ""
  val text = r["content"]?.jsonArray.orEmpty().mapNotNull { c -> c.jsonObject.takeIf { it["type"]?.jsonPrimitive?.content == "text" }?.get("text")?.jsonPrimitive?.contentOrNull }
   .joinToString("\n").filterNot { it.isISOControl() && it != '\n' }.take(MAX_RESULT)
  if (r["isError"]?.jsonPrimitive?.booleanOrNull == true) "[tool error] " + text else text
 }

 fun forget(serverId: String) { sessions.remove(serverId) }
}
