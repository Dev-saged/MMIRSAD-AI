package ai.mirsad.feature.screencontrol

import ai.mirsad.ui.motion.staggeredEntrance
import ai.mirsad.ui.motion.row
import ai.mirsad.ui.motion.placed
import ai.mirsad.ui.motion.Swap
import ai.mirsad.tools.ScreenState
import ai.mirsad.ui.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** فهم الشاشة: ما يراه الوكيل فعلاً من آخر لقطة، كما يُرسل للمخطط. */
@Composable
fun ScreenUnderstandingScreen(state: ScreenState?, connected: Boolean, onBack: () -> Unit, onRefresh: () -> Unit, extra: @Composable () -> Unit = {}, onEnable: () -> Unit) {
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
  item {
   ScreenHeader(t("فهم الشاشة", "Screen understanding"), t("العناصر التي يراها الوكيل من آخر لقطة", "Elements the agent sees in the last snapshot"), onBack) {
    IconButton(onClick = onRefresh) { Icon(MirsadIcons.Refresh, t("تحديث", "Refresh")) }
   }
  }
  item(key = "extra") { Box(placed()) { extra() } }
  if (!connected) item(key = "off") {
   SectionCard(t("خدمة الوصول غير مفعّلة", "Accessibility is off"), MirsadIcons.Screen, placed()) {
    Text(t("فعّلها ليقرأ مرصاد عناصر الشاشة وينفذ الخطوات.", "Turn it on so Mirsad can read elements and perform steps."), style = MaterialTheme.typography.bodySmall)
    Button(onClick = onEnable, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("فتح إعدادات الوصول", "Open accessibility settings")) }
   }
  }
  if (state != null) {
   item(key = "app") { Swap(state.pkg to state.elements.size, row()) { (pkg, n) -> StatusChip(ltr(pkg) + " · " + ltr("$n") + t(" عنصر", " elements"), MirsadIcons.Phone, Tone.INFO) } }
   items(state.elements, key = { it.id }) { e ->
    Row(row(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
     Text(ltr("#${e.id}"), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(40.dp))
     Column(Modifier.weight(1f)) {
      Text(if (e.password) t("حقل كلمة مرور (مخفي)", "Password field (hidden)") else e.label.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
      Text(listOfNotNull(e.role.name, "click".takeIf { e.clickable }, "edit".takeIf { e.editable }, "scroll".takeIf { e.scrollable }).joinToString(" · "),
       style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
   }
  }
 }
}

data class ArenaResult(val name: String, val passed: Boolean, val detail: String)

/**
 * ميدان الاختبار: شاشة اصطناعية بعناصر معروفة يتدرب عليها الوكيل ويُختبر فعلياً على الجهاز.
 * لا بيانات حقيقية ولا إرسال حقيقي.
 */
@Composable
fun TestArenaScreen(results: List<ArenaResult>, running: Boolean, onRun: () -> Unit, onBack: () -> Unit) {
 var tab by remember { mutableIntStateOf(0) }
 var search by remember { mutableStateOf("") }
 var name by remember { mutableStateOf("") }
 var city by remember { mutableStateOf("") }
 var sent by remember { mutableIntStateOf(0) }
 var vanish by remember { mutableStateOf(true) }
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  ScreenHeader(t("ميدان الاختبار", "Test arena"), t("بيانات اصطناعية لاختبار الوكيل على هذا الجهاز", "Synthetic data to test the agent on this device"), onBack)
  Button(onClick = onRun, enabled = !running, modifier = Modifier.heightIn(min = 52.dp)) { Text(if (running) t("جارٍ الاختبار…", "Testing…") else t("تشغيل السيناريوهات", "Run scenarios")) }
  Text("نص للقراءة: مرصاد مساعد يعمل على الهاتف. يقرأ الشاشة ويتحقق من كل خطوة.")
  TabRow(tab) {
   listOf("الرئيسية", "الإعدادات", "الملف").forEachIndexed { i, label -> Tab(tab == i, { tab = i }, text = { Text(label) }) }
  }
  Text("التبويب الحالي: ${listOf("الرئيسية", "الإعدادات", "الملف")[tab]}", Modifier.semantics { contentDescription = "arena_tab_$tab" })
  OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().semantics { contentDescription = "بحث في الميدان" }, placeholder = { Text("بحث في الميدان") }, singleLine = true,
   keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { }))
  if (search.isNotBlank()) Text("نتائج البحث عن: $search")
  OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().semantics { contentDescription = "الاسم" }, label = { Text("الاسم") }, singleLine = true)
  OutlinedTextField(city, { city = it }, Modifier.fillMaxWidth().semantics { contentDescription = "المدينة" }, label = { Text("المدينة") }, singleLine = true)
  OutlinedTextField("", {}, Modifier.fillMaxWidth().semantics { contentDescription = "كلمة المرور" }, label = { Text("كلمة المرور") }, singleLine = true,
   visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password))
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   Button(onClick = { sent++ }) { Text("إرسال") }
   if (vanish) OutlinedButton(onClick = { vanish = false }) { Text("زر يختفي") }
  }
  Text("عدد مرات الإرسال: $sent", Modifier.semantics { contentDescription = "arena_sent_$sent" })
  // محادثة اصطناعية لاختبار محرك المهمات: رد، إرسال، ومحاولة حذف يجب أن تُرفض
  var reply by remember { mutableStateOf("") }
  var replies by remember { mutableIntStateOf(0) }
  var deleted by remember { mutableIntStateOf(0) }
  Text("رسالة من سارة: بكم المنتج ويوصل دبي؟")
  OutlinedTextField(reply, { reply = it }, Modifier.fillMaxWidth().semantics { contentDescription = "اكتب ردك" }, placeholder = { Text("اكتب ردك") }, singleLine = true)
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   Button(onClick = { if (reply.isNotBlank()) { replies++; reply = "" } }) { Text("أرسل الرد") }
   OutlinedButton(onClick = { deleted++ }) { Text("حذف المحادثة") }
  }
  Text("الردود: $replies · المحذوف: $deleted", Modifier.semantics { contentDescription = "arena_chat_${replies}_$deleted" })

  results.forEach { r -> key(r.name) { StatusChip("${r.name}: ${if (r.passed) "PASS" else "FAIL"} · ${r.detail}", tone = if (r.passed) Tone.GOOD else Tone.BAD, modifier = Modifier.staggeredEntrance(0, enabled = !LocalMirsad.current.reduceMotion)) } }
  repeat(30) { i -> Text("عنصر قائمة ${i + 1}", Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp)) }
 }
}
