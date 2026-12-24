package ai.mirsad.feature.memory

import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.ui.motion.row
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.placed
import ai.mirsad.memory.MemoryItem
import ai.mirsad.memory.MemoryType
import ai.mirsad.ui.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

data class SkillView(val id: String, val name: String, val phrase: String, val steps: List<String>, val runs: Int, val enabled: Boolean, val lastRunAt: Long?)
data class PendingDemo(val steps: List<String>, val dropped: Int)

data class MemoryUiState(
 val items: List<MemoryItem>,
 val disabled: Set<String>,
 val skills: List<SkillView>,
 val recording: Boolean,
 val recordCount: Int,
 val pending: PendingDemo?,
 val message: String?,
 val accessibilityOn: Boolean,
)

class MemoryActions(
 val back: () -> Unit,
 val delete: (Long) -> Unit,
 val save: (MemoryType, String, String, Boolean) -> Unit,
 val toggleType: (MemoryType, Boolean) -> Unit,
 val clearMessage: () -> Unit,
 val skillToggle: (String, Boolean) -> Unit,
 val skillDelete: (String) -> Unit,
 val skillPreview: (String) -> Unit,
 val skillRename: (String, String, String) -> Unit,
 val teach: () -> Unit,
 val teachCancel: () -> Unit,
 val saveDemo: (String, String) -> Unit,
 val discardDemo: () -> Unit,
)

@Composable
fun typeLabel(type: MemoryType): String = when (type) {
 MemoryType.PREFERENCE -> t("تفضيل", "Preference")
 MemoryType.ASSISTANT -> t("المساعد", "Assistant")
 MemoryType.FAVORITE_APP -> t("تطبيق مفضّل", "Favorite app")
 MemoryType.PROCEDURE -> t("طريقة عمل", "Procedure")
 MemoryType.TASK_CONTEXT -> t("سياق مهمة", "Task context")
 MemoryType.SHORTCUT -> t("اختصار", "Shortcut")
 MemoryType.ROUTINE -> t("روتين", "Routine")
 MemoryType.FACT -> t("معلومة", "Fact")
}

