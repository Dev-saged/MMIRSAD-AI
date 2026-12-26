package ai.mirsad

import ai.mirsad.agent.BrainDown
import ai.mirsad.agent.LocalDriver
import ai.mirsad.agent.LongDriver
import ai.mirsad.agent.MissionBrain
import ai.mirsad.agent.MissionPrompt
import ai.mirsad.agent.Relay
import ai.mirsad.agent.Reviewed
import ai.mirsad.agent.Reviewer
import ai.mirsad.agent.Rung
import ai.mirsad.agent.Stage
import ai.mirsad.ai.Cooldown
import ai.mirsad.ai.FreeProviders
import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.ProviderException
import ai.mirsad.ai.Router
import ai.mirsad.ai.Usage
import ai.mirsad.common.ErrorCode
import ai.mirsad.common.ErrorText
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.first

/** آخر ما قرره التوجيه: من سُئل، ولماذا انتقل، وبأي سبب. يظهر في تقرير التشخيص، بلا مفاتيح ولا نصوص شاشات. */
class RunTrace {
 private val lines = ArrayDeque<String>()
 @Synchronized fun add(line: String, max: Int = 300) { lines += "${System.currentTimeMillis()} ${ai.mirsad.common.Redact.text(line).take(max)}"; while (lines.size > 120) lines.removeFirst() }
 @Synchronized fun all(): List<Pair<Long, String>> = lines.map { it.substringBefore(' ').toLong() to it.substringAfter(' ') }
}

/** يسأل النماذج بالترتيب الذي اختاره صاحب الهاتف: المحلي يقرر، والسحابي يراجعه إن وُجد ويحل محله إن عجز، ثم بديله. */
class Brains(private val graph: AppGraph) {
 val trace = RunTrace()

 private val reviewer = Reviewer { system, user, max, json ->
  clouds(graph.settings.settings.first()).take(2).firstNotNullOfOrNull { cfg ->
   try { ask(cfg, system, user, max, json) } catch (e: ProviderException) { trace.add("review: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}"); null }
  }
 }

 /** هل يراجع السحابي ما يقرره المحلي الآن؟ «هجين» فقط، بإنترنت ومزود يرد. */
 suspend fun reviews(s: AppSettings) = s.cloudReview && s.aiMode == AiMode.HYBRID && !reviewer.resting && clouds(s).isNotEmpty()

 /** جواب المحلي بعد مراجعته: هو نفسه إن وافق المراجع أو غاب، أو الأصح منه. */
 suspend fun reviewed(s: AppSettings, purpose: String, system: String, user: String, mine: String, maxTokens: Int, json: Boolean = false): String {
  if (!reviews(s)) return mine
  val better = reviewer.better(system, user, mine, maxTokens, json)
  trace.add("review $purpose: " + if (better != null) "corrected" else if (reviewer.resting) "no answer, going on without it" else "kept")
  return better ?: mine
 }

 fun hasLocal(s: AppSettings) = s.aiMode != AiMode.CLOUD && graph.planner.localPath(s) != null
 suspend fun clouds(s: AppSettings): List<ProviderConfig> = if (s.aiMode == AiMode.LOCAL || !graph.voice.online()) emptyList() else Router.candidates(graph.providers.enabled(), Usage.PLANNING, false)

 fun why(cfg: ProviderConfig, e: Throwable, ar: Boolean): String {
  val p = e as? ProviderException ?: return ErrorText.of(ErrorCode.UNKNOWN, ar)
  val said = p.message?.takeIf { it != p.code.name && it.isNotBlank() }?.let { " ($it)" }.orEmpty()
  return when {
   p.code == ErrorCode.NOT_FOUND -> if (ar) "النموذج «${cfg.modelId}» لم يعد متاحاً" else "The model “${cfg.modelId}” is no longer available"
   p.code == ErrorCode.QUOTA -> if (ar) "انتهى الحد المجاني الآن" else "The free limit is used up for now"
   p.code == ErrorCode.UNKNOWN && p.http > 0 -> (if (ar) "رفض الطلب برمز ${p.http}" else "It refused the request with code ${p.http}") + said
   p.code == ErrorCode.UNKNOWN -> (if (ar) "رده لم يكن مفهوماً" else "Its reply couldn't be used") + said
   else -> ErrorText.of(p.code, ar).trimEnd('.')
  }
 }

 /** طلب واحد لمزود واحد. نموذج أوقفه المزود يُستبدل بأفضل ما عنده الآن ويُحفظ، ثم يُعاد الطلب مرة. */
 suspend fun ask(cfg: ProviderConfig, system: String, user: String, maxTokens: Int, json: Boolean = false): String {
  suspend fun once(c: ProviderConfig) = graph.planner.withKeys(c) { key -> graph.chat.complete(c, key, system, user, maxTokens = maxTokens, json = json).text }
   .ifBlank { throw ProviderException(ErrorCode.UNKNOWN, message = "empty reply") }
  return try { once(cfg) } catch (e: ProviderException) {
   if (e.code == ErrorCode.QUOTA) Cooldown.hit(cfg.id)
   val fresh = if (e.code != ErrorCode.NOT_FOUND) null else runCatching { graph.planner.withKeys(cfg) { key -> FreeProviders.best(cfg.kind, graph.chat.models(cfg, key)) } }.getOrNull()?.takeIf { it != cfg.modelId }
   if (fresh == null) throw e
   trace.add("${cfg.name}: ${cfg.modelId} was retired, now $fresh")
   val healed = cfg.copy(modelId = fresh); graph.providers.save(healed)
   once(healed)
  }
 }

