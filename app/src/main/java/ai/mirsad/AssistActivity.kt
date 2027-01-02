package ai.mirsad

import ai.mirsad.feature.home.QuestionCard
import ai.mirsad.feature.screencontrol.HoldView
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.ThemeMode
import ai.mirsad.ui.MirsadTheme
import ai.mirsad.ui.OrbState
import ai.mirsad.ui.PresenceOrb
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.t
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * مرصاد كمساعد الهاتف: ورقة سفلية فوق ما تعمل عليه، تسمع فوراً وتختفي حين يبدأ العمل.
 * لا تظهر فوق شاشة القفل.
 */
class AssistActivity : ComponentActivity() {
 private val again = mutableIntStateOf(0)

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { startActivity(Intent(this, MainActivity::class.java)); finish(); return }
  val graph = (application as MirsadApp).graph
  // ui-audit-ok: ورقة المساعد فوق تطبيق آخر؛ أعلاها شفاف ويحسب شريط التنقل بنفسه
  setContent {
   val s = graph.settings.settings.collectAsState(null).value ?: return@setContent
   MirsadTheme(arabic = s.arabic, dark = when (s.theme) { ThemeMode.SYSTEM -> null; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }, reduceMotion = s.reduceMotion) { Sheet(graph, s, again.intValue) { finish() } }
  }
 }

 override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); again.intValue++ }
}

