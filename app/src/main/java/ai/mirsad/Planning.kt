package ai.mirsad

import ai.mirsad.agent.ReplanPort
import ai.mirsad.ai.ModelPlanner
import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.ProviderException
import ai.mirsad.ai.Router
import ai.mirsad.ai.Usage
import ai.mirsad.ai.planOrNull
import ai.mirsad.common.ErrorCode
import ai.mirsad.common.ErrorText
import ai.mirsad.memory.AiMode
import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.LowMemory
import ai.mirsad.memory.MemoryType
import ai.mirsad.models.ModelFiles
import ai.mirsad.planner.Errands
import ai.mirsad.planner.ParseResult
import ai.mirsad.planner.RulePlanner
import ai.mirsad.tools.Plan
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.ScreenState
import android.app.ActivityManager
import kotlinx.coroutines.flow.first
import java.io.File

data class PlanOutcome(val plan: Plan?, val reason: String?)

/**
 * التخطيط حسب الوضع: القواعد المحلية أولاً دائماً، ثم النموذج المحلي، ثم المزود السحابي فقط إذا سمح الوضع وتعذّر المحلي.
 * في «محلي فقط» لا يغادر أي شيء الهاتف ولا تحويل للسحابة عند الفشل.
 */
class PlanningService(private val graph: AppGraph) {
 companion object { const val STAGED = "staged"; const val LOCAL_STEPS = "local-steps" }
 fun localPath(s: AppSettings): String? {
  val ctx = graph.app
  val f = when {
   s.localModel.isBlank() -> null
   s.localModel == "imported" -> File(ctx.noBackupFilesDir, "models/imported/model.litertlm")
   else -> ModelFiles.file(ctx, s.localModel, "model.litertlm")
  }
  return f?.takeIf { it.isFile }?.path
 }

 internal fun prepareEngine(s: AppSettings): Boolean {
  val path = localPath(s) ?: return false
  val lowRam = graph.app.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
  graph.engine.activePath = path
  graph.engine.gpuAllowed = s.gpu
  graph.engine.lowMemory = s.lowMemory == LowMemory.ON || (s.lowMemory == LowMemory.AUTO && lowRam)
  return true
 }

 private suspend fun memoryHints(text: String): List<String> = runCatching {
  val useful = setOf(MemoryType.PREFERENCE, MemoryType.FAVORITE_APP, MemoryType.PROCEDURE, MemoryType.ROUTINE, MemoryType.FACT)
  graph.memory.items.first().filter { it.type in useful }.take(8).onEach { graph.memory.markUsed(it.id, "planning: " + text.take(80)) }.map { "${it.label}: ${it.value}" }
 }.getOrDefault(emptyList()) + runCatching { graph.mcp.known().take(24).map { "MCP TOOL server=${it.server} tool=${it.name}: ${it.description}" } }.getOrDefault(emptyList())

 internal suspend fun <T> withKeys(cfg: ProviderConfig, block: suspend (String?) -> T): T {
  val keys = graph.providers.keys(cfg.id)
  if (keys.isEmpty()) return if (cfg.kind.needsKey) throw ProviderException(ErrorCode.AUTH, beforeResponse = true) else block(null)
  var last: Throwable = ProviderException(ErrorCode.AUTH)
  for (k in keys) {
   try { return block(k) } catch (e: ProviderException) { last = e; if (e.code != ErrorCode.AUTH) throw e }
  }
  throw last
 }

