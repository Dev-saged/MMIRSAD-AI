package ai.mirsad.feature.voice

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedContent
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
 val wakeStatus: String? = null,
 val wakeHeard: String = "",
 val teaching: String? = null,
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
 val teachName: () -> Unit = {},
 val forgetName: () -> Unit = {},
)

/** شاشة الصوت: محرك التعرف ولغته، صوت النطق، وعبارة التنبيه مع حدودها الحقيقية. */
@Composable
fun VoiceScreen(st: VoiceUiState, a: VoiceActions) {
 val s = st.settings
 val local = s.aiMode == ai.mirsad.memory.AiMode.LOCAL
 var tab by rememberSaveable { mutableIntStateOf(0) }
 var showDevice by rememberSaveable { mutableStateOf(false) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("كيف يسمع ويتكلم", "How it hears and speaks"), null, onBack = a.back) }
  item { SegmentedTabs(listOf(t("صوته", "Voice"), t("سماعه", "Hearing"), t("اسمه", "Wake name")), tab) { tab = it } }
  if (tab == 0) {
   item { HumanVoice(st, a) }
   item { NavRow(t("صوت الجهاز الاحتياطي", "Device fallback voice"), t("يُستخدم فقط إن لم يتوفر الصوت البشري", "Used only when the human voice isn't available"), MirsadIcons.Speaker, Tone.NEUTRAL) { showDevice = !showDevice } }
  }
  if (tab != 0 && !st.micGranted) item {
   SectionCard(t("إذن الميكروفون", "Microphone access"), MirsadIcons.Mic) {
    Text(t("يحتاج مرصاد الميكروفون فقط حين تضغط زر الاستماع أو تفعّل التنبيه.", "Mirsad uses the microphone only when you tap listen or enable wake."), style = MaterialTheme.typography.bodyMedium)
    Button(onClick = a.requestMic, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("السماح", "Allow")) }
   }
  }
  if (tab == 1) item {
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
  if (tab == 1) item {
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
  if (tab == 0 && showDevice) item {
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
  if (tab == 2) item {
   SectionCard(t("التنبيه بالصوت", "Wake by voice"), MirsadIcons.Bolt) {
    st.wakeStatus?.let { LivePill(it, st.wakeRunning, if (st.wakeRunning) BrandConfig.Aqua else MaterialTheme.colorScheme.error) }
    Text(t("قل «${s.wakePhrase}» ثم الأمر، أو «${s.assistantName} توقف» لإيقاف أي مهمة.", "Say “${s.wakePhrase}” then a command, or “${s.assistantName} stop” to stop any task."), style = MaterialTheme.typography.bodyMedium)
    ToggleRow(t("تشغيل التنبيه", "Enable wake"),
     if (!st.whisperReady) t("يحتاج نموذج Whisper المحلي", "Needs the local Whisper model") else if (st.wakeRunning) t("يستمع الآن والإشعار ظاهر", "Listening now, notification shown") else null,
     s.wakeEnabled, enabled = st.whisperReady && st.micGranted, onChange = a.toggleWake)
    if (st.wakeHeard.isNotBlank()) Text(t("آخر ما سمعته: ", "Last heard: ") + "«${st.wakeHeard}»", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().glass().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
     Text(t("علّمني كيف أسمع اسمي", "Teach me how I hear my name"), style = MaterialTheme.typography.titleSmall)
     Text(t("نادني باسمي ثلاث مرات كما تناديني عادة. أحفظ كيف يصلني صوتك، فأنتبه لك أسرع. يبقى على هاتفك.", "Call my name three times the way you normally do. I keep how your voice reaches me, so I notice you faster. Stays on your phone."),
      style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     st.teaching?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
     Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = a.teachName, enabled = st.teaching == null && st.whisperReady && st.micGranted) { Icon(MirsadIcons.Mic, null); Spacer(Modifier.width(6.dp)); Text(t("ابدأ", "Start")) }
      if (s.wakeLearned.isNotEmpty()) TextButton(onClick = a.forgetName) { Text(t("انسَ ما تعلمته", "Forget it") + " (" + ltr("${s.wakeLearned.size}") + ")") }
     }
    }
    Text(t("الحساسية", "Sensitivity") + " " + ltr("%.0f%%".format((0.9f - s.wakeSensitivity) / 0.35f * 100)), style = MaterialTheme.typography.titleSmall)
    Slider(0.9f + 0.55f - s.wakeSensitivity, { v -> a.change { it.copy(wakeSensitivity = 0.9f + 0.55f - v) } }, valueRange = 0.55f..0.9f)
    Text(t("يستمع والإشعار ظاهر، حتى والشاشة مطفأة. حين يسمع اسمه يرد «نعم؟ أنا أسمعك». يعود للعمل عند فتح التطبيق بعد إعادة التشغيل. يُعالَج الصوت على الجهاز ولا يُحفظ.",
     "Listens while its notification is shown, even with the screen off. When it hears its name it answers “Yes? I'm listening.” It resumes when you open the app after a reboot. Audio is processed on the device and never stored."),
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

/** الصوت البشري: صوت واحد في المنتصف تقلّبه، تسمعه بلمسة، ثم تعتمده. */
@Composable
private fun HumanVoice(st: VoiceUiState, a: VoiceActions) {
 val s = st.settings
 val ar = LocalMirsad.current.arabic
 val all = ai.mirsad.ai.CloudVoice.voices
 var male by rememberSaveable { mutableStateOf(all.firstOrNull { it.id == s.neuralVoice }?.male ?: true) }
 val list = all.filter { it.male == male }
 var index by rememberSaveable(male) { mutableIntStateOf(list.indexOfFirst { it.id == s.neuralVoice }.coerceAtLeast(0)) }
 val v = list[index.coerceIn(0, list.lastIndex)]
 Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
  if (!st.neuralReady) Column(Modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
   Text(t("صوت طبيعي معبّر بدل صوت الجهاز الآلي. يحتاج مفتاح Gemini المجاني مرة واحدة، وبلا إنترنت يتحول إلى صوت «كريم» المحلي.", "A natural, expressive voice instead of the robotic device voice. Needs a free Gemini key once; offline it switches to the local “Kareem” voice."), style = MaterialTheme.typography.bodyMedium)
   Button(onClick = a.connectFree, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(t("اربط Gemini المجاني", "Connect free Gemini")) }
  }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
   IconButton(onClick = { index = (index - 1 + list.size) % list.size }, modifier = Modifier.size(48.dp).glass(CircleShape)) { Icon(MirsadIcons.Back, t("السابق", "Previous")) }
   PresenceOrb(if (st.previewing == v.id) OrbState.SPEAKING else OrbState.IDLE, size = 170.dp, label = t("اسمع", "Listen") + " " + v.id) {
    if (st.neuralReady && st.previewing == null) a.preview(v.id, s.voiceTone)
   }
   IconButton(onClick = { index = (index + 1) % list.size }, modifier = Modifier.size(48.dp).glass(CircleShape)) { Icon(MirsadIcons.Forward, t("التالي", "Next")) }
  }
  AnimatedContent(v, label = "voice") { cur ->
   Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text((if (ar) cur.ar else cur.en).substringBefore(" —"), style = MaterialTheme.typography.headlineMedium)
    Text((if (ar) cur.ar else cur.en).substringAfter("— ", "") + " · " + ltr("${index + 1}/${list.size}"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  SegmentedTabs(listOf(t("رجالي", "Male"), t("نسائي", "Female")), if (male) 0 else 1, Modifier.fillMaxWidth(0.7f)) { male = it == 0 }
  Column(Modifier.fillMaxWidth().glass().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
   val tones = ai.mirsad.ai.VoiceTone.entries
   SegmentedTabs(tones.map { if (ar) it.ar else it.en }, tones.indexOfFirst { it.name.equals(s.voiceTone, true) }.coerceAtLeast(0)) { i -> a.change { it.copy(voiceTone = tones[i].name.lowercase()) } }
   Row(verticalAlignment = Alignment.CenterVertically) {
    Text(t("السرعة", "Speed"), style = MaterialTheme.typography.titleSmall)
    Slider(s.ttsRate, { r -> a.change { it.copy(ttsRate = r) } }, Modifier.weight(1f).padding(horizontal = 10.dp), valueRange = 0.6f..1.6f)
    Text(ltr("%.1f×".format(s.ttsRate)), style = MaterialTheme.typography.labelLarge)
   }
   Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf("auto" to t("بشري ثم المحلي", "Human, then local"), "device" to t("الجهاز فقط", "Device only")).forEach { (k, label) ->
     FilterChip(s.voiceEngine == k, { a.change { it.copy(voiceEngine = k) } }, { Text(label) })
    }
   }
  }
  val chosen = s.neuralVoice == v.id
  Button(onClick = { a.change { it.copy(neuralVoice = v.id) } }, enabled = !chosen, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.large) {
   Text(if (chosen) t("هذا صوت مرصاد الآن", "This is Mirsad's voice now") else t("اعتمد صوت ", "Use the voice ") + (if (ar) v.ar else v.en).substringBefore(" —"))
  }
 }
}
