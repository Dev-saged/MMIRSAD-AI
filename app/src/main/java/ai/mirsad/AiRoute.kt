package ai.mirsad

import ai.mirsad.ui.NavHost
import ai.mirsad.ui.NavStack
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.saveable.rememberSaveable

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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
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

/** تبويب الذكاء: من أين يأتي عقل مرصاد، المزودون، النماذج المحلية، وأدوات MCP. */
@Composable
fun AiRoute(graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, stack: NavStack) {
 var editing by rememberSaveable { mutableStateOf<String?>(null) }
 val scope = rememberCoroutineScope()
 val providersFlow = remember { graph.providers.all }
 val providers by providersFlow.collectAsState(initial = emptyList())
 NavHost(stack) { key ->
  when (key) {
   "PROVIDERS" -> {
    val working by ai.mirsad.ai.Router.working.collectAsState()
    ProvidersScreen(providers, onBack = { stack.pop() }, onOpen = { editing = it; stack.push("EDIT") }, top = { ai.mirsad.feature.providers.FreeProvidersCard(working) { stack.push("QUICK") } }) { id, on -> scope.launch { graph.providers.setEnabled(id, on) } }
   }
   "QUICK" -> QuickConnectRoute(graph, s, update) { stack.pop() }
   "EDIT" -> ProviderEdit(graph, providers.firstOrNull { it.id == editing }, s.arabic, onBack = { stack.pop() }) { editing = it }
   "MODELS" -> ModelsRoute(graph, s, update) { stack.pop() }
   "MCP" -> McpRoute(graph, s.arabic) { stack.pop() }
   else -> AiHome(s, update, providers.size, providers.count { it.enabled }) { stack.push(it) }
  }
 }
}

