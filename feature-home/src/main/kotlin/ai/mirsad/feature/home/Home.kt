@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.home

import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.Reveal
import ai.mirsad.ui.*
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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** سطر في ورقة الحالة: ما هو، وقيمته الآن، وأين يُضبط. */
data class StatusRow(val title: String, val value: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val tone: Tone, val open: () -> Unit)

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
 val rows: List<StatusRow>,
 val error: String?,
 val suggestions: List<String>,
 val report: List<String> = emptyList(),
 val answer: String? = null,
 val needsAccessibility: Boolean = false,
 val canResume: Boolean = false,
 val canSaveSkill: Boolean = false,
 /** سطر التحديث في الحبة؛ تفاصيله وزره داخل ورقة الحالة. */
 val updateLine: String? = null,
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
 val onMascot: () -> Unit,
 val onEnableAccessibility: () -> Unit = {},
 val onResume: () -> Unit = {},
 val onSaveSkill: () -> Unit = {},
 val missionLive: String? = null,
)

/**
 * الرئيسية: الكرة، وجملة حالة واحدة، ومكان الكتابة. كل ما عداها في حبة حالة واحدة تفتح ورقة التفاصيل.
 * [work] ما يعمل الآن ويحتاج عينك، و[update] بطاقة التحديث داخل الورقة.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: HomeUiState, actions: HomeActions, update: @Composable ColumnScope.() -> Unit = {}, work: @Composable ColumnScope.() -> Unit = {}) {
 val haptic = LocalHapticFeedback.current
 val orb = when { state.listening -> OrbState.LISTENING; state.busy -> OrbState.WORKING; else -> OrbState.IDLE }
 var sheet by rememberSaveable { mutableStateOf(false) }
 var typing by remember { mutableStateOf(false) }
 val focus = LocalFocusManager.current
 // بعد الإرسال تُغلق اللوحة ليظهر الرد كاملاً
 val send = { if (state.command.isNotBlank()) { focus.clearFocus(); actions.onPreview() } }
 // مكان الكتابة مثبّت أسفل الشاشة خارج التمرير، فيبقى ظاهراً فوق لوحة المفاتيح مهما طال ما فوقه
 Column(Modifier.fillMaxSize()) {
 BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
 val tall = maxHeight
 val compact = typing || tall < 460.dp
 val orbSize by animateDpAsState(if (tall < 340.dp) 88.dp else if (compact || state.plan.isNotEmpty()) 132.dp else 244.dp, if (LocalMirsad.current.reduceMotion) snap() else spring(dampingRatio = 0.8f, stiffness = 260f), label = "orbSize")
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = tall).padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.SpaceBetween) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
   Text(state.assistantName, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.headlineSmall)
   // الأهم أولاً: تحديث جاهز، ثم تنبيه متعطل، ثم عمل جارٍ، ثم «يسمعك»
   val broken = state.wakeText != null && !state.wakeLive
   val (line, color) = when {
    state.updateLine != null -> state.updateLine.orEmpty() to BrandConfig.Lilac
    broken -> state.wakeText.orEmpty() to MaterialTheme.colorScheme.error
    actions.missionLive != null -> actions.missionLive.orEmpty() to BrandConfig.Lilac
    state.wakeText != null -> state.wakeText.orEmpty() to BrandConfig.Aqua
    else -> (state.rows.firstOrNull { it.tone == Tone.WARN }?.let { it.title + " · " + it.value } ?: t("جاهز", "Ready")) to (if (state.rows.any { it.tone == Tone.WARN }) MaterialTheme.colorScheme.error else BrandConfig.Aqua)
   }
   LivePill(line, live = state.updateLine != null || state.wakeLive || actions.missionLive != null, color = color, modifier = Modifier.weight(1f, fill = false).heightIn(min = 44.dp)) { sheet = true }
  }

  Column(Modifier.fillMaxWidth().padding(vertical = if (compact) 10.dp else 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 18.dp)) {
   PresenceOrb(orb, size = orbSize, label = state.status) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.onMic() }
   Swap(when { state.listening -> t("أنا أسمعك", "I'm listening"); state.busy -> state.status; else -> t("اضغط وتكلم", "Tap and talk") }) { line ->
    Text(line, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
   }
   if (state.progress.isNotBlank()) Text(ltr(state.progress), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
   if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth(0.6f).clip(CircleShape), color = BrandConfig.Aqua, trackColor = MaterialTheme.colorScheme.outlineVariant)
  }

  Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  work()
  state.error?.let { why ->
   Row(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(MirsadIcons.Info, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
    Text(why, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
   }
  }
  state.answer?.takeIf { it.isNotBlank() }?.let { a ->
   SectionCard(t("ما قرأته على الشاشة", "What I read on screen"), MirsadIcons.Screen) { Text(a, style = MaterialTheme.typography.bodyMedium) }
  }
  if (state.needsAccessibility) {
   SectionCard(t("أحتاج خدمة الوصول", "I need the accessibility service"), MirsadIcons.Hand) {
    Text(t("بدونها أفتح التطبيقات فقط ولا أستطيع تأكيد النتيجة.", "Without it I can only open apps and cannot confirm results."), style = MaterialTheme.typography.bodySmall)
    Button(onClick = actions.onEnableAccessibility, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("تفعيل خدمة مرصاد", "Enable Mirsad service")) }
   }
  }
  if (state.canResume) OutlinedButton(onClick = actions.onResume, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("استئناف المهمة من حيث توقفت", "Resume where it stopped")) }
  if (state.canSaveSkill) TextButton(onClick = actions.onSaveSkill, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Sparkle, null); Spacer(Modifier.width(6.dp)); Text(t("احفظها كمهارة", "Save as a skill")) }

  Reveal(state.plan.isNotEmpty()) {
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
     PrimaryButton(t("تنفيذ", "Run"), Modifier.weight(1f), MirsadIcons.Play, enabled = state.canRun && (state.consentText == null || consent)) { actions.onRun(consent) }
     if (state.canNext) OutlinedButton(onClick = actions.onNext, modifier = Modifier.heightIn(min = 52.dp)) { Text(t("الخطوة التالية", "Next step")) }
     TextButton(onClick = actions.onSpeak, modifier = Modifier.heightIn(min = 52.dp)) {
      Icon(MirsadIcons.Speaker, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(t("انطق الحالة", "Speak status"))
     }
    }
   }
  }
  }
 }
 }
 Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  if (typing && state.command.isBlank() && state.plan.isEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
   state.suggestions.take(4).forEach { s -> GlassChip(s) { actions.onCommand(s) } }
  }

  Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), strong = true).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   BasicTextField(state.command, actions.onCommand, Modifier.weight(1f).onFocusChanged { typing = it.isFocused }.padding(vertical = 12.dp), enabled = !state.listening, maxLines = 4, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(BrandConfig.Aqua),
    decorationBox = { inner -> Box { if (state.command.isEmpty()) Text(t("اكتب أمرك…", "Type a command…"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); inner() } })
   if (state.busy) IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); actions.onStop() }, modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.errorContainer)) {
    Icon(MirsadIcons.Stop, t("إيقاف", "Stop"), tint = MaterialTheme.colorScheme.onErrorContainer)
   } else IconButton(onClick = send, enabled = state.command.isNotBlank() && !state.listening,
    modifier = Modifier.size(48.dp).clip(CircleShape).background(if (state.command.isNotBlank()) Brush.linearGradient(listOf(BrandConfig.Violet, BrandConfig.Lilac)) else SolidColor(MaterialTheme.colorScheme.surfaceVariant))) {
    Icon(MirsadIcons.Forward, t("معاينة الخطة", "Preview plan"), tint = if (state.command.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
 }
 }
 if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = MaterialTheme.colorScheme.surface) {
  Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
   update()
   state.rows.forEach { r -> NavRow(r.title, r.value, r.icon, r.tone) { sheet = false; r.open() } }
  }
 }
}

@Composable
private fun GlassChip(text: String, onClick: () -> Unit) {
 Row(Modifier.heightIn(min = 44.dp).glass(RoundedCornerShape(50)).pressable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
  Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
 }
}
