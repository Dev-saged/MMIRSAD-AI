@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.home

import ai.mirsad.memory.TaskStatus
import ai.mirsad.memory.TaskView
import ai.mirsad.ui.IconBadge
import ai.mirsad.ui.Mascot
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.SectionCard
import ai.mirsad.ui.StatusChip
import ai.mirsad.ui.Tone
import ai.mirsad.ui.t
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

data class Chip(val text: String, val tone: Tone)

data class PlanLine(val text: String, val needsApproval: Boolean = false)

data class HomeUiState(
 val assistantName: String,
 val mood: MascotMood,
 val status: String,
 val busy: Boolean,
 val listening: Boolean,
 val command: String,
 val plan: List<PlanLine>,
 val consentText: String?,
 val canRun: Boolean,
 val canNext: Boolean,
 val progress: String,
 val chips: List<Chip>,
 val recent: List<TaskView>,
 val error: String?,
 val suggestions: List<String>,
 val report: List<String> = emptyList(),
 val answer: String? = null,
 val needsAccessibility: Boolean = false,
 val canResume: Boolean = false,
 val canSaveSkill: Boolean = false,
 val updateText: String? = null,
 val updateAction: String? = null,
)

data class HomeActions(
 val onCommand: (String) -> Unit,
 val onMic: () -> Unit,
 val onPreview: () -> Unit,
 val onRun: (consent: Boolean) -> Unit,
 val onStop: () -> Unit,
 val onNext: () -> Unit,
 val onSpeak: () -> Unit,
 val onOpenTask: (String) -> Unit,
 val onMascot: () -> Unit,
 val onEnableAccessibility: () -> Unit = {},
 val onResume: () -> Unit = {},
 val onSaveSkill: () -> Unit = {},
 val onUpdate: () -> Unit = {},
 val onMission: () -> Unit = {},
 val missionLive: String? = null,
)

@Composable
fun HomeScreen(state: HomeUiState, actions: HomeActions, extra: @Composable ColumnScope.() -> Unit = {}) {
 val haptic = LocalHapticFeedback.current
 Column(
  Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
  verticalArrangement = Arrangement.spacedBy(16.dp),
 ) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) {
    Text(t("مرحباً، أنا ${state.assistantName}", "Hi, I'm ${state.assistantName}"), style = MaterialTheme.typography.headlineSmall)
    Text(t("ماذا تريد أن أنجز لك؟", "What should I get done for you?"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   state.chips.forEach { StatusChip(it.text, tone = it.tone) }
  }
  extra()
  state.updateText?.let { msg ->
   Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
     Icon(MirsadIcons.Download, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
     Text(msg, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
     state.updateAction?.let { TextButton(onClick = actions.onUpdate, modifier = Modifier.heightIn(min = 48.dp)) { Text(it) } }
    }
   }
  }
  Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant, onClick = actions.onMission, modifier = Modifier.fillMaxWidth()) {
   Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(MirsadIcons.Bolt, null, tint = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
     Text(actions.missionLive ?: t("مهمة مستمرة", "Ongoing mission"), style = MaterialTheme.typography.titleSmall)
     Text(if (actions.missionLive != null) t("تعمل الآن · اضغط للمتابعة", "Running now · tap to follow") else t("يعمل لساعات: يرد ويبحث ويتواصل حتى تضغط إيقاف", "Works for hours: replies, searches and reaches out until you stop"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Icon(MirsadIcons.Forward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }

  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
   Mascot(state.mood, Modifier.size(210.dp), label = state.status, onTap = {
    haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.onMascot()
   })
  }
  Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
   Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Text(state.status, style = MaterialTheme.typography.titleMedium)
    if (state.progress.isNotBlank()) Text(state.progress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
   }
  }
  state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
  state.answer?.takeIf { it.isNotBlank() }?.let { a ->
   SectionCard(t("ما قرأته على الشاشة", "What I read on screen"), MirsadIcons.Screen) { Text(a, style = MaterialTheme.typography.bodyMedium) }
  }
  if (state.needsAccessibility) {
   SectionCard(t("أحتاج خدمة الوصول", "I need the accessibility service"), MirsadIcons.Hand) {
    Text(t("لأقرأ عناصر الشاشة وأنفذ الخطوات وأتحقق منها. بدونها أفتح التطبيقات فقط ولا أستطيع تأكيد النتيجة.",
     "To read screen elements, perform steps and verify them. Without it I can only open apps and cannot confirm results."), style = MaterialTheme.typography.bodySmall)
    Button(onClick = actions.onEnableAccessibility, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("تفعيل خدمة مرصاد", "Enable Mirsad service")) }
   }
  }
  if (state.canResume) OutlinedButton(onClick = actions.onResume, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("استئناف المهمة من حيث توقفت", "Resume where it stopped")) }
  if (state.canSaveSkill) TextButton(onClick = actions.onSaveSkill, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Sparkle, null); Spacer(Modifier.width(6.dp)); Text(t("احفظها كمهارة", "Save as a skill")) }

  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   OutlinedTextField(
    state.command, actions.onCommand, Modifier.weight(1f),
    placeholder = { Text(t("مثال: افتح الخرائط ثم افتح التقويم", "e.g. Open Maps then open Calendar")) },
    enabled = !state.listening, maxLines = 3, shape = MaterialTheme.shapes.large,
   )
   MicButton(state.listening) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); actions.onMic() }
  }
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   Button(onClick = actions.onPreview, enabled = state.command.isNotBlank() && !state.listening, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
    Icon(MirsadIcons.Screen, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(t("معاينة الخطة", "Preview plan"))
   }
   FilledTonalButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.onStop() }, modifier = Modifier.heightIn(min = 52.dp),
    colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f), contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
    Icon(MirsadIcons.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("إيقاف", "Stop"))
   }
  }

  AnimatedVisibility(state.plan.isNotEmpty()) {
   var consent by remember(state.plan, state.consentText) { mutableStateOf(false) }
   SectionCard(t("الخطة قبل التنفيذ", "Plan before running"), MirsadIcons.Tasks) {
    state.plan.forEachIndexed { i, line ->
     Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(Modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
       Text("${i + 1}", style = MaterialTheme.typography.labelMedium)
      }
      Text(line.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      if (line.needsApproval) StatusChip(t("موافقة", "Approval"), MirsadIcons.Lock, Tone.WARN)
     }
    }
    if (state.report.isNotEmpty()) {
     HorizontalDivider()
     state.report.forEach { line -> Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    state.consentText?.let { text ->
     Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(role = Role.Checkbox) { consent = !consent }.padding(4.dp),
      verticalAlignment = Alignment.CenterVertically) {
      Checkbox(consent, { consent = it }); Text(text, style = MaterialTheme.typography.bodySmall)
     }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
     Button(onClick = { actions.onRun(consent) }, enabled = state.canRun && (state.consentText == null || consent), modifier = Modifier.heightIn(min = 52.dp)) {
      Icon(MirsadIcons.Play, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(t("تنفيذ", "Run"))
     }
     if (state.canNext) OutlinedButton(onClick = actions.onNext, modifier = Modifier.heightIn(min = 52.dp)) { Text(t("الخطوة التالية", "Next step")) }
     TextButton(onClick = actions.onSpeak, modifier = Modifier.heightIn(min = 52.dp)) {
      Icon(MirsadIcons.Speaker, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("انطق الحالة", "Speak status"))
     }
    }
   }
  }

  if (state.plan.isEmpty() && state.suggestions.isNotEmpty()) {
   Text(t("جرّب", "Try"), style = MaterialTheme.typography.titleSmall)
   Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    state.suggestions.forEach { s -> SuggestionChip(onClick = { actions.onCommand(s) }, label = { Text(s) }) }
   }
  }

  if (state.recent.isNotEmpty()) {
   SectionCard(t("آخر المهام", "Recent tasks"), MirsadIcons.History) {
    state.recent.take(3).forEach { task -> RecentRow(task) { actions.onOpenTask(task.id) } }
   }
  }
  Spacer(Modifier.height(8.dp))
 }
}

