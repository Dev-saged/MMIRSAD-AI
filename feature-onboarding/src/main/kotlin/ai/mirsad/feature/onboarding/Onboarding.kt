package ai.mirsad.feature.onboarding

import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.SettingsRules
import ai.mirsad.ui.IconBadge
import ai.mirsad.ui.LocalMirsad
import ai.mirsad.ui.Mascot
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.SectionCard
import ai.mirsad.ui.ToggleRow
import ai.mirsad.ui.Tone
import ai.mirsad.ui.t
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val PAGES = 5

/** إعداد أول تشغيل: اللغة، الاسم وعبارة التنبيه منفصلتين، الصوت، الخصوصية، شرح الأذونات. */
@Composable
fun OnboardingScreen(initial: AppSettings, onLanguage: (Boolean) -> Unit, onFinish: (AppSettings) -> Unit) {
 var page by rememberSaveable { mutableIntStateOf(0) }
 var draft by remember(initial.arabic) { mutableStateOf(initial) }
 var mood by remember { mutableStateOf(MascotMood.IDLE) }
 Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding().padding(20.dp)) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
   repeat(PAGES) { i ->
    Box(Modifier.padding(3.dp).height(6.dp).width(if (i == page) 26.dp else 10.dp).clip(CircleShape)
     .background(if (i <= page) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant))
   }
  }
  val still = LocalMirsad.current.reduceMotion
  AnimatedContent(page, Modifier.weight(1f), transitionSpec = {
   if (still) fadeIn() togetherWith fadeOut() else (slideInHorizontally { w -> if (targetState > initialState) w / 4 else -w / 4 } + fadeIn()) togetherWith fadeOut()
  }, label = "onboarding") { p ->
   Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    when (p) {
     0 -> Welcome(draft.arabic, mood, onTap = { mood = if (mood == MascotMood.HAPPY) MascotMood.IDLE else MascotMood.HAPPY }) { ar ->
      draft = draft.copy(arabic = ar, assistantName = if (ar) "مرصاد" else "Mirsad", wakePhrase = if (ar) "يا مرصاد" else "Hey Mirsad",
       speechLocale = if (ar) "ar-PS" else "en-US")
      onLanguage(ar)
     }
     1 -> Identity(draft) { draft = it }
     2 -> VoicePage(draft) { draft = it }
     3 -> Privacy(draft) { draft = it }
     else -> PermissionsIntro()
    }
   }
  }
  Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
   if (page > 0) OutlinedButton(onClick = { page-- }, Modifier.heightIn(min = 52.dp)) { Text(t("السابق", "Back")) }
   Spacer(Modifier.weight(1f))
   val valid = draft.assistantName.isNotBlank() && draft.wakePhrase.isNotBlank()
   Button(
    onClick = { if (page < PAGES - 1) page++ else onFinish(SettingsRules.sanitize(draft.copy(onboarded = true))) },
    enabled = page != 1 || valid, modifier = Modifier.heightIn(min = 52.dp),
   ) { Text(if (page < PAGES - 1) t("التالي", "Next") else t("ابدأ مع ${draft.assistantName}", "Start with ${draft.assistantName}")) }
  }
 }
}

@Composable
private fun Welcome(arabic: Boolean, mood: MascotMood, onTap: () -> Unit, onLanguage: (Boolean) -> Unit) {
 Mascot(mood, Modifier.fillMaxWidth().height(240.dp), label = t("شخصية مرصاد", "Mirsad character"), onTap = onTap)
 Text(t("أهلاً، أنا مرصاد", "Hi, I'm Mirsad"), style = MaterialTheme.typography.displaySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
 Text(
  t("أفهم كلامك، وأقرأ شاشتك بإذنك، وأنفّذ المهام خطوة بخطوة وأتحقق من كل خطوة قبل أن أقول إنها تمت.",
   "I understand what you say, read your screen with your permission, and carry out tasks step by step, verifying each one before I call it done."),
  style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
  modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
 )
 Text(t("اختر لغة الواجهة", "Choose the interface language"), style = MaterialTheme.typography.titleSmall)
 Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
  Choice("العربية", arabic, Modifier.weight(1f)) { onLanguage(true) }
  Choice("English", !arabic, Modifier.weight(1f)) { onLanguage(false) }
 }
}

