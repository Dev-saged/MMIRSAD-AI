@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.providers

import ai.mirsad.ui.motion.staggeredEntrance
import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.ui.motion.RevealOf
import ai.mirsad.ui.motion.Reveal
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.placed
import ai.mirsad.ai.*
import ai.mirsad.memory.KeyView
import ai.mirsad.network.Connection
import ai.mirsad.ui.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun statusChip(s: ConnectionStatus?) = when (s) {
 ConnectionStatus.CONNECTED -> StatusChip(t("متصل", "Connected"), tone = Tone.GOOD)
 ConnectionStatus.AVAILABLE -> StatusChip(t("متاح", "Available"), tone = Tone.INFO)
 ConnectionStatus.UNAVAILABLE -> StatusChip(t("غير متاح", "Unavailable"), tone = Tone.WARN)
 ConnectionStatus.ERROR -> StatusChip(t("خطأ", "Error"), tone = Tone.BAD)
 null -> StatusChip(t("لم يُختبر", "Not tested"))
}

/** قائمة المزودين بالأولوية والحالة. */
@Composable
fun ProvidersScreen(list: List<ProviderConfig>, onBack: () -> Unit, onOpen: (String?) -> Unit, top: @Composable () -> Unit = {}, onToggle: (String, Boolean) -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item {
   ScreenHeader(t("المزودون", "Providers"), t("المفاتيح مشفرة في Keystore ولا تظهر كاملة أبداً", "Keys are encrypted in Keystore and never shown in full"), onBack) {
    IconButton(onClick = { onOpen(null) }) { Icon(MirsadIcons.Plus, t("إضافة", "Add")) }
   }
  }
  item(key = "top") { Box(placed()) { top() } }
  if (list.isEmpty()) item(key = "empty") { EmptyState(MirsadIcons.Cloud, t("لا مزودين", "No providers"), t("أضف مزوداً لاستخدامه في الوضع الهجين أو السحابي.", "Add one to use Hybrid or Cloud mode.")) }
  items(list, key = { it.id }) { p ->
   SectionCard(modifier = placed()) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).pressable { onOpen(p.id) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
     IconBadge(if (p.connection == Connection.LAN) MirsadIcons.Phone else MirsadIcons.Cloud, if (p.enabled) Tone.INFO else Tone.NEUTRAL)
     Column(Modifier.weight(1f)) {
      Text(p.name, style = MaterialTheme.typography.titleSmall)
      Text(ltr(p.modelId) + " · " + p.kind.label + " · " + t("أولوية ", "priority ") + ltr("${p.priority}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
     Switch(p.enabled, { onToggle(p.id, it) })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
     Swap(p.lastStatus) { statusChip(it) }
     p.capabilities.vision?.let { StatusChip(t("رؤية", "Vision"), if (it) MirsadIcons.Check else MirsadIcons.Close, tone = if (it) Tone.GOOD else Tone.NEUTRAL) }
     p.capabilities.tools?.let { StatusChip(t("أدوات", "Tools"), if (it) MirsadIcons.Check else MirsadIcons.Close, tone = if (it) Tone.GOOD else Tone.NEUTRAL) }
    }
   }
  }
 }
}

private fun checkName(id: String, ar: Boolean) = when (id) {
 "url" -> if (ar) "العنوان" else "Endpoint"; "model_id" -> if (ar) "معرّف النموذج" else "Model ID"
 "reachable" -> if (ar) "الوصول للخادم" else "Reachability"; "key" -> if (ar) "صلاحية المفتاح" else "Key validity"
 "model" -> if (ar) "توفر النموذج" else "Model availability"; "request" -> if (ar) "طلب تجريبي" else "Test request"
 "streaming" -> if (ar) "البث" else "Streaming"; "vision" -> if (ar) "الصور" else "Vision"; "tools" -> if (ar) "الأدوات" else "Tools"
 else -> id
}

