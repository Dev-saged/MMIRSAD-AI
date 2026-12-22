@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.settings

import ai.mirsad.ui.motion.entrance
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

enum class SettingsPage { MAIN, PERMISSIONS, SECURITY, DIAGNOSTICS, SCREEN, VOICE, MEMORY, ASSISTANT, AI_PRIVACY, PRIVACY, SYSTEM }

data class PermissionItem(val id: String, val icon: ImageVector, val title: String, val why: String, val granted: Boolean?, val action: String?)

private data class Entry(val page: SettingsPage?, val title: String, val subtitle: String, val icon: ImageVector, val tone: Tone, val keywords: String, val open: () -> Unit)

/**
 * مركز الإعدادات: ست مجموعات بحسب ما يريده المستخدم، مع بحث فوري.
 * كل خيار يعيش في صفحة واحدة فقط حتى لا يتكرر.
 */
@Composable
fun SettingsScreen(
 s: AppSettings,
 onChange: ((AppSettings) -> AppSettings) -> Unit,
 onOpen: (SettingsPage) -> Unit,
 onClearMemory: () -> Unit,
 onArena: () -> Unit = {},
 onOpenAi: () -> Unit = {},
 version: String = "",
 voiceLine: String = "",
 wakeLine: String = "",
 wakeLive: Boolean = false,
 brainLine: String = "",
 missingPermissions: Int = 0,
 onWakeToggle: (Boolean) -> Unit = { v -> onChange { it.copy(wakeEnabled = v) } },
 learnLine: String = "",
 onForget: () -> Unit = {},
 updateLine: String = "",
 updateBusy: Boolean = false,
 onCheckUpdate: () -> Unit = {},
 storageLine: String = "",
 onModels: () -> Unit = {},
) {
 var query by rememberSaveable { mutableStateOf("") }
 val mode = when (s.aiMode) { AiMode.LOCAL -> t("محلي فقط", "Local only"); AiMode.HYBRID -> t("هجين", "Hybrid"); AiMode.CLOUD -> t("سحابي", "Cloud") }
 val groups: List<Pair<String, List<Entry>>> = listOf(
  t("أنت ومرصاد", "You and Mirsad") to listOf(
   Entry(SettingsPage.ASSISTANT, t("المساعد والمظهر", "Assistant and look"), t("الاسم، عبارة التنبيه، اللغة، الوضع الداكن، الحركة", "Name, wake phrase, language, dark mode, motion"), MirsadIcons.Sparkle, Tone.INFO, "name wake language theme dark motion اسم لغة داكن حركة مظهر") { onOpen(SettingsPage.ASSISTANT) },
   Entry(SettingsPage.VOICE, t("الصوت", "Voice"), t("محرك السماع، صوت مرصاد وسرعته، التنبيه بالصوت", "Listening engine, Mirsad's voice and speed, wake"), MirsadIcons.Mic, Tone.INFO, "voice mic whisper tts speech صوت ميكروفون نطق سماع تنبيه") { onOpen(SettingsPage.VOICE) },
  ),
  t("العقل", "The brain") to listOf(
   Entry(SettingsPage.AI_PRIVACY, t("طريقة التفكير", "How it thinks"), mode + " · " + t("المعاينة قبل التنفيذ، مشاركة الشاشة", "preview first, screen sharing"), MirsadIcons.Chip, Tone.GOOD, "ai mode local cloud hybrid preview ذكاء محلي سحابي هجين معاينة") { onOpen(SettingsPage.AI_PRIVACY) },
   Entry(null, t("المزودون والنماذج وأدوات MCP", "Providers, models and MCP"), t("مفاتيح السحابة، النماذج المحلية، الأدوات الخارجية", "Cloud keys, local models, external tools"), MirsadIcons.Layers, Tone.INFO, "provider model key mcp openai gemini مزود نموذج مفتاح") { onOpenAi() },
   Entry(SettingsPage.MEMORY, t("الذاكرة والمهارات", "Memory and skills"), t("ما يتذكره مرصاد وما علّمته", "What Mirsad remembers and what you taught it"), MirsadIcons.Memory, Tone.INFO, "memory skill teach ذاكرة مهارة تعليم") { onOpen(SettingsPage.MEMORY) },
  ),
  t("الأمان والخصوصية", "Safety and privacy") to listOf(
   Entry(SettingsPage.PERMISSIONS, t("الأذونات", "Permissions"), t("ما يحتاجه مرصاد ولماذا، وكيف تسحبه", "What Mirsad needs, why, and how to revoke"), MirsadIcons.Key, Tone.INFO, "permission accessibility notification إذن وصول إشعار") { onOpen(SettingsPage.PERMISSIONS) },
   Entry(SettingsPage.PRIVACY, t("السجل والخصوصية", "History and privacy"), t("حفظ المهام، مدة الاحتفاظ، سجل الصوت، مسح الذاكرة", "Task history, retention, voice log, erase memory"), MirsadIcons.Lock, Tone.INFO, "history retention privacy erase سجل خصوصية مسح احتفاظ") { onOpen(SettingsPage.PRIVACY) },
   Entry(SettingsPage.SECURITY, t("مركز الأمان", "Security center"), t("كل ما رفضته البوابة أو أوقفته", "Everything the gate refused or stopped"), MirsadIcons.Shield, Tone.WARN, "security gate log أمان بوابة") { onOpen(SettingsPage.SECURITY) },
  ),
  t("النظام", "System") to listOf(
   Entry(SettingsPage.SYSTEM, t("الأداء والتنزيل", "Performance and downloads"), t("وضع الذاكرة، التنزيل عبر Wi-Fi", "Memory mode, Wi-Fi downloads"), MirsadIcons.Bolt, Tone.INFO, "performance memory wifi أداء ذاكرة تنزيل") { onOpen(SettingsPage.SYSTEM) },
   Entry(SettingsPage.SCREEN, t("فهم الشاشة", "Screen understanding"), t("ما يراه الوكيل الآن", "What the agent sees now"), MirsadIcons.Screen, Tone.INFO, "screen tree شاشة") { onOpen(SettingsPage.SCREEN) },
   Entry(null, t("ميدان الاختبار", "Test arena"), t("جرّب الوكيل على شاشة اصطناعية", "Try the agent on a synthetic screen"), MirsadIcons.Play, Tone.GOOD, "arena test ميدان اختبار", onArena),
   Entry(SettingsPage.DIAGNOSTICS, t("التشخيص", "Diagnostics"), t("الذاكرة والخدمات والشبكة", "Memory, services and network"), MirsadIcons.Phone, Tone.NEUTRAL, "diagnostics network تشخيص شبكة") { onOpen(SettingsPage.DIAGNOSTICS) },
  ),
 )
 var searching by rememberSaveable { mutableStateOf(false) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item {
   ScreenHeader(t("الإعدادات", "Settings"), t("ثلاثة أسئلة، وكل شيء تحتها", "Three questions, everything beneath them")) {
    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) { Icon(if (searching) MirsadIcons.Close else MirsadIcons.Search, t("ابحث", "Search")) }
   }
  }
  if (searching) item {
   OutlinedTextField(query, { query = it.take(40) }, Modifier.fillMaxWidth(), leadingIcon = { Icon(MirsadIcons.Search, null) },
    placeholder = { Text(t("ابحث: صوت، مفتاح، سجل…", "Search: voice, key, history…")) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge)
  }
  val q = query.trim().lowercase()
  if (q.isNotEmpty()) {
   val hits = groups.flatMap { it.second }.filter { e -> listOf(e.title, e.subtitle, e.keywords).any { it.lowercase().contains(q) } }
   if (hits.isEmpty()) item { EmptyState(MirsadIcons.Search, t("لا نتائج", "No results"), t("جرّب كلمة أخرى مثل: صوت، مفتاح، سجل.", "Try another word like: voice, key, history.")) }
   else item { SectionCard { hits.forEach { NavRow(it.title, it.subtitle, it.icon, it.tone, it.open) } } }
  } else {
   item {
    QuestionCard(t("كيف يسمع ويتكلم", "How it hears and speaks"), BrandConfig.Violet, onOpen = { onOpen(SettingsPage.VOICE) }) {
     Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      MiniTile(t("الصوت", "Voice"), voiceLine.ifBlank { s.neuralVoice }, Modifier.weight(1f))
      MiniTile(t("التنبيه", "Wake"), wakeLine.ifBlank { if (s.wakeEnabled) t("مفعّل", "On") else t("متوقف", "Off") }, Modifier.weight(1f), live = wakeLive)
     }
     ToggleRow(t("«${s.wakePhrase}» يعمل دائماً", "“${s.wakePhrase}” always on"), null, s.wakeEnabled) { onWakeToggle(it) }
    }
   }
   item {
    QuestionCard(t("كيف يفكر", "How it thinks"), BrandConfig.Aqua, onOpen = onOpenAi) {
     if (brainLine.isNotBlank()) Text(brainLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
     val modes = listOf(AiMode.LOCAL, AiMode.HYBRID, AiMode.CLOUD)
     SegmentedTabs(listOf(t("محلي", "Local"), t("هجين", "Hybrid"), t("سحابي", "Cloud")), modes.indexOf(s.aiMode)) { i -> onChange { it.copy(aiMode = modes[i]) } }
     NavRow(t("طريقة التفكير والمعاينة", "Thinking and preview"), null, MirsadIcons.Chip, Tone.GOOD) { onOpen(SettingsPage.AI_PRIVACY) }
     ToggleRow(t("يتعلم من استخدامك في الخلفية", "Learns from your use in the background"), learnLine.ifBlank { t("أماكن الأزرار والشاشات وأسلوب ردودك، على هاتفك فقط", "Screens, buttons and your reply style, on your phone only") }, s.learnInBackground) { v -> onChange { it.copy(learnInBackground = v) } }
     var forget by remember { mutableStateOf(false) }
     TextButton(onClick = { forget = true }, modifier = Modifier.heightIn(min = 44.dp)) { Text(t("انسَ كل ما تعلمه", "Forget everything learned")) }
     if (forget) AlertDialog(onDismissRequest = { forget = false },
      confirmButton = { TextButton(onClick = { forget = false; onForget() }) { Text(t("انسَ", "Forget")) } },
      dismissButton = { TextButton(onClick = { forget = false }) { Text(t("إلغاء", "Cancel")) } },
      title = { Text(t("نسيان ما تعلمه؟", "Forget what it learned?")) },
      text = { Text(t("يمسح خريطة التطبيقات والطرق المحفوظة وأمثلة أسلوبك. سيعود أبطأ حتى يتعلم من جديد.", "Erases the app map, saved routes and your style examples. It will be slower until it learns again.")) })
    }
   }
   item {
    QuestionCard(t("ماذا يُسمح له", "What it may do"), BrandConfig.Orchid, badge = if (missingPermissions > 0) t("ينقص $missingPermissions", "$missingPermissions missing") else null, onOpen = { onOpen(SettingsPage.PERMISSIONS) }) {
     ToggleRow(t("ثقة كاملة بما أطلبه", "Full trust in what I ask"), t("ما تطلبه بكلماتك يُنفّذ دون سؤال. الدفع وكلمات المرور ممنوعة دائماً.", "What you ask in your own words runs without asking. Payments and passwords are always blocked."), s.trustAll) { v -> onChange { it.copy(trustAll = v) } }
     NavRow(t("مركز الأمان", "Security center"), null, MirsadIcons.Shield, Tone.WARN) { onOpen(SettingsPage.SECURITY) }
    }
   }
   item {
    QuestionCard(t("التطبيق", "The app"), BrandConfig.Lilac, onOpen = onModels) {
     Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Column {
       Text(t("الإصدار ", "Version ") + ltr("v$version"), style = MaterialTheme.typography.titleSmall)
       if (updateLine.isNotBlank()) Text(updateLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      FilledTonalButton(onClick = onCheckUpdate, enabled = !updateBusy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
       if (updateBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(MirsadIcons.Download, null, Modifier.size(18.dp))
       Spacer(Modifier.width(8.dp)); Text(t("افحص التحديث", "Check for update"))
      }
     }
     NavRow(t("النماذج والمساحة", "Models and storage"), storageLine.ifBlank { null }, MirsadIcons.Chip, Tone.INFO, onClick = onModels)
    }
   }
   item {
    val more = listOf(
     Triple(t("المساعد والمظهر", "Assistant and look"), MirsadIcons.Sparkle) { onOpen(SettingsPage.ASSISTANT) },
     Triple(t("الذاكرة", "Memory"), MirsadIcons.Memory) { onOpen(SettingsPage.MEMORY) },
     Triple(t("الخصوصية", "Privacy"), MirsadIcons.Lock) { onOpen(SettingsPage.PRIVACY) },
     Triple(t("الأداء", "Performance"), MirsadIcons.Bolt) { onOpen(SettingsPage.SYSTEM) },
     Triple(t("فهم الشاشة", "Screen"), MirsadIcons.Screen) { onOpen(SettingsPage.SCREEN) },
     Triple(t("التشخيص", "Diagnostics"), MirsadIcons.Phone) { onOpen(SettingsPage.DIAGNOSTICS) },
     Triple(t("ميدان الاختبار", "Test arena"), MirsadIcons.Play, onArena),
    )
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
     more.forEach { (label, icon, go) ->
      Row(Modifier.heightIn(min = 44.dp).glass(androidx.compose.foundation.shape.RoundedCornerShape(50)).pressable(onClick = go).padding(horizontal = 14.dp, vertical = 10.dp),
       verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
       Icon(icon, null, Modifier.size(16.dp), tint = BrandConfig.Lilac); Text(label, style = MaterialTheme.typography.labelLarge)
      }
     }
    }
   }
  }
  item { Text("${BrandConfig.NAME_EN} · ${BrandConfig.NAME_AR}" + (if (version.isNotBlank()) " · " + ltr("v$version") else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp)) }
 }
}

/** بطاقة سؤال كبيرة بتدرج لوني خفيف، ورأسها يفتح صفحتها الكاملة. */
@Composable
private fun QuestionCard(title: String, accent: androidx.compose.ui.graphics.Color, badge: String? = null, onOpen: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
 Column(
  Modifier.entrance().fillMaxWidth().glass(MaterialTheme.shapes.extraLarge)
   .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(accent.copy(alpha = 0.18f), androidx.compose.ui.graphics.Color.Transparent)))
   .padding(16.dp),
  verticalArrangement = Arrangement.spacedBy(12.dp),
 ) {
  Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).pressable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
   Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
   if (badge != null) StatusChip(badge, tone = Tone.WARN)
   Icon(MirsadIcons.Forward, null, Modifier.padding(start = 8.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  content()
 }
}