@Composable
private fun Choice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
 val c = MaterialTheme.colorScheme
 Box(
  modifier.heightIn(min = 52.dp).clip(MaterialTheme.shapes.medium)
   .background(if (selected) c.secondaryContainer else c.surface)
   .border(if (selected) 2.dp else 1.dp, if (selected) c.secondary else c.outlineVariant, MaterialTheme.shapes.medium)
   .clickable(role = Role.RadioButton, onClick = onClick).padding(14.dp),
  contentAlignment = Alignment.Center,
 ) { Text(label, style = MaterialTheme.typography.titleSmall) }
}

@Composable
private fun Identity(s: AppSettings, onChange: (AppSettings) -> Unit) {
 Text(t("سمِّ مساعدك", "Name your assistant"), style = MaterialTheme.typography.headlineMedium)
 Text(t("الاسم وعبارة التنبيه منفصلان. يمكنك تغيير أي منهما لاحقاً من الإعدادات.",
  "The name and the wake phrase are separate. You can change either later in Settings."),
  color = MaterialTheme.colorScheme.onSurfaceVariant)
 OutlinedTextField(s.assistantName, { onChange(s.copy(assistantName = it.take(30))) }, Modifier.fillMaxWidth(),
  label = { Text(t("اسم المساعد", "Assistant name")) }, singleLine = true)
 OutlinedTextField(s.wakePhrase, { onChange(s.copy(wakePhrase = it.take(40))) }, Modifier.fillMaxWidth(),
  label = { Text(t("عبارة التنبيه", "Wake phrase")) }, singleLine = true,
  supportingText = { Text(t("مثال: يا مرصاد. الاستماع لها لا يعمل إلا إذا فعّلته بنفسك.", "Example: Hey Mirsad. Listening for it only runs if you turn it on.")) })
}

@Composable
private fun VoicePage(s: AppSettings, onChange: (AppSettings) -> Unit) {
 Text(t("صوتك ولهجتك", "Your voice and dialect"), style = MaterialTheme.typography.headlineMedium)
 Text(t("اختر لغة التعرّف على الكلام. الفلسطينية هي الافتراضية، ويمكنك المزج بين العربية والإنجليزية.",
  "Pick the speech-recognition language. You can mix Arabic and English."), color = MaterialTheme.colorScheme.onSurfaceVariant)
 val names = mapOf("ar-PS" to t("عربي فلسطيني", "Arabic (Palestine)"), "ar-SA" to t("عربي سعودي", "Arabic (Saudi)"),
  "ar-EG" to t("عربي مصري", "Arabic (Egypt)"), "ar-JO" to t("عربي أردني", "Arabic (Jordan)"), "ar-AE" to t("عربي إماراتي", "Arabic (UAE)"),
  "ar-MA" to t("عربي مغربي", "Arabic (Morocco)"), "en-US" to "English (US)", "en-GB" to "English (UK)")
 SettingsRules.speechLocales.chunked(2).forEach { row ->
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   row.forEach { tag -> Choice(names[tag] ?: tag, s.speechLocale == tag, Modifier.weight(1f)) { onChange(s.copy(speechLocale = tag)) } }
  }
 }
 Text(t("سرعة الكلام", "Speech rate") + " · ${"%.1f".format(s.ttsRate)}×", style = MaterialTheme.typography.titleSmall)
 Slider(s.ttsRate, { onChange(s.copy(ttsRate = it)) }, valueRange = 0.5f..2f, steps = 5)
}

