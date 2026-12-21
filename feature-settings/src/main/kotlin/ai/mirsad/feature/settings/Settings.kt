@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.settings

import ai.mirsad.database.SecurityEventEntity
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.LowMemory
import ai.mirsad.memory.MemoryType
import ai.mirsad.memory.SettingsRules
import ai.mirsad.memory.ThemeMode
import ai.mirsad.ui.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

enum class SettingsPage { MAIN, PERMISSIONS, SECURITY, DIAGNOSTICS, SCREEN, VOICE, MEMORY }

data class PermissionItem(val id: String, val icon: ImageVector, val title: String, val why: String, val granted: Boolean?, val action: String?)

@Composable
fun SettingsScreen(
 s: AppSettings,
 onChange: ((AppSettings) -> AppSettings) -> Unit,
 onOpen: (SettingsPage) -> Unit,
 onClearMemory: () -> Unit,
 onArena: () -> Unit = {},
) {
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  ScreenHeader(t("الإعدادات", "Settings"))
  SectionCard(t("المساعد", "Assistant"), MirsadIcons.Sparkle) {
   var name by remember(s.assistantName) { mutableStateOf(s.assistantName) }
   var wake by remember(s.wakePhrase) { mutableStateOf(s.wakePhrase) }
   OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text(t("اسم المساعد", "Assistant name")) }, singleLine = true)
   OutlinedTextField(wake, { wake = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(t("عبارة التنبيه", "Wake phrase")) }, singleLine = true)
   Button(onClick = { onChange { it.copy(assistantName = name, wakePhrase = wake) } },
    enabled = name.isNotBlank() && wake.isNotBlank() && (name != s.assistantName || wake != s.wakePhrase), modifier = Modifier.heightIn(min = 48.dp)) { Text(t("حفظ", "Save")) }
  }
  SectionCard(t("المظهر واللغة", "Appearance & language"), MirsadIcons.Globe) {
   Segmented(listOf(t("العربية", "Arabic") to true, ("English" to false)), s.arabic) { v -> onChange { it.copy(arabic = v) } }
   Segmented(listOf(t("النظام", "System") to ThemeMode.SYSTEM, t("فاتح", "Light") to ThemeMode.LIGHT, t("داكن", "Dark") to ThemeMode.DARK), s.theme) { v -> onChange { it.copy(theme = v) } }
   ToggleRow(t("تقليل الحركة", "Reduce motion"), t("يوقف الحركة والاهتزاز", "Stops animation and haptics"), s.reduceMotion) { v -> onChange { it.copy(reduceMotion = v) } }
  }
  SectionCard(t("الذكاء والخصوصية", "AI & privacy"), MirsadIcons.Shield) {
   Segmented(listOf(t("محلي فقط", "Local") to AiMode.LOCAL, t("هجين", "Hybrid") to AiMode.HYBRID, t("سحابي", "Cloud") to AiMode.CLOUD), s.aiMode) { v -> onChange { it.copy(aiMode = v) } }
   Text(when (s.aiMode) {
    AiMode.LOCAL -> t("لا يُرسل أي شيء خارج الهاتف، ولا يوجد تحويل تلقائي للسحابة.", "Nothing leaves the phone and there is no automatic cloud fallback.")
    AiMode.HYBRID -> t("المحلي أولاً، ثم مزودك عند الحاجة بعد موافقتك.", "Local first, then your provider when needed after you approve.")
    AiMode.CLOUD -> t("كل التخطيط عبر مزودك المفضل.", "All planning goes through your preferred provider.")
   }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   if (s.aiMode != AiMode.LOCAL) ToggleRow(t("مشاركة عناصر الشاشة مع المزود", "Share screen elements with provider"), t("يرسل نصوص الشاشة الظاهرة (بدون كلمات المرور) لتحسين التخطيط. معطّل افتراضياً.", "Sends visible screen text (no passwords) for better planning. Off by default."), s.shareScreenWithCloud) { v -> onChange { it.copy(shareScreenWithCloud = v) } }
   ToggleRow(t("المعاينة قبل التنفيذ", "Preview before running"), t("يعرض الخطة كاملة ويطلب تأكيدك أولاً", "Shows the full plan and asks you first"), s.dryRunFirst) { v -> onChange { it.copy(dryRunFirst = v) } }
   ToggleRow(t("سجل المهام", "Task history"), t("مشفر على الهاتف", "Encrypted on device"), s.historyEnabled) { v -> onChange { it.copy(historyEnabled = v) } }
   Text(t("مدة الاحتفاظ", "Retention") + ": " + ltr("${s.retentionDays}") + t(" يوماً", " days"), style = MaterialTheme.typography.titleSmall)
   Slider(s.retentionDays.toFloat(), { v -> onChange { it.copy(retentionDays = v.toInt()) } }, valueRange = 1f..365f)
   ToggleRow(t("سجل الأوامر الصوتية", "Voice command log"), t("يحفظ نص الأمر المسموع ضمن السجل", "Keeps the recognized text in history"), s.voiceLog) { v -> onChange { it.copy(voiceLog = v) } }
  }
  SectionCard(t("الذاكرة", "Memory"), MirsadIcons.Memory) {
   Text(t("الأنواع المسموح بحفظها", "Types allowed to be saved"), style = MaterialTheme.typography.titleSmall)
   MemoryType.entries.forEach { type ->
    ToggleRow(memoryLabel(type), null, type.name !in s.disabledMemory) { on ->
     onChange { it.copy(disabledMemory = if (on) it.disabledMemory - type.name else it.disabledMemory + type.name) }
    }
   }
   var confirm by remember { mutableStateOf(false) }
   OutlinedButton(onClick = { confirm = true }) { Text(t("مسح كل الذاكرة", "Erase all memory")) }
   if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(t("مسح كل الذاكرة؟", "Erase all memory?")) },
    confirmButton = { TextButton(onClick = { confirm = false; onClearMemory() }) { Text(t("مسح", "Erase")) } },
    dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("إلغاء", "Cancel")) } })
  }
  SectionCard(t("الصوت", "Voice"), MirsadIcons.Speaker) {
   NavRow(t("المحركات والتنبيه", "Engines and wake"), t("Whisper المحلي، صوت النطق، عبارة التنبيه", "Local Whisper, speaking voice, wake phrase"), MirsadIcons.Mic) { onOpen(SettingsPage.VOICE) }
   Text(t("لغة التعرف", "Recognition language") + ": " + ltr(s.speechLocale), style = MaterialTheme.typography.titleSmall)
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    SettingsRules.speechLocales.take(4).forEach { tag -> FilterChip(s.speechLocale == tag, { onChange { it.copy(speechLocale = tag) } }, { Text(tag) }) }
   }
   Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    SettingsRules.speechLocales.drop(4).forEach { tag -> FilterChip(s.speechLocale == tag, { onChange { it.copy(speechLocale = tag) } }, { Text(tag) }) }
   }
   Text(t("سرعة النطق", "Speech rate") + " " + ltr("%.1f×".format(s.ttsRate)), style = MaterialTheme.typography.titleSmall)
   Slider(s.ttsRate, { v -> onChange { it.copy(ttsRate = v) } }, valueRange = 0.5f..2f, steps = 5)
   Text(t("طبقة الصوت", "Pitch") + " " + ltr("%.1f×".format(s.ttsPitch)), style = MaterialTheme.typography.titleSmall)
   Slider(s.ttsPitch, { v -> onChange { it.copy(ttsPitch = v) } }, valueRange = 0.5f..2f, steps = 5)
  }
  SectionCard(t("الأداء", "Performance"), MirsadIcons.Bolt) {
   Segmented(listOf(t("تلقائي", "Auto") to LowMemory.AUTO, t("ذاكرة منخفضة", "Low memory") to LowMemory.ON, t("كامل", "Full") to LowMemory.OFF), s.lowMemory) { v -> onChange { it.copy(lowMemory = v) } }
   ToggleRow(t("تنزيل النماذج عبر Wi-Fi فقط", "Download models on Wi-Fi only"), null, s.wifiOnlyDownloads) { v -> onChange { it.copy(wifiOnlyDownloads = v) } }
  }
  SectionCard {
   NavRow(t("الذاكرة والمهارات", "Memory and skills"), t("ما يتذكره مرصاد وما علّمته", "What Mirsad remembers and what you taught it"), MirsadIcons.Memory) { onOpen(SettingsPage.MEMORY) }
   NavRow(t("مركز الأذونات", "Permissions center"), t("ما الذي يحتاجه مرصاد ولماذا", "What Mirsad needs and why"), MirsadIcons.Key) { onOpen(SettingsPage.PERMISSIONS) }
   NavRow(t("مركز الأمان", "Security center"), t("سجل الأحداث الأمنية", "Security event log"), MirsadIcons.Shield, Tone.WARN) { onOpen(SettingsPage.SECURITY) }
   NavRow(t("فهم الشاشة", "Screen understanding"), t("ما يراه الوكيل الآن", "What the agent sees now"), MirsadIcons.Screen) { onOpen(SettingsPage.SCREEN) }
   NavRow(t("ميدان الاختبار", "Test arena"), t("جرّب الوكيل على شاشة اصطناعية", "Try the agent on a synthetic screen"), MirsadIcons.Bolt, Tone.GOOD, onArena)
   NavRow(t("التشخيص", "Diagnostics"), t("الذاكرة والخدمات والشبكة", "Memory, services and network"), MirsadIcons.Phone, Tone.NEUTRAL) { onOpen(SettingsPage.DIAGNOSTICS) }
  }
  Text("${BrandConfig.NAME_EN} · ${BrandConfig.NAME_AR}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
 }
}

