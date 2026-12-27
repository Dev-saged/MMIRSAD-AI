package ai.mirsad

import ai.mirsad.feature.voice.EngineRow
import ai.mirsad.feature.voice.OfflineRow
import ai.mirsad.feature.voice.VoiceActions
import ai.mirsad.feature.voice.VoiceScreen
import ai.mirsad.feature.voice.VoiceUiState
import ai.mirsad.memory.AppSettings
import ai.mirsad.models.ModelState
import ai.mirsad.voice.EngineId
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import kotlinx.coroutines.launch

/** يربط شاشة الصوت بمركز الصوت وخدمة التنبيه. */
@Composable
fun VoiceRoute(activity: MainActivity, graph: AppGraph, s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onBack: () -> Unit, openModels: () -> Unit, onConnectFree: () -> Unit = {}) {
 val ar = s.arabic
 val hub = graph.voice
 val level by hub.level.collectAsState()
 val testing by hub.listening.collectAsState()
 val wakeRunning by WakeService.running.collectAsState()
 var heard by remember { mutableStateOf<String?>(null) }
 var granted by remember { mutableStateOf(activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
 val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
 var neuralReady by remember { mutableStateOf(false) }
 val wake by WakeStatus.state.collectAsState()
 val wakeText = when (wake) {
  WakeStatus.Kind.LISTENING -> if (ar) "يسمع «${s.wakePhrase}» الآن" else "Listening for “${s.wakePhrase}”"
  WakeStatus.Kind.HEARD -> if (ar) "سمعتك" else "Heard you"
  WakeStatus.Kind.NO_MIC -> if (ar) "متوقف: اسمح بالميكروفون من «سماعه»" else "Stopped: allow the microphone"
  WakeStatus.Kind.NO_MODEL -> if (ar) "متوقف: نزّل نموذج السماع" else "Stopped: download a listening model"
  WakeStatus.Kind.FAILED -> if (ar) "متوقف: رفض النظام تشغيل الخدمة، أعد المحاولة" else "Stopped: the system refused the service, try again"
  WakeStatus.Kind.OFF -> if (ar) "متوقف" else "Off"
 }
 val statuses = LocalVoice.voices.map { it.model }.distinct().associateWith { id -> remember(id) { graph.models.status(id) }.collectAsState(initial = null).value }
 val offline = remember(statuses, ar) { LocalVoice.voices.map { v ->
  val st = statuses[v.model]; val m = ai.mirsad.models.ModelCatalog.byId(v.model)
  val busy = st?.state == ModelState.DOWNLOADING || st?.state == ModelState.QUEUED || st?.state == ModelState.VERIFYING
  OfflineRow(v.id, v.male, if (ar) v.ar else v.en, if (ar) v.traitAr else v.traitEn, hub.local.ready(v.model), if (busy && m != null) (st.done * 100 / m.size).toInt() else null, m?.let { "${it.size / 1_048_576} MB" }.orEmpty())
 } }
 val speaker = remember(statuses, s.neuralVoice) { hub.local.pick(s.neuralVoice)?.id }
 var previewing by remember { mutableStateOf<String?>(null) }
 val wakeHeard by WakeStatus.heard.collectAsState()
 var teaching by remember { mutableStateOf<String?>(null) }
 val scope = rememberCoroutineScope()
 var online by remember { mutableStateOf(hub.online()) }
 var trial by remember { mutableStateOf<Pair<String, String>?>(null) }
 LaunchedEffect(Unit) { while (true) { online = hub.online(); kotlinx.coroutines.delay(2_500) } }
 LaunchedEffect(s.aiMode, s.voiceEngine) { neuralReady = runCatching { hub.neural.available(s.copy(voiceEngine = "auto")) }.getOrDefault(false) }
 DisposableEffect(Unit) { onDispose { hub.cancel(); hub.stopSpeaking() } }

 val engines = hub.engines().map { e ->
  when (e.id) {
   EngineId.WHISPER_LOCAL -> EngineRow("whisper", "Whisper", if (ar) "محلي بالكامل عبر sherpa-onnx" else "Fully on-device via sherpa-onnx", e.available(), true)
   EngineId.ANDROID_ON_DEVICE -> EngineRow("android", if (ar) "تعرّف Android على الجهاز" else "Android on-device", if (ar) "Android 12 فما فوق مع حزمة اللغة" else "Android 12+ with the language pack", e.available(), true)
   EngineId.ANDROID_ONLINE -> EngineRow("online", if (ar) "خدمة النظام عبر الإنترنت" else "System online service", if (ar) "بموافقتك، خارج «محلي فقط»" else "With consent, outside Local Only", e.available(), false)
  }
 }
 val ears by remember { graph.models.status(WhisperRecognizer.OMNI) }.collectAsState(null)
 val active = hub.pick(s)?.id?.let { id -> engines.firstOrNull { r -> (id == EngineId.WHISPER_LOCAL && r.key == "whisper") || (id == EngineId.ANDROID_ON_DEVICE && r.key == "android") || (id == EngineId.ANDROID_ONLINE && r.key == "online") }?.key }

 VoiceScreen(
  VoiceUiState(s, engines, active, hub.whisper.installed(), level, testing, heard, granted, wakeRunning, neuralReady, previewing, wakeText, wakeHeard, teaching, offline, speaker, online, trial,
   remember(s.voiceTone, ar, previewing) { if (s.aiMode == ai.mirsad.memory.AiMode.LOCAL) emptySet() else ai.mirsad.ai.CloudVoice.voices.map { it.id }.filter { hub.neural.kept(it, s.voiceTone, ar) }.toSet() },
   ears = ears.let { e -> when (e?.state) { null, ai.mirsad.models.ModelState.READY -> null; ai.mirsad.models.ModelState.NOT_DOWNLOADED, ai.mirsad.models.ModelState.FAILED -> -1f; else -> e.done.toFloat() / e.model.size } }),
  VoiceActions(
   back = onBack,
   change = update,
   testMic = { heard = null; hub.listen(s) { heard = it ?: if (ar) "تعذّر التعرف." else "Recognition failed." } },
   stopTest = { hub.cancel() },
   openModels = openModels,
   download = { id -> LocalVoice.byId(id)?.let { graph.models.download(it.model, s.wifiOnlyDownloads) } },
   getEars = { graph.models.download(WhisperRecognizer.OMNI, false) },
   toggleWake = { on -> update { it.copy(wakeEnabled = on) }; activity.window.decorView.postDelayed({ WakeService.syncFromForeground(activity) }, 300) },
   requestMic = { mic.launch(Manifest.permission.RECORD_AUDIO) },
   preview = { id ->
    previewing = id; trial = null
    hub.preview(id, s.voiceTone, s) { r ->
     if (previewing == id) previewing = null
     when (r) {
      VoiceHub.Trial.PLAYED -> null
      VoiceHub.Trial.NEEDS_NET -> if (ar) "هذا الصوت يحتاج إنترنت أول مرة، ثم يبقى معك." else "This voice needs internet the first time, then stays with you."
      VoiceHub.Trial.MUTED -> if (ar) "صوت الوسائط في هاتفك على الصفر. ارفعه بزر الصوت ثم جرّب." else "Your media volume is at zero. Raise it, then try again."
      VoiceHub.Trial.FAILED -> (if (ar) "لم يعمل هذا الصوت. " else "This voice didn't work. ") + (hub.local.lastError ?: hub.lastError ?: "")
     }?.let { trial = id to it }
    }
   },
   connectFree = onConnectFree,
   teachName = {
    scope.launch {
     val learned = hub.exclusive {
      val out = mutableListOf<String>()
      for (i in 1..3) {
       teaching = if (ar) "($i/3) نادني الآن…" else "($i/3) Call me now…"
       val samples = ai.mirsad.voice.AudioCapture().utterance(maxMs = 3_000, waitMs = 7_000, vad = ai.mirsad.voice.EnergyVad()) ?: continue
       val text = runCatching { hub.whisper.transcribe(samples, s.speechLocale) }.getOrNull().orEmpty()
       val word = text.split(' ').map { ai.mirsad.voice.WakeMatcher.skeleton(it) }.firstOrNull { it.length >= 2 }
       teaching = (if (ar) "سمعت: " else "Heard: ") + "«${text.trim()}»"
       if (word != null) out += word
       kotlinx.coroutines.delay(1_200)
      }
      out
     }
     if (learned.isNotEmpty()) update { it.copy(wakeLearned = (it.wakeLearned + learned).take(12).toSet()) }
     teaching = null
     hub.say(if (learned.isEmpty()) (if (ar) "لم أسمع اسمي، جرّب في مكان أهدأ." else "I didn't catch my name; try somewhere quieter.") else (if (ar) "تعلّمت، نادني متى شئت." else "Got it. Call me anytime."), s)
    }
   },
   forgetName = { update { it.copy(wakeLearned = emptySet()) } },
  ),
 )
}