@Composable
private fun AiHome(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, total: Int, enabled: Int, open: (String) -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("الذكاء", "AI"), t("من أين يأتي عقل مرصاد", "Where Mirsad's brain comes from")) }
  item {
   SectionCard(t("مصدر التخطيط", "Planning source"), MirsadIcons.Layers) {
    ai.mirsad.feature.settings.Segmented(listOf(t("محلي فقط", "Local only") to AiMode.LOCAL, t("هجين", "Hybrid") to AiMode.HYBRID, t("سحابي", "Cloud") to AiMode.CLOUD), s.aiMode) { v -> update { it.copy(aiMode = v) } }
    Text(t("القواعد المحلية تعمل أولاً دائماً. أي خطة من نموذج تمر عبر بوابة الأمان قبل التنفيذ.", "Local rules always run first. Any model plan passes the security gate before running."),
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  if (enabled == 0 && s.aiMode != AiMode.LOCAL) item {
   Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
     Text(t("خطوتك الأولى: أضف مزوداً", "First step: add a provider"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
     Text(t("المهام الطويلة والمعقدة تحتاج عقلاً سحابياً. أضف مفتاح Gemini أو OpenAI أو OpenRouter، وجرّبه بزر واحد.", "Long, complex tasks need a cloud brain. Add a Gemini, OpenAI or OpenRouter key and test it with one tap."),
      style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
     Button(onClick = { open("PROVIDERS"); open("QUICK") }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Plus, null); Spacer(Modifier.width(6.dp)); Text(t("اربط مزوداً مجانياً", "Connect a free provider")) }
    }
   }
  }
  item {
   Text(t("المصادر", "Sources"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp))
   Spacer(Modifier.height(6.dp))
   SectionCard {
    NavRow(t("المزودون السحابيون", "Cloud providers"), if (total == 0) t("لا مزود بعد · للمهام الكبيرة", "None yet · for big tasks") else t("$total مزود · $enabled مفعّل", "$total providers · $enabled enabled"), MirsadIcons.Cloud) { open("PROVIDERS") }
    NavRow(t("النماذج المحلية", "Local models"), if (s.localModel.isBlank()) t("ماذا أنزّل؟ نوصي لك حسب جهازك", "What to download? We recommend for your phone") else t("مفعّل: ", "Active: ") + s.localModel, MirsadIcons.Chip, Tone.GOOD) { open("MODELS") }
    NavRow(t("أدوات MCP", "MCP tools"), t("خوادم أدوات خارجية، كل استدعاء بموافقتك", "External tool servers, each call with your approval"), MirsadIcons.Layers, Tone.NEUTRAL) { open("MCP") }
   }
  }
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
 var maintenance by remember { mutableStateOf<String?>(null) }
 var maintaining by remember { mutableStateOf(false) }
 var tick by remember { mutableIntStateOf(0) }
 val usage by produceState(0L to 0L, tick, statuses.count { it.state == ai.mirsad.models.ModelState.READY }) {
  value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
   val root = java.io.File(ctx.noBackupFilesDir, "models")
   root.walkTopDown().filter { it.isFile }.sumOf { it.length() } to ai.mirsad.models.DownloadLeftovers.scan(ctx).sumOf { it.bytes }
  }
 }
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
  maintenance = maintenance, maintaining = maintaining, used = usage.first, leftovers = usage.second,
  onMaintain = {
   scope.launch {
    maintaining = true
    val ar = s.arabic
    val active = statuses.filter { it.state in setOf(ai.mirsad.models.ModelState.DOWNLOADING, ai.mirsad.models.ModelState.QUEUED, ai.mirsad.models.ModelState.VERIFYING) }.map { it.model.id }.toSet()
    val freed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ai.mirsad.models.DownloadLeftovers.clean(ctx, includeResumable = false, active = active) }
    val ready = statuses.filter { it.state == ai.mirsad.models.ModelState.READY }
    var repaired = 0
    ready.forEachIndexed { i, st ->
     maintenance = t2(ar, "يتحقق من ", "Checking ") + st.model.name + " (" + (i + 1) + "/" + ready.size + ")"
     val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.models.verify(st.model) }
     if (!ok) { repaired++; kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.models.repair(st.model.id, s.wifiOnlyDownloads) } }
    }
    val resumed = statuses.filter { it.state == ai.mirsad.models.ModelState.PAUSED || it.state == ai.mirsad.models.ModelState.FAILED }.onEach { graph.models.download(it.model.id, s.wifiOnlyDownloads) }.size
    val mb = freed / 1_048_576
    maintenance = buildList {
     add(t2(ar, "سليم: ", "Healthy: ") + (ready.size - repaired))
     if (repaired > 0) add(t2(ar, "يُعاد تنزيل التالف: ", "Re-downloading damaged: ") + repaired)
     if (resumed > 0) add(t2(ar, "يكمل الناقص: ", "Resuming unfinished: ") + resumed)
     if (mb > 0) add(t2(ar, "نُظّف ", "Cleaned ") + mb + " MB")
    }.joinToString(" · ")
    maintaining = false; tick++
   }
  },
  onDelete = { id -> scope.launch { graph.models.delete(id); if (s.localModel == id) update { it.copy(localModel = "") } } },
  onActivate = { id -> graph.engine.unloadNow(); update { it.copy(localModel = id ?: "") } },
  onUnload = { graph.engine.unloadNow() },
  onTest = {
   scope.launch {
    test = t2(s.arabic, "يجرّب ويقيس السرعة…", "Testing and measuring speed…")
    val t0 = System.nanoTime()
    val r = runCatching { graph.planner.plan("open the maps app", null, allowRules = false) }
    val planMs = (System.nanoTime() - t0) / 1_000_000
    // قياس سرعة التوليد على هذا الهاتف نفسه، لا أرقام تقديرية
    val t1 = System.nanoTime()
    val gen = if (graph.engine.activePath != null) runCatching { graph.engine.generate("Answer in Arabic only.", "اكتب ثلاث جمل قصيرة عن الصباح.") }.getOrNull() else null
    val genMs = (System.nanoTime() - t1) / 1_000_000
    val words = gen?.split(Regex("\\s+"))?.count { it.isNotBlank() } ?: 0
    val wps = if (genMs > 0) words * 1000f / genMs else 0f
    val verdict = when { gen == null -> ""; wps >= 4f -> t2(s.arabic, " · سريع بما يكفي ليعمل وحده", " · fast enough to work alone"); wps >= 1.5f -> t2(s.arabic, " · مقبول؛ الأفضل الوضع الهجين", " · usable; Hybrid works best"); else -> t2(s.arabic, " · بطيء على هاتفك؛ اترك السحابة أولاً", " · slow on this phone; keep cloud first") }
    LocalBench.last.value = "plan=${planMs}ms gen=${genMs}ms words=$words wps=${"%.1f".format(wps)}"
    test = (r.getOrNull()?.let { o -> o.plan?.let { p -> t2(s.arabic, "نجح: ", "OK: ") + p.steps.joinToString(" → ") { ai.mirsad.agent.Describe.action(it.action, s.arabic) } } ?: (o.reason ?: "—") }
     ?: (r.exceptionOrNull()?.javaClass?.simpleName ?: "error")) +
     "\n" + t2(s.arabic, "الخطة: ", "Plan: ") + ltr("%.1f".format(planMs / 1000f)) + t2(s.arabic, " ث", " s") +
     (if (gen != null) t2(s.arabic, " · التوليد: ", " · Generation: ") + ltr("%.1f".format(wps)) + t2(s.arabic, " كلمة/ث", " words/s") + verdict else "")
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

/** آخر قياس لسرعة العقل المحلي على هذا الهاتف؛ يظهر في تقرير التشخيص. */
object LocalBench { val last = kotlinx.coroutines.flow.MutableStateFlow<String?>(null) }