 suspend fun plan(text: String, screen: ScreenState?, allowRules: Boolean = true): PlanOutcome {
  var rules: Plan? = null
  if (allowRules) {
   runCatching { graph.skills.find(text) }.getOrNull()?.let { sk -> runCatching { graph.skills.markRun(sk.id) }; return PlanOutcome(sk.plan, null) }
   // طلب تلخيص أو إعداد داخل مشغّل لا تكفيه القواعد الثابتة
   rules = if (!ai.mirsad.agent.TemplatePrompt.needsScreen(text) && !Errands.beyondRules(text)) RulePlanner.plan(text) else null
   // «احذف كذا» بلا شاشة معروفة ليست خطة: العقل يقودها إن وُجد، وإلا يبقى البحث عن زر بالاسم
   rules?.takeIf { p -> p.steps.none { it.note == "sensitive" } }?.let { return PlanOutcome(it, null) }
  }
  val s = graph.settings.settings.first()
  val cloud = s.aiMode != AiMode.LOCAL && graph.voice.online() && graph.providers.enabled().isNotEmpty()
  val local = s.aiMode != AiMode.CLOUD && localPath(s) != null
  // المحلي هو الأساس في «هجين» و«محلي فقط»: يقود الأمر شاشة بشاشة، والسحابي يتابع عنه من الخطوة نفسها إن تعثّر
  if (allowRules && local) return PlanOutcome(null, LOCAL_STEPS)
  // خطوات لها مسارات جاهزة تعمل بلا نموذج، وما عداها من أوامر متعددة المراحل يرتبه السحابي
  if (allowRules && (Errands.isPlan(text) || cloud && ai.mirsad.agent.TemplatePrompt.looksStaged(text))) return PlanOutcome(null, STAGED)
  val memory = memoryHints(text)
  if (local && prepareEngine(s)) {
   val r = runCatching { ModelPlanner(graph.engine, PlanSource.LOCAL_MODEL).plan(text, screen, memory, s.arabic) }
   if (r.exceptionOrNull().let { it is kotlinx.coroutines.CancellationException && it !is kotlinx.coroutines.TimeoutCancellationException }) throw r.exceptionOrNull()!!
   r.getOrNull()?.planOrNull()?.let { return PlanOutcome(it, null) }
  }
  if (!cloud) {
   rules?.let { return PlanOutcome(it, null) }
   return PlanOutcome(null, when {
    s.aiMode == AiMode.LOCAL -> if (s.arabic) "هذا الأمر يحتاج نموذجاً محلياً. نزّله وفعّله من «العقل» ← النماذج المحلية." else "This command needs a local model. Download and activate one under Brain → Local models."
    graph.providers.enabled().isEmpty() -> if (s.arabic) "هذا الأمر يحتاج عقلاً: اربط مزوداً مجانياً أو نزّل نموذجاً محلياً من «العقل»." else "This command needs a brain: connect a free provider or download a local model under Brain."
    s.aiMode == AiMode.CLOUD -> if (s.arabic) "لا يوجد إنترنت، والوضع «سحابي فقط». اختر «هجين» ليعمل النموذج المحلي بلا إنترنت." else "You're offline and the mode is Cloud only. Choose Hybrid so the local model works offline."
    else -> if (s.arabic) "لا يوجد إنترنت ولا نموذج محلي مفعّل. نزّل نموذجاً من «العقل» ليعمل بلا إنترنت." else "You're offline and no local model is active. Download one under Brain to work offline."
   })
  }
  val candidates = Router.candidates(graph.providers.enabled(), Usage.PLANNING, false)
  if (candidates.isEmpty()) return PlanOutcome(null, if (s.arabic) "لا يوجد مزود مفعّل للتخطيط. أضف مزوداً من تبويب «العقل»." else "No provider is enabled for planning. Add one in the AI tab.")
  val shared = if (s.shareScreenWithCloud) screen else null
  return try {
   val (_, result) = Router.firstSuccess(candidates, { c, e -> graph.brains.trace.add("plan: ${c.name}/${c.modelId} failed: ${(e as? ProviderException)?.let { "${it.code} ${it.http} ${it.message}" } ?: e.javaClass.simpleName}") }) { cfg ->
    ModelPlanner({ sys, user -> graph.brains.ask(cfg, sys, user, 1500) }, PlanSource.CLOUD_MODEL).plan(text, shared, memory, s.arabic)
   }
   result.planOrNull()?.let { PlanOutcome(it, null) } ?: PlanOutcome(null, (if (s.arabic) "رُفض رد المزود لأنه خارج الأفعال المسموحة: " else "Provider reply rejected (outside allowed actions): ") + (result as ParseResult.Rejected).reason)
  } catch (e: kotlinx.coroutines.CancellationException) {
   throw e
  } catch (e: ProviderException) {
   PlanOutcome(null, ErrorText.of(e.code, s.arabic))
  } catch (e: Exception) {
   PlanOutcome(null, ErrorText.of(ErrorCode.UNKNOWN, s.arabic))
  }
 }

 /** إعادة التخطيط بعد فشل خطوة، بالشاشة الحالية وضمن حدود الوضع. */
 fun replanner(): ReplanPort = ReplanPort { goal, failed, screen ->
  plan("$goal", screen, allowRules = false).plan
 }

 suspend fun modelsAllowed(): Boolean {
  val s = graph.settings.settings.first()
  return s.aiMode != AiMode.LOCAL || localPath(s) != null
 }
}