@Composable
private fun Privacy(s: AppSettings, onChange: (AppSettings) -> Unit) {
 Text(t("أين يفكّر مرصاد؟", "Where does Mirsad think?"), style = MaterialTheme.typography.headlineMedium)
 ModeCard(MirsadIcons.Phone, t("محلي فقط", "Local only"), t("لا يغادر أي شيء هاتفك حتى مع وجود الإنترنت. موصى به.", "Nothing leaves your phone, even when online. Recommended."), s.aiMode == AiMode.LOCAL) { onChange(s.copy(aiMode = AiMode.LOCAL)) }
 ModeCard(MirsadIcons.Layers, t("هجين تلقائي", "Automatic hybrid"), t("المحلي أولاً، ويستعين بمزوّد تختاره عند الحاجة وبموافقتك.", "Local first; uses a provider you choose when needed, with your consent."), s.aiMode == AiMode.HYBRID) { onChange(s.copy(aiMode = AiMode.HYBRID)) }
 ModeCard(MirsadIcons.Cloud, t("سحابي فقط", "Cloud only"), t("يستخدم مزودك المفضل دائماً. قد تترتب رسوم.", "Always uses your preferred provider. Charges may apply."), s.aiMode == AiMode.CLOUD) { onChange(s.copy(aiMode = AiMode.CLOUD)) }
 ToggleRow(t("سجل المهام", "Task history"), t("يُحفظ مشفراً على الهاتف ويمكنك حذفه متى شئت.", "Stored encrypted on the phone; delete it any time."), s.historyEnabled) { onChange(s.copy(historyEnabled = it)) }
}

@Composable
private fun ModeCard(icon: ImageVector, title: String, body: String, selected: Boolean, onClick: () -> Unit) {
 val c = MaterialTheme.colorScheme
 Row(
  Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
   .background(if (selected) c.secondaryContainer else c.surface)
   .border(if (selected) 2.dp else 1.dp, if (selected) c.secondary else c.outlineVariant, MaterialTheme.shapes.large)
   .clickable(role = Role.RadioButton, onClick = onClick).padding(16.dp),
  horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
 ) {
  IconBadge(icon, if (selected) Tone.WARN else Tone.NEUTRAL, 42)
  Column(Modifier.weight(1f)) {
   Text(title, style = MaterialTheme.typography.titleMedium)
   Text(body, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
  }
  RadioButton(selected, onClick)
 }
}

@Composable
private fun PermissionsIntro() {
 Text(t("الأذونات عند الحاجة فقط", "Permissions only when needed"), style = MaterialTheme.typography.headlineMedium)
 Text(t("لن نطلب أي إذن الآن. عند أول استخدام لكل ميزة نشرح السبب ثم يطلب Android موافقتك. رفض إذن يعطّل ميزته فقط.",
  "Nothing is requested now. The first time you use a feature we explain why, then Android asks you. Declining disables only that feature."),
  color = MaterialTheme.colorScheme.onSurfaceVariant)
 SectionCard {
  Perm(MirsadIcons.Mic, t("الميكروفون", "Microphone"), t("لسماع أوامرك الصوتية.", "To hear your voice commands."))
  Perm(MirsadIcons.Screen, t("إمكانية الوصول", "Accessibility"), t("لقراءة عناصر الشاشة وتنفيذ النقر والكتابة والتمرير.", "To read on-screen elements and tap, type and scroll."))
  Perm(MirsadIcons.Pip, t("الإشعارات", "Notifications"), t("لإظهار حالة المهمة وزر الإيقاف أثناء العمل.", "To show task status and a stop button while working."))
  Perm(MirsadIcons.Screen, t("التقاط الشاشة", "Screen capture"), t("فقط عندما لا تكفي عناصر الواجهة، وبموافقة النظام كل مرة.", "Only when UI elements are not enough, with system consent each time."))
  Perm(MirsadIcons.Download, t("الإنترنت", "Internet"), t("لتنزيل النماذج ومزوديك فقط. الوضع المحلي لا يرسل شيئاً.", "Only for model downloads and your providers. Local mode sends nothing."))
 }
}

@Composable
private fun Perm(icon: ImageVector, title: String, body: String) {
 Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
  IconBadge(icon)
  Column { Text(title, style = MaterialTheme.typography.titleSmall); Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
 }
}
