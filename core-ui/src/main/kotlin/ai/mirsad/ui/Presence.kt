package ai.mirsad.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** خلفية «حضور»: توهجات بنفسجية وفيروزية تسبح ببطء؛ تثبت عند تقليل الحركة. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
 val env = LocalMirsad.current
 val base = MaterialTheme.colorScheme.background
 // القيمة تُقرأ داخل الرسم فقط: يُعاد الرسم كل إطار دون إعادة بناء الشاشة
 val drift = if (env.reduceMotion) null else rememberInfiniteTransition(label = "aurora").animateFloat(0f, 6.2832f, infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "drift")
 val alpha = if (env.dark) 1f else 0.55f
 // بدون Surface يصبح لون النص الافتراضي أسود؛ نعطي المحتوى لون الخلفية المعاكس
 androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
 Box(modifier.fillMaxSize().background(base).drawBehind {
  val a = drift?.value ?: 0.8f
  val w = size.width; val h = size.height
  fun glow(c: Color, cx: Float, cy: Float, r: Float) = drawCircle(Brush.radialGradient(listOf(c, Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy))
  glow(BrandConfig.Violet.copy(alpha = 0.42f * alpha), w * (0.15f + 0.08f * cos(a)), h * (0.12f + 0.05f * sin(a)), w * 0.85f)
  glow(BrandConfig.Aqua.copy(alpha = 0.16f * alpha), w * (0.95f + 0.06f * sin(a * 1.3f)), h * (0.72f + 0.05f * cos(a)), w * 0.9f)
  glow(BrandConfig.Orchid.copy(alpha = 0.12f * alpha), w * (0.5f + 0.12f * cos(a * 0.7f)), h * (1.02f), w * 0.7f)
 }, content = content)
 }
}

/** سطح زجاجي: تعبئة شفافة وحد لامع خفيف. */
@Composable
fun Modifier.glass(shape: Shape = MaterialTheme.shapes.large, strong: Boolean = false): Modifier {
 val env = LocalMirsad.current
 val fill = if (env.dark) Color.White.copy(alpha = if (strong) 0.09f else 0.055f) else Color.White.copy(alpha = if (strong) 0.95f else 0.8f)
 val edge = if (env.dark) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.04f)))
 else Brush.linearGradient(listOf(BrandConfig.Violet.copy(alpha = 0.22f), BrandConfig.Violet.copy(alpha = 0.06f)))
 return this.clip(shape).background(fill).border(1.dp, edge, shape)
}

/** ضغطة تنضغط بنابض وتهتز خفيفاً: التفاعل الموحد لكل البطاقات والأزرار الكبيرة. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit): Modifier {
 val source = remember { MutableInteractionSource() }
 val pressed by source.collectIsPressedAsState()
 val reduce = LocalMirsad.current.reduceMotion
 val s = animateFloatAsState(if (pressed && !reduce) 0.965f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "press")
 val shine = animateFloatAsState(if (pressed) 0.10f else 0f, tween(if (pressed) 60 else 260), label = "shine")
 val haptic = LocalHapticFeedback.current
 return this.graphicsLayer { scaleX = s.value; scaleY = s.value }
  .drawWithContent { drawContent(); if (shine.value > 0f) drawRect(Color.White.copy(alpha = shine.value)) }
  .clickable(source, null, enabled = enabled, role = role) {
  if (!reduce) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
  onClick()
 }
}

enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING, WORKING }

/**
 * قلب «حضور»: كرة متوهجة بحلقة ألوان تدور، تتنفس وهي هادئة، تنبض مع الاستماع،
 * وتسرع حين يفكر أو ينفذ. الضغط يفتح الميكروفون.
 */
