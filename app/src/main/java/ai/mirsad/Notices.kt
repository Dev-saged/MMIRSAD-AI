package ai.mirsad

import ai.mirsad.agent.HeldSend
import ai.mirsad.agent.Note
import ai.mirsad.agent.NoteBook
import ai.mirsad.agent.NoteGuard
import ai.mirsad.agent.ReplyPrompt
import ai.mirsad.memory.AppSettings
import android.app.Application
import android.app.Notification
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** يستمع للإشعارات بعد إذن صاحب الهاتف وحده. لا يحفظها على القرص ولا يكتب نصها في أي سجل. */
class NoticeListener : NotificationListenerService() {
 private val hub get() = (application as MirsadApp).graph.notes
 override fun onListenerConnected() { hub.connected(true); runCatching { activeNotifications?.forEach { hub.posted(it, old = true) } } }
 override fun onListenerDisconnected() = hub.connected(false)
 override fun onNotificationPosted(n: StatusBarNotification?) { n?.let { hub.posted(it) } }
 override fun onNotificationRemoved(n: StatusBarNotification?) { n?.let { hub.removed(it.key) } }
}

/** رسائل الهاتف كما تصل، والرد عليها من إشعارها دون فتح تطبيقها. */
class NotesHub(private val app: Application, private val graph: AppGraph) {
 val book = NoteBook()
 private val replies = HashMap<String, Notification.Action>()
 private val _on = MutableStateFlow(false)
 val on: StateFlow<Boolean> = _on
 /** إشعارات مرصاد نفسه تُقرأ في فحص الجهاز فقط. */
 @Volatile var testing = false
 private val people = setOf(Notification.CATEGORY_MESSAGE, Notification.CATEGORY_EMAIL, Notification.CATEGORY_CALL, Notification.CATEGORY_SOCIAL, Notification.CATEGORY_EVENT)

 fun connected(v: Boolean) { _on.value = v; if (!v) { book.clear(); synchronized(replies) { replies.clear() } } }

 fun allowed(): Boolean = Settings.Secure.getString(app.contentResolver, "enabled_notification_listeners").orEmpty().split(':').any { ComponentName.unflattenFromString(it)?.packageName == app.packageName }

 /** شاشة الإذن في النظام؛ لا يستطيع التطبيق منحه لنفسه. */
 fun openAccess(ctx: Context) {
  val page = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(app, NoticeListener::class.java).flattenToString()) else Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
  runCatching { ctx.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
 }

 fun removed(key: String) { book.gone(key); synchronized(replies) { replies.remove(key) } }

 @Suppress("DEPRECATION")
 fun posted(n: StatusBarNotification, old: Boolean = false) {
  val x = n.notification ?: return
  if (n.packageName == app.packageName && !testing || n.isOngoing || x.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
  val e = x.extras ?: return
  // آخر سطر في محادثة: بلا مرسل يعني أنه رد صاحب الهاتف نفسه
  val last = e.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle
  val sender = last?.let { b -> (if (Build.VERSION.SDK_INT >= 28) b.getParcelable<android.app.Person>("sender_person")?.name else null) ?: b.getCharSequence("sender") }
  if (last != null && sender == null) { book.gone(n.key); return }
  val text = (last?.getCharSequence("text") ?: e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()
  val title = (e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: e.getCharSequence(Notification.EXTRA_TITLE))?.toString().orEmpty().trim()
  if (text.isEmpty() || title.isEmpty()) return
  val action = x.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
  val info = runCatching { app.packageManager.getApplicationInfo(n.packageName, 0) }.getOrNull()
  // منبه قادم وإعداد لوحة مفاتيح: ضجيج النظام ليس مما «وصله»
  if (action == null && x.category !in people && info != null && info.flags and ApplicationInfo.FLAG_SYSTEM != 0) return
  val name = info?.let { runCatching { app.packageManager.getApplicationLabel(it).toString() }.getOrNull() } ?: n.packageName
  val note = Note(n.key, n.packageName, name, title, text.take(1_000), n.postTime, canReply = action != null, group = if (Build.VERSION.SDK_INT >= 28) e.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) else e.containsKey(Notification.EXTRA_CONVERSATION_TITLE))
  // تحديث الإشعار نفسه بالنص نفسه ليس رسالة جديدة
  val seen = book.all().any { it.key == note.key && it.text == note.text }
  book.add(note); synchronized(replies) { if (action != null) replies[n.key] = action else replies.remove(n.key) }
  if (!old && !seen) graph.auto.arrived(note)
 }

 /** يرسل [text] عبر زر الرد في الإشعار. */
 fun reply(n: Note, text: String): Boolean {
  val a = synchronized(replies) { replies[n.key] } ?: return false
  val inputs = a.remoteInputs ?: return false
  return runCatching {
   val i = Intent(); val b = Bundle()
   inputs.filter { it.allowFreeFormInput }.forEach { b.putCharSequence(it.resultKey, text) }
   RemoteInput.addResultsToIntent(inputs, i, b)
   if (Build.VERSION.SDK_INT >= 28) RemoteInput.setResultsSource(i, RemoteInput.SOURCE_FREE_FORM_INPUT)
   a.actionIntent.send(app, 0, i); true
  }.getOrDefault(false)
 }

 /** رد يطلبه صاحبه الآن: يظهر ثلاث ثوانٍ ثم يُرسل. يعيد ما حدث بكلام يُقال. */
 suspend fun replyWithHold(n: Note, text: String, ar: Boolean): String = when {
  !graph.hold.ask(HeldSend(text, n.app, n.who)) -> if (ar) HeldSend.CANCELLED else "Cancelled, nothing was sent."
  reply(n, text) -> { graph.auto.brake.sent(n.who); if (ar) "أرسلت الرد إلى ${n.who}." else "Sent the reply to ${n.who}." }
  else -> if (ar) "اختفى إشعار ${n.who} قبل أن أرسل. قل: افتح ${n.app} ورد على ${n.who}." else "${n.who}'s notification disappeared before I could send. Ask me to open ${n.app} and reply."
 }

 /** يكتب رداً باسم صاحبه. null إن كانت الرسالة خاصة أو عجز العقل. */
 suspend fun draft(n: Note, s: AppSettings): String? {
  if (NoteGuard.secret(n)) return null
  return ReplyPrompt.accept(graph.brains.text(s, "reply", ReplyPrompt.system(s.arabic, graph.atlas.atlas.styleSamples()), ReplyPrompt.user(n), 200))
 }
}
