package ai.mirsad

import ai.mirsad.agent.Auto
import ai.mirsad.agent.Note
import ai.mirsad.agent.NoteGuard
import ai.mirsad.agent.ReplyBrake
import ai.mirsad.agent.Rule
import ai.mirsad.agent.Trigger
import ai.mirsad.planner.Quick
import ai.mirsad.security.Keys
import ai.mirsad.security.SecretBox
import android.app.AlarmManager
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

private val Context.autoStore by preferencesDataStore("auto")

/**
 * الأوامر التلقائية: موعد أو شاحن أو رسالة تطلق أمراً قاله صاحب الهاتف مرة.
 * الهاتف المقفل لا يُفتح أبداً؛ ما يحتاج الشاشة ينتظر فتحه.
 */
class AutoHub(private val app: Application, private val graph: AppGraph) {
 private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
 private val codec = ListSerializer(Rule.serializer())
 private val box = SecretBox(Keys.AUTO)
 private val rulesKey = stringPreferencesKey("rules")
 private val tokenKey = stringPreferencesKey("token")
 private val _rules = MutableStateFlow<List<Rule>>(emptyList())
 val rules: StateFlow<List<Rule>> = _rules
 private val saving = Mutex()
 private val running = Mutex()
 private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()
 val brake = ReplyBrake()
 private data class Draft(val note: Note, val text: String)
 private val drafts = HashMap<Int, Draft>()

 private val power = object : BroadcastReceiver() {
  override fun onReceive(c: Context?, i: Intent?) { val on = i?.action == Intent.ACTION_POWER_CONNECTED; fire { it.trigger == Trigger.Power(on) } }
 }

