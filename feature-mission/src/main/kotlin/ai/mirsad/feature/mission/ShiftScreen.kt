@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.mirsad.feature.mission

import ai.mirsad.ui.motion.staggeredEntrance
import ai.mirsad.ui.motion.placed
import ai.mirsad.ui.motion.entrance
import ai.mirsad.ui.motion.RevealOf
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.Reveal
import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.agent.Achievement
import ai.mirsad.agent.PendingApproval
import ai.mirsad.agent.ShiftLibrary
import ai.mirsad.agent.ShiftPlan
import ai.mirsad.agent.ShiftTask
import ai.mirsad.agent.TaskPermissions
import ai.mirsad.ui.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

data class ShiftView(
 val plan: ShiftPlan,
 val armed: Boolean,
 val active: Boolean,
 val paused: Boolean,
 val task: String?,
 val now: String?,
 val today: List<Achievement>,
 val approvals: List<PendingApproval>,
 val issue: String?,
 val library: List<ShiftLibrary.Entry>,
 val journal: List<ai.mirsad.agent.JournalEntry> = emptyList(),
 val guard: String? = null,
 val readiness: List<ReadyItem> = emptyList(),
)

/** شرط لتصمد الوردية؛ ok = null يعني أن النظام لا يخبرنا وعلى صاحبه التحقق. */
class ReadyItem(val label: String, val why: String, val ok: Boolean?, val fix: () -> Unit)

class ShiftActions(
 val back: () -> Unit,
 val save: (ShiftPlan) -> Unit,
 val arm: (Boolean) -> Unit,
 val pause: (Boolean) -> Unit,
 val report: () -> Unit,
 val respond: (Long, Boolean) -> Unit,
 val export: () -> Unit = {},
 val rehearse: (String) -> Unit = {},
)

private fun step(v: String, by: Int): String {
 val t = runCatching { LocalTime.parse(v) }.getOrDefault(LocalTime.of(8, 0))
 return t.plusMinutes(by.toLong()).toString().take(5)
}

private fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime().toString().take(5)

