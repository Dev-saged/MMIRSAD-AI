package ai.mirsad.feature.mission

import ai.mirsad.agent.MissionPermit
import ai.mirsad.agent.MissionPhase
import ai.mirsad.agent.MissionState
import ai.mirsad.ui.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class AppChoice(val key: String, val label: String)

class MissionActions(
 val back: () -> Unit,
 val start: (goal: String, profile: String, permit: MissionPermit) -> Unit,
 val stop: () -> Unit,
 val template: () -> Triple<String, String, MissionPermit>,
)

/**
 * المهمات المستمرة: إعداد الهدف والتصريح مرة واحدة، ثم لوحة حيّة بالعدادات وآخر الخطوات
 * وما حُجز للمراجعة، مع زر إيقاف دائم.
 */
@Composable
fun MissionScreen(
 state: MissionState, draftGoal: String, draftProfile: String, draftPermit: MissionPermit?,
 apps: List<AppChoice>, phaseLabel: (MissionPhase) -> String, message: String?, a: MissionActions,
) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("المهمات المستمرة", "Ongoing missions"), t("مرصاد يعمل لساعات حتى تضغط إيقاف", "Mirsad works for hours until you press stop"), a.back) }
  message?.let { m -> item { Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.large) { Text(m, Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer) } } }
  if (state.active) {
   item { LiveCard(state, phaseLabel, a.stop) }
   if (state.review.isNotEmpty()) item {
    SectionCard(t("محجوز لمراجعتك", "Held for your review"), MirsadIcons.Hand) {
     Text(t("رسائل لم يرسلها مرصاد لأنها تحتوي رابطاً أو رقماً أو بيانات حساسة.", "Messages Mirsad did not send because they contain a link, number or sensitive data."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     state.review.takeLast(5).reversed().forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis) }
    }
   }
   item { Text(t("آخر الخطوات", "Latest steps"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
   items(state.log.takeLast(20).reversed(), key = { it.hashCode().toString() + it.length }) { line ->
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.animateItem()) {
     Icon(if (line.startsWith("failed") || line.startsWith("denied") || line.startsWith("not permitted")) MirsadIcons.Close else MirsadIcons.Check, null,
      tint = if (line.startsWith("failed") || line.startsWith("denied")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
     Spacer(Modifier.width(8.dp))
     Text(line, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
   }
  } else {
   item { Setup(state, draftGoal, draftProfile, draftPermit, apps, phaseLabel, a) }
  }
 }
}

@Composable
private fun LiveCard(st: MissionState, phaseLabel: (MissionPhase) -> String, stop: () -> Unit) {
 val pulse = rememberInfiniteTransition(label = "pulse")
 val reduce = LocalMirsad.current.reduceMotion
 val k by pulse.animateFloat(1f, if (reduce) 1f else 1.25f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "k")
 Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth().animateContentSize()) {
  Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
   Row(verticalAlignment = Alignment.CenterVertically) {
    val dot = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(14.dp).scale(k)) { drawCircle(dot) }
    Spacer(Modifier.width(10.dp))
    Text(phaseLabel(st.phase), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
   }
   Text(st.goal, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer)
   Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Stat(t("رسائل", "Sent"), st.counters.sends, Modifier.weight(1f))
    Stat(t("خطوات", "Steps"), st.counters.actions, Modifier.weight(1f))
    Stat(t("قرارات", "Decisions"), st.counters.decisions, Modifier.weight(1f))
    Stat(t("تعثّر", "Misses"), st.counters.failures, Modifier.weight(1f))
   }
   st.last?.let { Text(t("الآن: ", "Now: ") + it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f), maxLines = 2) }
   Button(onClick = stop, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
    Icon(MirsadIcons.Stop, null); Spacer(Modifier.width(8.dp)); Text(t("إيقاف المهمة", "Stop mission"))
   }
  }
 }
}

@Composable
private fun Stat(label: String, value: Int, modifier: Modifier) {
 Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
  Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
   Text(ltr("$value"), style = MaterialTheme.typography.titleLarge)
   Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
 }
}

