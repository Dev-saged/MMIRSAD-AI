package ai.mirsad

import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.TestReport
import ai.mirsad.feature.models.DeviceMemory
import ai.mirsad.feature.models.ModelsScreen
import ai.mirsad.feature.providers.ProviderEditScreen
import ai.mirsad.feature.providers.ProvidersScreen
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.KeyView
import ai.mirsad.models.Limits
import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelFiles
import ai.mirsad.models.ModelStatus
import ai.mirsad.ui.*
import android.app.ActivityManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

private enum class AiPage { MAIN, PROVIDERS, EDIT, MODELS, MCP }

/** تبويب الذكاء: وضع التخطيط، المزودون ومفاتيحهم واختبارهم، والنماذج المحلية. */
@Composable
fun AiRoute(graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
 var page by remember { mutableStateOf(AiPage.MAIN) }
 var editing by remember { mutableStateOf<String?>(null) }
 val scope = rememberCoroutineScope()
 BackHandler(page != AiPage.MAIN) { page = if (page == AiPage.EDIT) AiPage.PROVIDERS else AiPage.MAIN }
 val providersFlow = remember { graph.providers.all }
 val providers by providersFlow.collectAsState(initial = emptyList())
 when (page) {
  AiPage.MAIN -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
   ScreenHeader(t("الذكاء", "AI"), t("المحلي أولاً، والسحابة بقرارك", "Local first, cloud by your choice"))
   SectionCard(t("مصدر التخطيط", "Planning source"), MirsadIcons.Layers) {
    ai.mirsad.feature.settings.Segmented(listOf(t("محلي فقط", "Local only") to AiMode.LOCAL, t("هجين", "Hybrid") to AiMode.HYBRID, t("سحابي", "Cloud") to AiMode.CLOUD), s.aiMode) { v -> update { it.copy(aiMode = v) } }
    Text(t("القواعد المحلية تعمل دائماً أولاً. النماذج تقترح خطة فقط، والتنفيذ يمر عبر بوابة الأمان.", "Local rules always run first. Models only propose a plan; execution always passes the security gate."),
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
   SectionCard {
    NavRow(t("المزودون ومفاتيح API", "Providers & API keys"), t("${providers.size} مزود · ${providers.count { it.enabled }} مفعّل", "${providers.size} providers · ${providers.count { it.enabled }} enabled"), MirsadIcons.Key) { page = AiPage.PROVIDERS }
    NavRow(t("النماذج المحلية", "Local models"), s.localModel.ifBlank { t("لا نموذج مفعّل", "No active model") }, MirsadIcons.Chip, Tone.GOOD) { page = AiPage.MODELS }
    NavRow(t("أدوات MCP", "MCP tools"), t("خوادم أدوات خارجية بموافقتك", "External tool servers, with your approval"), MirsadIcons.Layers, Tone.NEUTRAL) { page = AiPage.MCP }
   }
  }
  AiPage.PROVIDERS -> ProvidersScreen(providers, onBack = { page = AiPage.MAIN }, onOpen = { editing = it; page = AiPage.EDIT }) { id, on -> scope.launch { graph.providers.setEnabled(id, on) } }
  AiPage.EDIT -> ProviderEdit(graph, providers.firstOrNull { it.id == editing }, s.arabic, onBack = { page = AiPage.PROVIDERS }) { editing = it }
  AiPage.MODELS -> ModelsRoute(graph, s, update) { page = AiPage.MAIN }
  AiPage.MCP -> McpRoute(graph, s.arabic) { page = AiPage.MAIN }
 }
}

@Composable
private fun ProviderEdit(graph: AppGraph, cfg: ProviderConfig?, ar: Boolean, onBack: () -> Unit, onSaved: (String) -> Unit) {
 val scope = rememberCoroutineScope()
 var keys by remember(cfg?.id) { mutableStateOf<List<KeyView>>(emptyList()) }
 var report by remember(cfg?.id) { mutableStateOf<TestReport?>(null) }
 var busy by remember { mutableStateOf(false) }
 var message by remember { mutableStateOf<String?>(null) }
 LaunchedEffect(cfg?.id) { cfg?.id?.let { keys = graph.providers.keyViews(it) } }
 ProviderEditScreen(cfg, keys, report, busy, message, onBack,
  onSave = { c -> scope.launch { val id = graph.providers.save(c); message = if (id == null) (if (ar) "العنوان أو معرّف النموذج غير صالح. HTTPS مطلوب، وHTTP للشبكة المحلية فقط." else "Invalid URL or model ID. HTTPS required; HTTP only on local network.") else null; id?.let(onSaved) } },
  onAddKey = { k -> scope.launch { val id = cfg?.id ?: return@launch; if (!graph.providers.addKey(id, k)) message = if (ar) "صيغة المفتاح غير صالحة." else "Invalid key format."; keys = graph.providers.keyViews(id) } },
  onRemoveKey = { i -> scope.launch { val id = cfg?.id ?: return@launch; graph.providers.removeKey(id, i); keys = graph.providers.keyViews(id) } },
  onTest = { st, vi, to ->
   val c = cfg ?: return@ProviderEditScreen
   busy = true; message = null
   scope.launch {
    val key = graph.providers.keys(c.id).firstOrNull()
    val r = runCatching { graph.tester.run(c, key, st, vi, to) }
    r.getOrNull()?.let { rep -> report = rep; graph.providers.status(c.id, rep.status, rep.latencyMs, rep.capabilities) }
    if (r.isFailure) message = if (ar) "تعذر إكمال الاختبار." else "The test could not complete."
    busy = false
   }
  },
  onDelete = { scope.launch { cfg?.id?.let { graph.providers.delete(it) }; onBack() } },
 )
}

@Composable
private fun ModelsRoute(graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
 val ctx = graph.app
 val scope = rememberCoroutineScope()
 val flows = remember { ModelCatalog.models.map { graph.models.status(it.id) } }
 val statusesFlow = remember { if (flows.isEmpty()) flowOf(emptyList()) else combine(flows) { it.toList() } }
 val statuses by statusesFlow.collectAsState(initial = emptyList<ModelStatus>())
 val engine by graph.engine.status.collectAsState()
 var test by remember { mutableStateOf<String?>(null) }
 var pendingSha by remember { mutableStateOf("") }
 val am = ctx.getSystemService(ActivityManager::class.java)
 val mem = ActivityManager.MemoryInfo().also { am?.getMemoryInfo(it) }
 LaunchedEffect(statuses) { statuses.filter { it.state == ai.mirsad.models.ModelState.READY }.forEach { graph.models.register(it.model) } }
 val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
  if (uri != null) scope.launch {
   test = if (importModel(graph, uri, pendingSha)) { update { it.copy(localModel = "imported") }; t2(s.arabic, "تم الاستيراد والتحقق من البصمة.", "Imported and checksum verified.") }
   else t2(s.arabic, "رُفض الملف: البصمة أو الصيغة أو الحجم غير صالح.", "File rejected: checksum, format or size invalid.")
  }
 }
 ModelsScreen(
  statuses, s.localModel.ifBlank { null }, engine, DeviceMemory(mem.totalMem / Limits.MiB, mem.availMem / Limits.MiB, am?.isLowRamDevice == true), s.wifiOnlyDownloads, test,
  onBack = onBack,
  onDownload = { graph.models.download(it, s.wifiOnlyDownloads) },
  onPause = { graph.models.pause(it) },
  onDelete = { id -> scope.launch { graph.models.delete(id); if (s.localModel == id) update { it.copy(localModel = "") } } },
  onActivate = { id -> graph.engine.unloadNow(); update { it.copy(localModel = id ?: "") } },
  onUnload = { graph.engine.unloadNow() },
  onTest = {
   scope.launch {
    test = t2(s.arabic, "يجرّب…", "Testing…")
    val r = runCatching { graph.planner.plan("open the maps app", null, allowRules = false) }
    test = r.getOrNull()?.let { o -> o.plan?.let { p -> t2(s.arabic, "نجح: ", "OK: ") + p.steps.joinToString(" → ") { ai.mirsad.agent.Describe.action(it.action, s.arabic) } } ?: (o.reason ?: "—") }
     ?: (r.exceptionOrNull()?.javaClass?.simpleName ?: "error")
   }
  },
  onImport = { sha -> pendingSha = sha; picker.launch(arrayOf("*/*")) },
 )
}

