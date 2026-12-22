package ai.mirsad.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** مزاج الشخصية يعكس حالة الوكيل الفعلية. */
enum class MascotMood { IDLE, LISTENING, THINKING, WORKING, HAPPY, WORRIED, SLEEPING }

private val HeadTop = BrandConfig.MascotHead
private val VisorTop = BrandConfig.MascotVisorTop
private val VisorBottom = BrandConfig.MascotVisorBottom
private val Cheek = BrandConfig.MascotCheek

/**
 * شخصية مرصاد المرسومة متجهياً: تتنفس، ترمش، تتبع الإصبع بعينيها،
 * وتقفز عند اللمس، وتتغير ملامحها مع حالة المهمة.
 */
@Composable
fun Mascot(mood: MascotMood, modifier: Modifier = Modifier, label: String = "", onTap: (() -> Unit)? = null) {
 val still = LocalMirsad.current.reduceMotion
 val inf = rememberInfiniteTransition(label = "mascot")
 val bob by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob")
 val blink by inf.animateFloat(1f, 1f, infiniteRepeatable(keyframes {
  durationMillis = 4600
  1f at 0; 1f at 4300; 0.08f at 4400; 1f at 4520
 }), label = "blink")
 val pulse by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
 val spin by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "spin")
 var target by remember { mutableStateOf(Offset.Zero) }
 val look by animateOffsetAsState(target, spring(dampingRatio = 0.6f, stiffness = 120f), label = "look")
 val bounce = remember { Animatable(1f) }
 val scope = rememberCoroutineScope()

 Canvas(
  modifier
   .semantics { contentDescription = label }
   .pointerInput(Unit) {
    detectTapGestures(
     onPress = { p ->
      target = Offset(((p.x / size.width) - 0.5f) * 2f, ((p.y / size.height) - 0.5f) * 2f)
      tryAwaitRelease(); target = Offset.Zero
     },
     onTap = {
      scope.launch { bounce.animateTo(1.1f, spring(stiffness = 900f)); bounce.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 300f)) }
      onTap?.invoke()
     },
    )
   }
   .pointerInput(Unit) {
    detectDragGestures(onDragEnd = { target = Offset.Zero }, onDragCancel = { target = Offset.Zero }) { change, _ ->
     target = Offset(((change.position.x / size.width) - 0.5f) * 2f, ((change.position.y / size.height) - 0.5f) * 2f)
    }
   }
 ) {
  val s = size.minDimension / 200f
  val dx = (size.width - 200f * s) / 2f
  val dy = (size.height - 200f * s) / 2f
  val b = if (still) 0f else bob
  val p = if (still) 0.5f else pulse
  val k = if (still || mood == MascotMood.SLEEPING) 1f else blink
  val lx = look.x.coerceIn(-1f, 1f); val ly = look.y.coerceIn(-1f, 1f)
  withTransform({ translate(dx, dy); scale(s, s, pivot = Offset.Zero) }) {
   drawOval(BrandConfig.Navy.copy(alpha = 0.10f + 0.04f * (1 - b)), topLeft = Offset(64f + 6f * b, 178f), size = Size(72f - 12f * b, 10f))
   withTransform({ translate(0f, -6f * b); scale(bounce.value, bounce.value, pivot = Offset(100f, 110f)) }) {
    body(mood, p, k, if (still) 0f else spin, lx, ly)
   }
  }
 }
}

