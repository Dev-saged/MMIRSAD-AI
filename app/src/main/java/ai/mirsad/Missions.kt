package ai.mirsad

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.MissionBrain
import ai.mirsad.agent.MissionEngine
import ai.mirsad.agent.MissionMove
import ai.mirsad.agent.MissionPermit
import ai.mirsad.agent.MissionPhase
import ai.mirsad.agent.MissionPrompt
import ai.mirsad.agent.MissionState
import ai.mirsad.agent.Thermal
import ai.mirsad.ai.Router
import ai.mirsad.ai.Usage
import ai.mirsad.execution.AndroidActions
import ai.mirsad.execution.AndroidScreen
import ai.mirsad.feature.screencontrol.PipActions
import ai.mirsad.feature.screencontrol.PipOverlay
import ai.mirsad.feature.screencontrol.PipState
import ai.mirsad.memory.AiMode
import ai.mirsad.tools.Bounds
import ai.mirsad.ui.MascotMood
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.missionStore by preferencesDataStore("missions")

/** عقل الخطوة: السحابة أولاً للتفكير، وإن غابت أو بلغت حدها يكمل النموذج المحلي فلا تتوقف الوردية. */
internal suspend fun brainComplete(graph: AppGraph, system: String, user: String, maxTokens: Int): String? =
 cloudComplete(graph, system, user, maxTokens) ?: localComplete(graph, system, user)