/** تحرير مزود: الحقول، المفاتيح المتعددة، الاستخدامات، الاختبار الكامل، الحذف. */
@Composable
fun ProviderEditScreen(
 initial: ProviderConfig?, keys: List<KeyView>, report: TestReport?, busy: Boolean, message: String?,
 onBack: () -> Unit, onSave: (ProviderConfig) -> Unit, onAddKey: (String) -> Unit, onRemoveKey: (Int) -> Unit,
 onTest: (stream: Boolean, vision: Boolean, tools: Boolean) -> Unit, onDelete: () -> Unit,
) {
 val ar = LocalMirsad.current.arabic
 var kind by remember(initial) { mutableStateOf(initial?.kind ?: ProviderKind.OPENAI) }
 var name by remember(initial) { mutableStateOf(initial?.name ?: kind.label) }
 var url by remember(initial) { mutableStateOf(initial?.baseUrl ?: kind.defaultUrl) }
 var model by remember(initial) { mutableStateOf(initial?.modelId ?: "") }
 var connection by remember(initial) { mutableStateOf(initial?.connection ?: kind.connection) }
 var priority by remember(initial) { mutableIntStateOf(initial?.priority ?: 0) }
 var usages by remember(initial) { mutableStateOf(initial?.usages ?: setOf(Usage.PLANNING)) }
 var newKey by remember { mutableStateOf("") }
 var stream by remember { mutableStateOf(false) }
 var vision by remember { mutableStateOf(false) }
 var tools by remember { mutableStateOf(false) }
 var pick by remember { mutableStateOf(false) }
 var confirm by remember { mutableStateOf(false) }
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  ScreenHeader(if (initial == null) t("مزود جديد", "New provider") else initial.name, onBack = onBack)
  SectionCard(t("الاتصال", "Connection"), MirsadIcons.Cloud) {
   Box {
    OutlinedButton(onClick = { pick = true }, enabled = initial == null, modifier = Modifier.fillMaxWidth()) { Text(kind.label) }
    DropdownMenu(pick, { pick = false }) {
     ProviderKind.entries.forEach { k -> DropdownMenuItem({ Text(k.label) }, { kind = k; url = k.defaultUrl; connection = k.connection; if (name.isBlank() || ProviderKind.entries.any { it.label == name }) name = k.label; pick = false }) }
    }
   }
   OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(t("الاسم", "Name")) }, singleLine = true)
   OutlinedTextField(url, { url = it.take(240) }, Modifier.fillMaxWidth(), label = { Text("Base URL") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
   OutlinedTextField(model, { model = it.take(160) }, Modifier.fillMaxWidth(), label = { Text("Model ID") }, singleLine = true)
   val listed = initial?.capabilities?.models.orEmpty()
   if (listed.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    listed.take(3).forEach { m -> SuggestionChip({ model = m }, { Text(m, maxLines = 1) }) }
   }
   Segmented(listOf("HTTPS" to Connection.HTTPS, t("شبكة محلية", "Local network") to Connection.LAN), connection) { connection = it }
   Reveal(connection == Connection.LAN) { Text(t("HTTP مسموح فقط لعناوين الشبكة المحلية مثل 192.168.x.x لـ Ollama وLM Studio.", "HTTP is allowed only for private LAN addresses like 192.168.x.x for Ollama and LM Studio."), style = MaterialTheme.typography.bodySmall) }
   Text(t("الأولوية", "Priority") + ": " + ltr("$priority") + t(" (الأقل أولاً)", " (lower first)"), style = MaterialTheme.typography.titleSmall)
   Slider(priority.toFloat(), { priority = it.toInt() }, valueRange = 0f..9f, steps = 8)
   Text(t("يُستخدم في", "Used for"), style = MaterialTheme.typography.titleSmall)
   Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Usage.entries.forEach { u ->
     FilterChip(u in usages, { usages = if (u in usages) usages - u else usages + u }, { Text(when (u) { Usage.PLANNING -> t("التخطيط", "Planning"); Usage.VISION -> t("الرؤية", "Vision"); Usage.VOICE -> t("الصوت", "Voice") }) })
    }
   }
   Button(onClick = { onSave(ProviderConfig(initial?.id ?: "", kind, name, url, model, connection, priority, usages, initial?.enabled ?: true)) },
    enabled = !busy && model.isNotBlank() && url.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) { Text(t("حفظ", "Save")) }
  }
  if (initial != null) {
   SectionCard(t("مفاتيح API", "API keys"), MirsadIcons.Key, Modifier.smoothSize()) {
    if (keys.isEmpty()) Text(t("لا مفاتيح محفوظة.", "No keys saved."), style = MaterialTheme.typography.bodySmall)
    keys.forEach { k -> Row(verticalAlignment = Alignment.CenterVertically) { Text(ltr(k.masked), Modifier.weight(1f)); IconButton(onClick = { onRemoveKey(k.index) }) { Icon(MirsadIcons.Trash, t("حذف المفتاح", "Delete key")) } } }
    OutlinedTextField(newKey, { newKey = it.take(512) }, Modifier.fillMaxWidth(), label = { Text(t("مفتاح جديد", "New key")) }, singleLine = true,
     visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    Text(t("حتى 5 مفاتيح؛ يُجرَّب التالي تلقائياً إذا رُفض الأول. المفتاح لا يُرسل إلا لهذا المزود.", "Up to 5 keys; the next is tried if one is rejected. A key is only ever sent to this provider."), style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { onAddKey(newKey); newKey = "" }, enabled = newKey.isNotBlank() && !busy) { Text(t("إضافة المفتاح", "Add key")) }
   }
   SectionCard(t("اختبار الاتصال", "Test connection"), MirsadIcons.Bolt, Modifier.smoothSize()) {
    Text(t("يرسل طلبات قصيرة حقيقية وقد تترتب رسوم بسيطة.", "Sends short real requests; small charges may apply."), style = MaterialTheme.typography.bodySmall)
    ToggleRow(t("اختبار البث", "Test streaming"), null, stream) { stream = it }
    ToggleRow(t("اختبار الصور", "Test vision"), null, vision) { vision = it }
    ToggleRow(t("اختبار الأدوات", "Test tools"), null, tools) { tools = it }
    Button(onClick = { onTest(stream, vision, tools) }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("اختبار", "Test")) }
    Reveal(busy) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    report?.let { r ->
     statusChip(r.status)
     r.latencyMs?.let { Text(t("زمن الاستجابة: ", "Latency: ") + ltr("$it ms")) }
     r.checks.forEachIndexed { i, c -> key(r, c.id) {
      Row(Modifier.staggeredEntrance(i, enabled = !LocalMirsad.current.reduceMotion), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
       StatusChip(when (c.status) { CheckStatus.PASS -> "PASS"; CheckStatus.FAIL -> "FAIL"; CheckStatus.SKIPPED -> "SKIP" }, tone = when (c.status) { CheckStatus.PASS -> Tone.GOOD; CheckStatus.FAIL -> Tone.BAD; CheckStatus.SKIPPED -> Tone.NEUTRAL })
       Text(checkName(c.id, ar) + if (c.detail.isNotBlank()) " · " + c.detail else "", style = MaterialTheme.typography.bodySmall)
      }
     } }
    }
   }
   OutlinedButton(onClick = { confirm = true }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Trash, null); Spacer(Modifier.width(8.dp)); Text(t("حذف المزود", "Delete provider")) }
  }
  RevealOf(message) { Text(it, color = MaterialTheme.colorScheme.error) }
 }
 if (confirm) AlertDialog({ confirm = false }, confirmButton = { TextButton({ confirm = false; onDelete() }) { Text(t("حذف", "Delete")) } },
  dismissButton = { TextButton({ confirm = false }) { Text(t("إلغاء", "Cancel")) } }, title = { Text(t("حذف المزود ومفاتيحه؟", "Delete provider and its keys?")) })
}

@Composable
private fun <T> Segmented(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
 SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
  options.forEachIndexed { i, (label, value) -> SegmentedButton(selected == value, { onSelect(value) }, SegmentedButtonDefaults.itemShape(i, options.size)) { Text(label) } }
 }
}