private fun DrawScope.body(mood: MascotMood, p: Float, k: Float, spin: Float, lx: Float, ly: Float) {
 val glowAlpha = when (mood) { MascotMood.LISTENING -> 0.30f + 0.25f * p; MascotMood.THINKING, MascotMood.WORKING -> 0.28f; MascotMood.SLEEPING -> 0.08f; else -> 0.2f }
 drawCircle(Brush.radialGradient(listOf(BrandConfig.Sky.copy(alpha = glowAlpha), Color.Transparent), center = Offset(100f, 102f), radius = 96f), 96f, Offset(100f, 102f))

 // الهوائي: يومض ذهبياً أو سماوياً عند التفكير
 drawLine(BrandConfig.Gold, Offset(100f, 46f), Offset(100f, 28f), 4f, StrokeCap.Round)
 val bulb = if (mood == MascotMood.THINKING || mood == MascotMood.WORKING) lerpColor(BrandConfig.Gold, BrandConfig.Sky, p) else BrandConfig.Gold
 drawCircle(bulb, 7f, Offset(100f, 24f))
 drawCircle(BrandConfig.WarmWhite.copy(alpha = 0.8f), 2.6f, Offset(98.5f, 22.5f))
 if (mood == MascotMood.THINKING) {
  val a = spin * 2 * PI
  drawCircle(BrandConfig.Sky, 2.6f, Offset(100f + 13f * cos(a).toFloat(), 24f + 13f * sin(a).toFloat()))
 }

 // الأذنان: موجات صوت عند الاستماع
 for (x in listOf(22f, 158f)) {
  drawRoundRect(BrandConfig.Midnight, Offset(x, 84f), Size(20f, 40f), CornerRadius(10f))
  val earAlpha = if (mood == MascotMood.LISTENING) 0.55f + 0.45f * p else if (mood == MascotMood.SLEEPING) 0.35f else 0.85f
  drawRoundRect(BrandConfig.Sky.copy(alpha = earAlpha), Offset(x + 5f, 94f), Size(10f, 20f), CornerRadius(5f))
 }
 if (mood == MascotMood.LISTENING) {
  for (i in 0..1) {
   val r = 14f + i * 9f + p * 4f
   val al = (0.55f - i * 0.2f) * (1 - p * 0.4f)
   drawArc(BrandConfig.Sky.copy(alpha = al), 120f, 120f, false, Offset(22f - r, 104f - r), Size(r * 2, r * 2), style = Stroke(3f, cap = StrokeCap.Round))
   drawArc(BrandConfig.Sky.copy(alpha = al), -60f, 120f, false, Offset(178f - r, 104f - r), Size(r * 2, r * 2), style = Stroke(3f, cap = StrokeCap.Round))
  }
 }

 // الرأس والقناع
 drawRoundRect(Brush.verticalGradient(listOf(HeadTop, BrandConfig.Navy), 44f, 156f), Offset(36f, 44f), Size(128f, 112f), CornerRadius(44f))
 drawRoundRect(BrandConfig.Gold, Offset(36f, 44f), Size(128f, 112f), CornerRadius(44f), style = Stroke(3f))
 drawRoundRect(Brush.verticalGradient(listOf(VisorTop, VisorBottom), 64f, 134f), Offset(50f, 64f), Size(100f, 70f), CornerRadius(30f))
 drawPath(Path().apply { moveTo(60f, 74f); quadraticTo(80f, 66f, 104f, 68f) }, BrandConfig.WarmWhite.copy(alpha = 0.16f), style = Stroke(4f, cap = StrokeCap.Round))

 // أقواس الرصد: تنقبض أثناء العمل كأنها تمسح
 val inset = if (mood == MascotMood.WORKING) 3f * p else 0f
 val bracket = Path().apply {
  moveTo(58f + inset, 80f + inset); lineTo(58f + inset, 72f + inset); lineTo(66f + inset, 72f + inset)
  moveTo(142f - inset, 80f + inset); lineTo(142f - inset, 72f + inset); lineTo(134f - inset, 72f + inset)
  moveTo(58f + inset, 118f - inset); lineTo(58f + inset, 126f - inset); lineTo(66f + inset, 126f - inset)
  moveTo(142f - inset, 118f - inset); lineTo(142f - inset, 126f - inset); lineTo(134f - inset, 126f - inset)
 }
 drawPath(bracket, BrandConfig.Gold.copy(alpha = 0.9f), style = Stroke(2.4f, cap = StrokeCap.Round))

 eyes(mood, k, lx, ly)
 mouth(mood, p, spin)
 if (mood != MascotMood.SLEEPING) {
  drawOval(Cheek.copy(alpha = if (mood == MascotMood.HAPPY) 0.55f else 0.32f), Offset(60f, 115f), Size(12f, 7f))
  drawOval(Cheek.copy(alpha = if (mood == MascotMood.HAPPY) 0.55f else 0.32f), Offset(128f, 115f), Size(12f, 7f))
 }
}