private fun t2(ar: Boolean, a: String, b: String) = if (ar) a else b

/** استيراد نموذج يختاره المستخدم: نسخ آمن، تحقق SHA-256، فحص ترويسة LiteRT-LM والحجم. */
private suspend fun importModel(graph: AppGraph, uri: Uri, sha: String): Boolean = withContext(Dispatchers.IO) {
 runCatching {
  require(Limits.sha256Hex(sha) && uri.scheme == "content")
  val dir = File(graph.app.noBackupFilesDir, "models/imported").apply { mkdirs() }
  val part = File(dir, "model.litertlm.part")
  val md = MessageDigest.getInstance("SHA-256")
  var size = 0L
  requireNotNull(graph.app.contentResolver.openInputStream(uri)).use { input -> part.outputStream().use { out ->
   val buf = ByteArray(256 * 1024)
   while (true) { val n = input.read(buf); if (n < 0) break; size += n; require(size <= Limits.MAX_MODEL); md.update(buf, 0, n); out.write(buf, 0, n) }
   out.fd.sync()
  } }
  val hex = md.digest().joinToString("") { "%02x".format(it) }
  val head = ByteArray(8).also { b -> part.inputStream().use { it.read(b) } }
  if (!hex.equals(sha, true) || String(head, Charsets.US_ASCII) != "LITERTLM" || size < Limits.MiB) { part.delete(); return@runCatching false }
  graph.engine.unloadNow()
  part.renameTo(File(dir, "model.litertlm"))
 }.getOrDefault(false)
}

