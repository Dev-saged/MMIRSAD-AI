package ai.mirsad

import ai.mirsad.ui.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

/**
 * بطاقة الإصدار الجديد: إطار متوهج يدور ببطء، أبرز الإضافات، تقدّم التنزيل في الخلفية،
 * ثم «ثبّت الآن» أو «لاحقاً». تختفي الحركة عند تفعيل تقليل الحركة.
 */
@Composable
fun UpdateCard(state: UpdateState, onDownload: () -> Unit, onInstall: () -> Unit, onLater: () -> Unit) {
 val (version, highlights) = when (state) {
  is UpdateState.Available -> state.version to state.highlights
  is UpdateState.Downloading -> state.version to state.highlights
  is UpdateState.Ready -> state.version to state.highlights
  UpdateState.Installing -> "" to emptyList()
  else -> return
 }
 val cs = MaterialTheme.colorScheme
 val still = LocalMirsad.current.reduceMotion
 val shift by rememberInfiniteTransition(label = "glow").animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Reverse), label = "shift")
 val p = if (still) 0.5f else shift
 val glow = Brush.linearGradient(listOf(cs.primary, cs.tertiary, cs.secondary, cs.primary), start = Offset(0f, 600f * p), end = Offset(900f, 600f * (1 - p)))
 Surface(
  shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainerHigh,
  modifier = Modifier.fillMaxWidth().border(1.5.dp, glow, MaterialTheme.shapes.extraLarge).animateContentSize(),
 ) {
  Box(Modifier.background(Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.10f), cs.surfaceContainerHigh)))) {
   Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
     IconBadge(MirsadIcons.Sparkle, Tone.GOOD, 40)
     Column(Modifier.padding(start = 12.dp).weight(1f)) {
      Text(t("إصدار جديد", "New release"), style = MaterialTheme.typography.labelLarge, color = cs.primary)
      Text(if (version.isNotBlank()) "MIRSAD AI " + ltr("v$version") else t("يُثبّت التحديث", "Installing the update"), style = MaterialTheme.typography.titleLarge)
     }
    }
    highlights.forEach { h ->
     Row(verticalAlignment = Alignment.Top) {
      Icon(MirsadIcons.Check, null, Modifier.size(18.dp).padding(top = 2.dp), tint = cs.primary)
      Text(h, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
     }
    }
    when (state) {
     is UpdateState.Downloading -> {
      val f = if (state.total > 0) state.done.toFloat() / state.total else 0f
      if (state.total > 0) LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
      Text(t("يُنزّل في الخلفية ", "Downloading in the background ") + ltr(if (state.total > 0) "${(f * 100).toInt()}%" else "${state.done / 1_048_576} MB") + t(" — يمكنك متابعة عملك", " — keep working"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
     }
     UpdateState.Installing -> LinearProgressIndicator(Modifier.fillMaxWidth())
     else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (state is UpdateState.Ready) Button(onClick = onInstall, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Download, null); Spacer(Modifier.width(6.dp)); Text(t("ثبّت الآن", "Install now")) }
      else Button(onClick = onDownload, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Download, null); Spacer(Modifier.width(6.dp)); Text(t("نزّل التحديث", "Download")) }
      TextButton(onClick = onLater, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("لاحقاً", "Later")) }
     }
    }
    if (state is UpdateState.Ready) Text(t("نزل وتحقق توقيعه. ثبّته متى شئت، ويُحذف الملف بعد التثبيت.", "Downloaded and signature-verified. Install whenever you like; the file is deleted afterwards."), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
   }
  }
 }
}