@Composable
fun PresenceOrb(state: OrbState, modifier: Modifier = Modifier, size: Dp = 220.dp, label: String, icon: ImageVector = MirsadIcons.Mic, onClick: () -> Unit) {
 val reduce = LocalMirsad.current.reduceMotion
 val inf = rememberInfiniteTransition(label = "orb")
 val speed = when (state) { OrbState.IDLE -> 16_000; OrbState.LISTENING -> 6_000; OrbState.SPEAKING -> 8_000; else -> 3_200 }
 val spin = inf.animateFloat(0f, 360f, infiniteRepeatable(tween(speed, easing = LinearEasing)), label = "spin")
 val breathe = inf.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(if (state == OrbState.LISTENING) 700 else 3_600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
 val ring = inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "ring")
 val glowAlpha by animateFloatAsState(when (state) { OrbState.IDLE -> 0.45f; OrbState.LISTENING -> 0.85f; else -> 0.7f }, tween(500), label = "glow")
 val core by animateColorAsState(when (state) { OrbState.LISTENING -> BrandConfig.OrbListen; OrbState.SPEAKING -> BrandConfig.OrbSpeak; OrbState.WORKING, OrbState.THINKING -> BrandConfig.OrbWork; else -> BrandConfig.OrbIdle }, tween(600), label = "core")
 Box(modifier.size(size).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
  Canvas(Modifier.matchParentSize()) {
   val r = this.size.minDimension / 2f
   val b = if (reduce) 1f else breathe.value
   rotate(if (reduce) 0f else spin.value) {
    drawCircle(Brush.sweepGradient(listOf(BrandConfig.Violet, BrandConfig.Aqua, BrandConfig.Orchid, BrandConfig.Violet)), r * 0.86f * b, alpha = glowAlpha * 0.55f)
   }
   if (state == OrbState.LISTENING && !reduce) {
    val ring = ring.value
    drawCircle(BrandConfig.Aqua, r * (0.82f + 0.18f * ring), alpha = (1f - ring) * 0.5f, style = Stroke(2.dp.toPx()))
    drawCircle(BrandConfig.Lilac, r * (0.82f + 0.18f * ((ring + 0.5f) % 1f)), alpha = (1f - (ring + 0.5f) % 1f) * 0.4f, style = Stroke(1.5.dp.toPx()))
   }
  }
  Box(
   Modifier.size(size * 0.74f).graphicsLayer { val b = if (reduce) 1f else breathe.value; scaleX = b; scaleY = b }.clip(CircleShape)
    .background(Brush.radialGradient(listOf(core.copy(alpha = 1f), BrandConfig.OrbDeep, BrandConfig.OrbDeepest), center = Offset.Unspecified))
    .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.05f))), CircleShape)
    .pressable(onClick = onClick),
   contentAlignment = Alignment.Center,
  ) {
   when (state) {
    OrbState.LISTENING, OrbState.SPEAKING -> VoiceBars(reduce, size)
    else -> Icon(icon, null, Modifier.size(size * 0.2f), tint = BrandConfig.Moon)
   }
  }
 }
}

