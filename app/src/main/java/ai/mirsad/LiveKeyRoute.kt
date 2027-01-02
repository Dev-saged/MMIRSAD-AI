package ai.mirsad

import ai.mirsad.ai.FreeProvider
import ai.mirsad.ai.LiveKeys
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ai.Realtime
import ai.mirsad.feature.providers.LiveKeyScreen
import ai.mirsad.feature.providers.LiveKeyState
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.ui.MirsadTheme
import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** عدد المفاتيح المربوطة لكل مزود لحظي. */
suspend fun liveKeyCounts(graph: AppGraph): Map<ProviderKind, Int> =
 graph.providers.enabled().filter { Realtime.supports(it.kind) }.groupBy { it.kind }
  .mapValues { (_, list) -> list.sumOf { graph.providers.keys(it.id).size } }

/**
 * ربط الصوت اللحظي: يحفظ المفتاح مشفراً، يختار أقوى نموذج للأوامر، ثم يجرّب الصوت الحي فعلاً قبل أن يقول «جاهز».
 * الشاشة فاتحة وقوية ليقرأ الخطوات بوضوح.
 */
@Composable
fun LiveKeyRoute(graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onDone: () -> Unit, onSkip: (() -> Unit)?, onBack: (() -> Unit)? = null, framed: Boolean = false) {
 val ctx = graph.app
 val ar = s.arabic
 val scope = rememberCoroutineScope()
 var state by remember { mutableStateOf(LiveKeyState()) }
 var detected by remember { mutableStateOf<Pair<FreeProvider, String>?>(null) }
 suspend fun refresh() { state = state.copy(keys = liveKeyCounts(graph)) }
 LaunchedEffect(Unit) { refresh() }
 val owner = LocalLifecycleOwner.current
 // عند العودة من صفحة المفتاح نفحص الحافظة مرة، ولا نحفظ محتواها
 LaunchedEffect(owner) {
  owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
   val clip = runCatching { ctx.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
   val found = LiveKeys.detect(clip)
   detected = found?.takeIf { (fp, k) -> graph.providers.enabled().filter { it.kind == fp.kind }.none { k in graph.providers.keys(it.id) } }
  }
 }
 val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  if (granted) scope.launch { graph.live.start(graph.settings.settings.first()) }
  onDone()
 }

 fun connect(fp: FreeProvider, key: String) {
  detected = null
  scope.launch {
   state = state.copy(kind = fp.kind, busy = true, ok = false, message = if (ar) "يحفظ المفتاح مشفراً…" else "Saving the key encrypted…")
   var last: ai.mirsad.feature.providers.QuickState? = null
   quickConnect(graph, fp, key, ar, update) { q -> last = q; if (q.busy) state = state.copy(message = q.message) }
   val id = graph.providers.enabled().firstOrNull { it.kind == fp.kind }?.id
   if (id == null || key !in graph.providers.keys(id)) {
    state = state.copy(busy = false, ok = false, message = last?.message ?: if (ar) "لم يُحفظ المفتاح." else "The key wasn't saved."); refresh(); return@launch
   }
   state = state.copy(message = if (ar) "يجرّب صوت مرصاد الحي…" else "Testing Mirsad's live voice…")
   val err = graph.live.probe(fp.kind, key, ar)
   if (err == null) {
    // السحابي اللحظي هو الأساس الآن؛ المحلي يبقى خياراً في الإعدادات
    update { it.copy(aiMode = AiMode.CLOUD, liveVoice = true, liveIntroSeen = true) }
    val n = liveKeyCounts(graph)[fp.kind] ?: 1
    state = state.copy(busy = false, ok = true, message = if (ar) "جاهز! صوت مرصاد الحي يعمل" + (if (n > 1) " — $n مفاتيح تعمل معاً." else ".") else "Ready! Mirsad's live voice works" + (if (n > 1) " — $n keys together." else "."))
   } else {
    // مفتاح مرفوض لا يُترك ليُجرَّب كل مرة
    if (err.contains(if (ar) "غير صالح" else "invalid")) graph.providers.removeKey(id, graph.providers.keys(id).indexOf(key).coerceAtLeast(0))
    state = state.copy(busy = false, ok = false, message = err)
   }
   refresh()
  }
 }

 MirsadTheme(arabic = ar, dark = false, reduceMotion = s.reduceMotion) {
  // كشاشة أولى تملك أحزمة النظام بلونها الفاتح؛ داخل التطبيق تبقى أحزمة التطبيق
  if (framed) ai.mirsad.ui.SystemBarsFrame { Content(state, detected, ctx, ::connect, update, mic, onSkip, onBack) }
  else Content(state, detected, ctx, ::connect, update, mic, onSkip, onBack)
 }
}

@Composable
private fun Content(state: LiveKeyState, detected: Pair<FreeProvider, String>?, ctx: android.content.Context, connect: (FreeProvider, String) -> Unit,
 update: ((AppSettings) -> AppSettings) -> Unit, mic: androidx.activity.compose.ManagedActivityResultLauncher<String, Boolean>, onSkip: (() -> Unit)?, onBack: (() -> Unit)?) {
 run {
  Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
   LiveKeyScreen(state, detected?.first,
    onOpenPage = { fp -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fp.keyPage)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
    onPasteDetected = { detected?.let { (fp, k) -> connect(fp, k) } },
    onKey = { fp, k -> connect(fp, k) },
    onStart = { update { it.copy(liveIntroSeen = true) }; mic.launch(Manifest.permission.RECORD_AUDIO) },
    onSkip = onSkip, onBack = onBack)
  }
 }
}
