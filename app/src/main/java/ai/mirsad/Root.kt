package ai.mirsad

import ai.mirsad.feature.history.HistoryScreen
import ai.mirsad.feature.history.TaskDetailScreen
import ai.mirsad.feature.onboarding.OnboardingScreen
import ai.mirsad.feature.settings.DiagnosticsScreen
import ai.mirsad.feature.settings.PermissionsScreen
import ai.mirsad.feature.settings.SecurityCenterScreen
import ai.mirsad.feature.settings.SettingsPage
import ai.mirsad.feature.settings.SettingsScreen
import ai.mirsad.feature.settings.SettingsSubPage
import ai.mirsad.ui.LocalMirsad
import ai.mirsad.ui.NavHost
import ai.mirsad.ui.NavStack
import ai.mirsad.ui.rememberNavStack
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
 val tasks = rememberNavStack("tasks")
 val ai = rememberNavStack("MAIN")
 val settings = rememberNavStack(SettingsPage.MAIN.name)
 val stackOf = { t: Tab -> when (t) { Tab.TASKS -> tasks; Tab.AI -> ai; Tab.SETTINGS -> settings; Tab.HOME -> null } }
 val tabs = rememberSaveableStateHolder()
 val reduce = LocalMirsad.current.reduceMotion

 // الرجوع يغلق الصفحة الحالية فقط ويعيدك لموضعك السابق، ثم يعود للرئيسية
 BackHandler(enabled = stackOf(tab)?.canPop == true || tab != Tab.HOME) {
  if (stackOf(tab)?.pop() != true) tab = Tab.HOME
 }
 val select: (Tab) -> Unit = { t -> if (tab == t) stackOf(t)?.popToRoot() else tab = t }
 val openSettings: (SettingsPage) -> Unit = { p -> tab = Tab.SETTINGS; settings.popToRoot(); settings.push(p.name) }
 val openModels: () -> Unit = { tab = Tab.AI; ai.popToRoot(); ai.push("MODELS") }
 val openQuick: () -> Unit = { tab = Tab.AI; ai.popToRoot(); ai.push("PROVIDERS"); ai.push("QUICK") }

 Scaffold(
  bottomBar = {
   NavigationBar {
    TabItem(tab == Tab.HOME, MirsadIcons.Home, t("الرئيسية", "Home")) { select(Tab.HOME) }
    TabItem(tab == Tab.TASKS, MirsadIcons.Tasks, t("المهام", "Tasks")) { select(Tab.TASKS) }
    TabItem(tab == Tab.AI, MirsadIcons.Chip, t("الذكاء", "AI")) { select(Tab.AI) }
    TabItem(tab == Tab.SETTINGS, MirsadIcons.Settings, t("الإعدادات", "Settings")) { select(Tab.SETTINGS) }
   }
  },
 ) { pad ->
  Box(Modifier.padding(pad)) {
   AnimatedContent(tab, transitionSpec = {
    if (reduce) fadeIn(tween(90)) togetherWith fadeOut(tween(90))
    else (fadeIn(tween(220, delayMillis = 60)) + scaleIn(tween(260), initialScale = 0.97f)) togetherWith fadeOut(tween(120))
   }, label = "tabs") { current ->
    tabs.SaveableStateProvider(current.name) {
     when (current) {
      Tab.HOME -> HomeRoute(activity, graph, s, onMission = { tab = Tab.TASKS; tasks.popToRoot(); tasks.push("mission") }, onTemplates = { tab = Tab.TASKS; tasks.popToRoot(); tasks.push("templates") }) { id -> tab = Tab.TASKS; tasks.popToRoot(); tasks.push("task:$id") }
      Tab.TASKS -> TasksTab(graph, s, tasks) { openSettings(SettingsPage.MEMORY) }
      Tab.AI -> AiRoute(graph, s, update, ai)
      Tab.SETTINGS -> NavHost(settings) { key -> SettingsDestination(activity, graph, s, update, SettingsPage.valueOf(key), settings, onAi = { select(Tab.AI) }, onModels = openModels, onQuick = openQuick, onHome = { tab = Tab.HOME }) }
     }
    }
   }
  }
 }
}

@Composable
private fun TasksTab(graph: AppGraph, s: AppSettings, stack: NavStack, onSkills: () -> Unit) {
 val scope = rememberCoroutineScope()
 val tasksFlow = remember { graph.history.recent() }
 val tasks by tasksFlow.collectAsState(initial = emptyList())
 NavHost(stack) { key ->
  val openTask = key.removePrefix("task:").takeIf { key.startsWith("task:") }
  if (key == "mission") MissionRoute(graph, s) { stack.pop() }
  else if (key == "templates") TemplateStudioRoute(graph, s) { stack.pop() }
  else if (openTask != null) {
   val stepsFlow = remember(openTask) { graph.history.steps(openTask) }
   val steps by stepsFlow.collectAsState(initial = emptyList())
   TaskDetailScreen(tasks.firstOrNull { it.id == openTask }, steps, onBack = { stack.pop() }) { id ->
    scope.launch { graph.history.delete(id) }; stack.pop()
   }
  } else HistoryScreen(tasks, s.historyEnabled, onOpen = { stack.push("task:$it") }, onClear = { scope.launch { graph.history.clear() } }) {
   Spacer(Modifier.height(8.dp))
   SectionCard(t("المهمات المستمرة", "Ongoing missions"), MirsadIcons.Bolt) {
    ai.mirsad.ui.NavRow(t("مهمة تعمل لساعات", "A mission that runs for hours"), t("ترد وتبحث وتتواصل حتى تضغط إيقاف", "Replies, searches and reaches out until you stop"), MirsadIcons.Bolt, onClick = { stack.push("mission") })
   }
   Spacer(Modifier.height(8.dp))
   SectionCard(t("المهارات", "Skills"), MirsadIcons.Sparkle) {
    ai.mirsad.ui.NavRow(t("استوديو القوالب", "Template studio"), t("الصق ما تريد، فيرتبه مراحل جاهزة بمعاملات", "Paste what you want; get runnable stages with parameters"), MirsadIcons.Layers, onClick = { stack.push("templates") })
    ai.mirsad.ui.NavRow(t("مهاراتك والتعليم بالعرض", "Your skills and teach by showing"), t("خطوات تكررها بعبارة واحدة", "Repeated steps behind one phrase"), MirsadIcons.Hand, onClick = onSkills)
   }
  }
 }
}