 /** رد نصي من النموذج المحلي؛ سبب عجزه يُرمى ليظهر لصاحبه بدل أن يضيع. */
 suspend fun local(s: AppSettings, system: String, user: String): String {
  if (!hasLocal(s)) throw BrainDown(if (s.arabic) "لا نموذج محلياً مفعّلاً" else "No local model is active")
  graph.planner.prepareEngine(s)
  return try { graph.engine.generate(system, user) } catch (e: TimeoutCancellationException) { throw BrainDown(if (s.arabic) "لم يرد خلال دقيقة" else "No reply within a minute") } catch (e: CancellationException) { throw e } catch (e: Exception) {
   val st = graph.engine.status.value
   throw BrainDown(st.problem?.let { ai.mirsad.feature.models.engineProblem(it, st.detail, s.arabic) } ?: (e.message ?: e.javaClass.simpleName).take(120))
  }
 }

 /** رد نصي بالترتيب: المحلي ويراجعه السحابي، وإن عجز فالسحابي ثم بديله. [short] ما يتسع له المحلي من السؤال، و[private] لا يخرج للمراجعة. null حين يعجزون كلهم، والأسباب في السجل. */
 suspend fun text(s: AppSettings, purpose: String, system: String, user: String, maxTokens: Int, json: Boolean = false, short: String = user, private: Boolean = false): String? {
  if (hasLocal(s)) try {
   local(s, system, short).takeIf { it.isNotBlank() }?.let { mine -> trace.add("$purpose: local answered"); return if (private) mine else reviewed(s, purpose, system, user, mine, maxTokens, json) }
  } catch (e: BrainDown) { trace.add("$purpose: local down: ${e.reason}") }
  for (cfg in clouds(s)) try { return ask(cfg, system, user, maxTokens, json).also { trace.add("$purpose: ${cfg.name}/${cfg.modelId} answered") } } catch (e: ProviderException) { trace.add("$purpose: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}") }
  return null
 }

 /** منفذو خطوة على الشاشة بترتيبهم. [goal] للنموذج المحلي بكلام صاحب الهاتف، و[brief] للسحابي مع سياق المهمة كلها. */
 suspend fun rungs(s: AppSettings, stage: Stage, goal: String, brief: String): List<Rung> = buildList {
  if (hasLocal(s)) add(Rung(if (s.arabic) "النموذج المحلي" else "Local model", LOCAL_MS, Reviewed(LocalDriver(goal, stage.app.takeIf { it != "any" }) { sys, user -> local(s, sys, user) }) { ctx, mine ->
   if (!reviews(s)) null else reviewed(s, "step", MissionPrompt.system(s.arabic), MissionPrompt.user(ctx.copy(goal = brief), "", emptyList()), mine, 700, json = true).takeIf { it != mine }
  }))
  for (cfg in clouds(s)) add(Rung(cfg.name, CLOUD_MS, MissionBrain { ctx ->
   val raw = try { ask(cfg, MissionPrompt.system(s.arabic), MissionPrompt.user(ctx.copy(goal = brief), "", emptyList()), 700, json = true) } catch (e: ProviderException) {
    trace.add("step: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}")
    throw BrainDown(why(cfg, e, s.arabic))
   }
   Router.working.value = cfg.name
   MissionPrompt.parse(raw).move
  }))
 }

 /**
  * عقل المهمات التي تطول: المحلي يقرر ويراجعه السحابي، والسحابي يتولى الخطوة إن عجز المحلي أو تعثّر مرتين، ثم يعود الدور للمحلي.
  * [profile] معلومات صاحب العمل، و[contacted] من تواصلنا معهم، ويُبلَّغ [onContact] بكل اسم جديد.
  */
 fun long(goal: String, brief: String, profile: String, style: () -> List<String>, contacted: () -> List<String>, onContact: (String) -> Unit): MissionBrain {
  suspend fun prompt(ctx: ai.mirsad.agent.MissionContext) = MissionPrompt.user(ctx.copy(goal = brief), profile, contacted(), style())
  val mine = Reviewed(LongDriver(goal, profile, contacted, style(), onContact) { sys, user -> local(graph.settings.settings.first(), sys, user) }) { ctx, said ->
   val s = graph.settings.settings.first()
   if (!reviews(s)) null else reviewed(s, "long step", MissionPrompt.system(s.arabic), prompt(ctx), said, 700, json = true).takeIf { it != said }
  }
  return MissionBrain { ctx ->
   val s = graph.settings.settings.first(); val clouds = clouds(s)
   val stuck = Relay.trailing(ctx.recent) >= 2 && clouds.isNotEmpty()
   if (hasLocal(s) && !stuck) try { mine.next(ctx)?.let { return@MissionBrain it } } catch (e: BrainDown) { trace.add("long step: local down: ${e.reason}") }
   for (cfg in clouds) {
    val raw = try { ask(cfg, MissionPrompt.system(s.arabic), prompt(ctx), 700, json = true) } catch (e: ProviderException) { trace.add("long step: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}"); continue }
    val p = MissionPrompt.parse(raw)
    p.remember?.let(onContact)
    p.move?.let { return@MissionBrain it }
   }
   // لا سحابي يعين: المحلي يحاول ولو تعثّر
   if (stuck && hasLocal(s)) try { mine.next(ctx) } catch (e: BrainDown) { null } else null
  }
 }

 companion object {
  /** أول قرار لمهمة طويلة على هاتف بطيء: فتح النموذج ثم محاولتان ثم المزودون. */
  const val LONG_MS = 240_000L
  /** يشمل فتح النموذج أول مرة وقرارين. */
  private const val LOCAL_MS = 130_000L
  private const val CLOUD_MS = 45_000L
 }
}
