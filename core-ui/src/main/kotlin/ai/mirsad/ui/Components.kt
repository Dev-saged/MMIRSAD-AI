package ai.mirsad.ui

import ai.mirsad.ui.motion.softColor
import ai.mirsad.ui.motion.entrance
import ai.mirsad.ui.motion.smoothSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** يعزل الأرقام والنصوص اللاتينية داخل جملة عربية. */
fun ltr(text: String) = "\u2066$text\u2069"

enum class Tone { NEUTRAL, GOOD, WARN, BAD, INFO }

@Composable
fun toneColors(tone: Tone): Pair<Color, Color> {
 val c = MaterialTheme.colorScheme
 val dark = LocalMirsad.current.dark
 return when (tone) {
  Tone.NEUTRAL -> c.surfaceVariant to c.onSurfaceVariant
  Tone.GOOD -> (if (dark) BrandConfig.GoodSoftDark else BrandConfig.GoodSoftLight) to (if (dark) BrandConfig.SuccessDark else BrandConfig.Success)
  Tone.WARN -> c.secondaryContainer to c.onSecondaryContainer
  Tone.BAD -> (if (dark) BrandConfig.BadSoftDark else BrandConfig.BadSoftLight) to c.error
  Tone.INFO -> c.tertiaryContainer to c.onTertiaryContainer
 }
}

@Composable
fun StatusChip(text: String, icon: ImageVector? = null, tone: Tone = Tone.NEUTRAL, modifier: Modifier = Modifier) {
 val (bg, fg) = toneColors(tone).let { (b, f) -> softColor(b) to softColor(f) }
 Row(
  modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 6.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
 ) {
  if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = fg)
  Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
 }
}

@Composable
fun SectionCard(title: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
 Column(modifier.entrance().fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  if (title != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   if (icon != null) IconBadge(icon)
   Text(title, style = MaterialTheme.typography.titleMedium)
  }
  content()
 }
}

@Composable
fun IconBadge(icon: ImageVector, tone: Tone = Tone.INFO, size: Int = 34) {
 val (bg, fg) = toneColors(tone).let { (b, f) -> softColor(b) to softColor(f) }
 Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
  Icon(icon, null, Modifier.size((size * 0.55f).dp), tint = fg)
 }
}

/** صف قابل للنقر بارتفاع لمس لا يقل عن 48dp. */
@Composable
fun NavRow(title: String, subtitle: String? = null, icon: ImageVector? = null, tone: Tone = Tone.INFO, onClick: () -> Unit) {
 Row(
  Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.medium)
   .pressable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
 ) {
  if (icon != null) IconBadge(icon, tone)
  Column(Modifier.weight(1f)) {
   Text(title, style = MaterialTheme.typography.titleSmall)
   if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  Icon(MirsadIcons.Forward, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
 }
}

@Composable
fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, enabled: Boolean = true, help: String? = null, onChange: (Boolean) -> Unit) {
 Row(
  Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(MaterialTheme.shapes.medium)
   .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.padding(horizontal = 6.dp, vertical = 6.dp),
  verticalAlignment = Alignment.CenterVertically,
 ) {
  Column(Modifier.weight(1f)) {
   Text(title, style = MaterialTheme.typography.titleSmall)
   if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  if (help != null) HelpButton(title, help) else Spacer(Modifier.width(12.dp))
  Switch(checked, onChange, enabled = enabled)
 }
}

/** عنوان نظيف؛ الشرح [subtitle] يختبئ خلف زر «؟» ويظهر في ورقة سفلية عند الطلب. */
@Composable
fun ScreenHeader(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
 Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
  if (onBack != null) IconButton(onClick = onBack) { Icon(MirsadIcons.Back, t("رجوع", "Back")) }
  Column(Modifier.weight(1f).padding(horizontal = if (onBack == null) 4.dp else 0.dp)) {
   Text(title, style = MaterialTheme.typography.headlineMedium)
  }
  action?.invoke()
  if (subtitle != null) HelpButton(title, subtitle)
 }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String) {
 Column(Modifier.entrance().fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
  IconBadge(icon, Tone.NEUTRAL, 56)
  Text(title, style = MaterialTheme.typography.titleMedium)
  Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
 }
}

/** زر «؟» يفتح شرحاً قصيراً، فلا يزاحم الشرح ما يحتاجه المستخدم فعلاً. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpButton(title: String, body: String) {
 var open by rememberSaveable(title) { mutableStateOf(false) }
 IconButton(onClick = { open = true }) { Icon(MirsadIcons.Info, t("شرح: ", "About: ") + title, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
 if (open) ModalBottomSheet(onDismissRequest = { open = false }, containerColor = MaterialTheme.colorScheme.surface) {
  Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
   Text(title, style = MaterialTheme.typography.titleLarge)
   Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
 }
}

/** ما هو ثانوي: سطر واحد بقيمته الحالية، ينفتح مكانه عند الحاجة. */
@Composable
fun MoreSection(title: String, value: String? = null, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
 var open by rememberSaveable(title) { mutableStateOf(false) }
 val turn by animateFloatAsState(if (open) 90f else 0f, if (LocalMirsad.current.reduceMotion) snap() else spring(dampingRatio = 0.8f), label = "more")
 Column(Modifier.entrance().fillMaxWidth().glass().smoothSize().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.medium).pressable { open = !open }.padding(horizontal = 6.dp),
   verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
   if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
   Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
   if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
   Icon(MirsadIcons.Forward, if (open) t("إغلاق", "Close") else t("فتح", "Open"), Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  if (open) Column(Modifier.padding(start = 6.dp, end = 6.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
 }
}

data class Tile(val label: String, val icon: ImageVector, val open: () -> Unit)

/** أبواب ثانوية متجاورة، اثنان في كل صف، وواحد مع الخط الكبير كي لا تنكسر الكلمات. */
@Composable
fun TileGrid(tiles: List<Tile>) {
 val columns = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f) 1 else 2
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
  tiles.chunked(columns).forEach { pair ->
   Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    pair.forEach { tile ->
     Row(Modifier.weight(1f).fillMaxHeight().heightIn(min = 56.dp).entrance().glass(MaterialTheme.shapes.medium).pressable(onClick = tile.open).padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(tile.icon, null, Modifier.size(20.dp), tint = BrandConfig.Lilac)
      Text(tile.label, style = MaterialTheme.typography.labelLarge)
     }
    }
    if (pair.size < columns) Spacer(Modifier.weight(1f))
   }
  }
 }
}
