package ai.mirsad.feature.home

import ai.mirsad.ui.*
import ai.mirsad.ui.motion.Swap
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

data class TalkBubble(val key: String, val mine: Boolean, val text: String)

data class TalkUi(
 val lines: List<TalkBubble>,
 val writing: String?,
 val thinking: Boolean,
 /** الكلام المتواصل بلا ضغط: يسمع، يرد، ثم يسمع من جديد. */
 val live: Boolean,
 val hearing: Boolean,
 val speaking: Boolean,
 val draft: String,
 val where: String,
 val local: Boolean,
 val error: String?,
 val suggestions: List<String>,
 /** ما حفظه عنه للتو، ليراه ويتراجع عنه. */
 val saved: String? = null,
 val question: Pair<String, List<String>>? = null,
)

class TalkActions(
 val back: () -> Unit,
 val draft: (String) -> Unit,
 val send: () -> Unit,
 val live: () -> Unit,
 val stop: () -> Unit,
 val clear: () -> Unit,
 val again: (String) -> Unit,
 val focused: () -> Unit = {},
 val undoSaved: () -> Unit = {},
 val dropQuestion: () -> Unit = {},
)

/** المحادثة الحرة: كلامه وكلام مرصاد، ومكان واحد للكتابة أو الكلام المتواصل. */
@Composable
fun TalkScreen(st: TalkUi, a: TalkActions) {
 val haptic = LocalHapticFeedback.current
 val list = rememberLazyListState()
 val busy = st.thinking || st.writing != null
 var asking by remember { mutableStateOf(false) }
 // القائمة معكوسة: أحدث سطر عند مكان الكتابة دائماً
 LaunchedEffect(st.lines.size, busy, st.saved) { list.animateScrollToItem(0) }
 Column(Modifier.fillMaxSize()) {
  Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
   IconButton(onClick = a.back, modifier = Modifier.size(48.dp)) { Icon(MirsadIcons.Back, t("رجوع", "Back")) }
   Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(t("نتكلم", "Let's talk"), style = MaterialTheme.typography.titleLarge)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
     Icon(if (st.local) MirsadIcons.Phone else MirsadIcons.Cloud, null, Modifier.size(14.dp), tint = BrandConfig.Aqua)
     Text(st.where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
   }
   if (st.lines.isNotEmpty()) IconButton(onClick = { asking = true }, modifier = Modifier.size(48.dp)) { Icon(MirsadIcons.Trash, t("محادثة جديدة", "New conversation"), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
  }
  if (st.lines.isEmpty() && !busy) Welcome(st, a, Modifier.weight(1f))
  else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, reverseLayout = true, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
   st.saved?.let { x -> item("saved") { Saved(x, Modifier.animateItem(), a.undoSaved) } }
   if (st.thinking) item("thinking") { Bubble(false) { Dots() } }
   st.writing?.let { w -> item("writing") { Bubble(false) { Text(w, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge) } } }
   items(st.lines.asReversed(), key = { it.key }) { line -> Bubble(line.mine, Modifier.animateItem()) { SelectionContainer { Text(line.text, style = MaterialTheme.typography.bodyLarge, color = if (line.mine) Color.White else MaterialTheme.colorScheme.onSurface) } } }
  }
  Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
   st.error?.let { Text(it, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
   st.question?.let { (ask, options) -> QuestionCard(ask, options, onDismiss = a.dropQuestion, onPick = a.again) }
   if (st.live) Live(st, a)
   else Composer(st.draft, a.draft, t("احكِ معي أو اطلب…", "Talk to me or ask for something…"), busy = busy || st.speaking, onSend = a.send, onStop = a.stop, onMic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); a.live() }) { if (it) a.focused() }
  }
 }
 if (asking) AlertDialog(
  onDismissRequest = { asking = false },
  title = { Text(t("تبدأ محادثة جديدة؟", "Start a new conversation?")) },
  text = { Text(t("تُمحى هذه المحادثة من هاتفك.", "This conversation is erased from your phone.")) },
  confirmButton = { TextButton(onClick = { asking = false; a.clear() }) { Text(t("ابدأ جديدة", "Start new")) } },
  dismissButton = { TextButton(onClick = { asking = false }) { Text(t("إلغاء", "Cancel")) } },
 )
}

@Composable
private fun Bubble(mine: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
 val shape = if (mine) RoundedCornerShape(topStart = 6.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 22.dp) else RoundedCornerShape(topStart = 22.dp, topEnd = 6.dp, bottomEnd = 22.dp, bottomStart = 22.dp)
 Row(modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
  Box((if (mine) Modifier.clip(shape).background(Brush.linearGradient(listOf(BrandConfig.ActionStart, BrandConfig.ActionEnd))) else Modifier.glass(shape, strong = true)).widthIn(max = 320.dp).padding(horizontal = 16.dp, vertical = 11.dp)) { content() }
 }
}