@Composable
private fun MiniTile(label: String, value: String, modifier: Modifier = Modifier, live: Boolean = false) {
 Column(modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.background.copy(alpha = 0.45f)).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
  Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  Text(value, style = MaterialTheme.typography.titleSmall, color = if (live) BrandConfig.Aqua else MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
 }
}

/** صفحات الإعدادات الفرعية؛ كل خيار مع سطر يشرح أثره. */
@Composable
fun SettingsSubPage(page: SettingsPage, s: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit, onClearMemory: () -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  when (page) {
   SettingsPage.ASSISTANT -> {
    item { ScreenHeader(t("المساعد والمظهر", "Assistant and look"), t("كيف تناديه وكيف يبدو", "How you call it and how it looks"), onBack) }
    item {
     SectionCard(t("الهوية", "Identity"), MirsadIcons.Sparkle) {
      var name by remember(s.assistantName) { mutableStateOf(s.assistantName) }
      var wake by remember(s.wakePhrase) { mutableStateOf(s.wakePhrase) }
      OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text(t("اسم المساعد", "Assistant name")) }, singleLine = true)
      OutlinedTextField(wake, { wake = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(t("عبارة التنبيه", "Wake phrase")) }, supportingText = { Text(t("تقولها قبل الأمر، مثل «يا مرصاد افتح الخرائط».", "Say it before a command, like “Hey Mirsad open Maps”.")) }, singleLine = true)
      Button(onClick = { onChange { it.copy(assistantName = name, wakePhrase = wake) } },
       enabled = name.isNotBlank() && wake.isNotBlank() && (name != s.assistantName || wake != s.wakePhrase), modifier = Modifier.heightIn(min = 48.dp)) { Text(t("حفظ", "Save")) }
     }
    }
    item {
     SectionCard(t("اللغة والمظهر", "Language and look"), MirsadIcons.Globe) {
      Text(t("لغة الواجهة", "Interface language"), style = MaterialTheme.typography.titleSmall)
      Segmented(listOf(t("العربية", "Arabic") to true, ("English" to false)), s.arabic) { v -> onChange { it.copy(arabic = v) } }
      Text(t("المظهر", "Theme"), style = MaterialTheme.typography.titleSmall)
      Segmented(listOf(t("النظام", "System") to ThemeMode.SYSTEM, t("فاتح", "Light") to ThemeMode.LIGHT, t("داكن", "Dark") to ThemeMode.DARK), s.theme) { v -> onChange { it.copy(theme = v) } }
      ToggleRow(t("تقليل الحركة", "Reduce motion"), t("يوقف الانتقالات والاهتزاز لراحة العين والبطارية", "Stops transitions and haptics for comfort and battery"), s.reduceMotion) { v -> onChange { it.copy(reduceMotion = v) } }
     }
    }
   }
   SettingsPage.AI_PRIVACY -> {
    item { ScreenHeader(t("طريقة التفكير", "How it thinks"), t("أين يخطط مرصاد وماذا يرى", "Where Mirsad plans and what it sees"), onBack) }
    item {
     SectionCard(t("مكان التخطيط", "Where planning happens"), MirsadIcons.Chip) {
      Segmented(listOf(t("محلي فقط", "Local") to AiMode.LOCAL, t("هجين", "Hybrid") to AiMode.HYBRID, t("سحابي", "Cloud") to AiMode.CLOUD), s.aiMode) { v -> onChange { it.copy(aiMode = v) } }
      Text(when (s.aiMode) {
       AiMode.LOCAL -> t("لا يغادر أي شيء هاتفك، ولا تحويل تلقائي للسحابة. مناسب للأوامر البسيطة.", "Nothing leaves your phone and there is no cloud fallback. Good for simple commands.")
       AiMode.HYBRID -> t("القواعد والنموذج المحلي أولاً، ثم مزودك حين تحتاج المهمة عقلاً أكبر. الأنسب لأغلب الناس.", "Rules and the local model first, then your provider when a task needs more. Best for most people.")
       AiMode.CLOUD -> t("كل التخطيط عبر مزودك. الأقوى للمهام الطويلة والمعقدة.", "All planning goes through your provider. Strongest for long, complex tasks.")
      }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    item {
     SectionCard(t("ماذا يرى المزود", "What the provider sees"), MirsadIcons.Screen) {
      ToggleRow(t("مشاركة عناصر الشاشة مع المزود", "Share screen elements with provider"),
       if (s.aiMode == AiMode.LOCAL) t("غير متاح في «محلي فقط»", "Not available in Local only") else t("يرسل نصوص الشاشة الظاهرة (بلا كلمات مرور) ليخطط بدقة أكبر", "Sends visible screen text (no passwords) for better plans"),
       s.shareScreenWithCloud && s.aiMode != AiMode.LOCAL, enabled = s.aiMode != AiMode.LOCAL) { v -> onChange { it.copy(shareScreenWithCloud = v) } }
     }
    }
    item {
     SectionCard(t("قبل التنفيذ", "Before running"), MirsadIcons.Hand) {
      ToggleRow(t("المعاينة أولاً", "Preview first"), t("يعرض الخطة ويطلب تأكيدك قبل أي نقرة. أوقفه ليبدأ فوراً، وتبقى الخطوات الحساسة بموافقتك.", "Shows the plan and asks before any tap. Turn off to start immediately; sensitive steps still ask."), s.dryRunFirst) { v -> onChange { it.copy(dryRunFirst = v) } }
      ToggleRow(t("الثقة الكاملة", "Full trust"), t("ينفّذ كل الخطوات دون أن يسألك، حتى الإرسال والنشر. يبقى ممنوعاً دائماً: الدفع، الحذف، تسجيل الخروج، التثبيت، الحظر، وكلمات المرور. كل خطوة تُسجَّل في مركز الأمان.",
       "Runs every step without asking, even sending and posting. Always blocked: paying, deleting, logging out, installing, blocking, and passwords. Every step is logged in the security center."), s.trustAll) { v -> onChange { it.copy(trustAll = v) } }
     }
    }
   }
   SettingsPage.PRIVACY -> {
    item { ScreenHeader(t("السجل والخصوصية", "History and privacy"), t("ما يُحفظ على هاتفك ولمدة كم", "What is kept on your phone and for how long"), onBack) }
    item {
     SectionCard(t("سجل المهام", "Task history"), MirsadIcons.History) {
      ToggleRow(t("حفظ المهام", "Keep task history"), t("مشفّر على الهاتف فقط، يفيد في الاستئناف والمراجعة", "Encrypted on the phone only, useful to resume and review"), s.historyEnabled) { v -> onChange { it.copy(historyEnabled = v) } }
      Text(t("مدة الاحتفاظ", "Keep for") + ": " + ltr("${s.retentionDays}") + t(" يوماً", " days"), style = MaterialTheme.typography.titleSmall)
      Slider(s.retentionDays.toFloat(), { v -> onChange { it.copy(retentionDays = v.toInt()) } }, valueRange = 1f..365f)
      ToggleRow(t("سجل الأوامر الصوتية", "Voice command log"), t("يحفظ نص ما سمعه مرصاد ضمن السجل. الصوت نفسه لا يُحفظ أبداً.", "Keeps the recognized text in history. Audio itself is never stored."), s.voiceLog) { v -> onChange { it.copy(voiceLog = v) } }
     }
    }
    item {
     SectionCard(t("تصوير الشاشة", "Screen capture"), MirsadIcons.Screen) {
      ToggleRow(t("حماية شاشات مرصاد من التصوير", "Block screenshots of Mirsad"), t("مطفأة افتراضياً: تقدر تصوّر الشاشة وتسجّلها بحرية. فعّلها إن كان هاتفك مشتركاً.", "Off by default: screenshots and recordings work freely. Turn on if your phone is shared."), s.secureScreen) { v -> onChange { it.copy(secureScreen = v) } }
     }
    }
    item {
     SectionCard(t("الذاكرة", "Memory"), MirsadIcons.Memory) {
      Text(t("الأنواع المسموح بحفظها", "Types allowed to be saved"), style = MaterialTheme.typography.titleSmall)
      MemoryType.entries.forEach { type ->
       ToggleRow(memoryLabel(type), null, type.name !in s.disabledMemory) { on ->
        onChange { it.copy(disabledMemory = if (on) it.disabledMemory - type.name else it.disabledMemory + type.name) }
       }
      }
      var confirm by remember { mutableStateOf(false) }
      OutlinedButton(onClick = { confirm = true }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Trash, null); Spacer(Modifier.width(6.dp)); Text(t("مسح كل الذاكرة", "Erase all memory")) }
      if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(t("مسح كل الذاكرة؟", "Erase all memory?")) },
       text = { Text(t("لا يمكن التراجع. المهارات تبقى.", "This can't be undone. Skills are kept.")) },
       confirmButton = { TextButton(onClick = { confirm = false; onClearMemory() }) { Text(t("مسح", "Erase")) } },
       dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("إلغاء", "Cancel")) } })
     }
    }
   }
   SettingsPage.SYSTEM -> {
    item { ScreenHeader(t("الأداء والتنزيل", "Performance and downloads"), t("كيف يستهلك مرصاد ذاكرة هاتفك وبياناتك", "How Mirsad uses your phone's memory and data"), onBack) }
    item {
     SectionCard(t("الذاكرة", "Memory"), MirsadIcons.Bolt) {
      Segmented(listOf(t("تلقائي", "Auto") to LowMemory.AUTO, t("موفّر", "Saver") to LowMemory.ON, t("كامل", "Full") to LowMemory.OFF), s.lowMemory) { v -> onChange { it.copy(lowMemory = v) } }
      Text(t("«موفّر» يفرّغ النماذج من الذاكرة بعد ثوانٍ من الخمول، مناسب لهواتف 4GB.", "“Saver” unloads models seconds after idle, good for 4GB phones."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    item {
     SectionCard(t("التنزيل", "Downloads"), MirsadIcons.Download) {
      ToggleRow(t("النماذج عبر Wi-Fi فقط", "Models on Wi-Fi only"), t("يمنع استهلاك باقة البيانات بملفات كبيرة", "Avoids using mobile data for large files"), s.wifiOnlyDownloads) { v -> onChange { it.copy(wifiOnlyDownloads = v) } }
     }
    }
   }
   else -> item { ScreenHeader(t("الإعدادات", "Settings"), null, onBack) }
  }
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
   SectionCard(modifier = Modifier.animateItem()) {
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
fun DiagnosticsScreen(rows: List<Pair<String, String>>, onBack: () -> Unit, onShare: () -> Unit = {}, onRefresh: () -> Unit) {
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
  SectionCard(t("أرسل تقريراً", "Send a report"), MirsadIcons.Forward) {
   Text(t("يجمع حالة الجهاز وآخر مهمة بخطواتها وسبب توقفها وسجل الأمان، بلا مفاتيح ولا كلمات مرور، لترسله بدل شرح المشكلة.", "Collects device state, the last task with its steps and stop reason, and the security log, without keys or passwords, so you can send it instead of describing the problem."), style = MaterialTheme.typography.bodyMedium)
   Button(onClick = onShare, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t("شارك تقرير التشخيص", "Share diagnostic report")) }
  }
 }
}
