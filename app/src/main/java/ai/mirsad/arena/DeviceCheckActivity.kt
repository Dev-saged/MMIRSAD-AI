package ai.mirsad.arena

import ai.mirsad.LocalVoice
import ai.mirsad.MirsadApp
import ai.mirsad.PlanningService
import ai.mirsad.RunPhase
import ai.mirsad.agent.LocalDriver
import ai.mirsad.memory.AiMode
import ai.mirsad.tools.Bounds
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * فحص الجهاز في اختبار المحاكي: كريم ينطق فعلاً، وWhisper يفهم ما نطقه، والنموذج المحلي يفتح ويقرر.
 * غير مُصدَّرة: لا تُفتح إلا من adb على المحاكي.
 */
class DeviceCheckActivity : ComponentActivity() {
 private fun log(line: String) { Log.i("MIRSAD_CHECK", line) }

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  val graph = (application as MirsadApp).graph
  val check = intent.getStringExtra("check")
  graph.scope.launch {
   runCatching { when (check) { "voice" -> voice(graph); "vad" -> vad(graph); "brain" -> brain(graph); "quick" -> quick(graph); "talk" -> talk(graph); "fix" -> fix(graph); "steps" -> steps(graph); "relay" -> relay(graph); "auto" -> AssistantChecks(application, graph, ::log).auto(); "review" -> AssistantChecks(application, graph, ::log).review(); "sheets" -> AssistantChecks(application, graph, ::log).sheets(); "owner" -> { graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, assistantName = "بوب", wakeEnabled = true, earlyStart = true, outside = true, learnInBackground = true, cloudReview = true, asleep = false) }; log("owner ready ${graph.settings.settings.first().let { it.assistantName + " wake=" + it.wakeEnabled }}") }; "dialect" -> dialect(graph); else -> graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true) } } }
    .onFailure { log("$check crashed ${it.javaClass.name}: ${it.message}") }
   log("$check finished")
  }
 }


 /** يثبت أن Silero VAD يحمّل من الأصول ويعمل على الجهاز: لا يسقط، والصمت لا يُعدّ كلاماً، وكلام TTS حقيقي يُكشف متى توفّر نموذج صوت. */
 private suspend fun vad(graph: ai.mirsad.AppGraph) {
  val v = ai.mirsad.SileroVad.create(application)
  if (v == null) { log("vad BAD create=null"); return }
  val frame = 480
  // 0.6 ث صمت: يجب ألا يبدأ كلاماً ولا يرمي استثناءً
  var silenceStart = false
  repeat(40) { if (v.accept(FloatArray(frame)) == ai.mirsad.voice.VadEvent.START) silenceStart = true }
  // كلام حقيقي من TTS إن وُجد نموذج صوت، وإلا نكتفي بإثبات التحميل والتشغيل
  val pcm = runCatching { graph.voice.local.speech("افتح الإعدادات يا بوب من فضلك", 1f, ai.mirsad.LocalVoice.ID)?.chunks?.toList()?.flatMap { it.asList() } }.getOrNull()
  var sawStart = false; var sawEnd = false; var spoke = false
  if (!pcm.isNullOrEmpty()) {
   spoke = true
   v.reset()
   val f = FloatArray(pcm.size) { pcm[it] / 32768f }
   var i = 0
   while (i + frame <= f.size) { if (v.accept(f.copyOfRange(i, i + frame)) == ai.mirsad.voice.VadEvent.START) sawStart = true; i += frame }
   repeat(60) { if (v.accept(FloatArray(frame)) == ai.mirsad.voice.VadEvent.END) sawEnd = true }
  }
  val ok = !silenceStart && (!spoke || (sawStart && sawEnd))
  log("vad ${if (ok) "OK" else "BAD"} loaded=true silenceStart=$silenceStart spoke=$spoke start=$sawStart end=$sawEnd")
 }

 private suspend fun voice(graph: ai.mirsad.AppGraph) {
  val hub = graph.voice
  val s = graph.settings.settings.first().copy(arabic = true)
  for ((name, id) in listOf("kareem" to LocalVoice.ID, "salim" to "natural-salim", "layan" to "natural-layan")) {
   val done = CompletableDeferred<String>()
   val started = System.currentTimeMillis()
   withContext(Dispatchers.Main) { hub.preview(id, s.voiceTone, s) { done.complete(it.name) } }
   val result = withTimeoutOrNull(90_000) { done.await() }
   log("$name picked=${hub.local.pick(id)?.id} result=$result ms=${System.currentTimeMillis() - started} error=${hub.local.lastError ?: hub.lastError}")
   // في النطق عشوائية طفيفة؛ ثلاث محاولات تكشف العطل ولا يسقطها حرف واحد
   repeat(3) {
    val t = System.currentTimeMillis()
    val speech = hub.local.speech("افتح الإعدادات", 1f, id) ?: return log("$name skipped")
    val pcm = speech.chunks.toList().flatMap { it.asList() }
    val took = System.currentTimeMillis() - t
    val step = speech.rate / 16_000.0
    val samples = FloatArray((pcm.size / step).toInt()) { pcm[(it * step).toInt()] / 32768f }
    log("$name heard=${hub.whisper.transcribe(samples, "ar")} stt=${hub.whisper.using()} made=${pcm.size * 1000L / speech.rate}ms in=${took}ms")
   }
  }
 }

 /** كل أمر فوري كما يقوله صاحبه، مع حالة الهاتف الفعلية بعده. */
 private suspend fun quick(graph: ai.mirsad.AppGraph) {
  val wifi = getSystemService(android.net.wifi.WifiManager::class.java)
  val audio = getSystemService(android.media.AudioManager::class.java)
  val blue = getSystemService(android.bluetooth.BluetoothManager::class.java)
  for (said in listOf("خلي الصوت على 50", "ارفع الصوت", "كم البطارية؟", "كم الساعة؟", "شو اليوم؟", "كم 15% من 240؟", "شغل الكشاف", "طفي الكشاف", "مؤقت 10 دقائق", "صحيني الساعة 7 ونص الصبح", "طفي الواي فاي", "شغل الواي فاي", "طفي البلوتوث", "شغل البلوتوث", "خلي السطوع على 60", "وطي السطوع", "شغل وضع الطيران", "طفي وضع الطيران", "شو بتعرف عني؟", "تذكر اني بحب الشاي", "شو بتعرف عني؟", "انسى اني بحب الشاي", "شو بتعرف عني؟", "خلي الصوت على 40", "لا، قصدي 60")) {
   val r = graph.desk.handle(said, "text", graph.settings.settings.first().copy(arabic = true)).await()
   log("quick «$said» => $r | wifi=${wifi.isWifiEnabled} bt=${blue.adapter?.isEnabled} light=${graph.quick.brightnessLevel()} air=${android.provider.Settings.Global.getInt(contentResolver, "airplane_mode_on", 0)} vol=${audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)}/${audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)}")
   if ("بلوتوث" in said || "الطيران" in said || "السطوع" in said) log("seen " + graph.quick.seen)
   delay(700)
  }
 }

 /** محادثة حقيقية مع النموذج المحلي: رد، ثم تذكّر، ثم تمييز طلب الفعل عن الكلام. */
 private suspend fun talk(graph: ai.mirsad.AppGraph) {
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = "gemma-4-e2b") }
  val s = graph.settings.settings.first()
  graph.talk.clear(); delay(500)
  for (said in listOf("السلام عليكم، اسمي ساجد وبحب القهوة", "شو المشروب اللي حكيتلك اني بحبه؟", "مين صنعك؟", "ممكن تبعت لمحمد اني جاي؟", "ليش السما زرقا؟", "انا ساكن في غزة وبشتغل مبرمج")) {
   val started = System.currentTimeMillis(); var first = 0L
   val watch = graph.scope.launch { graph.talk.state.first { it.writing != null }; first = System.currentTimeMillis() - started }
   val r = graph.talk.ask(said, s, aloud = false)
   watch.cancel()
   log("talk «$said» first=$first total=${System.currentTimeMillis() - started} => ${r.toString().replace('\n', ' ')}")
  }
  // الذاكرة الدائمة: تُمحى المحادثة كلها ثم يُسأل عما قيل فيها
  log("kept " + graph.memory.items.first().joinToString(" | ") { "${it.type}:${it.label}=${it.value}" })
  graph.talk.clear(); delay(800)
  log("after clear «وين ساكن انا؟» => ${graph.talk.ask("وين ساكن انا؟", s, aloud = false).toString().replace('\n', ' ')}")
  // الطريق الصوتي كاملاً: رد يُكتب ويُنطق جملة جملة
  val started = System.currentTimeMillis()
  val r = graph.desk.handle("احكيلي عن فوائد المشي", "voice", s).await()
  val written = System.currentTimeMillis() - started
  withTimeoutOrNull(90_000) { graph.voice.speaking.first { !it } }
  log("aloud written=$written spoken=${System.currentTimeMillis() - started} voiceError=${graph.voice.local.lastError ?: graph.voice.lastError} => ${r.toString().take(200).replace('\n', ' ')}")
 }

 private suspend fun brain(graph: ai.mirsad.AppGraph) {
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = "gemma-4-e2b", dryRunFirst = false) }
  fun el(id: Int, text: String, role: Role = Role.LIST_ITEM) = UiElement(id, role, text = text, bounds = Bounds(0, id * 100, 400, id * 100 + 80), clickable = true)
  val screen = ScreenState("com.sec.android.app.myfiles", 1, elements = listOf(el(0, "الصور"), el(1, "التنزيلات"), el(2, "سلة المحذوفات")))
  val command = "افتح ملفاتي وادخل علي سله المحذوفات وقم بحذف اي شيء فيها وافراغها"
  for (i in 1..2) {
   val started = System.currentTimeMillis()
   val raw = ai.mirsad.localComplete(graph, LocalDriver.SYSTEM, LocalDriver.user(command, "ملفاتي", emptyList(), screen))
   log("brain ms=${System.currentTimeMillis() - started} status=${graph.engine.status.value} raw=${raw?.replace('\n', ' ')}")
  }
  val ask = "افتح الإعدادات وادخل على Battery"
  log("plan=${graph.planner.plan(ask, null)}")
  log("take=${graph.templates.take(ask, PlanningService.LOCAL_STEPS, true)}")
  withTimeoutOrNull(400_000) {
   var seen = ""
   while (graph.templates.run.value.phase == RunPhase.RUNNING) {
    val now = "online=${graph.voice.online()} now=${graph.templates.run.value.now}"
    if (now != seen) { log(now); seen = now }
    delay(100)
   }
  }
  log("run=${graph.templates.run.value.phase} answer=${graph.templates.run.value.answer} failure=${graph.templates.run.value.failure} pace=${graph.templates.pace}")
 }

 private suspend fun fix(graph: ai.mirsad.AppGraph) {
  // التصحيح بالكلام بعد مهمة: يعاد الأمر بهدفه الجديد
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = "gemma-4-e2b", dryRunFirst = false) }
  for (said in listOf("افتح الإعدادات وادخل على Storage", "لا، قصدي Display")) {
   val r = withTimeoutOrNull(240_000) { graph.desk.handle(said, "text", graph.settings.settings.first()).await() }
   val top = ai.mirsad.accessibility.AccessibilityHub.lastSnapshot?.state?.elements?.map { it.label }?.filter { it.isNotBlank() }?.take(12)
   log("fix «$said» => $r pace=${graph.templates.pace} steps=${graph.templates.steps()} top=$top")
  }
  form(graph)
 }

 /** نموذج من حقلين على ميدان الاختبار: كم قراراً يحتاج النموذج المحلي لملئه؟ */
 private suspend fun form(graph: ai.mirsad.AppGraph) {
  startActivity(android.content.Intent(this, TestArenaActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); delay(3_000)
  val command = "اكتب سامي في الاسم واكتب غزة في المدينة"
  val screen = ai.mirsad.execution.AndroidScreen(this); val actions = ai.mirsad.execution.AndroidActions(this)
  val m = ai.mirsad.agent.MissionEngine(graph.scope, screen, actions, LocalDriver(command, "ميدان الاختبار") { sys, user -> ai.mirsad.localComplete(graph, sys, user).also { log("form raw=${it?.replace('\n', ' ')}") } }, needsNetwork = false, brainTimeoutMs = 180_000)
  m.start("form", command, ai.mirsad.agent.MissionPermit(apps = setOf(packageName), maxMinutes = 4, maxDecisions = 8, request = command))
  val end = withTimeoutOrNull(240_000) { m.state.first { it.phase != ai.mirsad.agent.MissionPhase.IDLE && !it.active } } ?: m.state.value
  val fields = screen.observe()?.elements?.filter { it.editable }?.joinToString(" | ") { "${it.desc}=${it.text}" }
  log("form ${end.phase} decisions=${end.counters.decisions} actions=${end.counters.actions} ms=${System.currentTimeMillis() - end.startedAt} fields=$fields log=${end.log}")
 }

 /** ينفذ أمراً كما يقوله صاحبه ويسجل كل خطوة ونتيجتها، وشاشة يوتيوب كما تُقرأ حين تتعثر خطوة. */
 private suspend fun run(graph: ai.mirsad.AppGraph, tag: String, said: String, limitMs: Long): String {
  val started = System.currentTimeMillis()
  val watch = graph.scope.launch { var seen = ""; graph.templates.run.collect { r -> val now = "${r.current + 1}/${r.stages.size} ${r.phase} ${r.now}"; if (now != seen) { seen = now; log("$tag $now".replace('\n', ' ')) } } }
  val dump = graph.scope.launch { var last = -1; while (true) { delay(2_500); val v = ai.mirsad.accessibility.AccessibilityHub.service.value?.snapshot()?.state ?: continue
   if (v.signature != last && (tag == "steps" || tag == "chrome" || tag == "maps" || tag.startsWith("dialect"))) { last = v.signature; v.elements.filter { it.label.isNotBlank() }.take(if (tag.startsWith("dialect")) 18 else 45).chunked(9).forEachIndexed { i, c -> log("$tag screen$i ${v.pkg.substringAfterLast('.')} " + c.joinToString(" | ") { "${it.role}${if (it.clickable) "*" else ""}:${it.resourceId?.substringAfter('/').orEmpty()}:${it.text.take(40)}~${it.desc.take(70)}" }.replace('\n', ' ')) } } } }
  val r = withTimeoutOrNull(limitMs) { graph.desk.handle(said, "text", graph.settings.settings.first()).await() }
  watch.cancel(); dump.cancel()
  val end = graph.templates.run.value
  graph.brains.trace.all().filter { it.first >= started }.forEach { log("$tag trace ${it.second}") }
  log("$tag RESULT ${end.phase} stages=${end.stages.joinToString(",") { it.name.take(1) }} ms=${System.currentTimeMillis() - started} «$said» => ${r.toString().replace('\n', ' ').take(900)}")
  return end.phase.name
 }

 private suspend fun steps(graph: ai.mirsad.AppGraph) {
  val model = graph.planner.localPath(graph.settings.settings.first().copy(localModel = "gemma-4-e2b")) != null
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = if (model) "gemma-4-e2b" else "", dryRunFirst = false) }
  delay(500)
  val pm = packageManager
  log("steps model=$model online=${graph.voice.online()} youtube=${runCatching { pm.getPackageInfo("com.google.android.youtube", 0).versionName }.getOrNull()} chrome=${runCatching { pm.getPackageInfo("com.android.chrome", 0).versionName }.getOrNull()}")
  run(graph, "steps", "ممكن تفتح اليوتيوب وتبحث عن ساجد العبادلة وتقوم بتشغيل أي فيديو له بجودة 144 ثم تسمع أول 15 ثانية ثم تخرج وتقوم بدخول على متصفح كروم وتبحث عن ساجد العبادلة وتعطيني بعض معلومات عنه؟", 600_000)
  delay(1_500); run(graph, "chrome", "ممكن تدخل على متصفح كروم وتبحث عن عاصمة اليابان وتعطيني بعض معلومات عنها وبعدين تخرج", 240_000)
  delay(1_500); run(graph, "maps", "شوفلي على الخرائط مدينة القدس وبعدين اطلع", 120_000)
 }

 private suspend fun dialect(graph: ai.mirsad.AppGraph) {
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = "gemma-4-e2b", dryRunFirst = false) }
  delay(500); var ok = 0
  val all = listOf(
   "بدي تفوت على الإعدادات وتدخل على Battery وبعدها ارجع", "افتحلي الساعة وبعدين استنى 5 ثواني وسكرها", "دورلي بجوجل على عاصمة اليابان وقولي شو هي",
   "خش على الإعدادات وادخل على Display ثم اطلع وافتح الساعة", "ممكن تفتح كروم وتبحث عن طقس غزة وتلخصلي النتيجة", "افتح الإعدادات وشغل Airplane mode وبعدين طفي Airplane mode ثم اخرج",
   "روح ع الإعدادات وفوت على Storage واقرالي كم المساحة المستخدمة", "افتح جهات الاتصال ثم انتظر 3 ثواني ثم اخرج وافتح التقويم", "ابحث عن مساحة فلسطين واعطيني الجواب وبعدين افتح الإعدادات", "عايزك تفتح الملفات وبعدين ترجع وتفتح الساعة",
   "افتح الرسائل وبعدين ارجع وافتح جهات الاتصال", "شوفلي على الخرائط مدينة القدس وبعدين اطلع", "افتح الساعة وادخل على Timer وبعدين اخرج", "خش عالإعدادات ودورلي على Bluetooth وبعدين ارجع")
  for ((i, said) in all.withIndex()) if (run(graph, "dialect$i", said, 300_000) == "DONE") ok++
  log("dialect SCORE $ok/${all.size}")
 }

 /** النموذج المحلي ملف تالف عمداً، ومزود يعمل داخل الجهاز: هل يكمل السحابي من الخطوة نفسها؟ */
 private suspend fun relay(graph: ai.mirsad.AppGraph) {
  java.io.File(noBackupFilesDir, "models/imported").apply { mkdirs() }.resolve("model.litertlm").writeBytes(ByteArray(2_000_000) { 7 })
  val server = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1")); var asked = 0
  val job = graph.scope.launch(Dispatchers.IO) { while (true) runCatching { server.accept().use { c ->
   val input = c.getInputStream().bufferedReader(); var length = 0
   while (true) { val l = input.readLine() ?: break; if (l.isEmpty()) break; if (l.startsWith("content-length:", true)) length = l.substringAfter(':').trim().toInt() }
   val bytes = StringBuilder(); var got = 0; while (got < length) { val ch = input.read(); if (ch < 0) break; bytes.append(ch.toChar()); got += ch.toChar().toString().toByteArray().size }
   val body = bytes.toString().replace("\\\"", "\""); asked++
   val row = Regex("#(\\d+) [A-Z_]+ \"Battery\"").find(body.substringAfterLast("<screen app="))
   val move = when { "اضغط على «Battery»" in body.substringBeforeLast("<screen app=") -> "{\"move\":\"finish\",\"summary\":\"وصلت عبر السحابي\"}"; row != null -> "{\"move\":\"act\",\"steps\":[{\"verb\":\"tap\",\"target\":{\"id\":${row.groupValues[1]}}}]}"; else -> "{\"move\":\"act\",\"steps\":[{\"verb\":\"scroll\",\"direction\":\"DOWN\"}]}" }
   val out = "{\"choices\":[{\"message\":{\"content\":${kotlinx.serialization.json.JsonPrimitive(move)}}}]}".toByteArray()
   c.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() } } } }
  val kind = ai.mirsad.ai.ProviderKind.OLLAMA
  val dead = graph.providers.save(ai.mirsad.ai.ProviderConfig("", kind, "مزود متوقف", "http://127.0.0.1:9/v1/", "x", kind.connection, priority = 0))
  val live = graph.providers.save(ai.mirsad.ai.ProviderConfig("", kind, "مزود بديل", "http://127.0.0.1:${server.localPort}/v1/", "x", kind.connection, priority = 1))
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.HYBRID, localModel = "imported", dryRunFirst = false) }; delay(500)
  run(graph, "relay", "ممكن تفتح الإعدادات وتدخل على البطارية ثم ترجع", 240_000)
  log("relay asked=$asked")
  job.cancel(); server.close(); listOfNotNull(dead, live).forEach { graph.providers.delete(it) }
  java.io.File(noBackupFilesDir, "models/imported").deleteRecursively()
 }
}
