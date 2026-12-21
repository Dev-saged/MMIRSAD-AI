package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.accessibility.Recorder
import ai.mirsad.agent.Describe
import ai.mirsad.feature.memory.MemoryActions
import ai.mirsad.feature.memory.MemoryScreen
import ai.mirsad.feature.memory.MemoryUiState
import ai.mirsad.feature.memory.PendingDemo
import ai.mirsad.feature.memory.SkillView
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.RememberResult
import ai.mirsad.memory.SensitiveFilter
import ai.mirsad.memory.SkillSave
import ai.mirsad.planner.Demonstration
import ai.mirsad.tools.DemoEvent
import ai.mirsad.tools.Plan
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** جلسة «علّمني»: تحوّل ما سجّله المستخدم إلى خطة تنتظر التسمية. */
object TeachSession {
 val pending = MutableStateFlow<Demonstration.Result?>(null)
 private const val ID = 4310

 fun install(ctx: Context) {
  Recorder.onFinished = { events: List<DemoEvent> ->
   pending.value = Demonstration.build("skill", events) { SensitiveFilter.isSensitive(it) }
   ctx.getSystemService(NotificationManager::class.java)?.cancel(ID)
  }
 }

 fun start(activity: MainActivity, ar: Boolean) {
  pending.value = null
  Recorder.start()
  val nm = activity.getSystemService(NotificationManager::class.java)
  if (nm != null) {
   nm.createNotificationChannel(NotificationChannel("mirsad.teach", "Mirsad teach", NotificationManager.IMPORTANCE_LOW))
   val open = PendingIntent.getActivity(activity, 21, Intent(activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
   runCatching {
    nm.notify(ID, android.app.Notification.Builder(activity, "mirsad.teach").setSmallIcon(R.drawable.ic_notification).setOngoing(true)
     .setContentTitle(if (ar) "مرصاد يتعلّم منك" else "Mirsad is learning from you")
     .setContentText(if (ar) "نفّذ الخطوات ثم عد إلى مرصاد للإنهاء" else "Do the steps, then return to Mirsad to finish")
     .setContentIntent(open).build())
   }
  }
  activity.moveTaskToBack(true)
 }

 fun cancel(ctx: Context) { Recorder.cancel(); pending.value = null; ctx.getSystemService(NotificationManager::class.java)?.cancel(ID) }
}

@Composable
fun MemoryRoute(activity: MainActivity, graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit, toHome: () -> Unit) {
 val ar = s.arabic
 val scope = rememberCoroutineScope()
 val items by graph.memory.items.collectAsState(initial = emptyList())
 val skills by graph.skills.items.collectAsState(initial = emptyList())
 val recording by Recorder.active.collectAsState()
 val count by Recorder.count.collectAsState()
 val pending by TeachSession.pending.collectAsState()
 val a11y by AccessibilityHub.service.collectAsState()
 var message by remember { mutableStateOf<String?>(null) }
 val describe = { p: Plan -> p.steps.map { Describe.action(it.action, ar) } }

 fun rememberMsg(r: RememberResult) {
  message = when (r) {
   is RememberResult.Saved -> null
   RememberResult.Disabled -> if (ar) "هذا النوع معطّل؛ فعّله أولاً." else "This type is disabled; enable it first."
   RememberResult.Sensitive -> if (ar) "رفضتُ الحفظ: يبدو أنه سرّ أو رمز." else "Refused: it looks like a secret or code."
   RememberResult.Invalid -> if (ar) "العنوان والقيمة مطلوبان." else "Label and value are required."
  }
 }
 fun skillMsg(r: SkillSave, ok: String) {
  message = when (r) {
   is SkillSave.Saved -> ok
   SkillSave.Sensitive -> if (ar) "لم أحفظها: تحتوي على بيانات حساسة." else "Not saved: contains sensitive data."
   SkillSave.Duplicate -> if (ar) "هناك مهارة بالعبارة نفسها." else "A skill with that phrase already exists."
   SkillSave.Invalid -> if (ar) "تعذّر الحفظ." else "Couldn't save."
  }
 }

 MemoryScreen(
  MemoryUiState(
   items = items, disabled = s.disabledMemory,
   skills = skills.map { SkillView(it.id, it.name, it.phrase, describe(it.plan), it.runs, it.enabled, it.lastRunAt) },
   recording = recording, recordCount = count,
   pending = pending?.let { r -> PendingDemo(r.plan?.let(describe).orEmpty(), r.dropped) },
   message = message, accessibilityOn = a11y != null,
  ),
  MemoryActions(
   back = onBack,
   delete = { id -> scope.launch { graph.memory.delete(id) } },
   save = { type, label, value, pinned -> scope.launch { rememberMsg(graph.memory.remember(type, label, value, "user", pinned)) } },
   toggleType = { type, on -> update { st -> st.copy(disabledMemory = if (on) st.disabledMemory - type.name else st.disabledMemory + type.name) } },
   clearMessage = { message = null },
   skillToggle = { id, on -> scope.launch { graph.skills.setEnabled(id, on) } },
   skillDelete = { id -> scope.launch { graph.skills.delete(id) } },
   skillPreview = { id -> skills.firstOrNull { it.id == id }?.let { sk -> graph.agent.preview(sk.phrase, "skill"); toHome() } },
   skillRename = { id, n, p -> scope.launch { skillMsg(graph.skills.rename(id, n, p), if (ar) "حُدّثت المهارة." else "Skill updated.") } },
   teach = { TeachSession.start(activity, ar) },
   teachCancel = { TeachSession.cancel(activity) },
   saveDemo = { n, p ->
    val plan = pending?.plan
    TeachSession.pending.value = null
    if (plan != null) scope.launch { skillMsg(graph.skills.save(n, p, plan.copy(goal = n)), if (ar) "تعلّمتها. قل «$p» لتشغيلها." else "Learned. Say “$p” to run it.") }
   },
   discardDemo = { TeachSession.pending.value = null },
  ),
 )
 LaunchedEffect(pending) { if (pending != null && pending?.plan == null) { message = if (ar) "لم أسجّل خطوات صالحة؛ جرّب مرة أخرى بخطوات أوضح." else "No usable steps were recorded; try again with clearer steps."; TeachSession.pending.value = null } }
}