 fun start() {
  val f = IntentFilter().apply { addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED) }
  runCatching { if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(power, f, Context.RECEIVER_NOT_EXPORTED) else app.registerReceiver(power, f) }
  graph.scope.launch {
   _rules.value = app.autoStore.data.first()[rulesKey]?.let { raw -> runCatching { json.decodeFromString(codec, String(box.open(raw, "auto"))) }.getOrNull() }.orEmpty()
   loaded.complete(Unit)
   _rules.value.forEach(::schedule)
  }
 }

 private suspend fun change(f: (List<Rule>) -> List<Rule>) = saving.withLock {
  loaded.await()
  val now = f(_rules.value); _rules.value = now
  app.autoStore.edit { it[rulesKey] = box.seal(json.encodeToString(codec, now).toByteArray(), "auto") }
 }

 suspend fun add(r: Rule) { change { (it.filterNot { o -> o.trigger == r.trigger && o.command == r.command && o.reply == r.reply } + r).takeLast(MAX) }; schedule(r) }
 suspend fun toggle(id: String, on: Boolean) { change { l -> l.map { if (it.id == id) it.copy(on = on) else it } }; _rules.value.firstOrNull { it.id == id }?.let(::schedule) }
 suspend fun delete(id: String) { _rules.value.firstOrNull { it.id == id }?.let { cancelAlarm(it.id) }; change { l -> l.filterNot { it.id == id } } }
 private suspend fun result(id: String, words: String) = change { l -> l.map { if (it.id == id) it.copy(lastRun = System.currentTimeMillis(), lastResult = words.take(160)) else it } }

 /** أمر تلقائي من كلامه، أو null إن لم يكن كذلك. يعيد ما يُقال له تأكيداً. */
 suspend fun learn(text: String, ar: Boolean): String? {
  val r = Auto.parse(text, UUID.randomUUID().toString()) ?: return null
  add(r)
  val said = Auto.whenText(r.trigger, ar) + (if (ar) "، " else ", ") + Auto.doText(r, ar)
  val need = if (r.trigger is Trigger.Note && !graph.notes.allowed()) (if (ar) " ينقصه إذن قراءة الإشعارات، فعّله من «المهام» ثم «أوامر تلقائية»." else " It still needs notification access: turn it on under Tasks, Automatic commands.") else ""
  return (if (ar) "حفظته. " else "Saved. ") + said.trimEnd('.') + "." + need
 }

 // المواعيد

 private fun alarm(id: String) = PendingIntent.getBroadcast(app, id.hashCode(), Intent(app, AutoAlarmReceiver::class.java).setAction("ai.mirsad.auto.$id").putExtra("id", id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
 private fun cancelAlarm(id: String) { runCatching { app.getSystemService(AlarmManager::class.java)?.cancel(alarm(id)) } }

 private fun schedule(r: Rule) {
  val t = r.trigger as? Trigger.At ?: return
  val am = app.getSystemService(AlarmManager::class.java) ?: return
  if (!r.on) { cancelAlarm(r.id); return }
  val at = Auto.next(t, System.currentTimeMillis())
  runCatching { if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(r.id)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(r.id)) }
 }

 fun due(id: String, done: () -> Unit) = graph.scope.launch {
  try {
   loaded.await()
   val r = _rules.value.firstOrNull { it.id == id && it.on } ?: return@launch
   if ((r.trigger as? Trigger.At)?.once == true) toggle(id, false) else schedule(r)
   fire { it.id == id }
  } finally { done() }
 }

 // الإطلاق

 private fun fire(note: Note? = null, match: (Rule) -> Boolean) {
  graph.scope.launch {
   loaded.await()
   for (r in _rules.value.filter { match(it) && (it.on || (it.trigger as? Trigger.At)?.once == true) }) launch { run(r, note) }
  }
 }

 fun arrived(n: Note) {
  if (_rules.value.none { it.on && (it.trigger as? Trigger.Note)?.let { t -> Auto.fits(t, n) } == true }) return
  fire(n) { r -> r.on && (r.trigger as? Trigger.Note)?.let { Auto.fits(it, n) } == true }
 }

 private suspend fun run(r: Rule, note: Note?) {
  val s = graph.settings.settings.first(); val ar = s.arabic
  val reply = r.reply
  if (s.asleep) { result(r.id, if (ar) "كان مرصاد متوقفاً فلم ينفذه" else "Mirsad was off, so it didn't run"); return }
  graph.brains.trace.add("auto: ${r.trigger::class.simpleName} fired")
  val words = when {
   note != null && reply != null -> answer(note, reply.text, reply.direct, ar)
   note != null && r.reads -> graph.notes.book.say(listOf(note), ar).also { graph.voice.say(it, s) }.let { if (ar) "قرأت لك رسالة ${note.who}" else "Read ${note.who}'s message to you" }
   else -> command(r.command, "auto")
  }
  result(r.id, words)
 }

 private suspend fun answer(n: Note, fixed: String, direct: Boolean, ar: Boolean): String {
  if (NoteGuard.secret(n)) return if (ar) "إشعار خاص، لم ألمسه" else "Private notification, left alone"
  if (!n.canReply) return if (ar) "إشعار ${n.app} لا يقبل الرد منه" else "${n.app}'s notification can't be replied to"
  if (n.group) return if (ar) "رسالة مجموعة، لا أرد عليها وحدي" else "A group message; I don't answer those on my own"
  if (!brake.may(n.who)) return if (ar) "رددت على ${n.who} قبل قليل، فلم أكرر" else "Answered ${n.who} a moment ago, so I didn't repeat"
  val text = fixed.ifEmpty { graph.notes.draft(n, graph.settings.settings.first()) ?: return if (ar) "لم أستطع كتابة رد لـ${n.who}" else "I couldn't write a reply to ${n.who}" }
  if (!direct) { brake.sent(n.who); suggest(n, text, ar); return if (ar) "كتبت رداً لـ${n.who} وينتظر موافقتك" else "Wrote a reply to ${n.who}; waiting for your OK" }
  if (!graph.notes.reply(n, text)) return if (ar) "اختفى الإشعار قبل الرد" else "The notification was gone before I could reply"
  brake.sent(n.who)
  runCatching { graph.security.log("reply", "auto reply on ${n.app}") }
  notify(n.who.hashCode(), if (ar) "رددت على ${n.who}" else "Replied to ${n.who}", text)
  return if (ar) "رددت على ${n.who}: $text" else "Replied to ${n.who}: $text"
 }

 /** رد مقترح بزرين؛ لا يُرسل إلا بضغطة، ولا تعمل والهاتف مقفل. */
 private fun suggest(n: Note, text: String, ar: Boolean) {
  val id = n.who.hashCode(); synchronized(drafts) { drafts[id] = Draft(n, text) }
  fun act(ok: Boolean, label: String) = Notification.Action.Builder(null, label, PendingIntent.getBroadcast(app, id + if (ok) 1 else 2, Intent(app, DraftReceiver::class.java).putExtra("id", id).putExtra("ok", ok), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).apply { if (ok && Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true) }.build()
  notify(id, if (ar) "رد مقترح لـ${n.who}" else "Suggested reply to ${n.who}", text, listOf(act(true, if (ar) "أرسل" else "Send"), act(false, if (ar) "تجاهل" else "Dismiss")), high = true)
 }

 fun answerDraft(id: Int, ok: Boolean) = graph.scope.launch {
  val d = synchronized(drafts) { drafts.remove(id) }
  val nm = app.getSystemService(NotificationManager::class.java); nm?.cancel(TAG, id)
  if (!ok || d == null) return@launch
  val ar = graph.settings.settings.first().arabic
  if (!graph.notes.reply(d.note, d.text)) notify(id, if (ar) "لم يُرسل الرد إلى ${d.note.who}" else "The reply to ${d.note.who} wasn't sent", if (ar) "اختفى إشعار الرسالة. افتح ${d.note.app} ورد من هناك." else "The message notification is gone. Open ${d.note.app} and reply there.")
 }

 private fun notify(id: Int, title: String, text: String, actions: List<Notification.Action> = emptyList(), high: Boolean = false) {
  val nm = app.getSystemService(NotificationManager::class.java) ?: return
  if (!nm.areNotificationsEnabled()) return
  val ch = if (high) "auto-ask" else "auto"
  nm.createNotificationChannel(NotificationChannel(ch, if (high) "ردود تنتظر موافقتك" else "الأوامر التلقائية", if (high) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW))
  val open = PendingIntent.getActivity(app, 65, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
  runCatching { nm.notify(TAG, id, Notification.Builder(app, ch).setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true)
   .setVisibility(Notification.VISIBILITY_PRIVATE).apply { actions.forEach { addAction(it) } }.build()) }
 }

 private fun locked() = app.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

 /** أوامر تعمل والهاتف مقفل لأنها لا تلمس الشاشة. */
 private fun blind(q: Quick?) = q is Quick.Volume || q is Quick.Silent || q is Quick.Player || q is Quick.Switch && q.gadget == Quick.Gadget.TORCH || q is Quick.Time || q is Quick.Date || q is Quick.Battery

 /** ينفذ أمراً لم يقله صاحبه الآن: ينتظر فتح الهاتف وفراغ مرصاد، ثم يمر من المدخل نفسه وبحدوده نفسها. */
 suspend fun command(text: String, from: String): String {
  val s = graph.settings.settings.first(); val ar = s.arabic
  if (locked() && !blind(Quick.parse(text))) {
   val id = text.hashCode()
   notify(id, if (ar) "ينتظر فتح الهاتف" else "Waiting for you to unlock", text)
   val open = withTimeoutOrNull(UNLOCK_MS) { while (locked()) delay(2_000); true }
   app.getSystemService(NotificationManager::class.java)?.cancel(TAG, id)
   if (open == null) return if (ar) "لم يُفتح الهاتف، فلم أنفذه" else "The phone stayed locked, so I skipped it"
  }
  return running.withLock {
   val free = withTimeoutOrNull(BUSY_MS) { while (graph.templates.active || graph.agent.state.value.busy || graph.voice.listening.value) delay(1_000); true }
   if (free == null) return@withLock if (ar) "كنت مشغولاً بمهمة أخرى" else "I was busy with another task"
   val lock = app.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mirsad:auto")?.apply { acquire(BUSY_MS) }
   try {
    // طلبه حين كتب الأمر، فلا معاينة؛ ومهلة الإرسال ومراجعة الحذف والدفع تبقى
    when (val r = graph.desk.handle(text, from, s.copy(dryRunFirst = false)).await()) {
     is Desk.Result.Quickly -> r.words
     is Desk.Result.Talked -> { graph.voice.say(r.words, s); r.words }
     is Desk.Result.Started -> r.outcome ?: if (ar) "تم." else "Done."
     is Desk.Result.Failed -> r.why
     is Desk.Result.Asked -> r.ask
     Desk.Result.Review -> { notify(text.hashCode(), if (ar) "ينتظر مراجعتك" else "Waiting for your review", text); if (ar) "فيه خطوة حساسة، وينتظر مراجعتك" else "It has a sensitive step and waits for your review" }
    }
   } catch (e: kotlinx.coroutines.CancellationException) { if (ar) "أُوقف قبل أن يكتمل" else "Stopped before it finished" } finally { runCatching { lock?.release() } }
  }
 }

 // أوامر من تطبيقات أخرى

 suspend fun token(fresh: Boolean = false): String {
  if (!fresh) app.autoStore.data.first()[tokenKey]?.let { raw -> runCatching { String(box.open(raw, "token")) }.getOrNull() }?.let { return it }
  val t = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
  app.autoStore.edit { it[tokenKey] = box.seal(t.toByteArray(), "token") }
  return t
 }

 private var wrong = 0; private var shut = 0L; private var lastAt = 0L
 /** يفحص الرمز بزمن ثابت، ويصمت عشر دقائق بعد خمس محاولات خاطئة. */
 suspend fun fromOutside(command: String, given: String): String? {
  val s = graph.settings.settings.first(); val now = System.currentTimeMillis()
  if (!s.outside || s.asleep || now < shut || command.isBlank() || command.length > 500) return null
  if (!MessageDigest.isEqual(given.toByteArray(), token().toByteArray())) { if (++wrong >= 5) { wrong = 0; shut = now + 10 * 60_000 }; runCatching { graph.security.log("outside", "wrong token") }; return null }
  if (now - lastAt < 2_000) return null
  wrong = 0; lastAt = now
  runCatching { graph.security.log("outside", "command accepted") }
  return command(command, "outside")
 }

 companion object {
  private const val MAX = 40; private const val TAG = "auto"
  private const val UNLOCK_MS = 60 * 60_000L; private const val BUSY_MS = 15 * 60_000L
  const val ACTION = "ai.mirsad.action.RUN"; const val RESULT = "ai.mirsad.action.RESULT"
 }
}

class AutoAlarmReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) { val p = goAsync(); (context.applicationContext as MirsadApp).graph.auto.due(intent.getStringExtra("id").orEmpty()) { p.finish() } }
}

/** بعد إعادة التشغيل أو التحديث يمسح أندرويد المواعيد؛ بدء التطبيق يعيدها. */
class AutoBootReceiver : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = Unit }

class DraftReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) { (context.applicationContext as MirsadApp).graph.auto.answerDraft(intent.getIntExtra("id", 0), intent.getBooleanExtra("ok", false)) }
}

/** أوامر من Tasker وأمثاله. مغلق حتى يفتحه صاحب الهاتف، ولا يقبل إلا رمزه. */
class OutsideReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) {
  if (intent.action != AutoHub.ACTION) return
  val graph = (context.applicationContext as MirsadApp).graph
  val command = intent.getStringExtra("command").orEmpty(); val token = intent.getStringExtra("token").orEmpty(); val back = intent.getStringExtra("reply_to")
  graph.scope.launch {
   val out = graph.auto.fromOutside(command, token) ?: return@launch
   if (!back.isNullOrBlank()) context.applicationContext.sendBroadcast(Intent(AutoHub.RESULT).setPackage(back).putExtra("result", out).putExtra("id", intent.getStringExtra("id")))
  }
 }
}