/** سطر هادئ يقول ما تذكّره الآن. */
@Composable
private fun Saved(what: String, modifier: Modifier, onUndo: () -> Unit) {
 Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
  Icon(MirsadIcons.Memory, null, Modifier.size(16.dp), tint = BrandConfig.Aqua)
  Text(t("تذكّرت · ", "Remembered · ") + what, Modifier.weight(1f, fill = false).padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  TextButton(onClick = onUndo, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("تراجع", "Undo")) }
 }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Welcome(st: TalkUi, a: TalkActions, modifier: Modifier) {
 BoxWithConstraints(modifier.fillMaxWidth()) {
  val low = maxHeight < 360.dp
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 12.dp else 22.dp, Alignment.CenterVertically)) {
   if (!low) item { PresenceOrb(OrbState.IDLE, size = 150.dp, label = t("كلام متواصل", "Hands-free talk")) { a.live() } }
   item { Text(t("اسألني، فضفض، أو فكّر معي", "Ask me anything, or just chat"), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
   item {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) { st.suggestions.forEach { s -> GlassChip(s) { a.again(s) } } }
   }
  }
 }
}

/** شريط الكلام المتواصل: كرة صغيرة تقول أين الدور الآن، وزر إنهاء. */
@Composable
private fun Live(st: TalkUi, a: TalkActions) {
 val (orb, line) = when {
  st.hearing -> OrbState.LISTENING to t("أسمعك", "Listening")
  st.thinking || (st.writing != null && !st.speaking) -> OrbState.THINKING to t("أفكر", "Thinking")
  st.speaking -> OrbState.SPEAKING to t("أتكلم · اضغط لتقاطعني", "Speaking · tap to interrupt")
  else -> OrbState.IDLE to t("لحظة", "One moment")
 }
 Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), strong = true).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
  PresenceOrb(orb, size = 72.dp, label = line) { if (st.speaking) a.live() }
  Box(Modifier.weight(1f)) { Swap(line) { Text(it, style = MaterialTheme.typography.titleMedium) } }
  IconButton(onClick = a.stop, modifier = Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.errorContainer)) { Icon(MirsadIcons.Stop, t("إنهاء الكلام", "End talk"), tint = MaterialTheme.colorScheme.onErrorContainer) }
 }
}

@Composable
private fun Dots() {
 val still = LocalMirsad.current.reduceMotion
 val label = t("يفكر", "Thinking")
 val phase = if (still) null else rememberInfiniteTransition(label = "dots").animateFloat(0f, 3f, infiniteRepeatable(tween(1_100, easing = LinearEasing)), label = "phase")
 Canvas(Modifier.size(44.dp, 22.dp).semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite }) {
  val r = 4.dp.toPx()
  for (i in 0..2) {
   val near = phase?.value?.let { p -> (1f - kotlin.math.abs(((p - i + 1.5f + 3f) % 3f) - 1.5f)).coerceIn(0f, 1f) } ?: 0.6f
   drawCircle(BrandConfig.Aqua.copy(alpha = 0.35f + 0.65f * near), r * (0.8f + 0.3f * near), Offset(r + i * (size.width - 2 * r) / 2, size.height / 2))
  }
 }
}

/** مكان الكتابة الواحد في الرئيسية والمحادثة: إرسال حين يوجد نص، وإيقاف حين يعمل، وميكروفون إن وُجد [onMic] وكان فارغاً. */
@Composable
internal fun Composer(text: String, onText: (String) -> Unit, hint: String, busy: Boolean, onSend: () -> Unit, onStop: () -> Unit, enabled: Boolean = true, onMic: (() -> Unit)? = null, onFocus: (Boolean) -> Unit = {}) {
 val haptic = LocalHapticFeedback.current
 Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp), strong = true).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
  BasicTextField(text, onText, Modifier.weight(1f).onFocusChanged { onFocus(it.isFocused) }.padding(vertical = 12.dp), enabled = enabled, maxLines = 4, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSend() }),
   textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(BrandConfig.Aqua),
   decorationBox = { inner -> Box { if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant); inner() } })
  val ready = text.isNotBlank()
  when {
   busy -> IconButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onStop() }, modifier = Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.errorContainer)) { Icon(MirsadIcons.Stop, t("إيقاف", "Stop"), tint = MaterialTheme.colorScheme.onErrorContainer) }
   !ready && onMic != null -> IconButton(onClick = onMic, modifier = Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(BrandConfig.Violet, BrandConfig.Lilac)))) { Icon(MirsadIcons.Mic, t("تكلم بلا توقف", "Hands-free talk"), tint = Color.White) }
   else -> IconButton(onClick = onSend, enabled = ready && enabled, modifier = Modifier.size(48.dp).clip(CircleShape).background(if (ready) Brush.linearGradient(listOf(BrandConfig.Violet, BrandConfig.Lilac)) else SolidColor(MaterialTheme.colorScheme.surfaceVariant))) {
    Icon(MirsadIcons.Forward, t("أرسل", "Send"), tint = if (ready) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
 }
}
