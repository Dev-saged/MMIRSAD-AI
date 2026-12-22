package ai.mirsad

import ai.mirsad.ui.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * بطاقة التحديث بهوية «حضور»: حلقة تقدم حية، أبرز ما في الإصدار، وزر واحد يتغير مع الحالة.
 * التنزيل يعمل في الخلفية ويكمل بعد الانقطاع؛ الحركة تتوقف مع تقليل الحركة.
 */
@Composable
fun UpdateCard(state: UpdateState, onDownload: () -> Unit, onInstall: () -> Unit, onLater: () -> Unit, onPause: () -> Unit = {}) {
 val (version, highlights) = when (state) {
  is UpdateState.Available -> state.version to state.highlights
  is UpdateState.Downloading -> state.version to state.highlights
  is UpdateState.Ready -> state.version to state.highlights
  UpdateState.Installing -> "" to emptyList()
  else -> return
 }
 val cs = MaterialTheme.colorScheme
 val still = LocalMirsad.current.reduceMotion
 val spin by rememberInfiniteTransition(label = "ring").animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "spin")
 val target = when (state) {
  is UpdateState.Downloading -> if (state.total > 0) (state.done.toFloat() / state.total).coerceIn(0f, 1f) else -1f
  is UpdateState.Ready -> 1f
  UpdateState.Installing -> -1f
  else -> 0f
 }
 val progress by animateFloatAsState(target.coerceAtLeast(0f), spring(stiffness = 120f), label = "p")
 var more by remember { mutableStateOf(false) }
 Column(Modifier.fillMaxWidth().glass(strong = true).padding(18.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
    val track = cs.onSurface.copy(alpha = 0.10f)
    val ring = Brush.sweepGradient(listOf(BrandConfig.Violet, BrandConfig.Lilac, BrandConfig.Aqua, BrandConfig.Violet))
    Canvas(Modifier.fillMaxSize()) {
     val w = 6.dp.toPx()
     drawArc(track, 0f, 360f, false, style = Stroke(w))
     if (target < 0f) drawArc(ring, if (still) -90f else spin - 90f, 90f, false, style = Stroke(w, cap = StrokeCap.Round))
     else drawArc(ring, -90f, 360f * progress, false, style = Stroke(w, cap = StrokeCap.Round))
    }
    AnimatedContent(state is UpdateState.Ready, label = "c") { ready ->
     if (ready) Icon(MirsadIcons.Check, null, Modifier.size(26.dp), tint = BrandConfig.Aqua)
     else if (target > 0f) Text(ltr("${(progress * 100).toInt()}%"), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
     else Icon(MirsadIcons.Download, null, Modifier.size(24.dp), tint = cs.primary)
    }
   }
   Column(Modifier.padding(start = 14.dp).weight(1f)) {
    Text(when (state) {
     is UpdateState.Ready -> t("جاهز للتثبيت", "Ready to install")
     is UpdateState.Downloading -> t("يُنزَّل في الخلفية", "Downloading in the background")
     UpdateState.Installing -> t("يُثبَّت الآن", "Installing")
     else -> t("إصدار جديد", "New release")
    }, style = MaterialTheme.typography.labelLarge, color = BrandConfig.Lilac)
    Text(if (version.isNotBlank()) "MIRSAD AI " + ltr("v$version") else t("التحديث", "The update"), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val sub = when (state) {
     is UpdateState.Downloading -> ltr("${state.done / 1_048_576}" + (if (state.total > 0) " / ${state.total / 1_048_576}" else "") + " MB") + t(" · يكمل وحده إن انقطع الإنترنت", " · resumes on its own if the connection drops")
     is UpdateState.Available -> if (state.resumeFrom > 0) t("نزل منه ", "Already have ") + ltr("${state.resumeFrom / 1_048_576} MB") + t("، يكمل من حيث توقف", ", resumes where it stopped") else null
     is UpdateState.Ready -> t("نزل وتحقق توقيعه. يُحذف الملف بعد التثبيت.", "Downloaded and signature-verified. The file is removed after installing.")
     else -> null
    }
    sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
   }
  }
  val shown = if (more) highlights else highlights.take(3)
  shown.forEach { h ->
   Row(verticalAlignment = Alignment.Top) {
    Icon(MirsadIcons.Check, null, Modifier.size(18.dp).padding(top = 2.dp), tint = BrandConfig.Aqua)
    Text(h, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
   }
  }
  if (highlights.size > 3) TextButton(onClick = { more = !more }, modifier = Modifier.heightIn(min = 44.dp)) { Text(if (more) t("أقل", "Less") else t("كل ما فيه", "Everything in it") + " (" + ltr("${highlights.size}") + ")") }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
   when (state) {
    is UpdateState.Ready -> Button(onClick = onInstall, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(t("ثبّت الآن", "Install now")) }
    is UpdateState.Downloading -> OutlinedButton(onClick = onPause, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(t("أوقف مؤقتاً", "Pause")) }
    is UpdateState.Available -> Button(onClick = onDownload, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
     Icon(MirsadIcons.Download, null); Spacer(Modifier.width(8.dp)); Text(if (state.resumeFrom > 0) t("أكمل التنزيل", "Resume download") else t("حدّث", "Update"))
    }
    else -> Unit
   }
   if (state !is UpdateState.Downloading && state != UpdateState.Installing) TextButton(onClick = onLater, modifier = Modifier.heightIn(min = 52.dp)) { Text(t("لاحقاً", "Later")) }
  }
 }
}