@Composable
private fun Sheet(graph: AppGraph, s: AppSettings, turn: Int, close: () -> Unit) {
 val ar = s.arabic; val hub = graph.voice
 var heard by remember { mutableStateOf("") }
 var line by remember { mutableStateOf<String?>(null) }
 var thinking by remember { mutableStateOf(false) }
 var retry by remember { mutableIntStateOf(0) }
 var picked by remember { mutableStateOf<String?>(null) }
 val listening by hub.listening.collectAsState()
 val speaking by hub.speaking.collectAsState()
 val question by graph.desk.question.collectAsState()
 val hold by graph.hold.card.collectAsState()
 val talk by graph.talk.state.collectAsState()
 val live by graph.live.state.collectAsState()
 var liveMode by remember { mutableStateOf(false) }
 val rise = remember { Animatable(if (s.reduceMotion) 0f else 1f) }
 val leave = { if (liveMode) graph.live.stop(); hub.cancel(); hub.stopSpeaking(); graph.desk.stop(); close() }
 LaunchedEffect(Unit) { rise.animateTo(0f, tween(260)) }
 BackHandler { leave() }
 // جولة: يسمع، ينفذ، ويسمع من جديد إن سأل هو أو كان الكلام حديثاً
 LaunchedEffect(turn, retry) {
  // انطلاقة فورية: مع مفتاح لحظي يبدأ الحديث الحي لحظة فتح الورقة
  if (!s.asleep && graph.live.ready(s)) {
   liveMode = true
   graph.live.start(s)
   while (true) {
    delay(150)
    val st = graph.live.state.value
    if (st.phase == Live.Phase.ERROR) break
    // مهمة على الشاشة: الورقة تفسح المكان والحديث مستمر؛ وانتهاء الحديث يغلقها
    if (!graph.live.active.value || graph.agent.state.value.busy || graph.templates.active) { close(); break }
   }
   return@LaunchedEffect
  }
  if (hub.pick(s) == null) { line = if (ar) "نزّل نموذج السماع من «العقل» لتكلمني." else "Download a listening model under Brain to talk to me."; return@LaunchedEffect }
  // متوقف بطلبه: لا يسمع حتى يضغط الدائرة
  if (s.asleep) { if (retry == 0) { line = if (ar) "مرصاد متوقف. اضغط الدائرة لأشتغل وأسمعك." else "Mirsad is off. Tap the circle to turn me on."; return@LaunchedEffect }; graph.sleep(false) }
  graph.desk.prepare(s); hub.stopSpeaking()
  while (true) {
   val said = picked ?: run { hub.speaking.first { !it }; line = null; hub.hear(s) }
   picked = null
   if (said.isNullOrBlank()) { line = if (said == null) (if (ar) "تعذّر السماع. اضغط الدائرة وأعد." else "I couldn't listen. Tap the circle to retry.") else if (ar) "لم أسمع شيئاً. اضغط الدائرة لأسمعك." else "I heard nothing. Tap the circle and I'll listen."; break }
   if (StopWords.matches(said, s.assistantName) && question == null) { leave(); break }
   heard = said; thinking = true
   val work = graph.desk.handle(said, "voice", s)
   // مهمة على الشاشة بدأت: الورقة تفسح لها المكان
   while (!work.isCompleted && !graph.templates.active && !graph.agent.state.value.busy) delay(80)
   if (!work.isCompleted) { close(); break }
   val r = try { work.await() } catch (e: kotlinx.coroutines.CancellationException) { thinking = false; break }
   thinking = false
   when (r) {
    is Desk.Result.Asked -> continue
    is Desk.Result.Talked -> { line = r.words; continue }
    is Desk.Result.Quickly -> { line = r.words; hub.speaking.first { !it }; delay(1_600); close(); break }
    is Desk.Result.Failed -> { line = r.why; break }
    is Desk.Result.Started -> { close(); break }
    Desk.Result.Review -> { graph.app.startActivity(Intent(graph.app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)); close(); break }
   }
  }
 }
 val orb = if (liveMode) when (live.phase) {
  Live.Phase.LISTENING -> OrbState.LISTENING; Live.Phase.SPEAKING -> OrbState.SPEAKING; Live.Phase.CONNECTING, Live.Phase.WORKING -> OrbState.THINKING; else -> OrbState.IDLE
 } else when { listening -> OrbState.LISTENING; thinking -> OrbState.THINKING; speaking -> OrbState.SPEAKING; else -> OrbState.IDLE }
 val liveLine = if (!liveMode) null else when (live.phase) {
  Live.Phase.ERROR -> live.error
  Live.Phase.CONNECTING -> if (ar) "لحظة…" else "One moment…"
  Live.Phase.WORKING -> if (ar) "أنفّذ على الهاتف…" else "On it…"
  else -> live.reply.ifBlank { if (live.phase == Live.Phase.LISTENING) (if (ar) "أسمعك" else "Listening") else null }
 }
 val shownLine = if (liveMode) liveLine else line
 val shownHeard = if (liveMode) live.heard else heard
 AssistSheet(orb, when { talk.writing != null -> talk.writing.orEmpty(); shownLine != null -> shownLine.orEmpty(); listening -> t("أسمعك", "Listening"); thinking -> t("لحظة", "One moment"); else -> "" }, shownHeard, { rise.value }, leave, { if (speaking) hub.stopSpeaking() else if (!listening) retry++ }) {
  hold?.let { HoldView(it) { graph.hold.cancel() } }
  question?.let { q -> QuestionCard(q.ask, q.options, onDismiss = { graph.desk.dismiss(); leave() }) { hub.cancel(); picked = it; retry++ } }
 }
}

/** شكل الورقة وحده، بلا منطق، ليُصوَّر في الفحص كما يظهر. */
@Composable
internal fun AssistSheet(orb: OrbState, line: String, heard: String, rise: () -> Float, onOutside: () -> Unit, onOrb: () -> Unit, extra: @Composable ColumnScope.() -> Unit = {}) {
 Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - rise() }.background(Color.Black.copy(alpha = 0.45f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = t("إغلاق", "Close"), onClick = onOutside), contentAlignment = Alignment.BottomCenter) {
  // الورقة خارج خلفية التطبيق، فلون النص يُحدد هنا وإلا كان أسود على داكن
  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) { Column(
   Modifier.widthIn(max = 560.dp).fillMaxWidth().graphicsLayer { translationY = size.height * rise() }.clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(MaterialTheme.colorScheme.surface)
    .clickable(remember { MutableInteractionSource() }, null) { }.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 22.dp),
   horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
   if (heard.isNotBlank()) Text(heard, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
   PresenceOrb(orb, size = 128.dp, label = t("تكلم مع مرصاد", "Talk to Mirsad"), onClick = onOrb)
   Swap(line) { Text(it, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, style = if (it.length > 60) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
   extra()
  } }
 }
}