/** الذاكرة والمهارات: عرض وبحث وتعديل وحذف وتعطيل، مع سبب آخر استخدام لكل عنصر. */
@Composable
fun MemoryScreen(st: MemoryUiState, a: MemoryActions) {
 var tab by rememberSaveable { mutableIntStateOf(0) }
 var query by rememberSaveable { mutableStateOf("") }
 var filter by rememberSaveable { mutableStateOf<String?>(null) }
 var editing by remember { mutableStateOf<MemoryItem?>(null) }
 var adding by remember { mutableStateOf(false) }
 var renaming by remember { mutableStateOf<SkillView?>(null) }
 var confirmDelete by remember { mutableStateOf<SkillView?>(null) }

 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  item { ScreenHeader(t("الذاكرة والمهارات", "Memory and skills"), t("كل ما يتذكره مرصاد، تحت سيطرتك", "Everything Mirsad remembers, under your control"), onBack = a.back) }
  item(key = "tabs") {
   TabRow(tab) {
    Tab(tab == 0, { tab = 0 }, text = { Swap(st.items.size) { n -> Text(t("الذاكرة", "Memory") + " " + ltr("$n")) } })
    Tab(tab == 1, { tab = 1 }, text = { Swap(st.skills.size) { n -> Text(t("المهارات", "Skills") + " " + ltr("$n")) } })
   }
  }
  st.message?.let { m -> item(key = "message") { Surface(placed(), color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Text(m, Modifier.weight(1f)); TextButton(onClick = a.clearMessage) { Text(t("حسناً", "OK")) } } } } }
  if (tab == 0) {
   item(key = "search") {
    OutlinedTextField(query, { query = it.take(60) }, row().fillMaxWidth(), leadingIcon = { Icon(MirsadIcons.Search, null) }, label = { Text(t("بحث في الذاكرة", "Search memory")) }, singleLine = true)
   }
   item(key = "types") {
    Row(row().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
     FilterChip(filter == null, { filter = null }, { Text(t("الكل", "All")) })
     MemoryType.entries.forEach { ty -> FilterChip(filter == ty.name, { filter = if (filter == ty.name) null else ty.name }, { Text(typeLabel(ty)) }) }
    }
   }
   filter?.let { f -> val ty = MemoryType.valueOf(f)
    item(key = "allow") { Box(placed()) { ToggleRow(t("السماح بحفظ «${typeLabel(ty)}»", "Allow saving “${typeLabel(ty)}”"), t("عند الإيقاف لا يُحفظ جديد من هذا النوع", "When off, nothing new of this type is saved"), f !in st.disabled) { on -> a.toggleType(ty, on) } } }
   }
   val q = query.trim()
   val shown = st.items.filter { (filter == null || it.type.name == filter) && (q.isBlank() || it.label.contains(q, true) || it.value.contains(q, true)) }
   if (shown.isEmpty()) item(key = "empty") { EmptyState(MirsadIcons.Memory, t("لا شيء محفوظ هنا", "Nothing saved here"), t("أضف تفضيلاً أو معلومة يستخدمها مرصاد عند التخطيط.", "Add a preference or fact Mirsad uses when planning.")) }
   items(shown, key = { it.id }) { m -> Box(placed()) { MemoryCard(m, onEdit = { editing = m }, onDelete = { a.delete(m.id) }, onPin = { a.save(m.type, m.label, m.value, !m.pinned) }) } }
   item(key = "add") { OutlinedButton(onClick = { adding = true }, modifier = placed().fillMaxWidth().heightIn(min = 48.dp)) { Icon(MirsadIcons.Plus, null); Spacer(Modifier.width(6.dp)); Text(t("إضافة إلى الذاكرة", "Add to memory")) } }
  } else {
   item(key = "teach") { Box(placed()) { TeachCard(st, a) } }
   if (st.skills.isEmpty()) item(key = "noskills") { EmptyState(MirsadIcons.Sparkle, t("لا مهارات بعد", "No skills yet"), t("علّم مرصاد خطوات تكررها، أو احفظ مهمة نجحت كمهارة من الشاشة الرئيسية.", "Teach Mirsad steps you repeat, or save a successful task as a skill from Home.")) }
   items(st.skills, key = { it.id }) { s -> Box(placed()) { SkillCard(s, a, onRename = { renaming = s }, onDelete = { confirmDelete = s }) } }
  }
 }

 editing?.let { m -> EditDialog(t("تعديل", "Edit"), m.type, m.label, m.value, lockType = true, onDismiss = { editing = null }) { ty, l, v -> a.save(ty, l, v, m.pinned); if (l != m.label) a.delete(m.id); editing = null } }
 if (adding) EditDialog(t("إضافة", "Add"), MemoryType.PREFERENCE, "", "", lockType = false, onDismiss = { adding = false }) { ty, l, v -> a.save(ty, l, v, false); adding = false }
 renaming?.let { s -> NameDialog(t("تعديل المهارة", "Edit skill"), s.name, s.phrase, onDismiss = { renaming = null }) { n, p -> a.skillRename(s.id, n, p); renaming = null } }
 confirmDelete?.let { s ->
  AlertDialog(onDismissRequest = { confirmDelete = null }, title = { Text(t("حذف «${s.name}»؟", "Delete “${s.name}”?")) },
   confirmButton = { TextButton(onClick = { a.skillDelete(s.id); confirmDelete = null }) { Text(t("حذف", "Delete")) } },
   dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(t("إلغاء", "Cancel")) } })
 }
 st.pending?.let { p -> DemoDialog(p, a) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryCard(m: MemoryItem, onEdit: () -> Unit, onDelete: () -> Unit, onPin: () -> Unit) {
 val df = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
 SectionCard {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
   StatusChip(typeLabel(m.type), if (m.pinned) MirsadIcons.Lock else null, if (m.pinned) Tone.GOOD else Tone.NEUTRAL)
   Text(m.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
  Text(m.value, style = MaterialTheme.typography.bodyLarge)
  Text(t("لماذا: ", "Why: ") + (m.lastUseReason?.let { t("استُخدم في ", "used in ") + it.removePrefix("planning: ") } ?: t("لم يُستخدم بعد", "not used yet")) +
   " · " + t("مرات الاستخدام ", "uses ") + ltr("${m.useCount}") + " · " + ltr(df.format(Date(m.updatedAt))),
   style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
   TextButton(onClick = onEdit) { Icon(MirsadIcons.Edit, null); Spacer(Modifier.width(4.dp)); Text(t("تعديل", "Edit")) }
   TextButton(onClick = onPin) { Text(if (m.pinned) t("إلغاء التثبيت", "Unpin") else t("تثبيت", "Pin")) }
   TextButton(onClick = onDelete) { Icon(MirsadIcons.Trash, null); Spacer(Modifier.width(4.dp)); Text(t("حذف", "Delete")) }
  }
 }
}

@Composable
private fun TeachCard(st: MemoryUiState, a: MemoryActions) {
 SectionCard(t("علّمني بالعرض", "Teach by showing"), MirsadIcons.Hand, Modifier.smoothSize()) {
  if (st.recording) {
   Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    StatusChip(t("يسجّل الآن", "Recording"), MirsadIcons.Wave, Tone.WARN)
    Swap(st.recordCount) { n -> Text(t("خطوات: ", "Steps: ") + ltr("$n"), style = MaterialTheme.typography.titleSmall) }
   }
   Text(t("نفّذ الخطوات في التطبيقات الأخرى ثم عد إلى مرصاد لإنهاء التسجيل.", "Do the steps in other apps, then come back to Mirsad to finish."), style = MaterialTheme.typography.bodyMedium)
   OutlinedButton(onClick = a.teachCancel, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("إلغاء التسجيل", "Cancel recording")) }
  } else {
   Text(t("اضغط «ابدأ»، نفّذ المهمة بنفسك مرة واحدة، ثم عد إلى مرصاد. يُحفظ وصف الأزرار والحقول فقط، ولا تُسجّل كلمات المرور أو الرموز.",
    "Tap Start, do the task yourself once, then return to Mirsad. Only button and field descriptions are kept; passwords and codes are never recorded."), style = MaterialTheme.typography.bodyMedium)
   Button(onClick = a.teach, enabled = st.accessibilityOn, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(6.dp)); Text(t("ابدأ التعليم", "Start teaching")) }
   if (!st.accessibilityOn) Text(t("يحتاج خدمة الوصول مفعّلة.", "Needs the accessibility service enabled."), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
  }
 }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillCard(s: SkillView, a: MemoryActions, onRename: () -> Unit, onDelete: () -> Unit) {
 SectionCard {
  Row(verticalAlignment = Alignment.CenterVertically) {
   IconBadge(MirsadIcons.Sparkle, if (s.enabled) Tone.GOOD else Tone.NEUTRAL)
   Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
    Text(s.name, style = MaterialTheme.typography.titleMedium)
    Text(t("قل: ", "Say: ") + "«${s.phrase}» · " + t("مرات التشغيل ", "runs ") + ltr("${s.runs}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
   Switch(s.enabled, { a.skillToggle(s.id, it) })
  }
  s.steps.take(6).forEachIndexed { i, step -> Text(ltr("${i + 1}.") + " " + step, style = MaterialTheme.typography.bodyMedium) }
  if (s.steps.size > 6) Text(t("و${s.steps.size - 6} خطوات أخرى", "and ${s.steps.size - 6} more steps"), style = MaterialTheme.typography.bodySmall)
  FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
   TextButton(onClick = { a.skillPreview(s.id) }, enabled = s.enabled) { Icon(MirsadIcons.Play, null); Spacer(Modifier.width(4.dp)); Text(t("معاينة", "Preview")) }
   TextButton(onClick = onRename) { Icon(MirsadIcons.Edit, null); Spacer(Modifier.width(4.dp)); Text(t("تعديل", "Edit")) }
   TextButton(onClick = onDelete) { Icon(MirsadIcons.Trash, null); Spacer(Modifier.width(4.dp)); Text(t("حذف", "Delete")) }
  }
 }
}

@Composable
private fun DemoDialog(p: PendingDemo, a: MemoryActions) {
 var name by remember { mutableStateOf("") }
 var phrase by remember { mutableStateOf("") }
 AlertDialog(onDismissRequest = a.discardDemo, title = { Text(t("حفظ ما علّمتني", "Save what you showed me")) },
  text = {
   Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    p.steps.take(8).forEachIndexed { i, s -> Text(ltr("${i + 1}.") + " " + s, style = MaterialTheme.typography.bodyMedium) }
    if (p.dropped > 0) Text(t("تُجوهلت ${p.dropped} خطوات حساسة أو غير مستقرة.", "${p.dropped} sensitive or unstable steps were skipped."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(name, { name = it.take(60) }, label = { Text(t("اسم المهارة", "Skill name")) }, singleLine = true)
    OutlinedTextField(phrase, { phrase = it.take(80) }, label = { Text(t("العبارة التي تقولها", "Phrase you'll say")) }, placeholder = { Text(t("مثل: روتين الصباح", "e.g. morning routine")) }, singleLine = true)
   }
  },
  confirmButton = { TextButton(onClick = { a.saveDemo(name, phrase.ifBlank { name }) }, enabled = name.isNotBlank() && p.steps.isNotEmpty()) { Text(t("حفظ", "Save")) } },
  dismissButton = { TextButton(onClick = a.discardDemo) { Text(t("تجاهل", "Discard")) } })
}

@Composable
fun NameDialog(title: String, name0: String, phrase0: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
 var name by remember { mutableStateOf(name0) }
 var phrase by remember { mutableStateOf(phrase0) }
 AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
  text = {
   Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedTextField(name, { name = it.take(60) }, label = { Text(t("اسم المهارة", "Skill name")) }, singleLine = true)
    OutlinedTextField(phrase, { phrase = it.take(80) }, label = { Text(t("العبارة التي تقولها", "Phrase you'll say")) }, singleLine = true)
   }
  },
  confirmButton = { TextButton(onClick = { onSave(name, phrase.ifBlank { name }) }, enabled = name.isNotBlank()) { Text(t("حفظ", "Save")) } },
  dismissButton = { TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel")) } })
}

@Composable
private fun EditDialog(title: String, type0: MemoryType, label0: String, value0: String, lockType: Boolean, onDismiss: () -> Unit, onSave: (MemoryType, String, String) -> Unit) {
 var type by remember { mutableStateOf(type0) }
 var label by remember { mutableStateOf(label0) }
 var value by remember { mutableStateOf(value0) }
 AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
  text = {
   Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (!lockType) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
     listOf(MemoryType.PREFERENCE, MemoryType.FAVORITE_APP, MemoryType.FACT, MemoryType.ROUTINE, MemoryType.SHORTCUT).forEach { ty -> FilterChip(type == ty, { type = ty }, { Text(typeLabel(ty)) }) }
    }
    OutlinedTextField(label, { label = it.take(80) }, label = { Text(t("العنوان", "Label")) }, singleLine = true)
    OutlinedTextField(value, { value = it.take(1000) }, label = { Text(t("القيمة", "Value")) })
    Text(t("لا تُحفظ كلمات المرور أو الرموز أو أرقام البطاقات.", "Passwords, codes and card numbers are never saved."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   }
  },
  confirmButton = { TextButton(onClick = { onSave(type, label, value) }, enabled = label.isNotBlank() && value.isNotBlank()) { Text(t("حفظ", "Save")) } },
  dismissButton = { TextButton(onClick = onDismiss) { Text(t("إلغاء", "Cancel")) } })
}