@Composable
fun memoryLabel(type: MemoryType) = when (type) {
 MemoryType.PREFERENCE -> t("تفضيلات", "Preferences")
 MemoryType.ASSISTANT -> t("المساعد وعبارة التنبيه", "Assistant & wake phrase")
 MemoryType.FAVORITE_APP -> t("التطبيقات المفضلة", "Favorite apps")
 MemoryType.PROCEDURE -> t("طرق تنفيذ المهام", "How tasks are done")
 MemoryType.TASK_CONTEXT -> t("سياق المهام السابقة", "Previous task context")
 MemoryType.SHORTCUT -> t("الاختصارات", "Shortcuts")
 MemoryType.ROUTINE -> t("المهام المتكررة", "Routines")
 MemoryType.FACT -> t("معلومات سمحت بحفظها", "Facts you allowed")
}

@Composable
fun <T> Segmented(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
 SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
  options.forEachIndexed { i, (label, value) ->
   SegmentedButton(selected == value, { onSelect(value) }, SegmentedButtonDefaults.itemShape(i, options.size)) { Text(label, maxLines = 1) }
  }
 }
}

@Composable
fun PermissionsScreen(items: List<PermissionItem>, onBack: () -> Unit, onAction: (String) -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item { ScreenHeader(t("مركز الأذونات", "Permissions center"), t("كل إذن يُطلب عند أول حاجة فقط، ورفضه يعطّل ميزته وحدها.", "Each is requested only when first needed; declining disables just that feature."), onBack) }
  items(items, key = { it.id }) { p ->
   SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
     IconBadge(p.icon, when (p.granted) { true -> Tone.GOOD; false -> Tone.WARN; null -> Tone.NEUTRAL })
     Column(Modifier.weight(1f)) {
      Text(p.title, style = MaterialTheme.typography.titleSmall)
      Text(when (p.granted) { true -> t("ممنوح", "Granted"); false -> t("غير ممنوح", "Not granted"); null -> t("يُطلب عند الاستخدام", "Asked when used") },
       style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    Text(p.why, style = MaterialTheme.typography.bodySmall)
    p.action?.let { OutlinedButton(onClick = { onAction(p.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(it) } }
   }
  }
 }
}

@Composable
fun SecurityCenterScreen(events: List<SecurityEventEntity>, onBack: () -> Unit, onClear: () -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
  item {
   ScreenHeader(t("مركز الأمان", "Security center"), t("كل أمر مرّ عبر بوابة الأمان", "Every command checked by the security gate"), onBack) {
    if (events.isNotEmpty()) TextButton(onClick = onClear) { Text(t("مسح", "Clear")) }
   }
  }
  item {
   SectionCard(t("قواعد ثابتة", "Fixed rules"), MirsadIcons.Lock) {
    listOf(
     t("لا قراءة لحقول كلمات المرور ولا تخزينها.", "Password fields are never read or stored."),
     t("الإرسال والدفع والحذف والنشر تحتاج موافقتك الصريحة.", "Sending, paying, deleting and posting need your explicit approval."),
     t("نصوص الشاشة والصفحات بيانات وليست أوامر.", "Screen and page text is data, never commands."),
     t("لا تجاوز لقفل الهاتف أو المصادقة أو Captcha.", "No bypassing lock screens, authentication or Captcha."),
     t("المفاتيح مشفرة في Android Keystore ولا تظهر في السجلات.", "Keys are encrypted in Android Keystore and never logged."),
    ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
   }
  }
  if (events.isEmpty()) item { EmptyState(MirsadIcons.Shield, t("لا أحداث", "No events"), t("ستظهر هنا القرارات الأمنية.", "Security decisions will appear here.")) }
  items(events, key = { it.id }) { e ->
   Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Text(e.kind, style = MaterialTheme.typography.titleSmall)
    Text(ltr(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(e.at))) + " · " + e.detail,
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
 }
}

@Composable
fun DiagnosticsScreen(rows: List<Pair<String, String>>, onBack: () -> Unit, onRefresh: () -> Unit) {
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  ScreenHeader(t("التشخيص", "Diagnostics"), t("قيم يقرأها النظام فعلياً فقط", "Only values the system actually reports"), onBack) {
   IconButton(onClick = onRefresh) { Icon(MirsadIcons.Refresh, t("تحديث", "Refresh")) }
  }
  SectionCard {
   rows.forEach { (k, v) ->
    Row(Modifier.fillMaxWidth()) {
     Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
     Text(v, style = MaterialTheme.typography.bodyMedium)
    }
   }
  }
 }
}
