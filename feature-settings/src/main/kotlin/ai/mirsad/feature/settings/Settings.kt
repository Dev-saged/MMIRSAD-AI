@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.settings

import ai.mirsad.ui.motion.row
import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.ui.motion.softColor
import ai.mirsad.ui.motion.RevealOf
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.placed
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
 updateLine: String = "",
 updateBusy: Boolean = false,
 onCheckUpdate: () -> Unit = {},
 onModels: () -> Unit = {},
 liveLine: String = "",
 liveOn: Boolean = false,
 onLive: () -> Unit = {},
) {
 var query by rememberSaveable { mutableStateOf("") }
 val mode = when (s.aiMode) { AiMode.LOCAL -> t("محلي فقط", "Local only"); AiMode.HYBRID -> t("هجين", "Hybrid"); AiMode.CLOUD -> t("سحابي", "Cloud") }
 val groups: List<Pair<String, List<Entry>>> = listOf(
  t("الصوت الحي", "Live voice") to listOf(
   Entry(null, t("الصوت الحي السحابي", "Cloud live voice"), liveLine.ifBlank { t("مفاتيح Gemini أو OpenAI، تعمل معاً", "Gemini or OpenAI keys, working together") }, MirsadIcons.Cloud, Tone.GOOD, "live realtime key gemini openai مفتاح صوت حي لحظي سحابي", onLive),
  ),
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
   ScreenHeader(t("الإعدادات", "Settings")) {
    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) { Icon(if (searching) MirsadIcons.Close else MirsadIcons.Search, t("ابحث", "Search")) }
   }
  }
  if (searching) item(key = "search") {
   OutlinedTextField(query, { query = it.take(40) }, placed().fillMaxWidth(), leadingIcon = { Icon(MirsadIcons.Search, null) },
    placeholder = { Text(t("ابحث: صوت، مفتاح، سجل…", "Search: voice, key, history…")) }, singleLine = true, shape = MaterialTheme.shapes.extraLarge)
  }
  val q = query.trim().lowercase()
  if (q.isNotEmpty()) {
   val hits = groups.flatMap { it.second }.filter { e -> listOf(e.title, e.subtitle, e.keywords).any { it.lowercase().contains(q) } }
   if (hits.isEmpty()) item { EmptyState(MirsadIcons.Search, t("لا نتائج", "No results"), t("جرّب كلمة أخرى مثل: صوت، مفتاح، سجل.", "Try another word like: voice, key, history.")) }
   else item(key = "hits") { SectionCard(modifier = Modifier.smoothSize()) { hits.forEach { NavRow(it.title, it.subtitle, it.icon, it.tone, it.open) } } }
  } else {
   item {
    QuestionCard(t("الصوت الحي", "Live voice"), liveLine.ifBlank { t("اربطه بمفتاح مجاني", "Connect with a free key") }, MirsadIcons.Cloud, BrandConfig.Aqua,
     badge = if (liveOn) t("الأساس", "Primary") else t("اربطه", "Connect"), onClick = onLive)
   }
   item {
    QuestionCard(t("كيف يسمع ويتكلم", "How it hears and speaks"), voiceLine.ifBlank { s.neuralVoice } + " · " + wakeLine.ifBlank { if (s.wakeEnabled) t("التنبيه مفعّل", "Wake on") else t("التنبيه متوقف", "Wake off") }, MirsadIcons.Mic, BrandConfig.Violet, live = wakeLive) { onOpen(SettingsPage.VOICE) }
   }
   item { QuestionCard(t("كيف يفكر", "How it thinks"), listOf(mode, brainLine).filter { it.isNotBlank() }.joinToString(" · "), MirsadIcons.Chip, BrandConfig.Aqua) { onOpen(SettingsPage.AI_PRIVACY) } }
   item {
    QuestionCard(t("ماذا يُسمح له", "What it may do"), if (s.trustAll) t("ينفّذ ما تطلبه دون سؤال", "Runs what you ask without asking") else t("يستأذنك في الخطوات الحساسة", "Asks before sensitive steps"),
     MirsadIcons.Shield, BrandConfig.Orchid, badge = if (missingPermissions > 0) t("ينقص $missingPermissions", "$missingPermissions missing") else null) { onOpen(SettingsPage.PERMISSIONS) }
   }
   item {
    QuestionCard(t("التطبيق ", "The app ") + ltr("v$version"), updateLine.ifBlank { t("افحص التحديث", "Check for update") }, MirsadIcons.Download, BrandConfig.Lilac, busy = updateBusy, onClick = onCheckUpdate)
   }
   item {
    TileGrid(listOf(
     Tile(t("المساعد والمظهر", "Assistant and look"), MirsadIcons.Sparkle) { onOpen(SettingsPage.ASSISTANT) },
     Tile(t("الذاكرة والمهارات", "Memory and skills"), MirsadIcons.Memory) { onOpen(SettingsPage.MEMORY) },
     Tile(t("الخصوصية", "Privacy"), MirsadIcons.Lock) { onOpen(SettingsPage.PRIVACY) },
     Tile(t("مركز الأمان", "Security center"), MirsadIcons.Shield) { onOpen(SettingsPage.SECURITY) },
     Tile(t("الأداء والتنزيل", "Performance"), MirsadIcons.Bolt) { onOpen(SettingsPage.SYSTEM) },
    ))
   }
   item {
    MoreSection(t("التشغيل المحلي (اختياري)", "On-device (optional)"), t("نماذج تعمل بلا إنترنت، احتياط للصوت الحي", "Models that work offline, a fallback for live voice"), MirsadIcons.Layers) {
     NavRow(t("النماذج المحلية", "On-device models"), t("نزّل نموذج فهم وسماع ليعمل بلا إنترنت", "Download understanding and listening models for offline use"), MirsadIcons.Layers, onClick = onModels)
    }
   }
   item {
    MoreSection(t("أدوات متقدمة", "Advanced tools"), null, MirsadIcons.Screen) {
     NavRow(t("فهم الشاشة", "Screen understanding"), null, MirsadIcons.Screen) { onOpen(SettingsPage.SCREEN) }
     NavRow(t("ميدان الاختبار", "Test arena"), null, MirsadIcons.Play, onClick = onArena)
     NavRow(t("التشخيص", "Diagnostics"), null, MirsadIcons.Phone) { onOpen(SettingsPage.DIAGNOSTICS) }
    }
   }
  }
  item { Text("${BrandConfig.NAME_EN} · ${BrandConfig.NAME_AR}" + (if (version.isNotBlank()) " · " + ltr("v$version") else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp)) }
 }
}

