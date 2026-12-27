package ai.mirsad.feature.voice

import ai.mirsad.ui.motion.Swap
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.shape.CircleShape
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

/** صوت على الهاتف: [ready] نُزّل، و[progress] نسبة التنزيل الجاري، و[size] حجمه حين لم يُنزَّل. */
data class OfflineRow(val id: String, val male: Boolean, val name: String, val trait: String, val ready: Boolean, val progress: Int? = null, val size: String = "")

data class VoiceUiState(
 val settings: AppSettings,
 val engines: List<EngineRow>,
 val active: String?,
 val whisperReady: Boolean,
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
 /** أصوات الهاتف: ما نُزّل منها وما يُنزَّل الآن. */
 val offline: List<OfflineRow> = emptyList(),
 /** الصوت المتكلم فعلاً حين لا يوجد صوت سحابي. */
 val speaker: String? = null,
 val online: Boolean = true,
 /** نتيجة آخر تجربة تعذّرت: الصوت وسببه. */
 val trial: Pair<String, String>? = null,
 /** أصوات سحابية جُرّبت من قبل فتُسمع بلا إنترنت. */
 val kept: Set<String> = emptySet(),
 /** نموذج السماع الدقيق: null إن كان مثبتاً، وإلا نسبة تنزيله (-1 لم يبدأ). */
 val ears: Float? = null,
)

class VoiceActions(
 val back: () -> Unit,
 val change: ((AppSettings) -> AppSettings) -> Unit,
 val testMic: () -> Unit,
 val stopTest: () -> Unit,
 val openModels: () -> Unit,
 val toggleWake: (Boolean) -> Unit,
 val requestMic: () -> Unit,
 val preview: (String) -> Unit = {},
 val connectFree: () -> Unit = {},
 val teachName: () -> Unit = {},
 val forgetName: () -> Unit = {},
 val download: (String) -> Unit = {},
 val getEars: () -> Unit = {},
)