@Composable
private fun SettingsDestination(activity: MainActivity, graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, page: SettingsPage, stack: NavStack, onAi: () -> Unit, onModels: () -> Unit, onQuick: () -> Unit, onHome: () -> Unit) {
 val scope = rememberCoroutineScope()
 val back: () -> Unit = { stack.pop() }
 when (page) {
  SettingsPage.MAIN -> SettingsScreen(s, update, onOpen = { stack.push(it.name) }, onClearMemory = { scope.launch { graph.memory.clear() } },
   onArena = { runCatching { activity.startActivity(android.content.Intent(activity, ai.mirsad.arena.TestArenaActivity::class.java)) } },
   onOpenAi = onAi, version = BuildConfigVersion.name(activity))
  SettingsPage.ASSISTANT, SettingsPage.AI_PRIVACY, SettingsPage.PRIVACY, SettingsPage.SYSTEM ->
   SettingsSubPage(page, s, update, back) { scope.launch { graph.memory.clear() } }
  SettingsPage.PERMISSIONS -> PermissionsRoute(activity, s.arabic, back)
  SettingsPage.SECURITY -> {
   val eventsFlow = remember { graph.security.recent() }
   val events by eventsFlow.collectAsState(initial = emptyList())
   SecurityCenterScreen(events, onBack = back) { scope.launch { graph.security.clear() } }
  }
  SettingsPage.SCREEN -> {
   var snap by remember { mutableStateOf(ai.mirsad.accessibility.AccessibilityHub.lastSnapshot?.state) }
   val svc by ai.mirsad.accessibility.AccessibilityHub.service.collectAsState()
   val projecting by ProjectionHub.active.collectAsState()
   val consent = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
    val data = r.data
    if (r.resultCode == android.app.Activity.RESULT_OK && data != null) ProjectionService.start(activity, r.resultCode, data)
   }
   ai.mirsad.feature.screencontrol.ScreenUnderstandingScreen(snap, svc != null, onBack = back,
    onRefresh = { snap = svc?.snapshot()?.state ?: ai.mirsad.accessibility.AccessibilityHub.lastSnapshot?.state },
    extra = { if (ProjectionHub.needed) ProjectionCard(projecting, onStart = { runCatching { consent.launch(ProjectionHub.consentIntent(activity)) } }, onStop = { activity.startService(android.content.Intent(activity, ProjectionService::class.java).setAction("stop")) }) },
    onEnable = { runCatching { activity.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
  }
  SettingsPage.MEMORY -> MemoryRoute(activity, graph, s, update, onBack = back, toHome = onHome)
  SettingsPage.VOICE -> VoiceRoute(activity, graph, s, update, onBack = back, openModels = onModels, onConnectFree = onQuick)
  SettingsPage.DIAGNOSTICS -> {
   var rows by remember { mutableStateOf(Diagnostics.read(activity, s)) }
   DiagnosticsScreen(rows, onBack = back, onShare = { graph.scope.launch { DiagnosticReport.share(activity, graph, s) } }) { rows = Diagnostics.read(activity, s) }
  }
 }
}

private object BuildConfigVersion {
 fun name(ctx: android.content.Context): String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }.getOrDefault("")
}

@Composable
private fun RowScope.TabItem(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
 NavigationBarItem(selected, onClick, icon = { Icon(icon, null) }, label = { Text(label) })
}



/** Android 10 فقط: يسمح لمرصاد بقراءة صورة الشاشة في التطبيقات التي تخفي عناصرها. */
@Composable
private fun ProjectionCard(active: Boolean, onStart: () -> Unit, onStop: () -> Unit) {
 ai.mirsad.ui.SectionCard(t("قراءة صورة الشاشة", "Read the screen image"), MirsadIcons.Screen) {
  Text(t("هاتفك بنظام Android 10، فتحتاج قراءة الصورة موافقة لكل جلسة. الصور تبقى في الذاكرة ولا تُحفظ.", "Your phone runs Android 10, so reading the image needs consent per session. Images stay in memory and are never stored."), style = MaterialTheme.typography.bodySmall)
  if (active) OutlinedButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("إيقاف قراءة الصورة", "Stop reading the image")) }
  else Button(onClick = onStart, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("اسمح بقراءة الصورة", "Allow reading the image")) }
 }
}
