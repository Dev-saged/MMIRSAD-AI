package ai.mirsad

import ai.mirsad.feature.history.HistoryScreen
import ai.mirsad.feature.history.TaskDetailScreen
import ai.mirsad.feature.onboarding.OnboardingScreen
import ai.mirsad.feature.settings.DiagnosticsScreen
import ai.mirsad.feature.settings.PermissionsScreen
import ai.mirsad.feature.settings.SecurityCenterScreen
import ai.mirsad.feature.settings.SettingsPage
import ai.mirsad.feature.settings.SettingsScreen
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.MemoryType
import ai.mirsad.memory.ThemeMode
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.MirsadTheme
import ai.mirsad.ui.SectionCard
import ai.mirsad.ui.t
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.launch

enum class Tab { HOME, TASKS, AI, SETTINGS }

@Composable
fun MirsadRoot(activity: MainActivity, graph: AppGraph, onReady: () -> Unit) {
 val settings by graph.settings.settings.collectAsState(initial = null)
 val s = settings ?: return
 LaunchedEffect(Unit) { onReady() }
 val scope = rememberCoroutineScope()
 val update: ((AppSettings) -> AppSettings) -> Unit = { change -> scope.launch { runCatching { graph.settings.update(change) } } }
 MirsadTheme(
  arabic = s.arabic,
  dark = when (s.theme) { ThemeMode.SYSTEM -> null; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true },
  reduceMotion = s.reduceMotion,
 ) {
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
   if (!s.onboarded) {
    OnboardingScreen(s, onLanguage = { ar -> update { it.copy(arabic = ar) } }) { done ->
     update { done }
     scope.launch {
      runCatching {
       graph.memory.remember(MemoryType.ASSISTANT, "name", done.assistantName, "onboarding", pinned = true)
       graph.memory.remember(MemoryType.ASSISTANT, "wake", done.wakePhrase, "onboarding", pinned = true)
      }
     }
    }
   } else Shell(activity, graph, s, update)
  }
 }
}

@Composable
private fun Shell(activity: MainActivity, graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
 var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
 var taskId by rememberSaveable { mutableStateOf<String?>(null) }
 var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
 val command by graph.agent.command.collectAsState()
 val scope = rememberCoroutineScope()

 BackHandler(enabled = taskId != null || page != SettingsPage.MAIN || tab != Tab.HOME) {
  when {
   taskId != null -> taskId = null
   page != SettingsPage.MAIN -> page = SettingsPage.MAIN
   else -> tab = Tab.HOME
  }
 }

 Scaffold(
  bottomBar = {
   NavigationBar {
    TabItem(tab == Tab.HOME, MirsadIcons.Home, t("الرئيسية", "Home")) { tab = Tab.HOME; taskId = null }
    TabItem(tab == Tab.TASKS, MirsadIcons.Tasks, t("المهام", "Tasks")) { tab = Tab.TASKS }
    TabItem(tab == Tab.AI, MirsadIcons.Chip, t("الذكاء", "AI")) { tab = Tab.AI }
    TabItem(tab == Tab.SETTINGS, MirsadIcons.Settings, t("الإعدادات", "Settings")) { tab = Tab.SETTINGS; page = SettingsPage.MAIN }
   }
  },
 ) { pad ->
  Box(Modifier.padding(pad)) {
   AnimatedContent(Triple(tab, taskId, page), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tabs") { (current, openTask, settingsPage) ->
    when (current) {
     Tab.HOME -> HomeRoute(activity, graph, s) { id -> taskId = id; tab = Tab.TASKS }
     Tab.TASKS -> {
      val tasksFlow = remember { graph.history.recent() }
      val tasks by tasksFlow.collectAsState(initial = emptyList())
      if (openTask != null) {
       val stepsFlow = remember(openTask) { graph.history.steps(openTask) }
       val steps by stepsFlow.collectAsState(initial = emptyList())
       TaskDetailScreen(tasks.firstOrNull { it.id == openTask }, steps, onBack = { taskId = null }) { id ->
        scope.launch { graph.history.delete(id) }; taskId = null
       }
      } else HistoryScreen(tasks, s.historyEnabled, onOpen = { taskId = it }, onClear = { scope.launch { graph.history.clear() } }) {
       LegacySkills(activity, s.arabic, command) { text -> graph.agent.preview(text, "skill"); tab = Tab.HOME }
      }
     }
     Tab.AI -> AiRoute(graph, s, update)
     Tab.SETTINGS -> when (settingsPage) {
      SettingsPage.MAIN -> SettingsScreen(s, update, onOpen = { page = it }, onClearMemory = { scope.launch { graph.memory.clear() } }) {
       runCatching { activity.startActivity(android.content.Intent(activity, ai.mirsad.arena.TestArenaActivity::class.java)) }
      }
      SettingsPage.PERMISSIONS -> PermissionsRoute(activity, s.arabic) { page = SettingsPage.MAIN }
      SettingsPage.SECURITY -> {
       val eventsFlow = remember { graph.security.recent() }
       val events by eventsFlow.collectAsState(initial = emptyList())
       SecurityCenterScreen(events, onBack = { page = SettingsPage.MAIN }) { scope.launch { graph.security.clear() } }
      }
      SettingsPage.SCREEN -> {
       var snap by remember { mutableStateOf(ai.mirsad.accessibility.AccessibilityHub.lastSnapshot?.state) }
       val svc by ai.mirsad.accessibility.AccessibilityHub.service.collectAsState()
       ai.mirsad.feature.screencontrol.ScreenUnderstandingScreen(snap, svc != null, onBack = { page = SettingsPage.MAIN },
        onRefresh = { snap = svc?.snapshot()?.state ?: ai.mirsad.accessibility.AccessibilityHub.lastSnapshot?.state },
        onEnable = { runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
      }
      SettingsPage.VOICE -> VoiceRoute(activity, graph, s, update, onBack = { page = SettingsPage.MAIN }) { tab = Tab.AI }
      SettingsPage.DIAGNOSTICS -> {
       var rows by remember { mutableStateOf(Diagnostics.read(activity, s)) }
       DiagnosticsScreen(rows, onBack = { page = SettingsPage.MAIN }) { rows = Diagnostics.read(activity, s) }
      }
     }
    }
   }
  }
 }
}

@Composable
private fun RowScope.TabItem(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
 NavigationBarItem(selected, onClick, icon = { Icon(icon, null) }, label = { Text(label) })
}

/** اختصارات فتح التطبيقات المحفوظة من الإصدار السابق، بلا تغيير في سلوكها. */
@Composable
private fun LegacySkills(activity: MainActivity, arabic: Boolean, command: String, load: (String) -> Unit) {
 val prefs by activity.store.data.collectAsState(initial = null)
 val p = prefs ?: return
 val scope = rememberCoroutineScope()
 Spacer(Modifier.height(8.dp))
 SectionCard(t("المهارات", "Skills"), MirsadIcons.Sparkle) {
  Skills(arabic, p, command, { change: (MutablePreferences) -> Unit -> scope.launch { runCatching { activity.store.edit { change(it) } } } }, load)
 }
}

