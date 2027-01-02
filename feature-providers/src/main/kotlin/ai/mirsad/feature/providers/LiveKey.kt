package ai.mirsad.feature.providers

import ai.mirsad.ai.FreeProvider
import ai.mirsad.ai.LiveKeys
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ui.*
import ai.mirsad.ui.motion.Reveal
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.placed
import ai.mirsad.ui.motion.smoothSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** حالة ربط الصوت اللحظي: ما يجري، وعدد المفاتيح المربوطة لكل مزود. */
data class LiveKeyState(
 val kind: ProviderKind? = null,
 val busy: Boolean = false,
 val message: String? = null,
 val ok: Boolean = false,
 val keys: Map<ProviderKind, Int> = emptyMap(),
) {
 val ready get() = keys.values.any { it > 0 }
}

/**
 * ربط الصوت اللحظي: يشرح بالضبط أين تضغط لتحصل على مفتاح مجاني، يلتقطه من الحافظة، يجرّب الصوت الحي فعلاً،
 * ثم يبدأ الحديث. أكثر من مفتاح مسموح، وكلها تعمل معاً.
 */
@Composable
fun LiveKeyScreen(
 state: LiveKeyState,
 detected: FreeProvider?,
 onOpenPage: (FreeProvider) -> Unit,
 onPasteDetected: () -> Unit,
 onKey: (FreeProvider, String) -> Unit,
 onStart: () -> Unit,
 onSkip: (() -> Unit)?,
 onBack: (() -> Unit)? = null,
) {
 val gemini = LiveKeys.of(ProviderKind.GEMINI)!!
 var showOpenAi by remember { mutableStateOf((state.keys[ProviderKind.OPENAI] ?: 0) > 0) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
  onBack?.let { back -> item { ScreenHeader(t("الصوت الحي", "Live voice"), onBack = back) } }
  item(key = "hero") { Hero(state) }
  detected?.let { fp ->
   item(key = "detected") {
    Surface(placed(), color = MaterialTheme.colorScheme.primary, shape = MaterialTheme.shapes.large) {
     Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(MirsadIcons.Sparkle, null, tint = MaterialTheme.colorScheme.onPrimary)
      Text(t("وجدت مفتاح ${fp.kind.label} منسوخاً", "Found a copied ${fp.kind.label} key"), Modifier.weight(1f).padding(horizontal = 10.dp),
       color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleSmall)
      FilledTonalButton(onClick = onPasteDetected, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("اربطه الآن", "Connect it")) }
     }
    }
   }
  }
  if (state.message != null) item(key = "status") { Box(placed()) { Status(state) } }
  if (state.ok || state.ready) item(key = "start") {
   Column(placed(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.extraLarge) {
     Icon(MirsadIcons.Mic, null); Spacer(Modifier.width(8.dp)); Text(t("ابدأ الحديث الآن", "Start talking now"), style = MaterialTheme.typography.titleMedium)
    }
    Text(t("أو نادِه باسمه من أي مكان", "Or call it by name from anywhere"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  item(key = "gemini") {
   KeyCard(gemini, t("Google Gemini Live", "Google Gemini Live"), t("مجاني · الأقوى للعربية", "Free · strongest for Arabic"), state.keys[ProviderKind.GEMINI] ?: 0, state.busy, open = !state.ready,
    steps = listOf(
     t("افتح صفحة المفتاح في Google AI Studio", "Open the key page in Google AI Studio"),
     t("سجّل بحساب Google، ثم اضغط «Create API key»", "Sign in with Google, then tap “Create API key”"),
     t("انسخ المفتاح وارجع لمرصاد — يلتقطه وحده", "Copy the key and come back — Mirsad picks it up"),
    ), onOpenPage = { onOpenPage(gemini) }, onKey = { onKey(gemini, it) })
  }
  item(key = "openai-toggle") {
   TextButton(onClick = { showOpenAi = !showOpenAi }, modifier = placed().fillMaxWidth().heightIn(min = 48.dp)) {
    Text(if (showOpenAi) t("إخفاء OpenAI", "Hide OpenAI") else t("عندي مفتاح OpenAI (مدفوع)", "I have an OpenAI key (paid)"))
   }
  }
  if (showOpenAi) item(key = "openai") {
   KeyCard(LiveKeys.openAi, "OpenAI Realtime", t("مدفوع بالدقيقة · صوت قوي جداً", "Paid per minute · very strong voice"), state.keys[ProviderKind.OPENAI] ?: 0, state.busy, open = true,
    steps = listOf(
     t("افتح صفحة المفاتيح في OpenAI", "Open the keys page at OpenAI"),
     t("اضغط «Create new secret key» وانسخه", "Tap “Create new secret key” and copy it"),
     t("الصقه هنا؛ يحتاج رصيداً في حسابك", "Paste it here; your account needs credit"),
    ), onOpenPage = { onOpenPage(LiveKeys.openAi) }, onKey = { onKey(LiveKeys.openAi, it) })
  }
  item(key = "safety") {
   Row(placed().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
    Icon(MirsadIcons.Lock, null, Modifier.size(18.dp).padding(top = 2.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(t("المفتاح يُحفظ مشفراً على هاتفك فقط، ولا يظهر في أي سجل. لا تشاركه مع أحد.", "Your key is stored encrypted on this phone only and never logged. Don't share it."),
     Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  onSkip?.let { skip ->
   item(key = "skip") {
    TextButton(onClick = skip, modifier = placed().fillMaxWidth().heightIn(min = 48.dp)) {
     Text(t("لاحقاً — أكمل بالتشغيل المحلي", "Later — continue on-device"), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
   }
  }
 }
}

@Composable
private fun Hero(state: LiveKeyState) {
 Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
  PresenceOrb(if (state.busy) OrbState.THINKING else if (state.ok || state.ready) OrbState.SPEAKING else OrbState.LISTENING, size = 112.dp, label = t("مرصاد", "Mirsad")) {}
  Text(t("خلّي مرصاد يفهمك فوراً", "Let Mirsad understand you instantly"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
   color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
  Text(t("بمفتاح مجاني من Google يصير لمرصاد صوت حيّ: يسمعك وأنت تتكلم، يفهم لهجتك، يرد في لحظة، وينفّذ على الهاتف وأنتما تتحدثان.",
   "A free Google key gives Mirsad a live voice: it hears you as you speak, understands your dialect, replies instantly and acts on the phone while you talk."),
   style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
 }
}

@Composable
private fun KeyCard(fp: FreeProvider, title: String, note: String, count: Int, busy: Boolean, open: Boolean, steps: List<String>, onOpenPage: () -> Unit, onKey: (String) -> Unit) {
 var key by remember { mutableStateOf("") }
 var expanded by remember(open) { mutableStateOf(open) }
 val primary = MaterialTheme.colorScheme.primary
 Surface(Modifier.smoothSize().fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface,
  tonalElevation = 2.dp, shadowElevation = 6.dp) {
  Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
   Row(verticalAlignment = Alignment.CenterVertically) {
    IconBadge(MirsadIcons.Cloud, if (count > 0) Tone.GOOD else Tone.INFO)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
     Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
     Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (count > 0) StatusChip(if (count == 1) t("مفتاح يعمل", "1 key") else t("$count مفاتيح معاً", "$count keys together"), tone = Tone.GOOD)
   }
   if (!expanded) {
    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t("أضف مفتاحاً آخر ليعمل معه", "Add another key to work alongside")) }
   }
   Reveal(expanded) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
     steps.forEachIndexed { i, step ->
      Row(verticalAlignment = Alignment.CenterVertically) {
       Box(Modifier.size(32.dp).clip(CircleShape).background(primary), contentAlignment = Alignment.Center) {
        Text(ltr("${i + 1}"), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
       }
       Text(step, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
      }
      if (i == 0) FilledTonalButton(onClick = onOpenPage, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
       Icon(MirsadIcons.Key, null); Spacer(Modifier.width(8.dp)); Text(t("افتح صفحة المفتاح", "Open the key page"))
      }
     }
     Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)).padding(12.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
       Text(t("أو الصقه هنا", "Or paste it here"), style = MaterialTheme.typography.titleSmall)
       OutlinedTextField(key, { key = it.trim().take(300) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("المفتاح", "Key")) },
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), shape = MaterialTheme.shapes.large)
       Button(onClick = { onKey(key); key = "" }, enabled = key.length >= 20 && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.large) {
        Text(t("جرّب الصوت وانطلق", "Test the voice and go"), style = MaterialTheme.typography.titleSmall)
       }
      }
     }
    }
   }
  }
 }
}

@Composable
private fun Status(state: LiveKeyState) {
 val tone = if (state.busy) Tone.INFO else if (state.ok) Tone.GOOD else Tone.BAD
 Surface(Modifier.fillMaxWidth().smoothSize(), shape = MaterialTheme.shapes.large, color = when (tone) {
  Tone.GOOD -> MaterialTheme.colorScheme.tertiaryContainer; Tone.BAD -> MaterialTheme.colorScheme.errorContainer; else -> MaterialTheme.colorScheme.secondaryContainer
 }) {
  Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
   Swap(state.busy) { busy -> if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp) else IconBadge(if (state.ok) MirsadIcons.Check else MirsadIcons.Close, tone, 30) }
   Text(state.message.orEmpty(), Modifier.padding(start = 12.dp).weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge)
  }
 }
}