@Composable
private fun Setup(st: MissionState, goal0: String, profile0: String, permit0: MissionPermit?, apps: List<AppChoice>, phaseLabel: (MissionPhase) -> String, a: MissionActions) {
 var goal by rememberSaveable(goal0) { mutableStateOf(goal0) }
 var profile by rememberSaveable(profile0) { mutableStateOf(profile0) }
 var selected by rememberSaveable(permit0) { mutableStateOf((permit0?.apps ?: setOf("instagram")).toList()) }
 var send by rememberSaveable(permit0) { mutableStateOf(permit0?.allowSend ?: true) }
 var cap by rememberSaveable(permit0) { mutableFloatStateOf((permit0?.maxSends ?: 25).toFloat()) }
 var hours by rememberSaveable(permit0) { mutableFloatStateOf(((permit0?.maxMinutes ?: 300) / 60f)) }
 var confirm by remember { mutableStateOf(false) }
 Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
  if (st.phase == MissionPhase.FINISHED || st.phase == MissionPhase.STOPPED || st.phase == MissionPhase.FAILED) {
   SectionCard(t("آخر مهمة", "Last mission"), MirsadIcons.History) {
    Text(phaseLabel(st.phase) + (st.message?.let { " · $it" } ?: ""), style = MaterialTheme.typography.titleSmall)
    Text(t("رسائل ", "Sent ") + ltr("${st.counters.sends}") + " · " + t("خطوات ", "steps ") + ltr("${st.counters.actions}"), style = MaterialTheme.typography.bodySmall)
   }
  }
  Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer, onClick = {
   val (g, p, pm) = a.template(); goal = g; if (profile.isBlank()) profile = p; selected = pm.apps.toList(); send = pm.allowSend; cap = pm.maxSends.toFloat(); hours = pm.maxMinutes / 60f
  }, modifier = Modifier.fillMaxWidth()) {
   Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    IconBadge(MirsadIcons.Sparkle, Tone.GOOD, 40)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
     Text(t("قالب: مندوب مبيعات إنستغرام", "Template: Instagram sales rep"), style = MaterialTheme.typography.titleSmall)
     Text(t("يرد على الرسائل، ويبحث عمّن سأل عن الشراء في الخليج ويراسله", "Answers DMs, finds people in the Gulf who asked to buy, and messages them"), style = MaterialTheme.typography.bodySmall)
    }
    Icon(MirsadIcons.Forward, null)
   }
  }
  SectionCard(t("الهدف", "Goal"), MirsadIcons.Bolt) {
   OutlinedTextField(goal, { goal = it.take(1500) }, Modifier.fillMaxWidth(), minLines = 4, label = { Text(t("ماذا تريد أن يفعل مرصاد؟", "What should Mirsad do?")) })
  }
  SectionCard(t("ملف البائع", "Seller profile"), MirsadIcons.Memory) {
   Text(t("منتجاتك وأسعارك والدول التي توصل لها وطريقة الطلب. يرد مرصاد بناءً عليه فقط، ولا يخترع أسعاراً.", "Your products, prices, delivery countries and how to order. Mirsad answers only from this and never invents prices."),
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   OutlinedTextField(profile, { profile = it.take(1500) }, Modifier.fillMaxWidth(), minLines = 3, placeholder = { Text(t("مثال: منظم مطبخ دوّار 89 درهم، توصيل لكل الإمارات خلال 3 أيام، الدفع عند الاستلام", "e.g. Rotating kitchen organizer 89 AED, delivery across UAE in 3 days, cash on delivery")) })
  }
  SectionCard(t("التصريح", "Permit"), MirsadIcons.Shield) {
   Text(t("توافق مرة واحدة هنا، ولن يسألك مرصاد أثناء المهمة.", "You approve once here; Mirsad won't ask during the mission."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   Text(t("التطبيقات المسموحة", "Allowed apps"), style = MaterialTheme.typography.titleSmall)
   Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    apps.forEach { app -> FilterChip(app.key in selected, { selected = if (app.key in selected) selected - app.key else selected + app.key }, { Text(app.label) }) }
   }
   ToggleRow(t("السماح بالإرسال", "Allow sending"), t("إرسال الرسائل والردود والتعليقات", "Send messages, replies and comments"), send) { send = it }
   AnimatedVisibility(send) {
    Column {
     Text(t("سقف المحادثات الجديدة", "New conversations cap") + ": " + ltr("${cap.toInt()}"), style = MaterialTheme.typography.titleSmall)
     Slider(cap, { cap = it }, valueRange = 5f..60f, steps = 10)
     Text(t("سقف معتدل يحمي حسابك من التقييد. الرد على من يراسلك لا يُحسب بالتساوي، لكنه يمر بنفس الإيقاع البشري.", "A moderate cap protects your account from limits. Replies follow the same human pace."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
   }
   Text(t("المدة", "Duration") + ": " + ltr("%.1f".format(hours)) + t(" ساعة", " h"), style = MaterialTheme.typography.titleSmall)
   Slider(hours, { hours = it }, valueRange = 0.5f..8f, steps = 14)
   Text(t("ممنوع دائماً: الدفع، الحذف، الحظر، الإبلاغ، تسجيل الخروج، التثبيت، كلمات المرور، ومغادرة التطبيقات المسموحة.", "Always blocked: paying, deleting, blocking, reporting, logging out, installing, passwords, and leaving the allowed apps."),
    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  Button(onClick = { confirm = true }, enabled = goal.isNotBlank() && selected.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
   Icon(MirsadIcons.Play, null); Spacer(Modifier.width(8.dp)); Text(t("ابدأ المهمة", "Start mission"))
  }
 }
 if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(t("تأكيد التصريح", "Confirm permit")) },
  text = {
   Text(t("سيعمل مرصاد في: ", "Mirsad will work in: ") + selected.joinToString("، ") + "\n" +
    (if (send) t("مسموح بالإرسال حتى ${cap.toInt()} محادثة جديدة.", "Sending allowed up to ${cap.toInt()} new conversations.") else t("دون إرسال.", "No sending.")) + "\n" +
    t("لمدة أقصاها ", "For up to ") + ltr("%.1f".format(hours)) + t(" ساعة. الشاشة تبقى مضاءة، والإيقاف من اللوحة العائمة أو الإشعار.", " h. The screen stays on; stop from the floating panel or the notification."))
  },
  confirmButton = { TextButton(onClick = { confirm = false; a.start(goal, profile, MissionPermit(selected.toSet(), allowTyping = true, allowSend = send, maxSends = cap.toInt(), maxMinutes = (hours * 60).toInt())) }) { Text(t("أوافق وأبدأ", "Approve and start")) } },
  dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("إلغاء", "Cancel")) } })
}
