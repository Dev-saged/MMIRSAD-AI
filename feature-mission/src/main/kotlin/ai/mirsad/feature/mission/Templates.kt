package ai.mirsad.feature.mission

import ai.mirsad.agent.Stage
import ai.mirsad.agent.TaskTemplate
import ai.mirsad.ui.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class StageView { WAITING, RUNNING, DONE, FAILED, SKIPPED }

/** بطاقة تشغيل قالب: المراحل كخط زمني، الحالة الآن، سبب الفشل بلغة مفهومة، والنتيجة. */
@Composable
fun StageRunCard(
 title: String, stages: List<Stage>, status: List<StageView>, now: String?, phaseText: String, running: Boolean, ready: Boolean,
 answer: String?, failure: String?, onRun: () -> Unit, onStop: () -> Unit, onRetry: (() -> Unit)?, onEdit: (() -> Unit)?, onClose: () -> Unit,
) {
 Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().animateContentSize()) {
  Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
   Row(verticalAlignment = Alignment.CenterVertically) {
    IconBadge(MirsadIcons.Layers, if (failure != null) Tone.BAD else Tone.GOOD, 36)
    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
     Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
     Text(phaseText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!running) IconButton(onClick = onClose) { Icon(MirsadIcons.Close, t("إغلاق", "Close")) }
   }
   stages.forEachIndexed { i, st ->
    val v = status.getOrElse(i) { StageView.WAITING }
    val dot by animateColorAsState(when (v) { StageView.DONE -> MaterialTheme.colorScheme.primary; StageView.RUNNING -> MaterialTheme.colorScheme.tertiary; StageView.FAILED -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.outlineVariant }, label = "dot")
    Row(verticalAlignment = Alignment.Top) {
     Surface(shape = CircleShape, color = dot, modifier = Modifier.size(26.dp)) {
      Box(contentAlignment = Alignment.Center) {
       when (v) {
        StageView.DONE -> Icon(MirsadIcons.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
        StageView.FAILED -> Icon(MirsadIcons.Close, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onError)
        StageView.RUNNING -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onTertiary)
        else -> Text(ltr("${i + 1}"), style = MaterialTheme.typography.labelMedium)
       }
      }
     }
     Column(Modifier.padding(start = 10.dp).weight(1f)) {
      Text(st.goal, style = MaterialTheme.typography.bodyMedium)
      Text(appLabel(st.app) + if (st.collect) t(" · يجمع المعلومات", " · collects info") else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
   }
   AnimatedVisibility(running && now != null) { Text(t("الآن: ", "Now: ") + now.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary, maxLines = 2) }
   failure?.let { Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium) } }
   answer?.let {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
     Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(t("النتيجة", "Result"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
      Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
     }
    }
   }
   Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
    if (running) Button(onClick = onStop, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Stop, null); Spacer(Modifier.width(6.dp)); Text(t("إيقاف", "Stop")) }
    else if (ready) Button(onClick = onRun, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(6.dp)); Text(t("نفّذ المراحل", "Run stages")) }
    if (!running && onRetry != null) OutlinedButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Refresh, null); Spacer(Modifier.width(6.dp)); Text(t("أعد من نفس المرحلة", "Retry this stage")) }
    if (!running && onEdit != null) TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Edit, null); Spacer(Modifier.width(6.dp)); Text(t("عدّل كقالب", "Edit as template")) }
   }
  }
 }
}

@Composable
fun appLabel(key: String): String = when (key) {
 "browser" -> t("المتصفح", "Browser")
 "home" -> t("الشاشة الرئيسية", "Home screen")
 "any" -> t("أي تطبيق", "Any app")
 else -> ai.mirsad.planner.Apps.find(key)?.let { if (LocalMirsad.current.arabic) it.ar else it.en } ?: key
}

class TemplateActions(
 val back: () -> Unit,
 val analyze: (String) -> Unit,
 val save: (TaskTemplate) -> Unit,
 val delete: (String) -> Unit,
 val run: (TaskTemplate, Map<String, String>) -> Unit,
)

/**
 * استوديو القوالب: تلصق ما تريد، فيرتبه مرصاد مراحل بمعاملات، تعدّلها ثم تجربها وتحفظها.
 */