private fun DrawScope.eyes(mood: MascotMood, k: Float, lx: Float, ly: Float) {
 val glow = BrandConfig.EyeGlow
 val ox = lx * 5f; val oy = ly * 4f
 when (mood) {
  MascotMood.HAPPY -> for (cx in listOf(80f, 120f)) {
   drawPath(Path().apply { moveTo(cx - 9f, 102f); quadraticTo(cx, 86f, cx + 9f, 102f) }, glow, style = Stroke(5f, cap = StrokeCap.Round))
  }
  MascotMood.SLEEPING -> for (cx in listOf(80f, 120f)) {
   drawPath(Path().apply { moveTo(cx - 8f, 99f); quadraticTo(cx, 104f, cx + 8f, 99f) }, glow.copy(alpha = 0.7f), style = Stroke(4f, cap = StrokeCap.Round))
  }
  else -> {
   val (w, h) = when (mood) { MascotMood.LISTENING -> 18f to 29f; MascotMood.WORKING -> 17f to 18f; MascotMood.THINKING -> 14f to 22f; MascotMood.WORRIED -> 14f to 20f; else -> 16f to 26f }
   val tx = if (mood == MascotMood.THINKING) 5f else ox
   val ty = if (mood == MascotMood.THINKING) -6f else oy
   for (cx in listOf(80f, 120f)) {
    val eh = (h * k).coerceAtLeast(2.5f)
    drawRoundRect(glow, Offset(cx - w / 2 + tx, 99f - eh / 2 + ty), Size(w, eh), CornerRadius(w / 2))
    if (k > 0.5f) drawCircle(Color.White, 2.8f, Offset(cx + w / 4 + tx, 99f - eh / 3 + ty))
   }
   if (mood == MascotMood.WORRIED) {
    drawLine(glow, Offset(72f, 84f), Offset(86f, 80f), 3f, StrokeCap.Round)
    drawLine(glow, Offset(128f, 84f), Offset(114f, 80f), 3f, StrokeCap.Round)
   }
  }
 }
}

private fun DrawScope.mouth(mood: MascotMood, p: Float, spin: Float) {
 val glow = BrandConfig.EyeGlow
 when (mood) {
  MascotMood.THINKING -> for (i in 0..2) {
   val phase = ((spin * 3f) - i).let { it - kotlin.math.floor(it) }
   drawCircle(glow.copy(alpha = 0.35f + 0.65f * (1 - phase)), 2.6f, Offset(91f + i * 9f, 123f))
  }
  MascotMood.LISTENING -> drawOval(glow, Offset(95f, 118f - p * 1.5f), Size(10f, 7f + p * 3f), style = Stroke(3f))
  MascotMood.WORKING -> drawLine(glow, Offset(93f, 123f), Offset(107f, 123f), 3.5f, StrokeCap.Round)
  MascotMood.WORRIED -> drawPath(Path().apply { moveTo(91f, 126f); quadraticTo(100f, 119f, 109f, 126f) }, glow, style = Stroke(3.5f, cap = StrokeCap.Round))
  MascotMood.HAPPY -> drawPath(Path().apply { moveTo(87f, 119f); quadraticTo(100f, 132f, 113f, 119f) }, glow, style = Stroke(4f, cap = StrokeCap.Round))
  MascotMood.SLEEPING -> drawCircle(glow.copy(alpha = 0.6f), 2.5f, Offset(100f, 123f))
  MascotMood.IDLE -> drawPath(Path().apply { moveTo(90f, 121f); quadraticTo(100f, 128f, 110f, 121f) }, glow, style = Stroke(3.5f, cap = StrokeCap.Round))
 }
}

private fun lerpColor(a: Color, b: Color, f: Float) = Color(
 a.red + (b.red - a.red) * f, a.green + (b.green - a.green) * f, a.blue + (b.blue - a.blue) * f, a.alpha + (b.alpha - a.alpha) * f,
)
