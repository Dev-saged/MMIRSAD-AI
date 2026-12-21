package ai.mirsad.feature.voice

import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.SettingsRules
import ai.mirsad.ui.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp

data class EngineRow(val key: String, val title: String, val detail: String, val available: Boolean, val offline: Boolean)

data class VoiceUiState(
 val settings: AppSettings,
 val engines: List<EngineRow>,
 val active: String?,
 val whisperReady: Boolean,
 val voices: List<Pair<String, Boolean>>,
 val level: Float,
 val testing: Boolean,
 val heard: String?,
 val micGranted: Boolean,
 val wakeRunning: Boolean,
 val neuralReady: Boolean = false,
 val previewing: String? = null,
)

class VoiceActions(
 val back: () -> Unit,
 val change: ((AppSettings) -> AppSettings) -> Unit,
 val testMic: () -> Unit,
 val stopTest: () -> Unit,
 val testSpeak: () -> Unit,
 val openModels: () -> Unit,
 val toggleWake: (Boolean) -> Unit,
 val requestMic: () -> Unit,
 val preview: (String, String) -> Unit = { _, _ -> },
 val connectFree: () -> Unit = {},
)

/** شاشة الصوت: محرك التعرف ولغته، صوت النطق، وعبارة التنبيه مع حدودها الحقيقية. */
@Composable
fun VoiceScreen(st: VoiceUiState, a: VoiceActions) {
 val s = st.settings
 val local = s.aiMode == ai.mirsad.memory.AiMode.LOCAL
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("الصوت", "Voice"), t("الاستماع والنطق والتنبيه", "Listening, speech and wake"), onBack = a.back) }
  if (!st.micGranted) item {
   SectionCard(t("إذن الميكروفون", "Microphone access"), MirsadIcons.Mic) {
    Text(t("يحتاج مرصاد الميكروفون فقط حين تضغط زر الاستماع أو تفعّل التنبيه.", "Mirsad uses the microphone only when you tap listen or enable wake."), style = MaterialTheme.typography.bodyMedium)
    Button(onClick = a.requestMic, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("السماح", "Allow")) }
   }
  }
  item {
   SectionCard(t("جرّب الاستماع", "Try listening"), MirsadIcons.Wave) {
    LevelMeter(st.level, st.testing)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
     if (st.testing) OutlinedButton(onClick = a.stopTest, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Stop, null); Spacer(Modifier.width(6.dp)); Text(t("إيقاف", "Stop")) }
     else Button(onClick = a.testMic, enabled = st.micGranted && st.active != null, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Mic, null); Spacer(Modifier.width(6.dp)); Text(t("تحدّث الآن", "Speak now")) }
     st.active?.let { k -> st.engines.firstOrNull { it.key == k }?.let { StatusChip(it.title, if (it.offline) MirsadIcons.Lock else MirsadIcons.Cloud, if (it.offline) Tone.GOOD else Tone.WARN) } }
    }
    st.heard?.let { Text(it.ifBlank { t("لم أسمع شيئاً واضحاً.", "Nothing clear was heard.") }, style = MaterialTheme.typography.bodyLarge) }
    if (st.active == null) Text(t("لا يوجد محرك متاح؛ نزّل Whisper أو ثبّت التعرف على الجهاز.", "No engine available; download Whisper or install on-device recognition."), color = MaterialTheme.colorScheme.error)
   }
  }
  item {
   SectionCard(t("محرك التعرف", "Recognition engine"), MirsadIcons.Chip) {
    EngineChoice(t("تلقائي", "Automatic"), t("أفضل محرك محلي متاح", "Best available on-device engine"), s.sttEngine == "auto", true, MirsadIcons.Sparkle) { a.change { it.copy(sttEngine = "auto") } }
    st.engines.forEach { e ->
     EngineChoice(e.title, e.detail, s.sttEngine == e.key, e.available && (e.offline || (s.onlineVoice && !local)), if (e.offline) MirsadIcons.Lock else MirsadIcons.Cloud) { a.change { it.copy(sttEngine = e.key) } }
    }
    if (!st.whisperReady) NavRow(t("تنزيل Whisper", "Download Whisper"), t("تعرّف محلي بالكامل يعمل على كل الأجهزة", "Fully offline recognition on any device"), MirsadIcons.Download) { a.openModels() }
    ToggleRow(t("السماح بالخدمات السحابية للصوت", "Allow cloud voice services"),
     if (local) t("معطّل في وضع «محلي فقط»", "Disabled in Local Only mode") else t("قد يرسل الصوت لخدمة النظام عبر الإنترنت", "Audio may go to the system's online service"),
     s.onlineVoice && !local, enabled = !local) { v -> a.change { it.copy(onlineVoice = v) } }
    Text(t("لغة التعرف", "Recognition language"), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
     SettingsRules.speechLocales.forEach { tag -> FilterChip(s.speechLocale == tag, { a.change { it.copy(speechLocale = tag) } }, { Text(ltr(tag)) }) }
    }
   }
  }
  item { HumanVoice(st, a) }
  item {
   SectionCard(t("صوت الجهاز (احتياطي)", "Device voice (fallback)"), MirsadIcons.Speaker) {
    if (st.voices.isEmpty()) Text(t("لا توجد أصوات مثبتة لهذه اللغة؛ ثبّتها من إعدادات تحويل النص إلى كلام.", "No installed voices for this language; add one in text-to-speech settings."), style = MaterialTheme.typography.bodyMedium)
    else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
     st.voices.forEachIndexed { i, (name, net) ->
      FilterChip(s.ttsVoice == name || (s.ttsVoice.isBlank() && i == 0), { a.change { it.copy(ttsVoice = name) } },
       { Text(ltr(t("صوت", "Voice") + " " + (i + 1)) + if (net) " · " + t("سحابي", "online") else "") },
       enabled = !net || (s.onlineVoice && !local))
     }
    }
    Text(t("السرعة", "Rate") + " " + ltr("%.1f×".format(s.ttsRate)), style = MaterialTheme.typography.titleSmall)
    Slider(s.ttsRate, { v -> a.change { it.copy(ttsRate = v) } }, valueRange = 0.5f..2f, steps = 5)
    Text(t("الطبقة", "Pitch") + " " + ltr("%.1f×".format(s.ttsPitch)), style = MaterialTheme.typography.titleSmall)
    Slider(s.ttsPitch, { v -> a.change { it.copy(ttsPitch = v) } }, valueRange = 0.5f..2f, steps = 5)
    OutlinedButton(onClick = a.testSpeak, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(6.dp)); Text(t("اسمع التجربة", "Play sample")) }
   }
  }
  item {
   SectionCard(t("التنبيه بالصوت", "Wake by voice"), MirsadIcons.Bolt) {
    Text(t("قل «${s.wakePhrase}» ثم الأمر، أو «${s.assistantName} توقف» لإيقاف أي مهمة.", "Say “${s.wakePhrase}” then a command, or “${s.assistantName} stop” to stop any task."), style = MaterialTheme.typography.bodyMedium)
    ToggleRow(t("تشغيل التنبيه", "Enable wake"),
     if (!st.whisperReady) t("يحتاج نموذج Whisper المحلي", "Needs the local Whisper model") else if (st.wakeRunning) t("يستمع الآن والإشعار ظاهر", "Listening now, notification shown") else null,
     s.wakeEnabled, enabled = st.whisperReady && st.micGranted, onChange = a.toggleWake)
    Text(t("الحساسية", "Sensitivity") + " " + ltr("%.0f%%".format((0.9f - s.wakeSensitivity) / 0.35f * 100)), style = MaterialTheme.typography.titleSmall)
    Slider(0.9f + 0.55f - s.wakeSensitivity, { v -> a.change { it.copy(wakeSensitivity = 0.9f + 0.55f - v) } }, valueRange = 0.55f..0.9f)
    Text(t("حدود صريحة: يعمل التنبيه والشاشة مضاءة والإشعار ظاهر، ويتوقف عند إطفاء الشاشة، ولا يبدأ تلقائياً بعد إعادة التشغيل. يُعالَج الصوت على الجهاز ولا يُحفظ.",
     "Honest limits: wake works while the screen is on and its notification is shown, pauses when the screen is off and does not start after reboot. Audio is processed on the device and never stored."),
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
 }
}

@Composable
private fun EngineChoice(title: String, detail: String, selected: Boolean, enabled: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
 Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
  RadioButton(selected, onClick, enabled = enabled)
  Column(Modifier.weight(1f)) {
   Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
   Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
 }
}

/** مؤشر مستوى الصوت: أعمدة تتبع الطاقة بنابض مرن، وتهدأ حين لا يُستمع. */
@Composable
private fun LevelMeter(level: Float, active: Boolean) {
 val v by animateFloatAsState(if (active) (level * 9f).coerceIn(0f, 1f) else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "level")
 val gold = MaterialTheme.colorScheme.primary
 val track = MaterialTheme.colorScheme.surfaceVariant
 Canvas(Modifier.fillMaxWidth().height(44.dp)) {
  val bars = 21; val w = size.width / (bars * 1.6f); val mid = bars / 2
  for (i in 0 until bars) {
   val fall = 1f - kotlin.math.abs(i - mid) / mid.toFloat()
   val h = size.height * (0.12f + 0.88f * v * (0.35f + 0.65f * fall))
   val x = i * w * 1.6f + w * 0.3f
   drawRoundRect(if (v > 0.02f) gold.copy(alpha = 0.45f + 0.55f * fall) else track, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
  }
 }
}

/** الصوت البشري: أصوات رجالية ونسائية بمعاينة مسموعة ونبرة يختارها المستخدم. */
@Composable
private fun HumanVoice(st: VoiceUiState, a: VoiceActions) {
 val s = st.settings
 val ar = LocalMirsad.current.arabic
 SectionCard(t("الصوت البشري", "Human voice"), MirsadIcons.Sparkle) {
  if (!st.neuralReady) {
   Text(t("صوت طبيعي معبّر بالعربية والإنجليزية بدل صوت الجهاز الآلي. يحتاج مفتاح Gemini المجاني مرة واحدة.", "A natural, expressive voice in Arabic and English instead of the robotic device voice. Needs a free Gemini key once."), style = MaterialTheme.typography.bodyMedium)
   Button(onClick = a.connectFree, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t("اربط Gemini المجاني", "Connect free Gemini")) }
  }
  Text(t("المحرك", "Engine"), style = MaterialTheme.typography.titleSmall)
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   listOf("auto" to t("بشري ثم الجهاز", "Human, then device"), "device" to t("الجهاز فقط", "Device only")).forEach { (k, label) ->
    FilterChip(s.voiceEngine == k, { a.change { it.copy(voiceEngine = k) } }, { Text(label) })
   }
  }
  Text(t("النبرة", "Tone"), style = MaterialTheme.typography.titleSmall)
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
   ai.mirsad.ai.VoiceTone.entries.forEach { tone ->
    FilterChip(s.voiceTone.equals(tone.name, true), { a.change { it.copy(voiceTone = tone.name.lowercase()) } }, { Text(if (ar) tone.ar else tone.en) })
   }
  }
  listOf(true to t("أصوات رجالية", "Male voices"), false to t("أصوات نسائية", "Female voices")).forEach { (male, title) ->
   Text(title, style = MaterialTheme.typography.titleSmall)
   ai.mirsad.ai.CloudVoice.voices.filter { it.male == male }.forEach { v ->
    val chosen = s.neuralVoice == v.id
    Surface(shape = MaterialTheme.shapes.medium, color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, onClick = { a.change { it.copy(neuralVoice = v.id) } }) {
     Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(if (ar) v.ar else v.en, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      if (chosen) Icon(MirsadIcons.Check, null, tint = MaterialTheme.colorScheme.primary)
      IconButton(onClick = { a.preview(v.id, s.voiceTone) }, enabled = st.neuralReady && st.previewing == null) {
       if (st.previewing == v.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(MirsadIcons.Play, t("اسمع", "Listen"))
      }
     }
    }
   }
  }
 }
}
