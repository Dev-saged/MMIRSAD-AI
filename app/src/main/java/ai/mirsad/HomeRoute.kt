package ai.mirsad

import ai.mirsad.feature.home.Chip
import ai.mirsad.feature.home.HomeActions
import ai.mirsad.feature.home.HomeScreen
import ai.mirsad.feature.home.HomeUiState
import ai.mirsad.feature.home.PlanLine
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.TaskStatus
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.Tone
import ai.mirsad.ui.t
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import kotlinx.coroutines.launch

fun Phase.status(): TaskStatus = when (this) {
 Phase.IDLE -> TaskStatus.IDLE
 Phase.UNDERSTAND -> TaskStatus.UNDERSTANDING
 Phase.OBSERVE, Phase.PLAN -> TaskStatus.PLANNING
 Phase.VALIDATE, Phase.EXECUTE -> TaskStatus.EXECUTING
 Phase.VERIFY -> TaskStatus.VERIFYING
 Phase.RECOVER -> TaskStatus.RECOVERING
 Phase.COMPLETE, Phase.FIELD_VERIFIED -> TaskStatus.COMPLETED
 Phase.UNVERIFIED -> TaskStatus.UNVERIFIED
 Phase.BLOCKED -> TaskStatus.FAILED
 Phase.CANCELLED -> TaskStatus.CANCELLED
}

private val terminal = setOf(Phase.COMPLETE, Phase.FIELD_VERIFIED, Phase.UNVERIFIED, Phase.BLOCKED, Phase.CANCELLED)

