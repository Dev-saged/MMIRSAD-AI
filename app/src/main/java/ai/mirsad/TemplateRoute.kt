package ai.mirsad

import ai.mirsad.agent.TaskTemplate
import ai.mirsad.feature.mission.StageRunCard
import ai.mirsad.feature.mission.StageView
import ai.mirsad.feature.mission.TemplateActions
import ai.mirsad.feature.mission.TemplateStudio
import ai.mirsad.memory.AppSettings
import ai.mirsad.ui.t
import androidx.compose.runtime.*
import kotlinx.coroutines.launch

/** بطاقة تشغيل المراحل، تظهر في الرئيسية وفي الاستوديو. */
@Composable
fun TemplateRunCard(graph: AppGraph, onEdit: ((TaskTemplate) -> Unit)? = null) {
 val r by graph.templates.run.collectAsState()
 val tpl = r.template ?: return
 val running = r.phase == RunPhase.RUNNING || r.phase == RunPhase.SUMMARIZING
 val phaseText = when (r.phase) {
  RunPhase.READY -> if (tpl.stages.size == 1) t("جاهز · ينفّذ خطوة بخطوة على الشاشة", "Ready · runs step by step on the screen") else t("${tpl.stages.size} مراحل جاهزة — راجعها ثم نفّذ", "${tpl.stages.size} stages ready — review, then run")
  RunPhase.RUNNING -> if (tpl.stages.size == 1) t("يعمل الآن", "Working") else t("المرحلة ${r.current + 1} من ${tpl.stages.size}", "Stage ${r.current + 1} of ${tpl.stages.size}")
  RunPhase.SUMMARIZING -> t("يلخّص ما جمعه", "Summarizing what it collected")
  RunPhase.DONE -> t("اكتمل", "Done")
  RunPhase.FAILED -> t("توقف قبل الإكمال", "Stopped before finishing")
  RunPhase.STOPPED -> t("أوقفته", "You stopped it")
  else -> ""
 }
 StageRunCard(
  title = tpl.name, stages = tpl.fill().stages, status = r.stages.map { StageView.valueOf(it.name) }, now = r.now, phaseText = phaseText,
  running = running, ready = r.phase == RunPhase.READY, answer = r.answer, failure = r.failure,
  onRun = { graph.templates.start(tpl) }, onStop = { graph.templates.stop() },
  onRetry = if (r.phase == RunPhase.FAILED && r.failedAt >= 0) ({ graph.templates.start(tpl, from = r.failedAt) }) else null,
  onEdit = onEdit?.let { e -> { e(tpl) } }, onClose = { graph.templates.clear() },
 )
}

@Composable
fun TemplateStudioRoute(graph: AppGraph, s: AppSettings, onBack: () -> Unit) {
 val scope = rememberCoroutineScope()
 val saved by graph.templates.saved.collectAsState(initial = emptyList())
 val r by graph.templates.run.collectAsState()
 var draft by remember { mutableStateOf<TaskTemplate?>(null) }
 TemplateStudio(
  saved = saved, draft = draft, busy = r.phase == RunPhase.COMPILING,
  message = r.failure.takeIf { r.phase == RunPhase.FAILED && r.template == null },
  run = { TemplateRunCard(graph) { draft = it } },
  a = TemplateActions(
   back = onBack,
   analyze = { text -> scope.launch { (graph.templates.compile(text) as? TemplateController.Compile.Ok)?.let { draft = it.template; graph.templates.clear() } } },
   save = { tpl -> scope.launch { graph.templates.save(tpl); draft = null } },
   delete = { id -> scope.launch { graph.templates.delete(id) } },
   run = { tpl, values -> graph.templates.prepare(tpl.copy(params = values)); graph.templates.start(tpl, values) },
  ),
 )
}