@Composable
private fun MicButton(listening: Boolean, onClick: () -> Unit) {
 val scale by animateFloatAsState(if (listening) 1.08f else 1f, label = "mic")
 val c = MaterialTheme.colorScheme
 Box(
  Modifier.size(60.dp).scale(scale).clip(CircleShape).background(if (listening) c.tertiary else c.primary)
   .clickable(role = Role.Button, onClick = onClick)
   .semantics { contentDescription = if (listening) "listening" else "microphone" },
  contentAlignment = Alignment.Center,
 ) { Icon(if (listening) MirsadIcons.Wave else MirsadIcons.Mic, null, Modifier.size(28.dp), tint = if (listening) c.onTertiary else c.onPrimary) }
}

@Composable
fun statusTone(s: TaskStatus) = when (s) {
 TaskStatus.COMPLETED -> Tone.GOOD
 TaskStatus.FAILED -> Tone.BAD
 TaskStatus.CANCELLED, TaskStatus.UNVERIFIED -> Tone.WARN
 else -> Tone.INFO
}

@Composable
fun statusLabel(s: TaskStatus) = when (s) {
 TaskStatus.IDLE -> t("جاهز", "Idle")
 TaskStatus.LISTENING -> t("يستمع", "Listening")
 TaskStatus.UNDERSTANDING -> t("يفهم", "Understanding")
 TaskStatus.PLANNING -> t("يخطط", "Planning")
 TaskStatus.WAITING_PERMISSION -> t("بانتظار الموافقة", "Waiting for permission")
 TaskStatus.EXECUTING -> t("ينفّذ", "Executing")
 TaskStatus.VERIFYING -> t("يتحقق", "Verifying")
 TaskStatus.RECOVERING -> t("يستعيد", "Recovering")
 TaskStatus.COMPLETED -> t("اكتملت", "Completed")
 TaskStatus.FAILED -> t("فشلت", "Failed")
 TaskStatus.CANCELLED -> t("أُلغيت", "Cancelled")
 TaskStatus.UNVERIFIED -> t("غير مؤكدة", "Unverified")
}

@Composable
private fun RecentRow(task: TaskView, onClick: () -> Unit) {
 Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(6.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
  IconBadge(if (task.source == "voice") MirsadIcons.Mic else MirsadIcons.Tasks, statusTone(task.status), 32)
  Text(task.command, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
  StatusChip(statusLabel(task.status), tone = statusTone(task.status))
 }
}
