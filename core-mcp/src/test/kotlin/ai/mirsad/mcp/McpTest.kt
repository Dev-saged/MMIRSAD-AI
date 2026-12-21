package ai.mirsad.mcp

import ai.mirsad.network.Connection
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class McpTest {
 private val server = McpServer("s1", "notes", "https://mcp.example.com/mcp", connection = Connection.HTTPS)

 private fun fake(): OkHttpClient = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
  val req = chain.request()
  val body = okio.Buffer().also { req.body!!.writeTo(it) }.readUtf8()
  val id = Regex("\"id\":(\\d+)").find(body)?.groupValues?.get(1)
  val method = Regex("\"method\":\"([^\"]+)\"").find(body)!!.groupValues[1]
  val (type, out) = when (method) {
   "initialize" -> "application/json" to """{"jsonrpc":"2.0","id":$id,"result":{"protocolVersion":"2025-06-18"}}"""
   "notifications/initialized" -> "application/json" to ""
   "tools/list" -> "text/event-stream" to "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":$id,\"result\":{\"tools\":[{\"name\":\"search_notes\",\"description\":\"Search notes\",\"annotations\":{\"readOnlyHint\":true}},{\"name\":\"bad name!\"}]}}\n\n"
   else -> "application/json" to """{"jsonrpc":"2.0","id":$id,"result":{"content":[{"type":"text","text":"found 2 notes"}]}}"""
  }
  Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(if (out.isEmpty()) 202 else 200).message("ok")
   .header("Content-Type", type).header("Mcp-Session-Id", "abc").body(out.toResponseBody()).build()
 }).build()

 @Test fun listsAndCallsTools() = runBlocking {
  val c = McpClient(fake())
  val tools = c.tools(server, null)
  assertEquals(1, tools.size); assertTrue(tools[0].readOnly); assertEquals("search_notes", tools[0].name)
  assertEquals("found 2 notes", c.call(server, null, "search_notes", """{"q":"x"}"""))
 }

 @Test fun parsesSseAndRejectsMismatchedIds() {
  val c = McpClient(fake())
  assertNotNull(c.parseResponse("text/event-stream", "data: {\"jsonrpc\":\"2.0\",\"id\":7,\"result\":{}}", 7))
  assertNull(c.parseResponse("application/json", "{\"jsonrpc\":\"2.0\",\"id\":8,\"result\":{}}", 7))
 }

 @Test(expected = ai.mirsad.network.NetworkException::class)
 fun refusesPlainHttpToPublicHosts() { runBlocking { McpClient(fake()).tools(server.copy(url = "http://mcp.example.com/mcp"), null) } }
}