@Composable
fun TemplateStudio(saved: List<TaskTemplate>, draft: TaskTemplate?, busy: Boolean, message: String?, run: @Composable () -> Unit, a: TemplateActions) {
 var text by rememberSaveable { mutableStateOf("") }
 var edit by remember(draft?.id) { mutableStateOf(draft) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  item { ScreenHeader(t("استوديو القوالب", "Template studio"), t("اكتب ما تريد، فيرتّبه مرصاد مراحل جاهزة للتنفيذ", "Write what you want; Mirsad arranges it into runnable stages"), a.back) }
  item { run() }
  item {
   SectionCard(t("ماذا تريد أن يفعل؟", "What should it do?"), MirsadIcons.Sparkle) {
    OutlinedTextField(text, { text = it.take(1500) }, Modifier.fillMaxWidth(), minLines = 4,
     placeholder = { Text(t("مثال: افتح اليوتيوب وابحث عن ساجد العبادلة وشغل فيديو له على جودة 144، ثم افتح المتصفح وابحث عنه ولخص لي ما تجده", "e.g. Open YouTube, search for a creator, play a video at 144p, then search the web about them and summarize")) })
    Button(onClick = { a.analyze(text) }, enabled = text.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
     if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(MirsadIcons.Layers, null)
     Spacer(Modifier.width(8.dp)); Text(if (busy) t("يحلّل ويرتّب…", "Analyzing…") else t("حلّل ورتّب المراحل", "Analyze into stages"))
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
   }
  }
  edit?.let { d -> item { Editor(d, onChange = { edit = it }, onSave = { a.save(it) }, onRun = { tpl, v -> a.run(tpl, v) }) } }
  if (saved.isNotEmpty()) item { Text(t("قوالبك", "Your templates"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
  items(saved.reversed(), key = { it.id }) { tpl ->
   SectionCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
     IconBadge(MirsadIcons.Layers, Tone.INFO)
     Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
      Text(tpl.name, style = MaterialTheme.typography.titleMedium)
      Text(t("${tpl.stages.size} مراحل", "${tpl.stages.size} stages") + (if (tpl.params.isNotEmpty()) " · " + tpl.params.keys.joinToString("، ") { "{$it}" } else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
     TextButton(onClick = { a.run(tpl, tpl.params) }) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(4.dp)); Text(t("تشغيل", "Run")) }
     TextButton(onClick = { edit = tpl }) { Icon(MirsadIcons.Edit, null); Spacer(Modifier.width(4.dp)); Text(t("تعديل", "Edit")) }
     TextButton(onClick = { a.delete(tpl.id) }) { Icon(MirsadIcons.Trash, null); Spacer(Modifier.width(4.dp)); Text(t("حذف", "Delete")) }
    }
   }
  }
 }
}

@Composable
private fun Editor(d: TaskTemplate, onChange: (TaskTemplate) -> Unit, onSave: (TaskTemplate) -> Unit, onRun: (TaskTemplate, Map<String, String>) -> Unit) {
 var values by remember(d.id) { mutableStateOf(d.params) }
 SectionCard(t("القالب", "Template"), MirsadIcons.Edit) {
  OutlinedTextField(d.name, { onChange(d.copy(name = it.take(60))) }, Modifier.fillMaxWidth(), label = { Text(t("الاسم", "Name")) }, singleLine = true)
  if (d.params.isNotEmpty()) {
   Text(t("المعاملات — غيّرها في كل تشغيل", "Parameters — change them each run"), style = MaterialTheme.typography.titleSmall)
   d.params.keys.forEach { k ->
    OutlinedTextField(values[k].orEmpty(), { v -> values = values + (k to v.take(120)) }, Modifier.fillMaxWidth(), label = { Text(ltr("{$k}")) }, singleLine = true)
   }
  }
  Text(t("المراحل", "Stages"), style = MaterialTheme.typography.titleSmall)
  d.stages.forEachIndexed { i, st ->
   Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
     Row(verticalAlignment = Alignment.CenterVertically) {
      Text(ltr("${i + 1}.") + " " + appLabel(st.app), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
      if (i > 0) IconButton(onClick = { onChange(d.copy(stages = d.stages.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) })) }) { Icon(MirsadIcons.Back, t("لأعلى", "Up")) }
      IconButton(onClick = { onChange(d.copy(stages = d.stages.filterIndexed { j, _ -> j != i })) }) { Icon(MirsadIcons.Trash, t("حذف المرحلة", "Delete stage")) }
     }
     OutlinedTextField(st.goal, { g -> onChange(d.copy(stages = d.stages.mapIndexed { j, x -> if (j == i) x.copy(goal = g.take(300)) else x })) }, Modifier.fillMaxWidth(), label = { Text(t("الهدف", "Goal")) })
     ToggleRow(t("اجمع المعلومات من هذه المرحلة", "Collect information here"), null, st.collect) { c -> onChange(d.copy(stages = d.stages.mapIndexed { j, x -> if (j == i) x.copy(collect = c) else x })) }
    }
   }
  }
  ToggleRow(t("لخّص لي في النهاية", "Summarize at the end"), d.summaryHint.ifBlank { null }, d.summarize) { onChange(d.copy(summarize = it)) }
  ToggleRow(t("السماح بالإرسال والنشر", "Allow sending and posting"), t("فقط إن كان القالب يرسل رسائل", "Only if the template sends messages"), d.allowSend) { onChange(d.copy(allowSend = it)) }
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   Button(onClick = { onRun(d, values) }, enabled = d.stages.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(6.dp)); Text(t("جرّب الآن", "Try now")) }
   OutlinedButton(onClick = { onSave(d.copy(params = values)) }, enabled = d.stages.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp)) { Text(t("حفظ كقالب", "Save as template")) }
  }
 }
}
