@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.home

import ai.mirsad.memory.TaskStatus
import ai.mirsad.memory.TaskView
import ai.mirsad.ui.BrandConfig
import ai.mirsad.ui.IconBadge
import ai.mirsad.ui.LivePill
import ai.mirsad.ui.OrbState
import ai.mirsad.ui.PresenceOrb
import ai.mirsad.ui.glass
import ai.mirsad.ui.pressable
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.SectionCard
import ai.mirsad.ui.StatusChip
import ai.mirsad.ui.Tone
import ai.mirsad.ui.t
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

data class Chip(val text: String, val tone: Tone)

data class PlanLine(val text: String, val needsApproval: Boolean = false, val done: Boolean = false, val running: Boolean = false)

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
 val wakeText: String? = null,
 val wakeLive: Boolean = false,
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
 val onWake: () -> Unit = {},
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(state: HomeUiState, actions: HomeActions, extra: @Composable ColumnScope.() -> Unit = {}) {
 val haptic = LocalHapticFeedback.current
 val orb = when { state.listening -> OrbState.LISTENING; state.busy -> OrbState.WORKING; else -> OrbState.IDLE }
 Column(
  Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
  verticalArrangement = Arrangement.spacedBy(16.dp),
 ) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   Text(state.assistantName, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
   state.wakeText?.let { LivePill(it, state.wakeLive, if (state.wakeLive) BrandConfig.Aqua else MaterialTheme.colorScheme.error, onClick = actions.onWake) }
  }
  if (state.chips.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   state.chips.forEach { StatusChip(it.text, tone = it.tone) }
  }
  actions.missionLive?.let { LivePill(it, live = true, color = BrandConfig.Lilac, modifier = Modifier.fillMaxWidth(), onClick = actions.onMission) }
  extra()
  state.updateText?.let { msg ->
   Row(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(MirsadIcons.Download, null, tint = MaterialTheme.colorScheme.primary)
    Text(msg, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium)
    state.updateAction?.let { TextButton(onClick = actions.onUpdate, modifier = Modifier.heightIn(min = 48.dp)) { Text(it) } }
   }
  }

  Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
   PresenceOrb(orb, size = 236.dp, label = state.status) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.onMic() }
   AnimatedContent(when { state.listening -> t("أنا أسمعك", "I'm listening"); state.busy -> state.status; else -> t("اضغط وتكلم", "Tap and talk") }, label = "headline") { line ->
    Text(line, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
   }
   Text(if (state.progress.isNotBlank()) state.progress else t("أو اكتب أمرك بالأسفل", "or type your command below"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
   if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth(0.6f).clip(CircleShape), color = BrandConfig.Aqua, trackColor = MaterialTheme.colorScheme.outlineVariant)
  }

  if (state.plan.isEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
   state.suggestions.take(4).forEach { s -> GlassChip(s) { actions.onCommand(s) } }
   if (actions.missionLive == null) GlassChip(t("مهمة لساعات", "Hours-long mission"), MirsadIcons.Bolt, actions.onMission)
  }

  Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), strong = true).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   BasicTextField(state.command, actions.onCommand, Modifier.weight(1f).padding(vertical = 12.dp), enabled = !state.listening, maxLines = 3,
    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(BrandConfig.Aqua),
    decorationBox = { inner -> Box { if (state.command.isEmpty()) Text(t("اكتب أمرك…", "Type a command…"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); inner() } })
   if (state.busy) IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.onStop() }, modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.errorContainer)) {
    Icon(MirsadIcons.Stop, t("إيقاف", "Stop"), tint = MaterialTheme.colorScheme.onErrorContainer)
   } else IconButton(onClick = actions.onPreview, enabled = state.command.isNotBlank() && !state.listening,
    modifier = Modifier.size(48.dp).clip(CircleShape).background(if (state.command.isNotBlank()) Brush.linearGradient(listOf(BrandConfig.Violet, BrandConfig.Lilac)) else SolidColor(MaterialTheme.colorScheme.surfaceVariant))) {
    Icon(MirsadIcons.Forward, t("معاينة الخطة", "Preview plan"), tint = if (state.command.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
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

  AnimatedVisibility(state.plan.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
   var consent by remember(state.plan, state.consentText) { mutableStateOf(false) }
   SectionCard(t("الخطة قبل التنفيذ", "Plan before running"), MirsadIcons.Tasks) {
    state.plan.forEachIndexed { i, line ->
     Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(Modifier.size(26.dp).clip(CircleShape).background(Brush.linearGradient(listOf(BrandConfig.Violet, BrandConfig.Lilac))), contentAlignment = Alignment.Center) {
       if (line.done) Icon(MirsadIcons.Check, t("تمت", "Done"), Modifier.size(16.dp), tint = Color.White)
       else Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Color.White)
      }
      Text(line.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = if (line.running) BrandConfig.Aqua else LocalContentColor.current)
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

  if (state.recent.isNotEmpty()) {
   SectionCard(t("آخر المهام", "Recent tasks"), MirsadIcons.History) {
    state.recent.take(3).forEach { task -> RecentRow(task) { actions.onOpenTask(task.id) } }
   }
  }
  Spacer(Modifier.height(8.dp))
 }
}

@Composable
private fun GlassChip(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
 Row(Modifier.heightIn(min = 44.dp).glass(RoundedCornerShape(50)).pressable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
  if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = BrandConfig.Lilac)
  Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
 }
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
