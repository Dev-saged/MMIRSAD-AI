package ai.mirsad

import ai.mirsad.agent.BrainDown
import ai.mirsad.agent.LocalDriver
import ai.mirsad.agent.MissionBrain
import ai.mirsad.agent.MissionPrompt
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

/** آخر ما قرره التوجيه: من سُئل، ولماذا انتقل، وبأي سبب. يظهر في تقرير التشخيص، بلا مفاتيح ولا نصوص شاشات. */
class RunTrace {
 private val lines = ArrayDeque<String>()
 @Synchronized fun add(line: String, max: Int = 300) { lines += "${System.currentTimeMillis()} ${ai.mirsad.common.Redact.text(line).take(max)}"; while (lines.size > 120) lines.removeFirst() }
 @Synchronized fun all(): List<Pair<Long, String>> = lines.map { it.substringBefore(' ').toLong() to it.substringAfter(' ') }
}

/** يسأل النماذج بالترتيب الذي اختاره صاحب الهاتف: المحلي أساس، والسحابي احتياطي، ثم بديله. */
class Brains(private val graph: AppGraph) {
 val trace = RunTrace()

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

 /** رد نصي بالترتيب: المحلي ثم السحابي ثم بديله. null حين يعجزون كلهم، والأسباب في السجل. */
 suspend fun text(s: AppSettings, purpose: String, system: String, user: String, maxTokens: Int): String? {
  if (hasLocal(s)) try { return local(s, system, user).takeIf { it.isNotBlank() }?.also { trace.add("$purpose: local answered") } } catch (e: BrainDown) { trace.add("$purpose: local down: ${e.reason}") }
  for (cfg in clouds(s)) try { return ask(cfg, system, user, maxTokens).also { trace.add("$purpose: ${cfg.name}/${cfg.modelId} answered") } } catch (e: ProviderException) { trace.add("$purpose: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}") }
  return null
 }

 /** منفذو خطوة على الشاشة بترتيبهم. [goal] للنموذج المحلي بكلام صاحب الهاتف، و[brief] للسحابي مع سياق المهمة كلها. */
 suspend fun rungs(s: AppSettings, stage: Stage, goal: String, brief: String): List<Rung> = buildList {
  if (hasLocal(s)) add(Rung(if (s.arabic) "النموذج المحلي" else "Local model", LOCAL_MS, LocalDriver(goal, stage.app.takeIf { it != "any" }) { sys, user -> local(s, sys, user) }))
  for (cfg in clouds(s)) add(Rung(cfg.name, CLOUD_MS, MissionBrain { ctx ->
   val raw = try { ask(cfg, MissionPrompt.system(s.arabic), MissionPrompt.user(ctx.copy(goal = brief), "", emptyList()), 700, json = true) } catch (e: ProviderException) {
    trace.add("step: ${cfg.name}/${cfg.modelId} failed: ${e.code} ${e.http} ${e.message}")
    throw BrainDown(why(cfg, e, s.arabic))
   }
   Router.working.value = cfg.name
   MissionPrompt.parse(raw).move
  }))
 }

 private companion object {
  /** يشمل فتح النموذج أول مرة وقرارين. */
  const val LOCAL_MS = 130_000L
  const val CLOUD_MS = 45_000L
 }
}
