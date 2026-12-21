package ai.mirsad.feature.screencontrol

import ai.mirsad.execution.ApprovalRequest
import ai.mirsad.tools.Bounds
import ai.mirsad.ui.BrandConfig
import ai.mirsad.ui.Mascot
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.MirsadTheme
import ai.mirsad.ui.t
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.flow.StateFlow

/** حالة اللوحة العائمة كما تعرضها الواجهة. */
data class PipState(
 val visible: Boolean = false,
 val mood: MascotMood = MascotMood.IDLE,
 val command: String = "",
 val step: String = "",
 val progress: String = "",
 val phase: String = "",
 val busy: Boolean = false,
 val canResume: Boolean = false,
 val target: Bounds? = null,
 val approval: ApprovalRequest? = null,
 val approvalText: String = "",
 val keepAwake: Boolean = false,
)

data class PipActions(
 val stop: () -> Unit,
 val resume: () -> Unit,
 val open: () -> Unit,
 val close: () -> Unit,
 val answer: (Long, Boolean) -> Unit,
)

/** مالك دورة حياة لنوافذ Compose خارج النشاط. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
 private val registry = LifecycleRegistry(this)
 private val saved = SavedStateRegistryController.create(this)
 override val lifecycle: Lifecycle get() = registry
 override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
 fun start() { saved.performRestore(null); registry.currentState = Lifecycle.State.RESUMED }
 fun stop() { registry.currentState = Lifecycle.State.DESTROYED }
}

/**
 * MIRSAD PIP: لوحة عائمة قابلة للسحب والتصغير تعرض الأمر والخطوة والتقدم،
 * مع إيقاف فوري واستئناف وفتح التفاصيل والموافقة على الخطوات الحساسة دون مغادرة التطبيق الحالي.
 * تُرسم كنافذة وصول فلا تحتاج إذن الرسم فوق التطبيقات.
 */
class PipOverlay(private val context: Context, private val arabic: () -> Boolean) {
 private val wm = context.getSystemService(WindowManager::class.java)
 private var view: ComposeView? = null
 private var highlight: ComposeView? = null
 private var owner: OverlayOwner? = null
 private val params = WindowManager.LayoutParams(
  WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
  WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
  WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
  PixelFormat.TRANSLUCENT,
 ).apply { gravity = Gravity.TOP or Gravity.START; x = 24; y = 260 }
 private val full = WindowManager.LayoutParams(
  WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
  WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
  WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
  PixelFormat.TRANSLUCENT,
 ).apply { gravity = Gravity.TOP or Gravity.START }

 val shown get() = view != null

 fun show(state: StateFlow<PipState>, actions: PipActions): Boolean = runCatching {
  if (view != null) return true
  val o = OverlayOwner().also { it.start() }
  owner = o
  val hl = ComposeView(context).apply {
   setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
   setContent { val s by state.collectAsState(); TargetHighlight(s.target) }
  }
  val v = ComposeView(context).apply {
   setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
   setContent {
    val s by state.collectAsState()
    // المهمات الطويلة تُبقي الشاشة مضاءة عبر نافذة اللوحة نفسها دون إذن إضافي
    LaunchedEffect(s.keepAwake) { this@apply.keepScreenOn = s.keepAwake }
    MirsadTheme(arabic = arabic(), dark = true) {
     PipCard(s, actions) { dx, dy ->
      params.x = (params.x + dx).coerceAtLeast(0); params.y = (params.y + dy).coerceAtLeast(0)
      runCatching { wm?.updateViewLayout(this@apply, params) }
     }
    }
   }
  }
  requireNotNull(wm).addView(hl, full)
  wm.addView(v, params)
  highlight = hl; view = v
  true
 }.getOrDefault(false)

 fun hide() {
  runCatching { view?.let { wm?.removeViewImmediate(it) } }
  runCatching { highlight?.let { wm?.removeViewImmediate(it) } }
  view = null; highlight = null
  owner?.stop(); owner = null
 }
}

