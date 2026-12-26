package ai.mirsad

import ai.mirsad.feature.home.TalkActions
import ai.mirsad.feature.home.TalkBubble
import ai.mirsad.feature.home.TalkScreen
import ai.mirsad.feature.home.TalkUi
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.ui.t
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun TalkRoute(graph: AppGraph, s: AppSettings, onBack: () -> Unit) {
 val ar = s.arabic
 val hub = graph.voice
 val talk by graph.talk.state.collectAsState()
 val hearing by hub.listening.collectAsState()
 val speaking by hub.speaking.collectAsState()
 val run by graph.templates.run.collectAsState()
 val question by graph.desk.question.collectAsState()
 var draft by rememberSaveable { mutableStateOf("") }
 var error by remember { mutableStateOf<String?>(null) }
 var live by remember { mutableStateOf(false) }
 val scope = rememberCoroutineScope()
 val cloud = remember(s.aiMode, talk.lines.size) { mutableStateOf(false) }
 LaunchedEffect(s.aiMode, talk.lines.size) { cloud.value = s.aiMode != AiMode.LOCAL && hub.online() && graph.providers.enabled().isNotEmpty() }
 LaunchedEffect(Unit) { graph.talk.load() }
 DisposableEffect(Unit) { onDispose { if (live) { hub.cancel(); hub.stopSpeaking(); graph.desk.stop() } } }

 suspend fun answer(text: String, from: String): Boolean {
  error = null
  val r = try { graph.desk.handle(text, from, s).await() } catch (e: CancellationException) { return false }
  when (r) {
   is Desk.Result.Failed -> { error = r.why; return false }
   Desk.Result.Review -> { onBack(); return false }
   else -> return true
  }
 }
 fun send(text: String) { if (text.isBlank()) return; draft = ""; hub.stopSpeaking(); scope.launch { answer(text, "text") } }

 // الكلام المتواصل: يسمع، يرد بصوته، ثم يسمع من جديد حتى يصمت صاحبه مرتين أو يقول «توقف»
 LaunchedEffect(live) {
  var silence = 0
  while (live) {
   hub.speaking.first { !it }; delay(250)
   val heard = hub.hear(s)
   when {
    !live -> Unit
    heard == null -> { error = if (ar) "تعذّر السماع. تأكد من الميكروفون ونموذج السماع." else "Listening failed. Check the microphone and the listening model."; live = false }
    heard.isBlank() -> if (++silence >= 2) live = false
    StopWords.matches(heard, s.assistantName) -> live = false
    else -> { silence = 0; if (!answer(heard, "voice")) { hub.speaking.first { !it }; live = false } }
   }
  }
 }
 val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  when {
   !granted -> error = if (ar) "إذن الميكروفون مرفوض. يمكنك الكتابة." else "Microphone denied. You can type."
   hub.pick(s) == null -> error = if (ar) "نزّل نموذج السماع من «العقل» ثم جرّب." else "Download a listening model under Brain, then try."
   else -> { error = null; graph.desk.prepare(s); live = true }
  }
 }

 TalkScreen(
  TalkUi(
   lines = talk.lines.mapIndexed { i, l -> TalkBubble("$i-${l.at}-${l.mine}", l.mine, l.text) }, writing = talk.writing, thinking = talk.thinking || run.phase == RunPhase.RUNNING, live = live, hearing = hearing, speaking = speaking,
   draft = draft, where = if (cloud.value) t("عبر مزودك السحابي", "Through your cloud provider") else t("على هاتفك · بلا إنترنت", "On your phone · offline"), local = !cloud.value, error = error, saved = talk.saved, question = question?.let { it.ask to it.options },
   suggestions = if (ar) listOf("اقترحلي عشا سريع", "اشرحلي كيف يطير الطيران", "انا زهقان شو اعمل؟", "كم 15% من 240؟") else listOf("Suggest a quick dinner", "How do planes fly?", "I'm bored, what should I do?", "What is 15% of 240?"),
  ),
  TalkActions(
   back = onBack,
   draft = { draft = it.take(1_000) },
   send = { send(draft) },
   live = { if (live && speaking) hub.stopSpeaking() else mic.launch(Manifest.permission.RECORD_AUDIO) },
   stop = { live = false; hub.cancel(); graph.stopAll("user stop") },
   clear = { hub.stopSpeaking(); graph.desk.stop(); graph.talk.clear() },
   again = { send(it) },
   undoSaved = { graph.talk.undoSaved() },
   dropQuestion = { graph.desk.dismiss() },
   focused = { graph.desk.prepare(s) },
  ),
 )
}
