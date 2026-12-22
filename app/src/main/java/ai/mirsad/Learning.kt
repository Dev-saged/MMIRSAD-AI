package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.AppAtlas
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * ذاكرة الأطلس على الهاتف فقط: تُحمَّل مرة وتُحفظ كل دقيقة إن تغيّرت.
 * ويتعلم من استخدامك العادي في الخلفية: الشاشات وأماكن الأزرار والانتقالات، وأسلوب ردودك في تطبيقات المحادثة.
 */
class AtlasHub(private val ctx: Context, private val scope: CoroutineScope, private val graph: () -> AppGraph) {
 private val file get() = File(ctx.filesDir, "atlas.json")
 val atlas: AppAtlas by lazy { AppAtlas(runCatching { AppAtlas.decode(file.readText()) }.getOrDefault(ai.mirsad.agent.AtlasData())) }
 private val _stats = MutableStateFlow(Triple(0, 0, 0))
 val stats: StateFlow<Triple<Int, Int, Int>> = _stats
 private var saver: Job? = null
 private var pending: Job? = null
 @Volatile private var currentSig: String? = null
 @Volatile private var lastClick: Pair<String, String>? = null
 private val typed = HashMap<String, String>()
 private val chatApps = setOf("com.instagram.android", "com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca", "com.facebook.katana", "org.telegram.messenger", "com.zhiliaoapp.musically", "com.twitter.android")
 private val sendWords = listOf("send", "إرسال", "ارسال", "أرسل", "ارسل")

 fun start() {
  scope.launch(Dispatchers.IO) { _stats.value = atlas.stats() }
  saver = scope.launch(Dispatchers.IO) {
   while (isActive) { delay(60_000); save() }
  }
  AccessibilityHub.onUserEvent = { pkg, type, label, text -> onEvent(pkg, type, label, text) }
 }

 fun save() {
  if (!atlas.dirty) return
  runCatching {
   val tmp = File(ctx.filesDir, "atlas.json.tmp")
   tmp.writeText(atlas.encode()); tmp.renameTo(file)
  }
  _stats.value = atlas.stats()
 }

 fun clear() { atlas.clear(); save() }

 private fun onEvent(pkg: String, type: Int, label: String, text: String?) {
  scope.launch(Dispatchers.Default) {
   if (!graph().settings.settings.first().learnInBackground) return@launch
   when (type) {
    AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> if (pkg in chatApps && !text.isNullOrBlank()) synchronized(typed) { typed[pkg] = text }
    AccessibilityEvent.TYPE_VIEW_CLICKED -> {
     val sig = currentSig
     if (sig != null && label.isNotBlank()) lastClick = sig to label.take(40)
     if (pkg in chatApps && sendWords.any { label.contains(it, ignoreCase = true) }) synchronized(typed) { typed.remove(pkg) }?.let { atlas.sample(it) }
     observeSoon()
    }
    AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> observeSoon()
   }
  }
 }

 /** ننتظر هدوء الشاشة قليلاً ثم نلتقطها مرة واحدة، فلا نثقل الهاتف بلقطة مع كل حدث. */
 private fun observeSoon() {
  pending?.cancel()
  pending = scope.launch(Dispatchers.Default) {
   delay(700)
   if (AccessibilityHub.agentBusy) return@launch
   val state = AccessibilityHub.service.value?.snapshot()?.state ?: return@launch
   if (state.pkg == ctx.packageName) return@launch
   val sig = atlas.observe(state)
   lastClick?.let { (from, label) -> if (from != sig) atlas.edge(from, label, sig) }
   lastClick = null
   currentSig = sig
  }
 }
}