@Composable
private fun VoiceBars(reduce: Boolean, orb: Dp) {
 // الأعمدة تتناسب مع الكرة، فلا تُقص في الصغيرة
 val unit = minOf(5.dp, orb * 0.034f)
 val inf = rememberInfiniteTransition(label = "bars")
 val colors = listOf(BrandConfig.Aqua, BrandConfig.Aqua, BrandConfig.Lilac, BrandConfig.Lilac, BrandConfig.Orchid, BrandConfig.Orchid, BrandConfig.Aqua)
 Row(horizontalArrangement = Arrangement.spacedBy(unit), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(minOf(44.dp, orb * 0.3f))) {
  colors.forEachIndexed { i, c ->
   val h = inf.animateFloat(0.3f, 1f, infiniteRepeatable(tween(520 + i * 70, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bar$i")
   Box(Modifier.width(unit).fillMaxHeight().graphicsLayer { scaleY = if (reduce) 0.6f else h.value }.clip(RoundedCornerShape(3.dp)).background(c))
  }
 }
}

data class DockItem(val icon: ImageVector, val label: String, val selected: Boolean, val onClick: () -> Unit)

/** شريط تنقل زجاجي عائم بحبة مضيئة تنزلق للتبويب المختار. */
@Composable
fun GlassDock(items: List<DockItem>, modifier: Modifier = Modifier) = CappedFont {
 val dark = LocalMirsad.current.dark
 Row(
  modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp).glass(RoundedCornerShape(28.dp), strong = true).padding(7.dp),
  horizontalArrangement = Arrangement.spacedBy(4.dp),
 ) {
  items.forEach { item ->
   val bg by animateColorAsState(if (item.selected) (if (dark) BrandConfig.Moon else BrandConfig.Ink) else Color.Transparent, tween(260), label = "dock")
   val fg by animateColorAsState(if (item.selected) (if (dark) BrandConfig.Night else BrandConfig.Moon) else MaterialTheme.colorScheme.onSurfaceVariant, tween(260), label = "dockfg")
   Column(
    Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(20.dp)).background(bg).pressable(role = Role.Tab, onClick = item.onClick).padding(vertical = 7.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
   ) {
    Icon(item.icon, null, Modifier.size(20.dp), tint = fg)
    Text(item.label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
   }
  }
 }
}

/** حبة حالة صغيرة بنقطة ملونة، تنبض حين تكون حية. */
@Composable
fun LivePill(text: String, live: Boolean, color: Color = BrandConfig.Aqua, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
 val reduce = LocalMirsad.current.reduceMotion
 val pulse = rememberInfiniteTransition(label = "pill").animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
 Row(
  modifier.heightIn(min = 36.dp).glass(RoundedCornerShape(50)).then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier).padding(horizontal = 12.dp, vertical = 8.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
 ) {
  Box(Modifier.size(8.dp).drawBehind { drawCircle(color.copy(alpha = if (live && !reduce) pulse.value else 1f)) })
  Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
 }
}

/** مجموعة اختيار مقسّمة بحبة متحركة، للتبويبات الصغيرة والأوضاع. */
@Composable
fun SegmentedTabs(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) = CappedFont {
 val dark = LocalMirsad.current.dark
 Row(modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
  options.forEachIndexed { i, label ->
   val on = i == selected
   val bg by animateColorAsState(if (on) (if (dark) BrandConfig.Moon else BrandConfig.Ink) else Color.Transparent, tween(240), label = "seg")
   val fg by animateColorAsState(if (on) (if (dark) BrandConfig.Night else BrandConfig.Moon) else MaterialTheme.colorScheme.onSurfaceVariant, tween(240), label = "segfg")
   Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(bg).pressable(role = Role.Tab) { onSelect(i) }, contentAlignment = Alignment.Center) {
    Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
   }
  }
 }
}

/** يحد تكبير الخط عند 1.3 لعناصر مضغوطة كالشريط والتبويبات، ويترك باقي الشاشة تكبر كما يريد المستخدم. */
@Composable
fun CappedFont(max: Float = 1.3f, content: @Composable () -> Unit) {
 val d = androidx.compose.ui.platform.LocalDensity.current
 androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale.coerceAtMost(max)), content = content)
}

/**
 * الزر الرئيسي بهوية «حضور»: تدرج بنفسجي يلمع، ينضغط بنابض ويهتز خفيفاً، ويخفت حين يتعطل.
 * زر واحد فقط في كل شاشة.
 */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
 val shape = RoundedCornerShape(18.dp)
 // تباين النص الفاتح على التدرج ≥ 4.5:1
 val fill = Brush.linearGradient(listOf(BrandConfig.ActionStart, BrandConfig.ActionEnd))
 Row(
  modifier.heightIn(min = 54.dp).clip(shape).background(if (enabled) fill else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.08f))))
   .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.05f))), shape)
   .pressable(enabled = enabled && !busy, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
  horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
 ) {
  val fg = if (enabled) BrandConfig.Moon else MaterialTheme.colorScheme.onSurfaceVariant
  if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = fg, strokeWidth = 2.dp)
  else if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = fg)
  if (busy || icon != null) Spacer(Modifier.width(10.dp))
  Text(text, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
 }
}
