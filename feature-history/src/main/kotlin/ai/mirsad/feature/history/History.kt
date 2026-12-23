package ai.mirsad.feature.history

import ai.mirsad.ui.motion.placed
import ai.mirsad.ui.motion.hero
import ai.mirsad.ui.motion.entrance
import ai.mirsad.ui.motion.shimmer
import ai.mirsad.database.TaskStepEntity
import ai.mirsad.memory.TaskStatus
import ai.mirsad.memory.TaskView
import ai.mirsad.ui.EmptyState
import ai.mirsad.ui.IconBadge
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.ScreenHeader
import ai.mirsad.ui.SectionCard
import ai.mirsad.ui.StatusChip
import ai.mirsad.ui.Tone
import ai.mirsad.ui.glass
import ai.mirsad.ui.ltr
import ai.mirsad.ui.pressable
import ai.mirsad.ui.t
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

private fun tone(s: TaskStatus) = when (s) {
 TaskStatus.COMPLETED -> Tone.GOOD
 TaskStatus.FAILED -> Tone.BAD
 TaskStatus.CANCELLED, TaskStatus.UNVERIFIED -> Tone.WARN
 else -> Tone.INFO
}

@Composable
private fun label(s: TaskStatus) = when (s) {
 TaskStatus.COMPLETED -> t("اكتملت", "Completed"); TaskStatus.FAILED -> t("فشلت", "Failed")
 TaskStatus.CANCELLED -> t("أُلغيت", "Cancelled"); TaskStatus.UNVERIFIED -> t("غير مؤكدة", "Unverified")
 TaskStatus.WAITING_PERMISSION -> t("بانتظار الموافقة", "Waiting"); TaskStatus.EXECUTING -> t("ينفّذ", "Executing")
 TaskStatus.VERIFYING -> t("يتحقق", "Verifying"); TaskStatus.RECOVERING -> t("يستعيد", "Recovering")
 TaskStatus.PLANNING -> t("يخطط", "Planning"); TaskStatus.UNDERSTANDING -> t("يفهم", "Understanding")
 TaskStatus.LISTENING -> t("يستمع", "Listening"); TaskStatus.IDLE -> t("جاهز", "Idle")
}

private fun time(ms: Long) = ltr(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms)))

