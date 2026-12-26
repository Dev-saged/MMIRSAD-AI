package ai.mirsad.feature.home

import ai.mirsad.ui.BrandConfig
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.glass
import ai.mirsad.ui.motion.entrance
import ai.mirsad.ui.pressable
import ai.mirsad.ui.t
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** سؤال مرصاد حين ينقص الأمر شيء. جوابه بالضغط على خيار أو بالكلام أو بالكتابة. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionCard(ask: String, options: List<String>, modifier: Modifier = Modifier, onDismiss: () -> Unit, onPick: (String) -> Unit) {
 Column(modifier.entrance().fillMaxWidth().glass(MaterialTheme.shapes.large, strong = true).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   Text(ask, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
   IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) { Icon(MirsadIcons.Close, t("اترك الأمر", "Drop it"), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
  }
  if (options.isEmpty()) Text(t("قل الجواب أو اكتبه.", "Say the answer or type it."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  else FlowRow(Modifier.padding(end = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
   options.forEach { o ->
    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(BrandConfig.Lilac.copy(alpha = 0.18f)).pressable { onPick(o) }.padding(horizontal = 18.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
     Text(o, style = MaterialTheme.typography.labelLarge)
    }
   }
  }
 }
}