/** شاشة الصوت: محرك التعرف ولغته، صوت النطق، وعبارة التنبيه مع حدودها الحقيقية. */
@Composable
fun VoiceScreen(st: VoiceUiState, a: VoiceActions) {
 val s = st.settings
 val local = s.aiMode == ai.mirsad.memory.AiMode.LOCAL
 var tab by rememberSaveable { mutableIntStateOf(0) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("كيف يسمع ويتكلم", "How it hears and speaks"), null, onBack = a.back) }
  item { SegmentedTabs(listOf(t("صوته", "Voice"), t("سماعه", "Hearing"), t("اسمه", "Wake name")), tab) { tab = it } }
  if (tab == 0) {
   item { HumanVoice(st, a) }
   item {
    val ar = LocalMirsad.current.arabic
    val tones = ai.mirsad.ai.VoiceTone.entries
    val tone = tones.indexOfFirst { it.name.equals(s.voiceTone, true) }.coerceAtLeast(0)
    MoreSection(t("النبرة والسرعة", "Tone and speed"), (if (ar) tones[tone].ar else tones[tone].en) + " · " + ltr("%.1f×".format(s.ttsRate)), MirsadIcons.Wave) {
     SegmentedTabs(tones.map { if (ar) it.ar else it.en }, tone) { i -> a.change { it.copy(voiceTone = tones[i].name.lowercase()) } }
     Row(verticalAlignment = Alignment.CenterVertically) {
      Text(t("سرعة أصوات الهاتف", "Phone voices' speed"), style = MaterialTheme.typography.titleSmall)
      Slider(s.ttsRate, { r -> a.change { it.copy(ttsRate = r) } }, Modifier.weight(1f).padding(horizontal = 10.dp), valueRange = 0.6f..1.6f)
     }
    }
   }
  }
  if (tab != 0 && !st.micGranted) item {
   SectionCard(t("إذن الميكروفون", "Microphone access"), MirsadIcons.Mic) {
    Text(t("يحتاج مرصاد الميكروفون فقط حين تضغط زر الاستماع أو تفعّل التنبيه.", "Mirsad uses the microphone only when you tap listen or enable wake."), style = MaterialTheme.typography.bodyMedium)
    Button(onClick = a.requestMic, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("السماح", "Allow")) }
   }
  }
  if (tab == 1 || tab == 2) st.ears?.let { p -> item { EarsCard(p, a.getEars) } }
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
   MoreSection(t("المحرك واللغة", "Engine and language"), (st.engines.firstOrNull { it.key == st.active }?.title ?: t("لا يوجد", "None")) + " · " + ltr(s.speechLocale), MirsadIcons.Chip) {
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
  if (tab == 2) {
   item {
    SectionCard {
     Row(verticalAlignment = Alignment.CenterVertically) {
      st.wakeStatus?.let { LivePill(it, st.wakeRunning, if (st.wakeRunning) BrandConfig.Aqua else MaterialTheme.colorScheme.error, Modifier.weight(1f, fill = false)) }
      Spacer(Modifier.weight(1f))
      HelpButton(t("التنبيه بالصوت", "Wake by voice"), t("قل «${s.wakePhrase}» ثم الأمر، أو «${s.assistantName} توقف» لإيقاف أي مهمة.\n\nيستمع والإشعار ظاهر، حتى والشاشة مطفأة، ويصمت سمعه وهو يتكلم. بعد إعادة تشغيل الهاتف يعود عند فتح التطبيق. يُعالَج الصوت على الجهاز ولا يُحفظ.",
       "Say “${s.wakePhrase}” then a command, or “${s.assistantName} stop” to stop any task.\n\nIt listens while its notification is shown, even with the screen off, and pauses listening while it speaks. After a reboot it resumes when you open the app. Audio is processed on the device and never stored."))
     }
     ToggleRow(t("ينتبه حين تناديه", "Answers when you call"), if (!st.whisperReady) t("يحتاج نموذج السماع", "Needs the listening model") else "«${s.wakePhrase}»",
      s.wakeEnabled, enabled = st.whisperReady && st.micGranted, onChange = a.toggleWake)
     if (!st.whisperReady) NavRow(t("نزّل نموذج السماع", "Download the listening model"), null, MirsadIcons.Download) { a.openModels() }
     if (st.wakeHeard.isNotBlank()) Text(t("آخر ما سمعته: ", "Last heard: ") + "«${st.wakeHeard}»", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
   }
   item {
    SectionCard {
     Row(verticalAlignment = Alignment.CenterVertically) {
      Text(t("علّمه صوتك", "Teach it your voice"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      HelpButton(t("علّمه صوتك", "Teach it your voice"), t("نادِه باسمه ثلاث مرات كما تناديه عادة. يحفظ كيف يصله صوتك فينتبه لك أسرع. يبقى على هاتفك.", "Call its name three times the way you normally do. It keeps how your voice reaches it, so it notices you faster. Stays on your phone."))
     }
     st.teaching?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary) }
     PrimaryButton(t("نادِه ثلاث مرات", "Call it three times"), Modifier.fillMaxWidth(), MirsadIcons.Mic, enabled = st.teaching == null && st.whisperReady && st.micGranted, onClick = a.teachName)
     if (s.wakeLearned.isNotEmpty()) TextButton(onClick = a.forgetName) { Text(t("انسَ ما تعلمته", "Forget it") + " (" + ltr("${s.wakeLearned.size}") + ")") }
    }
   }
   item {
    MoreSection(t("الحساسية", "Sensitivity"), ltr("%.0f%%".format((0.9f - s.wakeSensitivity) / 0.35f * 100)), MirsadIcons.Bolt) {
     Slider(0.9f + 0.55f - s.wakeSensitivity, { v -> a.change { it.copy(wakeSensitivity = 0.9f + 0.55f - v) } }, valueRange = 0.55f..0.9f)
    }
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

private class Speaker(val id: String, val male: Boolean, val name: String, val trait: String)

/** الصوت: صوت واحد في المنتصف تقلّبه، تسمعه بلمسة، ثم تعتمده. أصوات الهاتف أولاً لأنها تعمل بلا إنترنت. */
@Composable
private fun HumanVoice(st: VoiceUiState, a: VoiceActions) {
 val s = st.settings
 val ar = LocalMirsad.current.arabic
 val all = remember(ar, st.offline.size) {
  st.offline.map { Speaker(it.id, it.male, it.name, it.trait) } +
   ai.mirsad.ai.CloudVoice.voices.map { v -> (if (ar) v.ar else v.en).let { Speaker(v.id, v.male, it.substringBefore(" —"), it.substringAfter("— ", "")) } }
 }
 if (all.isEmpty()) return
 // بلا مفتاح أو في «محلي فقط» يتكلم صوت الهاتف مهما كان الاختيار
 val current = if (st.neuralReady) s.neuralVoice else st.speaker ?: s.neuralVoice
 var male by rememberSaveable(st.neuralReady) { mutableStateOf(all.firstOrNull { it.id == current }?.male ?: true) }
 val list = all.filter { it.male == male }
 var index by rememberSaveable(male, st.neuralReady) { mutableIntStateOf(list.indexOfFirst { it.id == current }.coerceAtLeast(0)) }
 val v = list[index.coerceIn(0, list.lastIndex)]
 val near = st.offline.firstOrNull { it.id == v.id }
 val playable = near?.ready ?: (st.neuralReady || v.id in st.kept)
 val playing = st.previewing == v.id
 Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
  SegmentedTabs(listOf(t("رجالي", "Male"), t("نسائي", "Female")), if (male) 0 else 1, Modifier.fillMaxWidth(0.7f)) { male = it == 0 }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
   IconButton(onClick = { index = (index - 1 + list.size) % list.size }, modifier = Modifier.size(48.dp).glass(CircleShape)) { Icon(MirsadIcons.Back, t("السابق", "Previous")) }
   PresenceOrb(if (playing) OrbState.SPEAKING else OrbState.IDLE, size = 170.dp, label = t("اسمع ", "Listen to ") + v.name, icon = MirsadIcons.Play) { if (playable && !playing) a.preview(v.id) }
   IconButton(onClick = { index = (index + 1) % list.size }, modifier = Modifier.size(48.dp).glass(CircleShape)) { Icon(MirsadIcons.Forward, t("التالي", "Next")) }
  }
  Swap(v) { cur ->
   Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(cur.name, style = MaterialTheme.typography.headlineMedium)
    Text(cur.trait + " · " + ltr("${index + 1}/${list.size}"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  when {
   near?.ready == true -> StatusChip(t("على هاتفك · بلا إنترنت", "On your phone · offline"), MirsadIcons.Phone, Tone.GOOD)
   near?.progress != null -> StatusChip(t("يُنزَّل ", "Downloading ") + ltr("${near.progress}%"), MirsadIcons.Download, Tone.INFO)
   near != null -> StatusChip(t("يعمل بلا إنترنت بعد التنزيل", "Works offline once downloaded"), MirsadIcons.Download, Tone.INFO)
   !st.neuralReady -> StatusChip(t("يحتاج مفتاح Gemini المجاني", "Needs a free Gemini key"), MirsadIcons.Key, Tone.WARN)
   st.online -> StatusChip(t("سحابي", "Cloud"), MirsadIcons.Cloud, Tone.INFO)
   v.id in st.kept -> StatusChip(t("تجربته محفوظة عندك", "Its sample is saved"), MirsadIcons.Check, Tone.GOOD)
   else -> StatusChip(t("يحتاج إنترنت", "Needs internet"), MirsadIcons.Cloud, Tone.WARN)
  }
  if (playing) Text(t("يحضّر صوته ويتكلم…", "Preparing and speaking…"), style = MaterialTheme.typography.bodyMedium, color = BrandConfig.Aqua)
  st.trial?.takeIf { it.first == v.id && !playing }?.let { Text(it.second, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
  val chosen = current == v.id
  when {
   near != null && !near.ready -> PrimaryButton(if (near.progress != null) t("يُنزَّل…", "Downloading…") else t("نزّل الصوت · ", "Download voice · ") + ltr(near.size), Modifier.fillMaxWidth(), MirsadIcons.Download, enabled = near.progress == null) { a.download(near.id) }
   near == null && !st.neuralReady -> PrimaryButton(t("اربط Gemini المجاني", "Connect free Gemini"), Modifier.fillMaxWidth(), MirsadIcons.Key, onClick = a.connectFree)
   else -> PrimaryButton(if (chosen) t("هذا صوت مرصاد الآن", "This is Mirsad's voice now") else t("اعتمد صوت ", "Use the voice ") + v.name, Modifier.fillMaxWidth(), if (chosen) MirsadIcons.Check else null, enabled = !chosen) { a.change { it.copy(neuralVoice = v.id) } }
  }
 }
}

/** نموذج سماع أدق لم يُنزَّل بعد: أخطاء الحروف تقل من نحو الثلث إلى نحو 6%. */
@Composable
private fun EarsCard(progress: Float, get: () -> Unit) {
 SectionCard(t("سماع أدق للهجتك", "Sharper hearing for your dialect"), MirsadIcons.Mic) {
  Text(t("النموذج الحالي يخطئ في الأسماء القصيرة ويقص آخر الكلام. الجديد يعمل بلا إنترنت، وأخطأ في 6% من الحروف بدل 31% في تجربتنا على كلام عربي حقيقي.", "The current model misses short names and cuts the last words. The new one works offline and got 6% of letters wrong instead of 31% in our test on real Arabic speech."), style = MaterialTheme.typography.bodyMedium)
  if (progress < 0f) PrimaryButton(t("نزّله · 349 م.ب", "Download · 349 MB"), Modifier.fillMaxWidth(), onClick = get)
  else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
   LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
   Text(t("يُنزَّل… ", "Downloading… ") + ltr("${(progress * 100).toInt()}%"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
 }
}
