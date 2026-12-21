package ai.mirsad.ai

import ai.mirsad.common.ErrorCode
import ai.mirsad.network.EndpointPolicy

enum class CheckStatus { PASS, FAIL, SKIPPED }

data class Check(val id: String, val status: CheckStatus, val detail: String = "")

data class TestReport(val checks: List<Check>, val latencyMs: Long?, val capabilities: Capabilities, val status: ConnectionStatus) {
 fun of(id: String) = checks.firstOrNull { it.id == id }
}

/**
 * اختبار المزود: العنوان، الوصول، صلاحية المفتاح دون كشفه، توفر النموذج، صحة الطلب، زمن الاستجابة،
 * البث والرؤية والأدوات عند طلبها. نجاح الاتصال لا يعني دعم كل الميزات.
 */
class ProviderTester(private val client: ChatClient = ChatClient()) {
 suspend fun run(cfg: ProviderConfig, key: String?, streaming: Boolean, vision: Boolean, tools: Boolean): TestReport {
  val checks = mutableListOf<Check>()
  fun add(id: String, s: CheckStatus, d: String = "") { checks += Check(id, s, d) }
  if (EndpointPolicy.validate(cfg.baseUrl, cfg.connection) == null) {
   add("url", CheckStatus.FAIL, "HTTPS required; HTTP only for private LAN addresses")
   return TestReport(checks, null, cfg.capabilities, ConnectionStatus.ERROR)
  }
  add("url", CheckStatus.PASS)
  if (!EndpointPolicy.validModel(cfg.modelId)) { add("model_id", CheckStatus.FAIL); return TestReport(checks, null, cfg.capabilities, ConnectionStatus.ERROR) }
  if (cfg.kind.needsKey && key.isNullOrBlank()) { add("key", CheckStatus.FAIL, "missing"); return TestReport(checks, null, cfg.capabilities, ConnectionStatus.ERROR) }
  val reach = runCatching { client.reachable(cfg) }
  if (reach.isFailure) { add("reachable", CheckStatus.FAIL, codeName(reach.exceptionOrNull())); return TestReport(checks, null, cfg.capabilities, ConnectionStatus.UNAVAILABLE) }
  add("reachable", CheckStatus.PASS)
  var models = emptyList<String>()
  val list = runCatching { client.models(cfg, key) }
  val listErr = (list.exceptionOrNull() as? ProviderException)?.code
  when {
   list.isSuccess -> { models = list.getOrThrow(); add("key", CheckStatus.PASS) }
   listErr == ErrorCode.AUTH -> { add("key", CheckStatus.FAIL, "rejected"); return TestReport(checks, null, cfg.capabilities, ConnectionStatus.ERROR) }
   else -> add("key", CheckStatus.SKIPPED, "no models endpoint")
  }
  if (models.isNotEmpty()) add("model", if (models.any { it == cfg.modelId || it.endsWith("/" + cfg.modelId) || it == "models/" + cfg.modelId }) CheckStatus.PASS else CheckStatus.FAIL, "${models.size} models listed")
  else add("model", CheckStatus.SKIPPED)
  val req = runCatching { client.complete(cfg, key, "You are a connectivity check.", "Reply with OK only.", maxTokens = 8) }
  val latency = req.getOrNull()?.latencyMs
  if (req.isFailure) {
   val code = (req.exceptionOrNull() as? ProviderException)?.code ?: ErrorCode.UNKNOWN
   add("request", CheckStatus.FAIL, code.name)
   return TestReport(checks, null, cfg.capabilities.copy(models = models), if (code == ErrorCode.AUTH || code == ErrorCode.NOT_FOUND) ConnectionStatus.ERROR else ConnectionStatus.AVAILABLE)
  }
  add("request", CheckStatus.PASS, "${latency} ms")
  val stream = if (streaming) runCatching { client.streams(cfg, key) }.getOrDefault(false).also { add("streaming", if (it) CheckStatus.PASS else CheckStatus.FAIL) } else null
  val sees = if (vision) runCatching {
   val c = client.complete(cfg, key, "Answer with one word.", "What color is this image?", 8, ChatClient.RED_PNG)
   c.text.lowercase().let { it.contains("red") || it.contains("أحمر") }
  }.getOrDefault(false).also { add("vision", if (it) CheckStatus.PASS else CheckStatus.FAIL) } else null
  val tool = if (tools) runCatching { client.complete(cfg, key, "Call the ping tool now.", "ping", 32, withTool = true).toolCalled }.getOrDefault(false)
   .also { add("tools", if (it) CheckStatus.PASS else CheckStatus.FAIL) } else null
  val caps = Capabilities(stream ?: cfg.capabilities.streaming, sees ?: cfg.capabilities.vision, tool ?: cfg.capabilities.tools, models)
  return TestReport(checks, latency, caps, ConnectionStatus.CONNECTED)
 }

 private fun codeName(t: Throwable?) = (t as? ProviderException)?.code?.name ?: "NETWORK"
}

/**
 * الموجّه: يختار المزودين المفعّلين حسب الاستخدام والقدرة المطلوبة والأولوية وآخر حالة.
 * يجرب التالي فقط إذا فشل الطلب قبل وصول أي رد أو بسبب حد الاستخدام أو عطل الخادم،
 * ولا يعيد نفس الطلب لنفس المزود.
 */
object Router {
 /** آخر مزود أجاب، لعرض «من يعمل الآن». */
 val working = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

 fun candidates(all: List<ProviderConfig>, usage: Usage, needVision: Boolean): List<ProviderConfig> =
  all.filter { it.enabled && usage in it.usages && (!needVision || it.capabilities.vision != false) }
   .sortedWith(compareBy<ProviderConfig> { Cooldown.cooling(it.id) }.thenBy { it.lastStatus == ConnectionStatus.ERROR }.thenBy { it.priority }.thenBy { it.name })

 fun shouldFallback(e: Throwable): Boolean {
  val p = e as? ProviderException ?: return false
  return p.beforeResponse || p.code == ErrorCode.QUOTA || p.http in 500..599 || p.code == ErrorCode.AUTH
 }

 suspend fun <T> firstSuccess(list: List<ProviderConfig>, call: suspend (ProviderConfig) -> T): Pair<ProviderConfig, T> {
  var last: Throwable = ProviderException(ErrorCode.UNSUPPORTED, message = "no provider")
  for (cfg in list) {
   try { return (cfg to call(cfg)).also { working.value = cfg.name } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
    last = e
    if ((e as? ProviderException)?.code == ErrorCode.QUOTA) Cooldown.hit(cfg.id)
    if (!shouldFallback(e)) break
   }
  }
  throw last
 }
}