@Composable
fun HomeRoute(
 activity: MainActivity, graph: AppGraph, s: AppSettings, agent: AgentModel,
 command: String, onCommand: (String) -> Unit, openTask: (String) -> Unit,
) {
 val ar = s.arabic
 val phase by agent.phase.collectAsState()
 val progress by agent.progress.collectAsState()
 val storageError by agent.storageError.collectAsState()
 val recentFlow = remember { graph.history.recent(5) }
 val recent by recentFlow.collectAsState(initial = emptyList())
 val scope = rememberCoroutineScope()
 var listening by remember { mutableStateOf(false) }
 var error by remember { mutableStateOf<String?>(null) }
 var source by remember { mutableStateOf("text") }
 var taskId by remember { mutableStateOf<String?>(null) }
 var happyTap by remember { mutableStateOf(false) }

 fun preview(text: String, from: String) {
  error = null; source = from; agent.preview(text)
  scope.launch {
   runCatching {
    val previous = taskId
    graph.history.finish(previous, TaskStatus.CANCELLED, stopReason = "superseded")
    val logged = if (from == "voice" && !s.voiceLog) "[voice]" else text
    taskId = graph.history.start(logged, from, dryRun = true, targetApp = agent.action?.destination?.pkg)
    graph.history.step(taskId, "PLAN", action = agent.progress.value.ifBlank { agent.action?.let { describe(it, ar) } },
     verdict = if (agent.action == null) "BLOCKED" else "PREVIEW")
    if (agent.action == null) graph.history.finish(taskId, TaskStatus.FAILED, error = "unsupported command").also { taskId = null }
   }
  }
 }

 val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  if (!granted) { error = if (ar) "إذن الميكروفون مرفوض. يمكنك الكتابة بدلاً من الكلام." else "Microphone denied. You can type instead."; return@rememberLauncherForActivityResult }
  listening = true
  activity.voice.listen(s.speechLocale) { heard ->
   listening = false
   when {
    heard == null -> error = if (ar) "التعرف على الكلام على الجهاز غير متاح أو لم يُفهم الصوت. جرّب مرة أخرى أو اكتب الأمر." else "On-device speech is unavailable or unclear. Try again or type the command."
    StopWords.matches(heard, s.assistantName) -> { agent.stop(); scope.launch { graph.history.finish(taskId, TaskStatus.CANCELLED, stopReason = "voice stop") }; taskId = null }
    else -> { onCommand(heard); preview(heard, "voice") }
   }
  }
 }

 LaunchedEffect(phase) {
  val id = taskId ?: return@LaunchedEffect
  if (phase == Phase.PLAN || phase == Phase.IDLE) return@LaunchedEffect
  runCatching {
   graph.history.step(id, phase.name, verdict = phase.status().name)
   if (phase in terminal) {
    graph.history.finish(id, phase.status(), result = if (phase == Phase.FIELD_VERIFIED) "field verified" else null,
     stopReason = if (phase == Phase.CANCELLED) "user stop" else null, targetApp = agent.action?.destination?.pkg)
    if (phase == Phase.BLOCKED) graph.security.log("blocked", "${agent.action?.let { Registry.tool(it).id } ?: "unknown"} blocked by gate or context")
    if (phase != Phase.COMPLETE || agent.queue.index + 1 >= agent.queue.actions.size) taskId = null
   }
  }
 }

 val action = agent.action
 val plan = if (phase == Phase.IDLE) emptyList() else agent.queue.actions.mapIndexed { i, a ->
  PlanLine(describe(a, ar) + if (i == agent.queue.index && phase != Phase.PLAN) " ·" else "", a !is Action.Open)
 }.ifEmpty { listOfNotNull(action?.let { PlanLine(describe(it, ar), it !is Action.Open) }) }
 val consent = when (action) {
  is Action.FindChat -> if (ar) "أوافق على فتح واتساب والنقر على البحث وكتابة «${action.name}» في الحقل الفارغ والتحقق منه. لا إرسال. يتطلب خدمة إمكانية الوصول." else "Open WhatsApp, tap Search, type “${action.name}” into the empty box and check it. Nothing is sent. Requires Accessibility."
  is Action.Search -> if (ar) "أوافق على إرسال «${action.query}» إلى Google عبر Chrome. لا يمكن التحقق من النتائج." else "Send “${action.query}” to Google via Chrome. Results cannot be verified."
  else -> null
 }
 val busy = phase in setOf(Phase.UNDERSTAND, Phase.OBSERVE, Phase.VALIDATE, Phase.EXECUTE, Phase.VERIFY, Phase.RECOVER)
 val statusText = when (phase) {
  Phase.IDLE -> if (listening) t("أستمع إليك…", "Listening…") else t("جاهز. قل أو اكتب ما تريد.", "Ready. Say or type what you need.")
  Phase.PLAN -> t("هذه خطتي. راجعها ثم اضغط تنفيذ.", "Here is my plan. Review it, then tap Run.")
  Phase.COMPLETE -> t("تحققتُ من فتح التطبيق المطلوب.", "Verified: the requested app opened.")
  Phase.FIELD_VERIFIED -> t("تحققتُ من نص البحث فقط، لا من وجود المحادثة.", "Verified the search text only, not the conversation.")
  Phase.UNVERIFIED -> t("لم أستطع التأكد من النتيجة.", "I could not confirm the result.")
  Phase.BLOCKED -> t("أمر غير مدعوم أو التطبيق غير متاح.", "Unsupported command or app unavailable.")
  Phase.CANCELLED -> t("توقفت. الإجراءات المكتملة لا تُعكس.", "Stopped. Completed actions are not undone.")
  else -> t("أتحقق…", "Verifying…")
 }
 val mood = when {
  listening -> MascotMood.LISTENING
  busy -> MascotMood.WORKING
  phase == Phase.PLAN -> MascotMood.THINKING
  phase == Phase.COMPLETE || phase == Phase.FIELD_VERIFIED || happyTap -> MascotMood.HAPPY
  phase == Phase.UNVERIFIED || phase == Phase.BLOCKED -> MascotMood.WORRIED
  else -> MascotMood.IDLE
 }
 val chips = listOf(
  when (s.aiMode) {
   AiMode.LOCAL -> Chip(t("محلي فقط", "Local only"), Tone.GOOD)
   AiMode.HYBRID -> Chip(t("هجين", "Hybrid"), Tone.INFO)
   AiMode.CLOUD -> Chip(t("سحابي", "Cloud"), Tone.WARN)
  },
  if (Observer.active != null) Chip(t("الوصول متصل", "Accessibility on"), Tone.GOOD) else Chip(t("الوصول غير مفعّل", "Accessibility off"), Tone.NEUTRAL),
  if (s.dryRunFirst) Chip(t("معاينة أولاً", "Preview first"), Tone.INFO) else Chip(t("تنفيذ مباشر", "Direct mode"), Tone.WARN),
 )
 val suggestions = if (ar) listOf("افتح الخرائط ثم افتح التقويم", "افتح الإعدادات", "دور على حالة الطقس", "افتح واتساب وابحث عن مثال")
 else listOf("Open Maps then open Calendar", "Open Settings", "Search for weather", "search whatsapp for example")

 HomeScreen(
  HomeUiState(
   assistantName = s.assistantName, mood = mood, status = statusText, busy = busy, listening = listening,
   command = command, plan = plan, consentText = consent.takeIf { phase == Phase.PLAN },
   canRun = phase == Phase.PLAN && action != null,
   canNext = phase == Phase.COMPLETE && agent.queue.index + 1 < agent.queue.actions.size,
   progress = progress, chips = chips, recent = recent,
   error = error ?: if (storageError) t("تعذر حفظ السجل", "Log write failed") else null,
   suggestions = suggestions,
  ),
  HomeActions(
   onCommand = { onCommand(it.take(160)); if (phase == Phase.PLAN) agent.stop() },
   onMic = {
    activity.speaker.stop(); agent.stop()
    mic.launch(Manifest.permission.RECORD_AUDIO)
   },
   onPreview = { preview(command, "text") },
   onRun = { consentGiven ->
    scope.launch { runCatching {
     if (consentGiven) { graph.history.step(taskId, "APPROVAL", approval = "GRANTED"); graph.security.log("approval", "user approved ${action?.let { Registry.tool(it).id }}") }
     graph.history.step(taskId, "RUN", action = action?.let { describe(it, ar) }, risk = action?.let { Registry.tool(it).risk.name })
    } }
    agent.run(activity, consentGiven, ar)
   },
   onStop = { activity.voice.cancel(); activity.speaker.stop(); listening = false; agent.stop() },
   onNext = { agent.next() },
   onSpeak = { activity.speaker.speak(statusText, ar) { error = if (ar) "لا يتوفر صوت محلي على الجهاز." else "No offline voice available." } },
   onOpenTask = openTask,
   onMascot = { happyTap = !happyTap },
  ),
 )
}

