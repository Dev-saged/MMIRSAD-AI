package ai.mirsad.feature.providers

import ai.mirsad.ui.motion.placed
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.Reveal
import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.ai.FreeProvider
import ai.mirsad.ai.FreeProviders
import ai.mirsad.ui.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** حالة ربط مزود مجاني: ما يحدث الآن والنماذج الحية بعد الاختبار. */
data class QuickState(val kind: ai.mirsad.ai.ProviderKind? = null, val busy: Boolean = false, val message: String? = null, val ok: Boolean = false, val models: List<String> = emptyList(), val chosen: String? = null)

/** بطاقة مختصرة أعلى قائمة المزودين. */
@Composable
fun FreeProvidersCard(working: String?, onOpen: () -> Unit) {
 SectionCard {
  Row(verticalAlignment = Alignment.CenterVertically) {
   IconBadge(MirsadIcons.Sparkle, Tone.GOOD)
   Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
    Text(t("مزودون مجانيون بنقرة", "Free providers in one tap"), style = MaterialTheme.typography.titleMedium)
    Text(working?.let { t("يعمل الآن: ", "Working now: ") + it } ?: t("انسخ المفتاح والصقه، والباقي علينا: الاختبار واختيار أفضل نموذج", "Copy the key and paste it; testing and model choice are automatic"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  Button(onClick = onOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t("اربط مزوداً مجانياً", "Connect a free provider")) }
 }
}

/**
 * الربط السريع: لكل مزود صفحة مفتاحه، ولصق من الحافظة يتعرف على المزود تلقائياً،
 * ثم اختبار وجلب النماذج الحية واختيار أفضلها. عدة مزودين معاً تعني تبديلاً تلقائياً عند الحد.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickConnectScreen(state: QuickState, connected: Set<ai.mirsad.ai.ProviderKind>, detected: FreeProvider?, onBack: () -> Unit, onOpenPage: (FreeProvider) -> Unit, onPasteDetected: () -> Unit, onKey: (FreeProvider, String) -> Unit, onChoose: (String) -> Unit) {
 val ar = LocalMirsad.current.arabic
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  item { ScreenHeader(t("مزودون مجانيون", "Free providers"), t("اربط أكثر من مزود ليتبادلوا العمل تلقائياً عند بلوغ الحد", "Connect several so they take over from each other at limits"), onBack) }
  detected?.let { fp ->
   item(key = "detected") {
    Surface(placed(), color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
     Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(MirsadIcons.Sparkle, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
      Text(t("وجدت مفتاح ${fp.kind.label} في الحافظة", "Found a ${fp.kind.label} key on the clipboard"), Modifier.weight(1f).padding(horizontal = 10.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
      Button(onClick = onPasteDetected, enabled = !state.busy) { Text(t("اربطه", "Connect")) }
     }
    }
   }
  }
  if (state.kind != null) item(key = "status") { Box(placed()) { Status(state, onChoose) } }
  items(FreeProviders.all, key = { it.kind.name }) { fp ->
   var key by remember { mutableStateOf("") }
   var open by remember { mutableStateOf(false) }
   SectionCard(modifier = placed().smoothSize()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
     IconBadge(MirsadIcons.Cloud, if (fp.kind in connected) Tone.GOOD else Tone.INFO)
     Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
      Text(fp.kind.label, style = MaterialTheme.typography.titleMedium)
      Text(if (ar) fp.noteAr else fp.noteEn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
     Reveal(fp.kind in connected) { StatusChip(t("مربوط", "Connected"), tone = Tone.GOOD) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
     FilledTonalButton(onClick = { onOpenPage(fp); open = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("١. احصل على مفتاح مجاني", "1. Get a free key")) }
     OutlinedButton(onClick = { open = !open }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("٢. الصق المفتاح", "2. Paste the key")) }
    }
    Reveal(open) {
     Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(t("سجّل الدخول، اضغط «Create API key»، انسخه ثم عد هنا. سيظهر شريط «وجدت مفتاحاً» تلقائياً.", "Sign in, tap “Create API key”, copy it and come back. A “found a key” bar appears automatically."), style = MaterialTheme.typography.bodySmall)
      OutlinedTextField(key, { key = it.trim().take(300) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(t("المفتاح", "Key")) },
       visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
      Button(onClick = { onKey(fp, key); key = "" }, enabled = key.length >= 20 && !state.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t("اختبر واربط", "Test and connect")) }
     }
    }
   }
  }
 }
}

@Composable
private fun Status(state: QuickState, onChoose: (String) -> Unit) {
 SectionCard(modifier = Modifier.smoothSize()) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   Swap(state.busy) { busy -> if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else IconBadge(if (state.ok) MirsadIcons.Check else MirsadIcons.Close, if (state.ok) Tone.GOOD else Tone.BAD, 30) }
   Swap(state.message.orEmpty(), Modifier.padding(start = 10.dp).weight(1f)) { Text(it, style = MaterialTheme.typography.bodyMedium) }
  }
  if (state.models.isNotEmpty()) {
   Text(t("النماذج المتاحة الآن (${state.models.size})", "Models available now (${state.models.size})"), style = MaterialTheme.typography.titleSmall)
   Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    state.models.take(24).forEach { m -> FilterChip(selected = m == state.chosen, onClick = { onChoose(m) }, label = { Text(ltr(m)) }) }
   }
  }
 }
}