@Composable
private fun McpRoute(graph: AppGraph, ar: Boolean, onBack: () -> Unit) {
 val scope = rememberCoroutineScope()
 val servers by graph.mcp.servers.collectAsState(initial = emptyList())
 var tools by remember { mutableStateOf(mapOf<String, List<ai.mirsad.mcp.McpTool>>()) }
 var busy by remember { mutableStateOf<String?>(null) }
 var message by remember { mutableStateOf<String?>(null) }
 ai.mirsad.feature.providers.McpScreen(
  ai.mirsad.feature.providers.McpUiState(servers, tools, busy, message),
  ai.mirsad.feature.providers.McpActions(
   back = onBack,
   add = { name, url, token, lan ->
    scope.launch {
     val id = graph.mcp.save(name, url, token, if (lan) ai.mirsad.network.Connection.LAN else ai.mirsad.network.Connection.HTTPS)
     message = if (id == null) (if (ar) "العنوان غير صالح: HTTPS فقط، أو HTTP لعنوان شبكة محلية." else "Invalid URL: HTTPS only, or HTTP for a private LAN address.") else null
    }
   },
   discover = { id ->
    busy = id
    scope.launch {
     graph.mcp.discover(id).onSuccess { tools = tools + (id to it); message = null }
      .onFailure { message = if (ar) "تعذّر الاتصال بالخادم أو رفض الطلب." else "Couldn't reach the server or it refused." }
     busy = null
    }
   },
   toggle = { id, on -> scope.launch { graph.mcp.setEnabled(id, on) } },
   delete = { id -> scope.launch { graph.mcp.delete(id); tools = tools - id } },
  ),
 )
}
