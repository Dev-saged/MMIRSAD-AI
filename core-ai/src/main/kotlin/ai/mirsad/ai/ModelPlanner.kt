package ai.mirsad.ai

import ai.mirsad.planner.ActionParser
import ai.mirsad.planner.ParseResult
import ai.mirsad.planner.PromptBuilder
import ai.mirsad.tools.Plan
import ai.mirsad.tools.PlanSource
import ai.mirsad.tools.ScreenState

/** واجهة توليد نص من أي نموذج محلي أو سحابي. */
fun interface TextModel {
 suspend fun generate(system: String, user: String): String
}

/** يخطط بالنموذج ثم يمر الرد عبر المحلل الصارم؛ لا يصل نص النموذج للتنفيذ مباشرة أبداً. */
class ModelPlanner(private val model: TextModel, private val source: PlanSource) {
 suspend fun plan(command: String, screen: ScreenState?, memory: List<String>, arabic: Boolean): ParseResult {
  val raw = model.generate(PromptBuilder.system(arabic), PromptBuilder.user(command, screen, memory))
  return ActionParser.parse(raw, source, command)
 }
}

fun ParseResult.planOrNull(): Plan? = (this as? ParseResult.Ok)?.plan