fun describe(a: Action, ar: Boolean): String = when (a) {
 is Action.Open -> if (ar) "افتح ${a.target.ar}" else "Open ${a.target.en}"
 is Action.Search -> if (ar) "ابحث في Google عبر Chrome عن «${a.query}»" else "Search Google in Chrome for “${a.query}”"
 is Action.FindChat -> if (ar) "افتح واتساب واكتب «${a.name}» في حقل البحث" else "Open WhatsApp and type “${a.name}” into search"
}

/** كلمات الإيقاف الصوتي، مع اسم المساعد أو دونه. */
object StopWords {
 private val words = listOf("توقف", "وقف", "اوقف", "إيقاف", "ايقاف", "خلص", "بس", "الغاء", "إلغاء", "stop", "cancel", "abort")
 fun matches(heard: String, name: String): Boolean {
  val n = ai.mirsad.common.TextSafety.normalizeArabic(heard).replace(ai.mirsad.common.TextSafety.normalizeArabic(name), "").replace("يا", "").trim()
  return n.split(' ').filter { it.isNotBlank() }.let { tokens -> tokens.isNotEmpty() && tokens.size <= 3 && listOf(tokens.first(), tokens.last()).any { tok -> words.any { ai.mirsad.common.TextSafety.normalizeArabic(it) == tok } } }
 }
}
