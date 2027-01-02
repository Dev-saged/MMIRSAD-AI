package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.AgentPhase
import ai.mirsad.agent.Describe
import ai.mirsad.agent.DryRun
import ai.mirsad.execution.ApprovalCenter
import ai.mirsad.feature.home.HomeActions
import ai.mirsad.feature.home.HomeScreen
import ai.mirsad.feature.home.HomeUiState
import ai.mirsad.feature.home.PlanLine
import ai.mirsad.feature.home.StatusRow
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Risk
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.Tone
import ai.mirsad.ui.t
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch

@Composable
fun HomeRoute(activity: MainActivity, graph: AppGraph, s: AppSettings, onMission: () -> Unit = {}, onTemplates: () -> Unit = {}, onWake: () -> Unit = {}, onShift: () -> Unit = {}, onBrain: () -> Unit = {}, onTalk: () -> Unit = {}) {
 val mission by graph.missions.state.collectAsState()
 val shift by graph.shifts.ui.collectAsState()
 val ar = s.arabic
 val agent = graph.agent
 agent.arabic = ar
 val st by agent.state.collectAsState()
 val command by agent.command.collectAsState()
 var text by rememberSaveable(command) { mutableStateOf(command) }
 val connected by AccessibilityHub.service.collectAsState()
 val planning by agent.planning.collectAsState()
 val approval by ApprovalCenter.request.collectAsState()
 var listening by remember { mutableStateOf(false) }
 var error by remember { mutableStateOf<String?>(null) }
 var happyTap by remember { mutableStateOf(false) }
 var savingSkill by remember { mutableStateOf(false) }
 val direct = !s.dryRunFirst
 val upd by graph.updater.state.collectAsState()
 LaunchedEffect(Unit) { graph.updater.check() }
 var laterFor by rememberSaveable { mutableStateOf("") }
 // على شبكة غير محدودة ينزل التحديث تلقائياً في الخلفية ليكون جاهزاً للتثبيت
 LaunchedEffect(upd) {
  val cm = activity.getSystemService(android.net.ConnectivityManager::class.java)
  if (upd is UpdateState.Available && cm?.isActiveNetworkMetered == false) graph.updater.download()
 }
 val updateLine = when (val u = upd) {
  is UpdateState.Available -> if (ar) "تحديث جديد" else "New update"
  is UpdateState.Downloading -> (if (ar) "يُنزَّل التحديث" else "Updating") + (if (u.total > 0) " " + ai.mirsad.ui.ltr("${u.done * 100 / u.total}%") else "")
  is UpdateState.Ready -> if (ar) "التحديث جاهز" else "Update ready"
  UpdateState.Installing -> if (ar) "يُثبَّت التحديث" else "Installing"
  else -> null
 }.takeIf { laterFor != upd.javaClass.simpleName }

 var said by rememberSaveable { mutableStateOf<String?>(null) }
 var waiting by remember { mutableStateOf(false) }
 val chat by graph.talk.state.collectAsState()
 val scope = rememberCoroutineScope()
 val openTalk by rememberUpdatedState(onTalk)
 // ينتقل إلى المحادثة لحظة يبدأ الرد فعلاً؛ قبلها قد يتبين أن الكلام أمر أو يفشل، ومكان ذلك هنا
 LaunchedEffect(waiting, chat.writing != null) { if (waiting && chat.writing != null) { text = ""; openTalk() } }

 // سؤاله بالصوت يُجاب بالصوت: يفتح الميكروفون من جديد بعد أن ينتهي من الكلام
 var listenAgain by remember { mutableIntStateOf(0) }
 fun submit(value: String, from: String) {
  if (value.isBlank()) return
  error = null; said = null; waiting = true
  scope.launch {
   val r = try { graph.desk.handle(value, from, s).await() } catch (e: kotlinx.coroutines.CancellationException) { null }
   waiting = false
   when (r) {
    is Desk.Result.Quickly -> { said = r.words; text = "" }
    is Desk.Result.Failed -> error = r.why
    is Desk.Result.Asked -> { text = ""; if (from == "voice") { graph.voice.quiet(); if (graph.desk.question.value != null) listenAgain++ } }
    is Desk.Result.Talked -> { text = ""; openTalk() }
    else -> Unit
   }
  }
 }

 val question by graph.desk.question.collectAsState()
 val hold by graph.hold.card.collectAsState()
 val run by graph.templates.run.collectAsState()
 val arranging = run.phase == RunPhase.COMPILING
 val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { agent.run(direct) }
 val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  if (!granted) { error = if (ar) "إذن الميكروفون مرفوض. يمكنك الكتابة بدلاً من الكلام." else "Microphone denied. You can type instead."; return@rememberLauncherForActivityResult }
  if (graph.voice.pick(s) == null) { error = if (ar) "لا يوجد محرك تعرف متاح. نزّل Whisper من الإعدادات ← الصوت، أو اكتب الأمر." else "No recognition engine available. Download Whisper in Settings → Voice, or type the command."; return@rememberLauncherForActivityResult }
  listening = true
  graph.voice.listen(s) { heard ->
   listening = false
   when {
    heard == null -> error = if (ar) "تعذّر التعرف على الكلام. جرّب مرة أخرى أو اكتب الأمر." else "Speech recognition failed. Try again or type the command."
    heard.isBlank() -> error = if (ar) "لم أسمع شيئاً واضحاً." else "Nothing clear was heard."
    StopWords.matches(heard, s.assistantName) -> { agent.stop("voice stop"); graph.desk.dismiss() }
    else -> { text = heard; submit(heard, "voice") }
   }
  }
 }

 val liveMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  if (granted) graph.live.start(s) else error = if (ar) "إذن الميكروفون مرفوض. يمكنك الكتابة بدلاً من الكلام." else "Microphone denied. You can type instead."
 }

 LaunchedEffect(listenAgain) { if (listenAgain > 0) mic.launch(Manifest.permission.RECORD_AUDIO) }

 val plan = st.plan
 val busy = st.busy && st.message != "preview"
 val previewing = st.phase == AgentPhase.PLANNING && st.message == "preview"
 val lines = plan?.steps?.mapIndexed { i, step ->
  val done = st.reports.any { it.index == i && it.verdict == ai.mirsad.agent.Verdict.PASS }
  PlanLine(Describe.action(step.action, ar), step.risk == Risk.HIGH || (step.risk == Risk.MEDIUM && !direct), done = done, running = !done && i == st.stepIndex && busy)
 }.orEmpty()
 val report = plan?.let { p ->
  val r = DryRun.report(p, ar, direct)
  buildList {
   if (r.apps.isNotEmpty()) add(t("التطبيقات: ", "Apps: ") + r.apps.joinToString("، "))
   r.reads.forEach { add(t("يقرأ: ", "Reads: ") + it) }
   if (r.changes.isNotEmpty()) add(t("يغيّر: ", "Changes: ") + r.changes.joinToString("، "))
   if (r.approvals.isNotEmpty()) add(t("يحتاج موافقتك: ", "Needs your approval: ") + r.approvals.joinToString("، "))
  }
 }.orEmpty()
 val needsA11y = connected == null && plan != null && plan.steps.any { it.action !is AgentAction.OpenApp && it.action !is AgentAction.WebSearch && it.action !is AgentAction.McpCall }
 // المحادثة اللحظية: حالتها تحل محل حالة الأوامر ما دامت تعمل
 val live by graph.live.state.collectAsState()
 val liveOn = live.active
 val liveStatus = when (live.phase) {
  Live.Phase.CONNECTING -> t("يتصل بالعقل السحابي…", "Connecting…")
  Live.Phase.LISTENING -> t("أسمعك", "Listening") + (live.provider?.let { " · $it" } ?: "")
  Live.Phase.SPEAKING -> t("يتكلم… قاطعه متى شئت", "Speaking… interrupt anytime")
  Live.Phase.WORKING -> t("ينفّذ على الهاتف", "Working on the phone")
  else -> null
 }
 val statusText = when {
  listening -> t("أستمع إليك…", "Listening…")
  planning || arranging || (waiting && !busy) -> t("أفكر في خطة…", "Thinking of a plan…")
  previewing -> t("هذه خطتي. راجعها ثم اضغط تنفيذ.", "Here is my plan. Review it, then tap Run.")
  st.phase == AgentPhase.IDLE -> t("جاهز. قل أو اكتب ما تريد.", "Ready. Say or type what you need.")
  st.phase == AgentPhase.CANCELLED -> t("توقفت. ما اكتمل من خطوات لا يُعكس.", "Stopped. Completed steps are not undone.")
  st.phase == AgentPhase.UNVERIFIED && connected == null -> t("نفّذت دون تأكيد: خدمة الوصول غير مفعّلة.", "Done without confirmation: the accessibility service is off.")
  else -> AgentController.phaseLabel(st.phase, ar)
 }
 val suggestions = if (ar) listOf("افتح يوتيوب وابحث عن تلاوة", "شغل الكشاف", "اقترحلي عشا سريع", "مؤقت 10 دقائق")
 else listOf("Open YouTube and search for lofi", "Turn on the flashlight", "Suggest a quick dinner", "Timer for 10 minutes")

 val wake by WakeStatus.state.collectAsState()
 val wakeText = when (wake) {
  WakeStatus.Kind.LISTENING -> if (ar) "يسمع «${s.wakePhrase}»" else "Listening for “${s.wakePhrase}”"
  WakeStatus.Kind.HEARD -> if (ar) "سمعتك" else "Heard you"
  WakeStatus.Kind.NO_MIC -> if (ar) "التنبيه متوقف · إذن الميكروفون" else "Wake off · microphone permission"
  WakeStatus.Kind.NO_MODEL -> if (ar) "التنبيه متوقف · نزّل نموذج السماع" else "Wake off · download a listening model"
  WakeStatus.Kind.FAILED -> if (ar) "التنبيه متوقف · اضغط للإصلاح" else "Wake off · tap to fix"
  WakeStatus.Kind.OFF -> if (s.wakeEnabled) (if (ar) "التنبيه متوقف · اضغط للإصلاح" else "Wake off · tap to fix") else null
 }
 val missionLive = if (shift.armed) (if (ar) "الوردية · " + (shift.task ?: if (shift.paused) "متوقفة مؤقتاً" else "بانتظار وقتها") else "Shift · " + (shift.task ?: if (shift.paused) "paused" else "waiting for its hours"))
  else if (mission.active) (if (ar) "مهمة تعمل · رسائل ${mission.counters.sends}" else "Mission running · sent ${mission.counters.sends}") else null
 val rows = listOfNotNull(
  StatusRow(t("التنبيه بالصوت", "Wake by voice"), wakeText ?: if (ar) "متوقف" else "Off", MirsadIcons.Mic, if (wakeText != null && wake != WakeStatus.Kind.LISTENING && wake != WakeStatus.Kind.HEARD) Tone.WARN else Tone.INFO, onWake),
  StatusRow(t("الوردية والمهام الطويلة", "Shift and long missions"), missionLive?.let { if (shift.armed) it + (if (ar) " · إنجازات " else " · done ") + shift.today.size else it } ?: if (ar) "لا شيء يعمل الآن" else "Nothing running", MirsadIcons.Bolt, Tone.INFO, if (shift.armed) onShift else onMission),
  StatusRow(t("العقل", "Brain"), when (s.aiMode) { AiMode.LOCAL -> t("محلي فقط", "Local only"); AiMode.HYBRID -> t("هجين", "Hybrid"); AiMode.CLOUD -> t("سحابي", "Cloud") } + " · " + if (direct) t("تنفيذ مباشر", "Direct mode") else t("معاينة أولاً", "Preview first"), MirsadIcons.Chip, Tone.INFO, onBrain),
  StatusRow(t("خدمة الوصول", "Accessibility service"), if (connected != null) t("متصلة", "Connected") else t("غير مفعّلة · فعّلها ليتحكم بالتطبيقات", "Off · turn it on so it can control apps"), MirsadIcons.Hand, if (connected != null) Tone.GOOD else Tone.WARN) { runCatching { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
  if (upd is UpdateState.Failed) StatusRow(t("التحديث", "Update"), t("تعذّر، اضغط لإعادة المحاولة", "Failed, tap to retry"), MirsadIcons.Refresh, Tone.NEUTRAL) { graph.scope.launch { graph.updater.check(force = true) } } else null,
 )
 HomeScreen(
  HomeUiState(
   assistantName = s.assistantName,
   mood = when {
    liveOn -> when (live.phase) { Live.Phase.WORKING -> ai.mirsad.ui.MascotMood.WORKING; Live.Phase.CONNECTING -> ai.mirsad.ui.MascotMood.THINKING; Live.Phase.SPEAKING -> ai.mirsad.ui.MascotMood.HAPPY; else -> ai.mirsad.ui.MascotMood.LISTENING }
    planning -> ai.mirsad.ui.MascotMood.THINKING
    happyTap && !busy -> ai.mirsad.ui.MascotMood.HAPPY
    else -> st.mood(listening)
   },
   status = liveStatus ?: statusText,
   busy = busy || planning || arranging || waiting, said = if (liveOn) live.reply.ifBlank { null } else said,
   listening = listening || (liveOn && live.phase != Live.Phase.CONNECTING), command = if (liveOn) live.heard else text, plan = lines, consentText = null,
   canRun = previewing, canNext = false,
   progress = if (plan != null && st.stepIndex >= 0 && busy) "${st.stepIndex + 1}/${plan.steps.size}" else "",
   rows = rows, error = error ?: live.error?.takeIf { live.phase == Live.Phase.ERROR }, suggestions = suggestions,
   report = if (previewing) report else emptyList(), answer = st.answer,
   needsAccessibility = needsA11y, canResume = agent.canResume,
   updateLine = updateLine,
   wakeText = wakeText, wakeLive = wake == WakeStatus.Kind.LISTENING || wake == WakeStatus.Kind.HEARD,
   question = question?.let { it.ask to it.options },
   asleep = s.asleep,
   canSaveSkill = st.phase == AgentPhase.COMPLETED && st.plan?.source != ai.mirsad.tools.PlanSource.SKILL && st.plan?.steps?.any { it.action !is AgentAction.Done && it.action !is AgentAction.ReadScreen } == true,
  ),
  HomeActions(
   onCommand = { text = it.take(1_000); said = null; if (previewing) agent.runtime.reset() },
   onMic = {
    said = null; error = null
    // زر الميكروفون: مع مفتاح لحظي يفتح المحادثة الحية أو يغلقها، وإلا فالسماع المحلي
    scope.launch {
     if (graph.live.active.value) graph.live.stop()
     else if (graph.live.ready(s)) liveMic.launch(Manifest.permission.RECORD_AUDIO)
     else { graph.voice.stopSpeaking(); agent.stop("new voice command"); graph.desk.prepare(s); mic.launch(Manifest.permission.RECORD_AUDIO) }
    }
   },
   onPreview = { submit(text, "text") },
   onPick = { graph.voice.cancel(); listening = false; submit(it, "text") }, onDropQuestion = { graph.voice.cancel(); listening = false; graph.voice.stopSpeaking(); graph.desk.dismiss() },
   onRun = {
    if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
     notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    else agent.run(direct)
   },
   onStop = { graph.voice.cancel(); listening = false; graph.live.stop(); graph.stopAll("user stop") },
   onTalk = onTalk, onTyping = { graph.desk.prepare(s) },
   onSleep = { on -> graph.scope.launch { graph.sleep(on) } },
   onNext = {},
   onSpeak = { graph.voice.say(st.answer?.takeIf { it.isNotBlank() } ?: statusText, s) { error = if (ar) "الصوت العربي يُنزَّل الآن، والرد مكتوب أمامك." else "The Arabic voice is downloading; the reply is written above." } },
   onMascot = { happyTap = !happyTap },
   onEnableAccessibility = { runCatching { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
   onSaveSkill = { savingSkill = true },
   missionLive = missionLive,
   onResume = { agent.resume(direct) },
  ),
  update = { if (laterFor != upd.javaClass.simpleName) UpdateCard(upd,
   onDownload = { graph.scope.launch { graph.updater.download() } },
   onInstall = {
    if (!graph.updater.canInstall()) runCatching { activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + activity.packageName))) }
    else graph.scope.launch { graph.updater.installNow() }
   },
   onLater = { laterFor = upd.javaClass.simpleName },
   onPause = { graph.updater.pause() }) },
 ) {
  hold?.let { ai.mirsad.feature.screencontrol.HoldView(it) { graph.hold.cancel() } }
  TemplateRunCard(graph) { onTemplates() }
 }

 approval?.let { req ->
  AlertDialog(
   onDismissRequest = { ApprovalCenter.respond(req.id, false) },
   title = { Text(t("هل أنفذ هذه الخطوة؟", "Run this step?")) },
   text = { Text(Describe.action(req.step.action, ar) + (req.label?.let { "\n«$it»" } ?: "") + "\n" + t("الخطورة: ", "Risk: ") + Describe.risk(req.step.risk, ar)) },
   confirmButton = { TextButton(onClick = { ApprovalCenter.respond(req.id, true) }) { Text(t("موافق", "Approve")) } },
   dismissButton = { TextButton(onClick = { ApprovalCenter.respond(req.id, false) }) { Text(t("رفض", "Decline")) } },
  )
 }

 if (savingSkill) st.plan?.let { plan ->
  ai.mirsad.feature.memory.NameDialog(t("حفظ كمهارة", "Save as skill"), command.take(60), command.take(80), onDismiss = { savingSkill = false }) { name, phrase ->
   savingSkill = false
   graph.scope.launch {
    val r = graph.skills.save(name, phrase, plan)
    val msg = when (r) {
     is ai.mirsad.memory.SkillSave.Saved -> if (ar) "حُفظت المهارة. قل «$phrase» لتشغيلها." else "Skill saved. Say “$phrase” to run it."
     ai.mirsad.memory.SkillSave.Sensitive -> if (ar) "لم أحفظها: تحتوي على بيانات حساسة." else "Not saved: it contains sensitive data."
     ai.mirsad.memory.SkillSave.Duplicate -> if (ar) "هناك مهارة بالعبارة نفسها." else "A skill with that phrase exists."
     ai.mirsad.memory.SkillSave.Invalid -> if (ar) "لا يمكن حفظ هذه الخطة." else "This plan can't be saved."
    }
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { android.widget.Toast.makeText(activity, msg, android.widget.Toast.LENGTH_LONG).show() }
   }
  }
 }
}

/** كلمات الإيقاف الصوتي، مع اسم المساعد أو دونه. */
object StopWords {
 private val words = listOf("توقف", "وقف", "اوقف", "إيقاف", "ايقاف", "خلص", "بس", "الغاء", "إلغاء", "stop", "cancel", "abort")
 fun matches(heard: String, name: String): Boolean {
  val n = ai.mirsad.common.TextSafety.normalizeArabic(heard).replace(ai.mirsad.common.TextSafety.normalizeArabic(name), "").replace("يا", "").trim()
  return n.split(' ').filter { it.isNotBlank() }.let { tokens -> tokens.isNotEmpty() && tokens.size <= 3 && listOf(tokens.first(), tokens.last()).any { tok -> words.any { ai.mirsad.common.TextSafety.normalizeArabic(it) == tok } } }
 }
}
