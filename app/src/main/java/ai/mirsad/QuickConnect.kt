package ai.mirsad

import ai.mirsad.ai.ConnectionStatus
import ai.mirsad.ai.FreeProvider
import ai.mirsad.ai.FreeProviders
import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ai.Router
import ai.mirsad.ai.Usage
import ai.mirsad.feature.providers.QuickConnectScreen
import ai.mirsad.feature.providers.QuickState
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * يربط مزوداً مجانياً كاملاً من مفتاح واحد: يحفظه، يجلب النماذج الحية، يختار أفضل نموذج محادثة، يختبره،
 * ويفعّل الوضع الهجين إن كان محلياً فقط. المفتاح لا يظهر في أي رسالة أو سجل.
 */
suspend fun quickConnect(graph: AppGraph, fp: FreeProvider, key: String, ar: Boolean, update: ((AppSettings) -> AppSettings) -> Unit, progress: (QuickState) -> Unit) {
 fun say(m: String, busy: Boolean = true, ok: Boolean = false, models: List<String> = emptyList(), chosen: String? = null) = progress(QuickState(fp.kind, busy, m, ok, models, chosen))
 if (fp.keyPrefix != null && !fp.keyPrefix!!.matches(key)) { say(if (ar) "هذا لا يبدو مفتاح ${fp.kind.label}. انسخه كاملاً من صفحة المفتاح." else "This doesn't look like a ${fp.kind.label} key. Copy it in full from the key page.", false); return }
 say(if (ar) "يحفظ المفتاح مشفراً…" else "Saving the key encrypted…")
 val existing = graph.providers.enabled().firstOrNull { it.kind == fp.kind }
 val base = existing ?: ProviderConfig("", fp.kind, fp.kind.label, fp.kind.defaultUrl, fp.fallbackModel, fp.kind.connection, priority = FreeProviders.all.indexOf(fp), usages = setOf(Usage.PLANNING, Usage.VISION))
 val id = graph.providers.save(base) ?: run { say(if (ar) "تعذر حفظ المزود." else "Couldn't save the provider.", false); return }
 if (!graph.providers.addKey(id, key)) { say(if (ar) "صيغة المفتاح غير صالحة." else "Invalid key format.", false); return }
 say(if (ar) "يجلب النماذج المتاحة الآن…" else "Fetching models available now…")
 var cfg = base.copy(id = id)
 val listed = runCatching { graph.chat.models(cfg, key) }
 val models = FreeProviders.chatModels(fp.kind, listed.getOrDefault(emptyList()))
 if (listed.isFailure && (listed.exceptionOrNull() as? ai.mirsad.ai.ProviderException)?.code == ai.mirsad.common.ErrorCode.AUTH) {
  graph.providers.removeKey(id, graph.providers.keys(id).indexOf(key).coerceAtLeast(0))
  say(if (ar) "رفض المزود المفتاح. أنشئ مفتاحاً جديداً وانسخه كاملاً." else "The provider rejected the key. Create a new one and copy it fully.", false); return
 }
 val chosen = FreeProviders.best(fp.kind, listed.getOrDefault(emptyList())) ?: fp.fallbackModel
 cfg = cfg.copy(modelId = chosen)
 graph.providers.save(cfg)
 say(if (ar) "يختبر ${chosen}…" else "Testing $chosen…", models = models, chosen = chosen)
 val rep = runCatching { graph.tester.run(cfg, key, streaming = false, vision = true, tools = false) }.getOrNull()
 rep?.let { graph.providers.status(id, it.status, it.latencyMs, it.capabilities.copy(models = models.take(200))) }
 if (rep?.status == ConnectionStatus.CONNECTED) {
  if (graph.settings.settings.first().aiMode == AiMode.LOCAL) update { it.copy(aiMode = AiMode.HYBRID) }
  Router.working.value = cfg.name
  say((if (ar) "تم الربط ويعمل. النموذج: " else "Connected and working. Model: ") + chosen + (rep.latencyMs?.let { " · $it ms" } ?: ""), false, true, models, chosen)
 } else say(if (ar) "حُفظ المفتاح، لكن الاختبار لم ينجح الآن (قد يكون حداً مؤقتاً). جرّب نموذجاً آخر من القائمة." else "Key saved, but the test didn't pass now (maybe a temporary limit). Try another model from the list.", false, false, models, chosen)
}

@Composable
fun QuickConnectRoute(graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit) {
 val ctx = graph.app
 val scope = rememberCoroutineScope()
 var state by remember { mutableStateOf(QuickState()) }
 var detected by remember { mutableStateOf<Pair<FreeProvider, String>?>(null) }
 val providers by remember { graph.providers.all }.collectAsState(initial = emptyList())
 val connected = providers.filter { it.enabled && it.lastStatus == ConnectionStatus.CONNECTED }.map { it.kind }.toSet()
 val owner = LocalLifecycleOwner.current
 // عند العودة من صفحة المفتاح نفحص الحافظة مرة، ولا نحفظ محتواها
 LaunchedEffect(owner) {
  owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
   val clip = runCatching { ctx.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
   detected = FreeProviders.detect(clip)?.takeIf { (fp, _) -> fp.kind !in connected }
  }
 }
 fun connect(fp: FreeProvider, key: String) { scope.launch { quickConnect(graph, fp, key, s.arabic, update) { state = it }; detected = null } }
 QuickConnectScreen(state, connected, detected?.first, onBack,
  onOpenPage = { fp -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fp.keyPage)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
  onPasteDetected = { detected?.let { (fp, k) -> connect(fp, k) } },
  onKey = { fp, k -> connect(fp, k) },
  onChoose = { model ->
   val kind = state.kind ?: return@QuickConnectScreen
   scope.launch {
    val cfg = graph.providers.enabled().firstOrNull { it.kind == kind } ?: return@launch
    graph.providers.save(cfg.copy(modelId = model))
    state = state.copy(chosen = model, message = (if (s.arabic) "النموذج الآن: " else "Model now: ") + model)
   }
  },
 )
}
