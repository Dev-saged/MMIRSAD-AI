package ai.mirsad

import ai.mirsad.agent.MissionPermit
import ai.mirsad.feature.mission.AppChoice
import ai.mirsad.feature.mission.MissionActions
import ai.mirsad.feature.mission.MissionScreen
import ai.mirsad.memory.AppSettings
import ai.mirsad.planner.Apps
import androidx.compose.runtime.*
import kotlinx.coroutines.launch

@Composable
fun MissionRoute(graph: AppGraph, s: AppSettings, onBack: () -> Unit) {
 val ar = s.arabic
 val scope = rememberCoroutineScope()
 val st by graph.missions.state.collectAsState()
 val draft by graph.missions.draft.collectAsState(initial = null)
 var message by remember { mutableStateOf<String?>(null) }
 val apps = remember(ar) {
  listOf("instagram", "whatsapp", "facebook", "telegram", "chrome", "gmail").mapNotNull { k -> Apps.find(k)?.let { AppChoice(k, if (ar) it.ar else it.en) } }
 }
 MissionScreen(st, draft?.goal.orEmpty(), draft?.profile.orEmpty(), draft?.permit, apps, { graph.missions.phaseLabel(it, ar) }, message,
  MissionActions(
   back = onBack,
   start = { goal, profile, permit ->
    scope.launch {
     message = when (graph.missions.start(MissionDraft(goal, profile, permit))) {
      MissionController.StartResult.Started -> null
      MissionController.StartResult.NeedsAccessibility -> if (ar) "فعّل خدمة الوصول لمرصاد أولاً من الإعدادات ← الأذونات." else "Enable Mirsad's accessibility service first in Settings → Permissions."
      MissionController.StartResult.NeedsProvider -> if (ar) "المهمات الطويلة تحتاج مزوداً سحابياً مفعّلاً ووضعاً هجيناً أو سحابياً. أضفه من تبويب «العقل»." else "Long missions need an enabled cloud provider and Hybrid or Cloud mode. Add one in the AI tab."
      MissionController.StartResult.Invalid -> if (ar) "اكتب الهدف واختر تطبيقاً واحداً على الأقل." else "Write a goal and pick at least one app."
     }
    }
   },
   stop = { graph.missions.stop("user stop") },
   template = { MissionTemplates.instagramSales(ar).let { Triple(it.goal, it.profile, it.permit) } },
  ))
}