/**
 * الوردية: مرصاد يدير نشاطك اليومي في نافذة وقت تحددها؛ ترى ما يعمل الآن، تحدّثه، وتراجع ما أنجزه.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ShiftScreen(v: ShiftView, a: ShiftActions) {
 val plan = v.plan
 val edit: (ShiftPlan) -> Unit = { a.save(it) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("الوردية", "Shift"), t("يدير نشاطك اليومي بدلاً عنك في الوقت الذي تحدده. اضغط على الدائرة أو قل «شو أنجزت؟» لتسمع ملخص اليوم.", "Runs your daily activity for you in the hours you set. Tap the orb or say “what have you done?” to hear today's summary."), a.back) }

  item(key = "now") {
   Column(Modifier.entrance().fillMaxWidth().glass(strong = true).padding(18.dp).smoothSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val working = v.active && !v.paused
    PresenceOrb(if (working) OrbState.WORKING else OrbState.IDLE, size = 150.dp, label = t("مرصاد", "Mirsad"), onClick = a.report)
    val status = when {
     !v.armed -> t("الوردية متوقفة", "Shift is off")
     v.paused -> t("متوقف مؤقتاً", "Paused")
     v.active -> t("يعمل الآن: ", "Working on: ") + (v.task ?: "…")
     else -> t("مفعّلة، تبدأ ", "Armed, starts ") + ltr(plan.start)
    }
    LivePill(status, live = working, color = if (v.paused) BrandConfig.Orchid else BrandConfig.Aqua)
    Swap(v.now) { now ->
     if (now != null) Text(now,
      style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
    }
    PrimaryButton(if (v.armed) t("أنهِ الوردية", "End the shift") else t("ابدأ الوردية", "Start the shift"), Modifier.fillMaxWidth(), if (v.armed) MirsadIcons.Stop else MirsadIcons.Play) { a.arm(!v.armed) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
     TextButton(onClick = a.report) { Icon(MirsadIcons.Speaker, null); Spacer(Modifier.width(6.dp)); Text(t("شو أنجزت؟", "What's done?")) }
     if (v.armed) TextButton(onClick = { a.pause(!v.paused) }) { Text(if (v.paused) t("كمّل", "Resume") else t("توقف مؤقتاً", "Pause")) }
    }
    RevealOf(v.guard) { Text(it, color = BrandConfig.Orchid, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
    RevealOf(v.issue) { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
   }
  }

  val missing = v.readiness.filter { it.ok != true }
  if (missing.isNotEmpty()) item(key = "ready") {
   SectionCard(t("ليصمد ساعات", "To last for hours"), MirsadIcons.Bolt, placed().smoothSize()) {
    missing.forEach { r ->
     Row(verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
       Text(r.label, style = MaterialTheme.typography.titleSmall)
       Text(r.why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      TextButton(onClick = r.fix) { Text(if (r.ok == null) t("تحقق", "Check") else t("فعّل", "Enable")) }
     }
    }
   }
  }

  val waiting = v.approvals.filter { it.state == PendingApproval.WAITING }
  if (waiting.isNotEmpty()) item(key = "waiting") {
   SectionCard(t("ينتظر موافقتك", "Waiting for you"), MirsadIcons.Lock, placed().smoothSize()) {
    waiting.forEach { p ->
     Text(p.what, style = MaterialTheme.typography.bodyMedium)
     Text(t("يُلغى تلقائياً الساعة ", "Cancels automatically at ") + ltr(clock(p.expiresAt)) + t(" وتكمل الوردية", " and the shift carries on"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = { a.respond(p.id, true) }) { Text(t("ادفع", "Pay")) }
      OutlinedButton(onClick = { a.respond(p.id, false) }) { Text(t("ألغِ", "Cancel")) }
     }
    }
   }
  }

  item(key = "today") {
   SectionCard(modifier = placed().smoothSize()) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
     IconBadge(MirsadIcons.Check)
     Text(t("إنجازات اليوم", "Today's work"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
     Swap(v.today.size) { n -> Text(ltr("$n"), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), color = BrandConfig.Aqua) }
    }
    if (v.today.isEmpty()) Text(t("لا شيء بعد. كل ما ينجزه فعلاً يظهر هنا بأرقامه.", "Nothing yet. Everything it actually does shows up here with its numbers."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    v.today.takeLast(20).reversed().forEachIndexed { i, x -> key(x.at, x.text) {
     Row(Modifier.staggeredEntrance(i, enabled = !LocalMirsad.current.reduceMotion), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(ltr(clock(x.at)), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
      Text(x.text, style = MaterialTheme.typography.bodyMedium)
     }
    } }
   }
  }
  item(key = "order") { Text(modifier = placed(), text = t("مهامه بالترتيب", "Its tasks, in order"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
  items(v.library, key = { it.template.id }) { e ->
   val task = plan.tasks.firstOrNull { it.templateId == e.template.id }
   TaskCard(e, task, onRehearse = { a.rehearse(e.template.id) }, onToggle = { on ->
    edit(plan.copy(tasks = if (on) plan.tasks + ShiftTask(e.template.id, e.category, e.minutes, TaskPermissions(send = e.sends), e.template.params) else plan.tasks.filterNot { it.templateId == e.template.id }))
   }) { changed -> edit(plan.copy(tasks = plan.tasks.map { if (it.templateId == changed.templateId) changed else it })) }
  }

  item {
   MoreSection(t("متى يعمل", "When it works"), ltr(plan.start + "–" + plan.end), MirsadIcons.Clock) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
     TimeStepper(t("من", "From"), plan.start, Modifier.weight(1f)) { edit(plan.copy(start = step(plan.start, it))) }
     TimeStepper(t("إلى", "To"), plan.end, Modifier.weight(1f)) { edit(plan.copy(end = step(plan.end, it))) }
    }
    val ar = LocalMirsad.current.arabic
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
     (1..7).forEach { d ->
      FilterChip(selected = d in plan.days, onClick = { edit(plan.copy(days = if (d in plan.days) plan.days - d else plan.days + d)) }, label = { Text(ShiftPlan.dayName(d, ar)) })
     }
    }
   }
  }

  item {
   MoreSection(t("صلاحياته", "What it may do"), if (plan.fullControl) t("تحكم كامل", "Full control") else t("مسودات فقط", "Drafts only"), MirsadIcons.Shield) {
    SegmentedTabs(listOf(t("تحكم كامل", "Full control"), t("مسودات فقط", "Drafts only")), if (plan.fullControl) 0 else 1) { edit(plan.copy(fullControl = it == 0)) }
    Swap(plan.fullControl) { full -> Text(if (full) t("يكتب ويرسل باسمك ضمن حدود كل مهمة. الدفع دائماً يحتاج موافقتك.", "Types and sends as you within each task's limits. Payments always need your approval.")
     else t("يكتب الردود ولا يرسل شيئاً. الدفع يحتاج موافقتك.", "Writes replies but sends nothing. Payments need your approval."),
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
   }
  }

  item {
   MoreSection(t("الصندوق الأسود", "Black box"), ltr("${v.journal.size}"), MirsadIcons.History) {
    Text(t("ما حدث اليوم بوقته، ولقطة عند كل توقف. يبقى على هاتفك.", "Everything that happened today with its time and reason, and a screen capture at every stop. Stays on your phone."),
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (v.journal.isEmpty()) Text(t("لا أحداث بعد.", "No events yet."), style = MaterialTheme.typography.bodySmall)
    v.journal.takeLast(30).reversed().forEach { e -> JournalRow(e) }
    OutlinedButton(onClick = a.export, modifier = Modifier.fillMaxWidth()) { Icon(MirsadIcons.Forward, null); Spacer(Modifier.width(8.dp)); Text(t("صدّر تقرير الوردية", "Export shift report")) }
   }
  }

 }
}

@Composable
private fun TimeStepper(label: String, value: String, modifier: Modifier, onStep: (Int) -> Unit) {
 Column(modifier.glass().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
  Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  Row(verticalAlignment = Alignment.CenterVertically) {
   IconButton(onClick = { onStep(-30) }) { Text("−", style = MaterialTheme.typography.titleLarge) }
   Swap(value) { Text(ltr(it), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")) }
   IconButton(onClick = { onStep(30) }) { Icon(MirsadIcons.Plus, t("أكثر", "Later")) }
  }
 }
}

@Composable
private fun TaskCard(e: ShiftLibrary.Entry, task: ShiftTask?, onRehearse: () -> Unit, onToggle: (Boolean) -> Unit, onChange: (ShiftTask) -> Unit) {
 Column(Modifier.entrance().fillMaxWidth().glass().padding(14.dp).smoothSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
  Row(verticalAlignment = Alignment.CenterVertically) {
   Column(Modifier.weight(1f)) {
    Text(e.template.name, style = MaterialTheme.typography.titleSmall)
    Text(appLabel(e.template.stages.first().app) + " · " + ltr("${task?.minutes ?: e.minutes}") + t(" دقيقة", " min"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
   Switch(checked = task != null, onCheckedChange = onToggle)
  }
  Reveal(task != null) {
   if (task != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Slider(value = task.minutes.toFloat(), onValueChange = { onChange(task.copy(minutes = it.toInt())) }, valueRange = 5f..120f, steps = 22)
    if (e.sends) ToggleRow(t("يرسل باسمك", "Sends as you"), t("حتى ", "Up to ") + ltr("${task.permissions.maxSends}") + t(" رسالة في كل دورة، و", " per round, ") + ltr("${task.permissions.dailyCap}") + t(" في اليوم حمايةً للحساب", " per day to protect the account"), checked = task.permissions.send) { onChange(task.copy(permissions = task.permissions.copy(send = it))) }
    if (e.sends) TextButton(onClick = onRehearse) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(6.dp)); Text(t("بروفة دقيقتين دون إرسال", "2-minute rehearsal, nothing sent")) }
    e.template.params.keys.forEach { k ->
     var text by remember(task.templateId, k) { mutableStateOf(task.params[k].orEmpty()) }
     OutlinedTextField(text, { text = it.take(600); onChange(task.copy(params = task.params + (k to text))) }, Modifier.fillMaxWidth(), minLines = if (k == "user") 1 else 2,
      label = { Text(when (k) { "offer" -> t("المنتجات والأسعار والتوصيل", "Products, prices and delivery"); "user" -> t("اسم حسابك على GitHub", "Your GitHub username"); else -> t("ملاحظات لأسلوب الرد", "Notes for the replies") }) })
    }
   }
  }
 }
}

@Composable
private fun JournalRow(e: ai.mirsad.agent.JournalEntry) {
 val bad = e.kind == ai.mirsad.agent.JournalEntry.FAILED || e.kind == ai.mirsad.agent.JournalEntry.CRASH || e.kind == ai.mirsad.agent.JournalEntry.GUARD
 Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
  Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   Text(ltr(clock(e.at)), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
   Text(e.text, style = MaterialTheme.typography.bodyMedium, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
  }
  val path = e.shot
  if (path != null) {
   val img = remember(path) { runCatching { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
   if (img != null) androidx.compose.foundation.Image(img, t("لقطة الشاشة عند التوقف", "Screen at the stop"), Modifier.fillMaxWidth(0.55f).clip(MaterialTheme.shapes.medium))
  }
 }
}
