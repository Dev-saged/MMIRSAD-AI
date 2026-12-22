package ai.mirsad

import ai.mirsad.feature.voice.EngineRow
import ai.mirsad.feature.voice.VoiceActions
import ai.mirsad.feature.voice.VoiceScreen
import ai.mirsad.feature.voice.VoiceUiState
import ai.mirsad.memory.AppSettings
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
 var voices by remember { mutableStateOf(emptyList<Pair<String, Boolean>>()) }
 LaunchedEffect(ar) { voices = runCatching { hub.speaker.voices(ar).map { it.name to it.isNetworkConnectionRequired } }.getOrDefault(emptyList()) }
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
 var previewing by remember { mutableStateOf<String?>(null) }
 val scope = rememberCoroutineScope()
 LaunchedEffect(s.aiMode, s.voiceEngine) { neuralReady = runCatching { hub.neural.available(s.copy(voiceEngine = "auto")) }.getOrDefault(false) }
 DisposableEffect(Unit) { onDispose { hub.cancel() } }

 val engines = hub.engines().map { e ->
  when (e.id) {
   EngineId.WHISPER_LOCAL -> EngineRow("whisper", "Whisper", if (ar) "محلي بالكامل عبر sherpa-onnx" else "Fully on-device via sherpa-onnx", e.available(), true)
   EngineId.ANDROID_ON_DEVICE -> EngineRow("android", if (ar) "تعرّف Android على الجهاز" else "Android on-device", if (ar) "Android 12 فما فوق مع حزمة اللغة" else "Android 12+ with the language pack", e.available(), true)
   EngineId.ANDROID_ONLINE -> EngineRow("online", if (ar) "خدمة النظام عبر الإنترنت" else "System online service", if (ar) "بموافقتك، خارج «محلي فقط»" else "With consent, outside Local Only", e.available(), false)
  }
 }
 val active = hub.pick(s)?.id?.let { id -> engines.firstOrNull { r -> (id == EngineId.WHISPER_LOCAL && r.key == "whisper") || (id == EngineId.ANDROID_ON_DEVICE && r.key == "android") || (id == EngineId.ANDROID_ONLINE && r.key == "online") }?.key }

 VoiceScreen(
  VoiceUiState(s, engines, active, hub.whisper.installed(), voices, level, testing, heard, granted, wakeRunning, neuralReady, previewing, wakeText),
  VoiceActions(
   back = onBack,
   change = update,
   testMic = { heard = null; hub.listen(s) { heard = it ?: if (ar) "تعذّر التعرف." else "Recognition failed." } },
   stopTest = { hub.cancel() },
   testSpeak = { hub.say(if (ar) "أهلاً، أنا ${s.assistantName}. جاهز لمساعدتك." else "Hi, I'm ${s.assistantName}. Ready to help.", s) },
   openModels = openModels,
   toggleWake = { on -> update { it.copy(wakeEnabled = on) }; activity.window.decorView.postDelayed({ WakeService.syncFromForeground(activity) }, 300) },
   requestMic = { mic.launch(Manifest.permission.RECORD_AUDIO) },
   preview = { id, tone ->
    previewing = id
    scope.launch {
     val t = runCatching { ai.mirsad.ai.VoiceTone.valueOf(tone.uppercase()) }.getOrDefault(ai.mirsad.ai.VoiceTone.WARM)
     runCatching { hub.neural.preview(id, t, ar, s.copy(voiceEngine = "auto")) }
     previewing = null
    }
   },
   connectFree = onConnectFree,
  ),
 )
}
