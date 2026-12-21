package ai.mirsad

import ai.mirsad.mcp.McpClient
import ai.mirsad.mcp.McpServer
import ai.mirsad.mcp.McpTool
import ai.mirsad.network.EndpointPolicy
import ai.mirsad.security.TextSealer
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

private val Context.mcpStore by preferencesDataStore("mcp")

private data class Stored(val server: McpServer, val token: String = "")

/** خوادم MCP: الإعدادات والرموز مشفّرة معاً في Keystore، والأدوات تُكتشف عند الطلب. */
class McpRegistry(private val ctx: Context, private val sealer: TextSealer, val client: McpClient = McpClient()) {
 private val key = stringPreferencesKey("servers")
 private val json = Json { ignoreUnknownKeys = true }
 @Volatile private var cache: Map<String, List<McpTool>> = emptyMap()

 private fun decode(blob: String?): List<Stored> = blob?.let { b -> runCatching {
  json.parseToJsonElement(sealer.open(b, "mcp")).jsonArray.map { e ->
   val o = e.jsonObject
   Stored(json.decodeFromJsonElement(McpServer.serializer(), o["server"]!!), o["token"]?.jsonPrimitive?.content.orEmpty())
  }
 }.getOrNull() }.orEmpty()
 private suspend fun all() = decode(ctx.mcpStore.data.first()[key])
 private suspend fun write(list: List<Stored>) {
  val arr = JsonArray(list.map { JsonObject(mapOf("server" to json.encodeToJsonElement(McpServer.serializer(), it.server), "token" to JsonPrimitive(it.token))) })
  ctx.mcpStore.edit { it[key] = sealer.seal(arr.toString(), "mcp") }
 }

 val servers: Flow<List<McpServer>> = ctx.mcpStore.data.map { p -> decode(p[key]).map { it.server } }

 suspend fun save(name: String, url: String, token: String?, connection: ai.mirsad.network.Connection, id: String? = null): String? {
  val n = ai.mirsad.common.TextSafety.clean(name, 40)
  val u = url.trim()
  if (n.isBlank() || EndpointPolicy.validate(u, connection) == null || (token != null && token.isNotBlank() && !EndpointPolicy.validKey(token))) return null
  val list = all()
  val key = id ?: UUID.randomUUID().toString()
  val old = list.firstOrNull { it.server.id == key }
  val item = Stored(McpServer(key, n, u, old?.server?.enabled ?: true, connection), token?.takeIf { it.isNotBlank() } ?: old?.token.orEmpty())
  write(list.filterNot { it.server.id == key } + item)
  client.forget(key); cache = cache - n
  return key
 }

 suspend fun setEnabled(id: String, on: Boolean) = write(all().map { if (it.server.id == id) it.copy(server = it.server.copy(enabled = on)) else it })
 suspend fun delete(id: String) { write(all().filterNot { it.server.id == id }); client.forget(id) }

 suspend fun discover(id: String): Result<List<McpTool>> {
  val s = all().firstOrNull { it.server.id == id } ?: return Result.failure(IllegalArgumentException())
  return runCatching { client.tools(s.server, s.token) }.onSuccess { cache = cache + (s.server.name to it) }
 }

 /** أدوات الخوادم المفعّلة المعروفة، لتعليمات النموذج فقط. */
 suspend fun known(): List<McpTool> {
  val enabled = all().filter { it.server.enabled }.map { it.server.name }.toSet()
  return cache.filterKeys { it in enabled }.values.flatten()
 }

 suspend fun call(server: String, tool: String, args: String): String? {
  val s = all().firstOrNull { it.server.enabled && it.server.name == server } ?: return null
  if (known().none { it.server == server && it.name == tool }) discover(s.server.id)
  if (known().none { it.server == server && it.name == tool }) return null
  return runCatching { client.call(s.server, s.token, tool, args) }.getOrNull()
 }
}