/** النموذج المحلي المفعّل، أو null إن لم يوجد أو تعذّر؛ السبب في حالة المحرك. */
internal suspend fun localComplete(graph: AppGraph, system: String, user: String): String? {
 val s = graph.settings.settings.first()
 if (s.aiMode == AiMode.CLOUD || !graph.planner.prepareEngine(s)) return null
 return try { graph.engine.generate(system, user) } catch (e: kotlinx.coroutines.TimeoutCancellationException) { null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
}

/** استدعاء نصي عبر أول مزود سحابي متاح، مع تجربة المفاتيح والانتقال للمزود التالي عند الفشل. */
internal suspend fun cloudComplete(graph: AppGraph, system: String, user: String, maxTokens: Int): String? {
 val s = graph.settings.settings.first()
 if (s.aiMode == AiMode.LOCAL) return null
 val candidates = Router.candidates(graph.providers.enabled(), Usage.PLANNING, false)
 if (candidates.isEmpty()) return null
 return runCatching {
  Router.firstSuccess(candidates, { c, e -> graph.brains.trace.add("cloud: ${c.name}/${c.modelId} failed: ${(e as? ai.mirsad.ai.ProviderException)?.let { "${it.code} ${it.http} ${it.message}" } ?: e.javaClass.simpleName}") }) { cfg -> graph.brains.ask(cfg, system, user, maxTokens) }.second
 }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.getOrNull()
}

/** إعداد المهمة الأخير: الهدف وملف البائع والتصريح، ليعود المستخدم إليه دون إعادة كتابة. */
data class MissionDraft(val goal: String, val profile: String, val permit: MissionPermit)

/** قالب جاهز للمهمة الأكثر طلباً: مندوب مبيعات على إنستغرام. */
object MissionTemplates {
 fun instagramSales(ar: Boolean) = MissionDraft(
  goal = if (ar) "افتح إنستغرام. أولاً رد على كل رسالة جديدة في الرسائل بأسلوب بائع مهذب. ثم ابحث في تعليقات منشورات المنتجات المشابهة في الإمارات والسعودية ودول الخليج عن أشخاص سألوا عن السعر أو التوفر أو التوصيل، وافتح حساباتهم وأرسل لكل واحد رسالة قصيرة مخصّصة بأن لدينا هذا المنتج. لا تراسل نفس الشخص مرتين. كرر ذلك وارجع للرسائل كل فترة لترد على من رد."
  else "Open Instagram. First reply to every new DM like a polite seller. Then look in comments on similar product posts in the UAE, Saudi Arabia and the Gulf for people who asked about price, availability or delivery, open their profiles and send each a short personal message that we have this product. Never message the same person twice. Repeat, and return to DMs regularly to answer replies.",
  profile = "",
  permit = MissionPermit(apps = setOf("instagram"), allowTyping = true, allowSend = true, maxSends = 25, maxMinutes = 300),
 )
}

/**
 * يدير المهمات الطويلة: العقل السحابي، محرك المهمة، اللوحة العائمة المضاءة، والإشعار.
 * المهمة تحتاج مزوداً سحابياً، لأن القرار في كل خطوة على شاشات متغيرة يفوق قدرة نموذج الهاتف.
 */
class MissionController(private val app: android.app.Application, private val graph: AppGraph) {
 private val aim = MutableStateFlow<Bounds?>(null)
 private val contacted = ArrayList<String>()
 @Volatile private var profile = ""
 @Volatile private var arabic = true
 private var pip: PipOverlay? = null
 private val json = Json { ignoreUnknownKeys = true }
 private val draftKey = stringPreferencesKey("draft")

 private val brain = MissionBrain { ctx ->
  val s = graph.settings.settings.first()
  val sys = MissionPrompt.system(s.arabic)
  val user = MissionPrompt.user(ctx, profile, synchronized(contacted) { contacted.toList() }, graph.atlas.atlas.styleSamples())
  val raw = brainComplete(graph, sys, user, 500) ?: return@MissionBrain null
  val parsed = MissionPrompt.parse(raw)
  parsed.remember?.let { r -> synchronized(contacted) { if (r !in contacted) contacted += r; while (contacted.size > 400) contacted.removeAt(0) } }
  parsed.move
 }

 private val thermal = Thermal {
  runCatching { app.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: 0 }.getOrDefault(0)
 }

 val engine = MissionEngine(
  graph.scope,
  AndroidScreen(app) { st -> graph.vision.read(st) },
  AndroidActions(app),
  brain, thermal,
  pacer = graph.agent.runtime.pacer,
  onCheckpoint = { st -> graph.scope.launch { notify(st) } },
  onAim = { aim.value = it },
  atlas = graph.atlas.atlas,
 )
 val state: StateFlow<MissionState> = engine.state

 init {
  graph.scope.launch {
   var was = false
   engine.state.collect { st ->
    if (was && !st.active) { notify(st); kotlinx.coroutines.delay(5000); if (!engine.state.value.active) hidePip() }
    was = st.active
   }
  }
 }

 val draft: kotlinx.coroutines.flow.Flow<MissionDraft?> = app.missionStore.data.map { p ->
  p[draftKey]?.let { raw -> runCatching {
   val o = json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonObject
   MissionDraft(
    (o["goal"] as kotlinx.serialization.json.JsonPrimitive).content,
    (o["profile"] as kotlinx.serialization.json.JsonPrimitive).content,
    json.decodeFromJsonElement(MissionPermit.serializer(), o["permit"]!!),
   )
  }.getOrNull() }
 }

 private suspend fun saveDraft(d: MissionDraft) {
  val o = kotlinx.serialization.json.buildJsonObject {
   put("goal", kotlinx.serialization.json.JsonPrimitive(d.goal))
   put("profile", kotlinx.serialization.json.JsonPrimitive(d.profile))
   put("permit", json.encodeToJsonElement(MissionPermit.serializer(), d.permit))
  }
  app.missionStore.edit { it[draftKey] = o.toString() }
 }

 sealed interface StartResult {
  data object Started : StartResult
  data object NeedsAccessibility : StartResult
  data object NeedsProvider : StartResult
  data object Invalid : StartResult
 }

 suspend fun start(d: MissionDraft): StartResult {
  val s = graph.settings.settings.first()
  arabic = s.arabic
  if (d.goal.isBlank() || d.permit.apps.isEmpty()) return StartResult.Invalid
  if (AccessibilityHub.service.value == null) return StartResult.NeedsAccessibility
  if (s.aiMode == AiMode.LOCAL || graph.providers.enabled().isEmpty()) return StartResult.NeedsProvider
  saveDraft(d)
  profile = d.profile
  synchronized(contacted) { contacted.clear() }
  graph.agent.stop("mission started")
  graph.security.log("mission", "start: apps=${d.permit.apps.joinToString(",")} send=${d.permit.allowSend} cap=${d.permit.maxSends} minutes=${d.permit.maxMinutes}")
  engine.start(UUID.randomUUID().toString(), d.goal, d.permit)
  kotlinx.coroutines.withContext(Dispatchers.Main) { showPip() }
  notify(engine.state.value)
  return StartResult.Started
 }

 fun stop(reason: String = "user") {
  engine.stop(reason)
  graph.scope.launch { graph.security.log("mission", "stop: $reason") }
 }

 fun phaseLabel(p: MissionPhase, ar: Boolean) = when (p) {
  MissionPhase.IDLE -> if (ar) "جاهز" else "Ready"
  MissionPhase.RUNNING -> if (ar) "يعمل" else "Working"
  MissionPhase.WAITING -> if (ar) "ينتظر" else "Waiting"
  MissionPhase.PAUSED_OFFLINE -> if (ar) "متوقف: لا إنترنت" else "Paused: offline"
  MissionPhase.PAUSED_HOT -> if (ar) "متوقف: الجهاز ساخن" else "Paused: device hot"
  MissionPhase.PAUSED_BLOCKED -> if (ar) "متوقف: المنصة قيّدت الإجراء" else "Paused: platform limit"
  MissionPhase.FINISHED -> if (ar) "انتهت" else "Finished"
  MissionPhase.STOPPED -> if (ar) "أُوقفت" else "Stopped"
  MissionPhase.FAILED -> if (ar) "تعثّرت" else "Failed"
 }

 private val pipState: StateFlow<PipState> = combine(engine.state, aim) { st, target ->
  PipState(
   visible = st.active, mood = if (st.phase == MissionPhase.RUNNING) MascotMood.WORKING else MascotMood.THINKING,
   command = st.goal.take(70), step = st.last.orEmpty(),
   progress = (if (arabic) "رسائل " else "sent ") + "${st.counters.sends} · " + (if (arabic) "خطوات " else "steps ") + "${st.counters.actions}",
   phase = phaseLabel(st.phase, arabic), busy = st.active, target = target, keepAwake = st.active,
  )
 }.stateIn(graph.scope, SharingStarted.Eagerly, PipState())

 private fun showPip() {
  val service = AccessibilityHub.service.value ?: return
  if (pip?.shown == true) return
  val overlay = PipOverlay(service) { arabic }
  overlay.show(pipState, PipActions(
   stop = { stop("pip stop") },
   resume = {},
   open = { runCatching { service.startActivity(Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) } },
   close = { overlay.hide(); pip = null },
   answer = { _, _ -> },
  ))
  pip = overlay
 }

 private fun hidePip() { val p = pip ?: return; pip = null; graph.scope.launch(Dispatchers.Main) { p.hide() } }

 private fun notify(st: MissionState) {
  val nm = app.getSystemService(NotificationManager::class.java) ?: return
  if (!st.active) { nm.cancel(NOTE_ID); return }
  if (!nm.areNotificationsEnabled()) return
  nm.createNotificationChannel(NotificationChannel(CHANNEL, if (arabic) "مهمات مرصاد الطويلة" else "Mirsad missions", NotificationManager.IMPORTANCE_LOW))
  val stop = PendingIntent.getBroadcast(app, 41, Intent(app, MissionStopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
  val open = PendingIntent.getActivity(app, 42, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
  val n = android.app.Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_notification)
   .setContentTitle((if (arabic) "مهمة مستمرة · " else "Mission · ") + phaseLabel(st.phase, arabic))
   .setContentText((if (arabic) "رسائل ${st.counters.sends} · خطوات ${st.counters.actions}" else "sent ${st.counters.sends} · steps ${st.counters.actions}"))
   .setOngoing(true).setContentIntent(open)
   .addAction(android.app.Notification.Action.Builder(null, if (arabic) "إيقاف" else "Stop", stop).build())
   .build()
  runCatching { nm.notify(NOTE_ID, n) }
 }

 companion object {
  private const val CHANNEL = "missions"
  private const val NOTE_ID = 9
 }
}

class MissionStopReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) {
  (context.applicationContext as MirsadApp).graph.missions.stop("notification stop")
 }
}
