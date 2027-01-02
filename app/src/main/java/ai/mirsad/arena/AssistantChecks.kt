package ai.mirsad.arena

import ai.mirsad.AppGraph
import ai.mirsad.AutoHub
import ai.mirsad.OutsideReceiver
import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.Auto
import ai.mirsad.agent.Trigger
import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.ProviderKind
import ai.mirsad.memory.AiMode
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

/** فحوص المساعد على جهاز حقيقي النظام: إشعار ورد فعلي، موعد، شاحن، سؤال، بدء مبكر، وأمر من تطبيق آخر. */
class AssistantChecks(private val app: Context, private val graph: AppGraph, private val log: (String) -> Unit) {
 private val got = ArrayList<String>()
 private val nm = app.getSystemService(NotificationManager::class.java)
 private val audio = app.getSystemService(AudioManager::class.java)
 private suspend fun say(t: String) = graph.desk.handle(t, "text", graph.settings.settings.first()).await().toString().replace('\n', ' ')
 private suspend fun wait(ms: Long, ok: () -> Boolean) = withTimeoutOrNull(ms) { while (!ok()) delay(200); true } == true
 private fun top() = AccessibilityHub.service.value?.snapshot()?.state?.pkg

 private fun message(id: Int, who: String, text: String) {
  nm.createNotificationChannel(NotificationChannel("check", "check", NotificationManager.IMPORTANCE_DEFAULT))
  val back = PendingIntent.getBroadcast(app, id, Intent("ai.mirsad.check.REPLY").setPackage(app.packageName), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
  nm.notify(id, Notification.Builder(app, "check").setSmallIcon(ai.mirsad.R.drawable.ic_notification).setContentTitle(who).setContentText(text).setCategory(Notification.CATEGORY_MESSAGE)
   .addAction(Notification.Action.Builder(null, "Reply", back).addRemoteInput(RemoteInput.Builder("t").setLabel("Reply").build()).build()).build())
 }

 suspend fun auto() {
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = "", dryRunFirst = false, outside = true) }
  graph.auto.rules.value.forEach { graph.auto.delete(it.id) }
  val rx = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent) { synchronized(got) { got += RemoteInput.getResultsFromIntent(i)?.getCharSequence("t").toString() } } }
  androidx.core.content.ContextCompat.registerReceiver(app, rx, IntentFilter("ai.mirsad.check.REPLY"), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
  graph.notes.testing = true
  log("auto access=${graph.notes.allowed()} listening=${wait(8_000) { graph.notes.on.value }}")
  message(901, "أحمد الأغا", "وينك؟ طولت"); message(902, "بنك فلسطين", "رمز التحقق 482913")
  wait(8_000) { graph.notes.book.find(from = "أحمد").isNotEmpty() && graph.notes.book.find(from = "بنك").isNotEmpty() }
  val read = say("شو وصلني؟"); log("auto read ${if ("وينك؟ طولت" in read && "482913" !in read) "OK" else "BAD"} $read")
  var at = System.currentTimeMillis(); val sent = say("رد على أحمد وقله أنا جاي")
  log("auto reply ${if (wait(3_000) { "أنا جاي" in got } && System.currentTimeMillis() - at >= 2_900) "OK" else "BAD"} ms=${System.currentTimeMillis() - at} got=$got $sent")
  at = System.currentTimeMillis()
  got.clear(); message(901, "أحمد الأغا", "تمام بستناك"); delay(1_500)
  val stop = graph.scope.launch { graph.hold.card.first { it != null }; delay(1_000); graph.hold.cancel() }
  val off = say("رد على أحمد وقله لا تستنى"); stop.join(); delay(1_500)
  log("auto cancel ${if (got.isEmpty()) "OK" else "BAD"} got=$got $off")

  log("auto learn " + say("لما أحمد يبعثلي رسالة رد عليه وقله أنا مشغول بحكيك بعدين"))
  // لا يرد على الشخص نفسه مرتين في دقيقة
  delay((61_000 - (System.currentTimeMillis() - at)).coerceAtLeast(0))
  message(901, "أحمد الأغا", "كلمني ضروري")
  log("auto answer ${if (wait(8_000) { "أنا مشغول بحكيك بعدين" in got }) "OK" else "BAD"} got=$got")
  message(902, "بنك فلسطين", "رمز التحقق 555123"); delay(1_500)

  log("auto charger " + say("لما أشبك الشاحن حط الصوت على 20"))
  log("auto power-now"); val was = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
  val charged = wait(40_000) { graph.auto.rules.value.any { it.trigger is Trigger.Power && it.lastRun > 0 } }
  log("auto power ${if (charged) "OK" else "BAD"} vol=$was->${audio.getStreamVolume(AudioManager.STREAM_MUSIC)}")

  val c = Calendar.getInstance().apply { add(Calendar.MINUTE, 2) }
  log("auto clock " + say("الساعة ${c.get(Calendar.HOUR_OF_DAY)}:${c.get(Calendar.MINUTE).toString().padStart(2, '0')} حط الصوت على 70"))
  val due = graph.auto.rules.value.firstOrNull { it.trigger is Trigger.At }
  log("auto when=${due?.let { Auto.whenText(it.trigger, true) }}")
  val fired = wait(200_000) { graph.auto.rules.value.any { it.trigger is Trigger.At && it.lastRun > 0 } }
  log("auto time ${if (fired) "OK" else "BAD"} vol=${audio.getStreamVolume(AudioManager.STREAM_MUSIC)} ${graph.auto.rules.value.map { it.lastResult to it.on }}")

  fun tasker(token: String, command: String) = app.sendBroadcast(Intent(AutoHub.ACTION).setClass(app, OutsideReceiver::class.java).putExtra("token", token).putExtra("command", command))
  tasker("0000", "حط الصوت على 100"); delay(3_000); val loud = audio.getStreamVolume(AudioManager.STREAM_MUSIC) == audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
  tasker(graph.auto.token(), "حط الصوت على 100"); val ok = wait(8_000) { audio.getStreamVolume(AudioManager.STREAM_MUSIC) == audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
  log("auto outside ${if (!loud && ok) "OK" else "BAD"} wrongToken=$loud rightToken=$ok")

  val q = say("افتح"); val a = graph.desk.question.value?.ask
  log("auto ask ${if (a == "أي تطبيق أفتح؟") "OK" else "BAD"} $q"); say("الإعدادات")
  log("auto answered ${if (wait(10_000) { top() == "com.android.settings" }) "OK" else "BAD"} top=${top()}")
  app.startActivity(Intent(app, ShotsActivity::class.java).putExtra("screen", "home").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); delay(3_000)
  graph.agent.stop("check"); graph.desk.listening(); at = System.currentTimeMillis()
  val s = graph.settings.settings.first()
  graph.desk.early("افتح", s); graph.desk.early("افتح الإعدادات", s); delay(1_200); val soon = top() == "com.android.settings"
  graph.desk.early("افتح الإعدادات وادخل", s)
  log("auto early ${if (!soon && wait(6_000) { top() == "com.android.settings" }) "OK" else "BAD"} tooSoon=$soon top=${top()}")
  graph.auto.rules.value.forEach { graph.auto.delete(it.id) }; graph.notes.testing = false; nm.cancel(901); nm.cancel(902); app.unregisterReceiver(rx)
  graph.settings.update { it.copy(outside = false) }
 }

 /** المحلي يرد أولاً ثم يراجعه مزود داخل الجهاز: يوافق، ثم يصحح، ثم يتأخر، ثم يغيب. */
 /** ملف إكسل حقيقي في التنزيلات: يجمع العمودين ويكتب الثالث؛ ثم الرد الفوري والإيقاف الكامل. */
 suspend fun sheets() {
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.LOCAL, localModel = "", asleep = false) }
  val f = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "حسابات.xlsx")
  log("sheets file=${f.exists()} access=${graph.files.allowed()}")
  var at = System.currentTimeMillis()
  val done = say("افتح ملف الاكسل واجمع ما في العمود الاول مع العمود الثاني وحط النتيجة في العمود الثالث")
  val xml = runCatching { java.util.zip.ZipFile(f).use { z -> z.getInputStream(z.getEntry("xl/worksheets/sheet1.xml")).readBytes().decodeToString() } }.getOrDefault("")
  val sums = Regex("<c r=\"C(\\d+)\"[^>]*><f>A\\1\\+B\\1</f><v>([^<]+)</v>").findAll(xml).associate { it.groupValues[1] to it.groupValues[2] }
  log("sheets sum ${if (sums["1"] == "11") "OK" else "BAD"} cells=$sums ms=${System.currentTimeMillis() - at} $done")
  at = System.currentTimeMillis(); val again = say("اجمع العمود الاول مع الثاني في الثالث بملف حسابات")
  log("sheets ask ${if ("فوق" in again || "اكتب" in again) "OK" else "BAD"} $again")
  graph.desk.dismiss()
  at = System.currentTimeMillis(); val hi = say("كيف حالك")
  log("sheets quick ${if (hi.isNotBlank() && System.currentTimeMillis() - at < 1_500) "OK" else "BAD"} ms=${System.currentTimeMillis() - at} $hi")
  graph.sleep(true); delay(1_500)
  val off = graph.settings.settings.first().asleep && ai.mirsad.WakeStatus.state.value != ai.mirsad.WakeStatus.Kind.LISTENING
  log("sheets sleep ${if (off) "OK" else "BAD"} wake=${ai.mirsad.WakeStatus.state.value}")
  graph.sleep(false)
 }

 suspend fun review() {
  var mode = "OK"; var asked = 0; var saw = ""
  val server = java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"))
  val job = graph.scope.launch(Dispatchers.IO) { while (true) runCatching { server.accept().use { c ->
   val input = c.getInputStream(); val head = StringBuilder(); while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) break; head.append(b.toChar()) }
   val body = ByteArray(Regex("content-length: *(\\d+)", RegexOption.IGNORE_CASE).find(head)!!.groupValues[1].toInt()); var n = 0; while (n < body.size) { val r = input.read(body, n, body.size - n); if (r < 0) break; n += r }
   asked++; saw = String(body); if (mode == "slow") delay(12_000)
   val out = "{\"choices\":[{\"message\":{\"content\":${kotlinx.serialization.json.JsonPrimitive(mode)}}}]}".toByteArray()
   c.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${out.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(out); flush() } } } }
  val kind = ProviderKind.OLLAMA
  val id = graph.providers.save(ProviderConfig("", kind, "مراجع", "http://127.0.0.1:${server.localPort}/v1/", "x", kind.connection, priority = 0))
  graph.settings.update { it.copy(onboarded = true, liveIntroSeen = true, arabic = true, aiMode = AiMode.HYBRID, localModel = "gemma-4-e2b", dryRunFirst = false) }; delay(500)
  val s = graph.settings.settings.first(); graph.talk.clear(); delay(400)
  suspend fun one(m: String, said: String): String { mode = m; val n = asked; val at = System.currentTimeMillis(); val r = graph.talk.ask(said, s, aloud = false); log("review $m asked=${asked - n} proposed=${"PROPOSED" in saw} ms=${System.currentTimeMillis() - at} => ${r.toString().replace('\n', ' ')}"); return r.toString() }
  val kept = one("OK", "ليش السما زرقا؟"); log("review keep ${if (asked == 1 && "PROPOSED" in saw && "OK)" !in kept && kept.startsWith("Said")) "OK" else "BAD"}")
  val fixed = one("عاصمة أستراليا كانبرا.", "شو عاصمة أستراليا؟"); log("review fix ${if ("كانبرا." in fixed) "OK" else "BAD"}")
  val slow = one("slow", "شو فايدة المشي؟"); log("review slow ${if (slow.startsWith("Said") && "slow" !in slow) "OK" else "BAD"}")
  job.cancel(); server.close(); mode = "gone"
  val alone = one("gone", "احكيلي نكتة قصيرة"); log("review alone ${if (alone.startsWith("Said")) "OK" else "BAD"}")
  id?.let { graph.providers.delete(it) }
  graph.settings.update { it.copy(aiMode = AiMode.LOCAL) }
  // معالج الرسوميات: المحاكي بلا OpenCL، فالمطلوب أن تفشل التجربة وحدها ويبقى مرصاد والمعالج يعملان
  graph.planner.prepareEngine(graph.settings.settings.first())
  val path = graph.engine.activePath!!; val report = graph.engine.tryGpu(path)
  log("review gpu report=$report verdict=${graph.engine.gpuStore.get(path).verdict} then=${ai.mirsad.localComplete(graph, "Reply with one word.", "hello")?.take(40)} onGpu=${graph.engine.status.value.gpu}")
 }
}
