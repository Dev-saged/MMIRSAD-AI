package ai.mirsad

import ai.mirsad.agent.Rule
import ai.mirsad.feature.mission.AutoActions
import ai.mirsad.feature.mission.AutoScreen
import ai.mirsad.feature.mission.AutoView
import ai.mirsad.memory.AppSettings
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch

@Composable
fun AutoRoute(graph: AppGraph, s: AppSettings, onBack: () -> Unit) {
 val ctx = LocalContext.current
 val rules by graph.auto.rules.collectAsState()
 var access by remember { mutableStateOf(graph.notes.allowed()) }
 var token by remember { mutableStateOf("") }
 var removed by remember { mutableStateOf<Rule?>(null) }
 LifecycleResumeEffect(Unit) { access = graph.notes.allowed(); onPauseOrDispose { } }
 LaunchedEffect(s.outside) { if (s.outside) token = graph.auto.token() }
 LaunchedEffect(removed) { if (removed != null) { kotlinx.coroutines.delay(8_000); removed = null } }
 AutoScreen(AutoView(rules, access, s.outside, token, removed), AutoActions(
  back = onBack,
  save = { r -> graph.scope.launch { graph.auto.add(r) } },
  toggle = { id, on -> graph.scope.launch { graph.auto.toggle(id, on) } },
  delete = { r -> removed = r; graph.scope.launch { graph.auto.delete(r.id) } },
  undo = { removed?.let { r -> graph.scope.launch { graph.auto.add(r) } }; removed = null },
  access = { graph.notes.openAccess(ctx) },
  outside = { on -> graph.scope.launch { graph.settings.update { it.copy(outside = on) } } },
  newToken = { graph.scope.launch { token = graph.auto.token(fresh = true) } },
  copy = { text ->
   val clip = ClipData.newPlainText("MIRSAD", text)
   if (Build.VERSION.SDK_INT >= 33 && text.startsWith("token:")) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
   ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
  },
 ))
}
