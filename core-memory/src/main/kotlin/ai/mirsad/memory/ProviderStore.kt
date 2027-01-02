package ai.mirsad.memory

import ai.mirsad.ai.Capabilities
import ai.mirsad.ai.ConnectionStatus
import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ai.Usage
import ai.mirsad.database.ProviderDao
import ai.mirsad.database.ProviderEntity
import ai.mirsad.network.Connection
import ai.mirsad.network.EndpointPolicy
import ai.mirsad.security.TextSealer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

/** مفتاح محفوظ يظهر للمستخدم مقنّعاً فقط. */
data class KeyView(val index: Int, val masked: String)

/**
 * مخزن المزودين: الإعدادات في Room، والمفاتيح مشفرة بمفتاح Keystore ومرتبطة بمعرّف المزود،
 * فلا يمكن استخدام مفتاح مزود مع مزود آخر.
 */
class ProviderStore(private val dao: ProviderDao, private val sealer: TextSealer) {
 private val json = Json
 private fun aad(id: String) = "provider:$id"

 val all: Flow<List<ProviderConfig>> = dao.all().map { list -> list.mapNotNull { it.config() } }

 suspend fun enabled(): List<ProviderConfig> = dao.enabled().mapNotNull { it.config() }

 fun ProviderEntity.config(): ProviderConfig? {
  val k = runCatching { ProviderKind.valueOf(kind) }.getOrNull() ?: return null
  return ProviderConfig(id, k, name, baseUrl, modelId, runCatching { Connection.valueOf(connection) }.getOrDefault(Connection.HTTPS), priority,
   usages.split(',').mapNotNull { u -> runCatching { Usage.valueOf(u) }.getOrNull() }.toSet(), enabled,
   lastStatus?.let { s -> runCatching { ConnectionStatus.valueOf(s) }.getOrNull() }, caps(capabilitiesJson))
 }

 private fun caps(s: String?): Capabilities = runCatching {
  val o = json.parseToJsonElement(s ?: return Capabilities()).jsonObject
  Capabilities(o["streaming"]?.jsonPrimitive?.booleanOrNull, o["vision"]?.jsonPrimitive?.booleanOrNull, o["tools"]?.jsonPrimitive?.booleanOrNull,
   o["models"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty())
 }.getOrDefault(Capabilities())

 fun capsJson(c: Capabilities): String = buildJsonObject {
  c.streaming?.let { put("streaming", it) }; c.vision?.let { put("vision", it) }; c.tools?.let { put("tools", it) }
  putJsonArray("models") { c.models.take(200).forEach { add(JsonPrimitive(it)) } }
 }.toString()

 /** يحفظ المزود بعد التحقق من العنوان والنموذج. يعيد المعرّف أو null عند رفض المدخلات. */
 suspend fun save(cfg: ProviderConfig): String? {
  if (EndpointPolicy.validate(cfg.baseUrl, cfg.connection) == null || !EndpointPolicy.validModel(cfg.modelId)) return null
  val id = cfg.id.ifBlank { UUID.randomUUID().toString() }
  val old = dao.get(id)
  dao.upsert(ProviderEntity(id, cfg.kind.name, ai.mirsad.common.TextSafety.clean(cfg.name, 40).ifBlank { cfg.kind.label }, cfg.baseUrl.trim(), cfg.modelId.trim(),
   cfg.connection.name, cfg.priority, cfg.usages.joinToString(",") { it.name }, cfg.enabled, old?.keyCount ?: 0, old?.lastStatus, old?.lastLatencyMs,
   old?.lastCheckedAt, old?.capabilitiesJson, old?.sealedKeys))
  return id
 }

 suspend fun keys(id: String): List<String> {
  val blob = dao.get(id)?.sealedKeys ?: return emptyList()
  return runCatching { json.decodeFromString(ListSerializer(String.serializer()), sealer.open(blob, aad(id))) }.getOrDefault(emptyList())
 }

 suspend fun keyViews(id: String): List<KeyView> = keys(id).mapIndexed { i, k -> KeyView(i, "••••" + k.takeLast(4)) }

 suspend fun addKey(id: String, key: String): Boolean {
  val k = key.trim()
  if (!EndpointPolicy.validKey(k)) return false
  // حتى عشرة مفاتيح لكل مزود، تعمل معاً ويُنتقل بينها عند النفاد
  val list = (keys(id) + k).distinct().take(10)
  dao.keys(id, sealer.seal(json.encodeToString(ListSerializer(String.serializer()), list), aad(id)), list.size)
  return true
 }

 suspend fun removeKey(id: String, index: Int) {
  val list = keys(id).filterIndexed { i, _ -> i != index }
  dao.keys(id, if (list.isEmpty()) null else sealer.seal(json.encodeToString(ListSerializer(String.serializer()), list), aad(id)), list.size)
 }

 suspend fun status(id: String, status: ConnectionStatus, latency: Long?, caps: Capabilities) =
  dao.status(id, status.name, latency, System.currentTimeMillis(), capsJson(caps))

 suspend fun setEnabled(id: String, on: Boolean) { dao.get(id)?.let { dao.upsert(it.copy(enabled = on)) } }
 suspend fun delete(id: String) = dao.delete(id)
 suspend fun lastLatency(id: String) = dao.get(id)?.lastLatencyMs
}
