package ai.mirsad

import ai.mirsad.feature.mission.ShiftActions
import ai.mirsad.feature.mission.ShiftScreen
import ai.mirsad.feature.mission.ShiftView
import ai.mirsad.memory.AppSettings
import androidx.compose.runtime.*
import kotlinx.coroutines.launch

@Composable
fun ShiftRoute(graph: AppGraph, s: AppSettings, onBack: () -> Unit) {
 val u by graph.shifts.ui.collectAsState()
 val scope = rememberCoroutineScope()
 val shifts = graph.shifts
 ShiftScreen(
  ShiftView(u.plan, u.armed, u.active, u.paused, u.task, u.now, u.today, u.approvals, u.issue, shifts.library(), u.journal),
  ShiftActions(
   back = onBack,
   save = { shifts.save(it) },
   arm = { shifts.arm(it) },
   pause = { shifts.setPaused(it) },
   report = { scope.launch { graph.voice.say(shifts.summary(s.arabic), s) } },
   respond = { id, ok -> shifts.respond(id, ok) },
   export = { DiagnosticReport.shareText(graph.app, "MIRSAD AI shift report", shifts.report()) },
  ),
 )
}