@Composable
private fun TargetHighlight(b: Bounds?) {
 if (b == null) return
 Canvas(Modifier.fillMaxSize()) {
  val l = b.left.toFloat(); val tp = b.top.toFloat(); val r = b.right.toFloat(); val bt = b.bottom.toFloat()
  val arm = minOf(28f, (r - l) / 3, (bt - tp) / 3).coerceAtLeast(8f)
  val c = BrandConfig.Gold
  fun corner(x: Float, y: Float, sx: Float, sy: Float) {
   drawLine(c, Offset(x, y), Offset(x + sx * arm, y), 6f, StrokeCap.Round)
   drawLine(c, Offset(x, y), Offset(x, y + sy * arm), 6f, StrokeCap.Round)
  }
  corner(l - 6, tp - 6, 1f, 1f); corner(r + 6, tp - 6, -1f, 1f); corner(l - 6, bt + 6, 1f, -1f); corner(r + 6, bt + 6, -1f, -1f)
 }
}

@Composable
private fun PipCard(s: PipState, a: PipActions, drag: (Int, Int) -> Unit) {
 var expanded by remember { mutableStateOf(true) }
 val shape = RoundedCornerShape(24.dp)
 Column(
  Modifier.widthIn(max = 300.dp).clip(shape).background(BrandConfig.Navy.copy(alpha = 0.96f))
   .border(1.dp, BrandConfig.Gold.copy(alpha = 0.6f), shape)
   .pointerInput(Unit) { detectDragGestures { change, d -> change.consume(); drag(d.x.toInt(), d.y.toInt()) } }
   .padding(10.dp),
  verticalArrangement = Arrangement.spacedBy(8.dp),
 ) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   Mascot(s.mood, Modifier.size(44.dp).clickable { expanded = !expanded }, label = s.phase)
   if (expanded) Column(Modifier.weight(1f, fill = false)) {
    Text("MIRSAD PIP", style = MaterialTheme.typography.labelSmall, color = BrandConfig.Gold)
    Text(s.phase, style = MaterialTheme.typography.titleSmall, color = BrandConfig.WarmWhite, maxLines = 1)
   }
   PipButton(MirsadIcons.Stop, t("إيقاف", "Stop"), BrandConfig.DangerDark, a.stop)
   if (expanded) PipButton(MirsadIcons.Close, t("إغلاق", "Close"), BrandConfig.CoolGray, a.close)
  }
  AnimatedVisibility(expanded) {
   Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (s.command.isNotBlank()) Text(s.command, style = MaterialTheme.typography.bodySmall, color = BrandConfig.CoolGray, maxLines = 2)
    if (s.step.isNotBlank()) Text(s.step, style = MaterialTheme.typography.bodyMedium, color = BrandConfig.WarmWhite, maxLines = 2)
    if (s.progress.isNotBlank()) Text(s.progress, style = MaterialTheme.typography.labelMedium, color = BrandConfig.Sky)
    if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = BrandConfig.Gold, trackColor = BrandConfig.Midnight)
    s.approval?.let { req ->
     Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(BrandConfig.Midnight).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(t("يحتاج موافقتك", "Needs your approval"), style = MaterialTheme.typography.labelLarge, color = BrandConfig.Gold)
      Text(s.approvalText, style = MaterialTheme.typography.bodySmall, color = BrandConfig.WarmWhite)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
       Button(onClick = { a.answer(req.id, true) }, colors = ButtonDefaults.buttonColors(containerColor = BrandConfig.Gold, contentColor = BrandConfig.Navy), modifier = Modifier.heightIn(min = 44.dp)) { Text(t("موافق", "Approve")) }
       OutlinedButton(onClick = { a.answer(req.id, false) }, modifier = Modifier.heightIn(min = 44.dp)) { Text(t("رفض", "Decline"), color = BrandConfig.WarmWhite) }
      }
     }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
     if (s.canResume) TextButton(onClick = a.resume) { Text(t("استئناف", "Resume"), color = BrandConfig.Gold) }
     TextButton(onClick = a.open) { Text(t("التفاصيل", "Details"), color = BrandConfig.Sky) }
    }
   }
  }
 }
}

@Composable
private fun PipButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
 Box(Modifier.size(44.dp).clip(CircleShape).background(BrandConfig.Midnight).clickable(onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
  Icon(icon, null, Modifier.size(22.dp), tint = tint)
 }
}