/** سجل المهام: كل مهمة بما حدث فعلياً، مع حذف مفرد أو كامل. */
@Composable
fun HistoryScreen(tasks: List<TaskView>, enabled: Boolean, loading: Boolean = false, onOpen: (String) -> Unit, onClear: () -> Unit, extra: @Composable () -> Unit = {}) {
 var confirm by remember { mutableStateOf(false) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item {
   ScreenHeader(t("المهام", "Tasks"), t("ما الذي حدث فعلاً في كل مهمة", "What actually happened in each task")) {
    if (tasks.isNotEmpty()) TextButton(onClick = { confirm = true }) { Text(t("مسح الكل", "Clear all")) }
   }
  }
  item { extra() }
  if (!enabled) item { StatusChip(t("السجل متوقف من الإعدادات", "History is off in Settings"), MirsadIcons.Lock, Tone.WARN) }
  // هيكل وميض أثناء التحميل بدل «لا مهام» الكاذبة
  if (loading) items(4) { i -> SkeletonRow(i) }
  else if (tasks.isEmpty()) item { EmptyState(MirsadIcons.Tasks, t("لا مهام بعد", "No tasks yet"), t("ابدأ من الرئيسية وستظهر هنا.", "Start from Home and they will appear here.")) }
  items(tasks, key = { it.id }) { task ->
   Row(placed().hero("task-" + task.id).entrance().fillMaxWidth().glass().pressable { onOpen(task.id) }.padding(12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    IconBadge(if (task.source == "voice") MirsadIcons.Mic else if (task.dryRun) MirsadIcons.Screen else MirsadIcons.Tasks, tone(task.status), 38)
    Column(Modifier.weight(1f)) {
     Text(task.command, style = MaterialTheme.typography.titleSmall, maxLines = 2)
     Text(time(task.startedAt) + (task.targetApp?.let { " · " + ltr(it) } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    StatusChip(label(task.status), tone = tone(task.status))
   }
  }
 }
 if (confirm) AlertDialog(onDismissRequest = { confirm = false },
  title = { Text(t("مسح كل السجل؟", "Clear all history?")) },
  text = { Text(t("لا يمكن التراجع عن الحذف.", "This cannot be undone.")) },
  confirmButton = { TextButton(onClick = { confirm = false; onClear() }) { Text(t("مسح", "Clear")) } },
  dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("إلغاء", "Cancel")) } })
}

@Composable
fun TaskDetailScreen(task: TaskView?, steps: List<TaskStepEntity>, onBack: () -> Unit, onDelete: (String) -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item { ScreenHeader(t("تفاصيل المهمة", "Task details"), onBack = onBack) }
  if (task == null) { item { EmptyState(MirsadIcons.Info, t("المهمة غير موجودة", "Task not found"), "") }; return@LazyColumn }
  item {
   SectionCard(modifier = Modifier.hero("task-" + task.id)) {
    Text(task.command, style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
     StatusChip(label(task.status), tone = tone(task.status))
     if (task.dryRun) StatusChip(t("معاينة فقط", "Dry run"), MirsadIcons.Screen)
     StatusChip(if (task.source == "voice") t("صوتي", "Voice") else t("نصي", "Text"))
    }
    Field(t("البداية", "Started"), time(task.startedAt))
    task.endedAt?.let { Field(t("النهاية", "Ended"), time(it)) }
    task.targetApp?.let { Field(t("التطبيق", "App"), ltr(it)) }
    Field(t("النموذج", "Model"), task.model ?: t("قواعد محلية", "Local rules"))
    Field(t("المحاولات", "Attempts"), ltr(task.attempts.toString()))
    Field(t("الموافقات", "Approvals"), ltr(task.approvals.toString()))
    task.result?.let { Field(t("النتيجة", "Result"), it) }
    task.error?.let { Field(t("الخطأ", "Error"), it) }
    task.stopReason?.let { Field(t("سبب التوقف", "Stop reason"), it) }
   }
  }
  item { Text(t("الخطوات", "Steps"), style = MaterialTheme.typography.titleMedium) }
  if (steps.isEmpty()) item { Text(t("لا خطوات مسجلة.", "No steps recorded."), color = MaterialTheme.colorScheme.onSurfaceVariant) }
  items(steps, key = { it.id }) { s ->
   Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
    Text(ltr("${s.position + 1}"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
    Column(Modifier.weight(1f)) {
     Text(listOfNotNull(s.phase, s.action).joinToString(" · "), style = MaterialTheme.typography.titleSmall)
     val meta = listOfNotNull(s.risk?.let { t("خطورة", "Risk") + ": " + it }, s.approval?.let { t("موافقة", "Approval") + ": " + it }, s.verdict)
     if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     s.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
   }
  }
  item {
   OutlinedButton(onClick = { onDelete(task.id) }, modifier = Modifier.heightIn(min = 52.dp)) {
    Icon(MirsadIcons.Trash, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(t("حذف المهمة", "Delete task"))
   }
  }
 }
}

@Composable
private fun Field(k: String, v: String) {
 Row { Text("$k: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun SkeletonRow(i: Int) {
 val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
 val shine = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
 Row(Modifier.entrance().fillMaxWidth().glass().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
  Box(Modifier.size(38.dp).clip(MaterialTheme.shapes.medium).shimmer(base, shine))
  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
   Box(Modifier.fillMaxWidth(if (i % 2 == 0) 0.8f else 0.6f).heightIn(min = 14.dp).clip(MaterialTheme.shapes.small).shimmer(base, shine))
   Box(Modifier.fillMaxWidth(0.4f).heightIn(min = 10.dp).clip(MaterialTheme.shapes.small).shimmer(base, shine))
  }
 }
}