/** بطاقة كبيرة: عنوان وسطر واحد بقيمته الآن، والضغط يفتح صفحتها. */
@Composable
private fun QuestionCard(title: String, value: String, icon: ImageVector, accent: androidx.compose.ui.graphics.Color, badge: String? = null, live: Boolean = false, busy: Boolean = false, onClick: () -> Unit) {
 Row(
  Modifier.entrance().fillMaxWidth().glass(MaterialTheme.shapes.extraLarge)
   .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(accent.copy(alpha = 0.20f), androidx.compose.ui.graphics.Color.Transparent)))
   .pressable(enabled = !busy, onClick = onClick).padding(horizontal = 18.dp, vertical = 20.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
 ) {
  Icon(icon, null, Modifier.size(26.dp), tint = accent)
  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
   Text(title, style = MaterialTheme.typography.titleMedium)
   Swap(value) { Text(it, style = MaterialTheme.typography.bodyMedium, color = softColor(if (live) BrandConfig.Aqua else MaterialTheme.colorScheme.onSurfaceVariant), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
  }
  RevealOf(badge) { StatusChip(it, tone = Tone.WARN) }
  Swap(busy) { b -> if (b) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
  else Icon(MirsadIcons.Forward, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
 }
}

/** صفحات الإعدادات الفرعية؛ كل خيار مع سطر يشرح أثره. */
@Composable
fun SettingsSubPage(page: SettingsPage, s: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit, learnLine: String = "", gpuLine: String = "", onForget: () -> Unit = {}, onProviders: () -> Unit = {}, onClearMemory: () -> Unit) {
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
      Swap(s.aiMode) { mode -> Text(when (mode) {
       AiMode.LOCAL -> t("لا يغادر أي شيء هاتفك. للأوامر البسيطة.", "Nothing leaves your phone. For simple commands.")
       AiMode.HYBRID -> t("النموذج المحلي يعمل أولاً، ومزودك يعينه حين يتوفر الإنترنت.", "The local model works first; your provider helps when online.")
       AiMode.CLOUD -> t("كل التخطيط عبر مزودك. الأقوى للمهام الطويلة.", "All planning goes through your provider. Strongest for long tasks.")
      }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
      if (s.aiMode == AiMode.HYBRID) ToggleRow(t("مزودك يراجع النموذج المحلي", "Your provider checks the local model"), t("يصحح الخطأ قبل التنفيذ، ولا ينتظره إن تأخر", "Fixes mistakes before running, and isn't waited for"), s.cloudReview,
       help = t("يصل مزودك سؤالك وما قرره النموذج المحلي ونص الشاشة الظاهر. شاشات كلمات المرور ورموز البنوك والدفع لا تُرسل أبداً. إن لم يرد خلال 7 ثوانٍ ينفّذ مرصاد وحده.", "Your provider receives your request, what the local model decided, and the visible screen text. Password, bank code and payment screens are never sent. With no answer in 7 seconds Mirsad goes on by itself.")) { v -> onChange { it.copy(cloudReview = v) } }
      NavRow(t("المزودون والنماذج", "Providers and models"), null, MirsadIcons.Layers, onClick = onProviders)
     }
    }
    item {
     SectionCard(t("ماذا يرى المزود", "What the provider sees"), MirsadIcons.Screen) {
      ToggleRow(t("يرى الشاشة وهو يضع الخطة", "Sees the screen while planning"),
       if (s.aiMode == AiMode.LOCAL) t("غير متاح في «محلي فقط»", "Not available in Local only") else t("نص الشاشة الظاهر، بلا كلمات مرور", "Visible screen text, no passwords"),
       s.shareScreenWithCloud && s.aiMode != AiMode.LOCAL, enabled = s.aiMode != AiMode.LOCAL) { v -> onChange { it.copy(shareScreenWithCloud = v) } }
     }
    }
    item {
     SectionCard(t("قبل التنفيذ", "Before running"), MirsadIcons.Hand) {
      ToggleRow(t("المعاينة أولاً", "Preview first"), t("يعرض الخطة قبل أي نقرة", "Shows the plan before any tap"), s.dryRunFirst,
       help = t("يعرض الخطة ويطلب تأكيدك قبل أي نقرة. أوقفه ليبدأ فوراً، وتبقى الخطوات الحساسة بموافقتك.", "Shows the plan and asks before any tap. Turn off to start immediately; sensitive steps still ask.")) { v -> onChange { it.copy(dryRunFirst = v) } }
      ToggleRow(t("ابدأ قبل أن أكمل", "Start before I finish"), t("يفتح التطبيق المطلوب وأنت تتكلم", "Opens the app while you're still talking"), s.earlyStart && !s.dryRunFirst, enabled = !s.dryRunFirst) { v -> onChange { it.copy(earlyStart = v) } }
      ToggleRow(t("الثقة الكاملة", "Full trust"), t("ينفّذ ويرسل وينشر دون سؤال", "Runs, sends and posts without asking"), s.trustAll,
       help = t("ينفّذ كل الخطوات دون أن يسألك، حتى الإرسال والنشر. يبقى ممنوعاً دائماً: الدفع، الحذف، تسجيل الخروج، التثبيت، الحظر، وكلمات المرور. كل خطوة تُسجَّل في مركز الأمان.",
        "Runs every step without asking, even sending and posting. Always blocked: paying, deleting, logging out, installing, blocking, and passwords. Every step is logged in the security center.")) { v -> onChange { it.copy(trustAll = v) } }
     }
    }
    item {
     SectionCard(t("ما يتعلمه منك", "What it learns from you"), MirsadIcons.Memory) {
      ToggleRow(t("يتعلم في الخلفية", "Learns in the background"), learnLine.ifBlank { t("على هاتفك فقط", "On your phone only") }, s.learnInBackground,
       help = t("يتعلم أماكن الأزرار والشاشات وأسلوب ردودك، ويتذكر ما تقوله عن نفسك في المحادثة. يُحفظ على هاتفك مشفّراً. إن كنت تستخدم مزوداً سحابياً، يصله ما يعرفه عنك مع سؤالك.", "Learns buttons, screens and your reply style, and remembers what you say about yourself in conversation. Stored encrypted on your phone. If you use a cloud provider, what it knows about you is sent along with your question.")) { v -> onChange { it.copy(learnInBackground = v) } }
      var forget by remember { mutableStateOf(false) }
      TextButton(onClick = { forget = true }, modifier = Modifier.heightIn(min = 44.dp)) { Text(t("انسَ كل ما تعلمه", "Forget everything learned")) }
      if (forget) AlertDialog(onDismissRequest = { forget = false },
       confirmButton = { TextButton(onClick = { forget = false; onForget() }) { Text(t("انسَ", "Forget")) } },
       dismissButton = { TextButton(onClick = { forget = false }) { Text(t("إلغاء", "Cancel")) } },
       title = { Text(t("نسيان ما تعلمه؟", "Forget what it learned?")) },
       text = { Text(t("يمسح خريطة التطبيقات والطرق المحفوظة وأمثلة أسلوبك. سيعود أبطأ حتى يتعلم من جديد.", "Erases the app map, saved routes and your style examples. It will be slower until it learns again.")) })
     }
    }
   }
   SettingsPage.PRIVACY -> {
    item { ScreenHeader(t("السجل والخصوصية", "History and privacy"), t("ما يُحفظ على هاتفك ولمدة كم", "What is kept on your phone and for how long"), onBack) }
    item {
     SectionCard(t("سجل المهام", "Task history"), MirsadIcons.History) {
      ToggleRow(t("حفظ المهام", "Keep task history"), t("مشفّر على هاتفك فقط", "Encrypted, on your phone only"), s.historyEnabled) { v -> onChange { it.copy(historyEnabled = v) } }
      Text(t("مدة الاحتفاظ", "Keep for") + ": " + ltr("${s.retentionDays}") + t(" يوماً", " days"), style = MaterialTheme.typography.titleSmall)
      Slider(s.retentionDays.toFloat(), { v -> onChange { it.copy(retentionDays = v.toInt()) } }, valueRange = 1f..365f)
      ToggleRow(t("سجل الأوامر الصوتية", "Voice command log"), t("النص فقط، الصوت لا يُحفظ أبداً", "Text only; audio is never stored"), s.voiceLog) { v -> onChange { it.copy(voiceLog = v) } }
     }
    }
    item {
     SectionCard(t("تصوير الشاشة", "Screen capture"), MirsadIcons.Screen) {
      ToggleRow(t("حماية شاشات مرصاد من التصوير", "Block screenshots of Mirsad"), t("فعّلها إن كان هاتفك مشتركاً", "Turn on if your phone is shared"), s.secureScreen) { v -> onChange { it.copy(secureScreen = v) } }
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
     SectionCard(t("سرعة النموذج المحلي", "Local model speed"), MirsadIcons.Chip) {
      ToggleRow(t("معالج الرسوميات", "Graphics processor"), gpuLine.ifBlank { null }, s.gpu,
       help = t("يجرّبه مرصاد مرة لكل نموذج في عملية منفصلة، ولا يعتمده إلا إن أجاب صحيحاً وكان أسرع. عند أي خلل يعود للمعالج وحده.", "Mirsad tests it once per model in a separate process and only uses it if it answers correctly and faster. On any fault it goes back to the CPU by itself.")) { v -> onChange { it.copy(gpu = v) } }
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
   SectionCard(modifier = placed()) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
     IconBadge(p.icon, when (p.granted) { true -> Tone.GOOD; false -> Tone.WARN; null -> Tone.NEUTRAL })
     Column(Modifier.weight(1f)) {
      Text(p.title, style = MaterialTheme.typography.titleSmall)
      Swap(p.granted) { g -> Text(when (g) { true -> t("ممنوح", "Granted"); false -> t("غير ممنوح", "Not granted"); null -> t("يُطلب عند الاستخدام", "Asked when used") },
       style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
  if (events.isEmpty()) item(key = "empty") { EmptyState(MirsadIcons.Shield, t("لا أحداث", "No events"), t("ستظهر هنا القرارات الأمنية.", "Security decisions will appear here.")) }
  items(events, key = { it.id }) { e ->
   Column(row().fillMaxWidth().padding(vertical = 6.dp)) {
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
