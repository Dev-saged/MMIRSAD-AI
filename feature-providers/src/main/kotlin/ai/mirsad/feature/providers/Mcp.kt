package ai.mirsad.feature.providers

import ai.mirsad.ui.motion.staggeredEntrance
import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.placed
import ai.mirsad.mcp.McpServer
import ai.mirsad.mcp.McpTool
import ai.mirsad.network.Connection
import ai.mirsad.ui.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

data class McpUiState(val servers: List<McpServer>, val tools: Map<String, List<McpTool>>, val busy: String?, val message: String?)

class McpActions(
 val back: () -> Unit,
 val add: (name: String, url: String, token: String, lan: Boolean) -> Unit,
 val discover: (String) -> Unit,
 val toggle: (String, Boolean) -> Unit,
 val delete: (String) -> Unit,
)

/** خوادم MCP: إضافة واختبار واكتشاف الأدوات. كل استدعاء أداة يحتاج موافقتك أثناء المهمة. */
@Composable
fun McpScreen(st: McpUiState, a: McpActions) {
 var adding by remember { mutableStateOf(false) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
  item { ScreenHeader(t("أدوات MCP", "MCP tools"), t("خوادم أدوات خارجية تحت بوابة الأمان", "External tool servers behind the security gate"), onBack = a.back) }
  item {
   SectionCard(t("كيف يعمل", "How it works"), MirsadIcons.Shield) {
    Text(t("يرى المخطِّط أسماء الأدوات ووصفها فقط. كل استدعاء يُعرض عليك للموافقة، ونتيجته تُعرض كنص ولا تُنفَّذ منه أي تعليمات.",
     "The planner sees tool names and descriptions only. Every call asks for your approval, and its result is shown as text; nothing in it is executed."), style = MaterialTheme.typography.bodyMedium)
   }
  }
  st.message?.let { item(key = "message") { Text(it, placed(), color = MaterialTheme.colorScheme.error) } }
  if (st.servers.isEmpty()) item(key = "empty") { EmptyState(MirsadIcons.Layers, t("لا خوادم بعد", "No servers yet"), t("أضف عنوان خادم MCP يدعم Streamable HTTP.", "Add an MCP server URL that supports Streamable HTTP.")) }
  items(st.servers, key = { it.id }) { s ->
   SectionCard(modifier = placed().smoothSize()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
     IconBadge(MirsadIcons.Layers, if (s.enabled) Tone.GOOD else Tone.NEUTRAL)
     Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
      Text(s.name, style = MaterialTheme.typography.titleMedium)
      Text(ltr(s.url), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
     }
     Switch(s.enabled, { a.toggle(s.id, it) })
    }
    val tools = st.tools[s.id].orEmpty()
    tools.take(12).forEachIndexed { i, tool ->
     Row(Modifier.staggeredEntrance(i, enabled = !LocalMirsad.current.reduceMotion), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      StatusChip(if (tool.readOnly) t("قراءة", "read") else t("تغيير", "write"), tone = if (tool.readOnly) Tone.GOOD else Tone.WARN)
      Text(ltr(tool.name), style = MaterialTheme.typography.titleSmall)
     }
     if (tool.description.isNotBlank()) Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
     TextButton(onClick = { a.discover(s.id) }, enabled = st.busy == null) {
      Swap(st.busy == s.id) { busy -> if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(MirsadIcons.Refresh, null) }
      Spacer(Modifier.width(4.dp)); Text(t("اختبار واكتشاف", "Test and discover"))
     }
     TextButton(onClick = { a.delete(s.id) }) { Icon(MirsadIcons.Trash, null); Spacer(Modifier.width(4.dp)); Text(t("حذف", "Delete")) }
    }
   }
  }
  item(key = "add") { Button(onClick = { adding = true }, modifier = placed().fillMaxWidth().heightIn(min = 48.dp)) { Icon(MirsadIcons.Plus, null); Spacer(Modifier.width(6.dp)); Text(t("إضافة خادم", "Add server")) } }
 }
 if (adding) {
  var name by remember { mutableStateOf("") }
  var url by remember { mutableStateOf("https://") }
  var token by remember { mutableStateOf("") }
  var lan by remember { mutableStateOf(false) }
  AlertDialog(onDismissRequest = { adding = false }, title = { Text(t("خادم MCP", "MCP server")) },
   text = {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
     OutlinedTextField(name, { name = it.take(40) }, label = { Text(t("الاسم", "Name")) }, singleLine = true)
     OutlinedTextField(url, { url = it.take(300) }, label = { Text(t("العنوان", "URL")) }, singleLine = true)
     OutlinedTextField(token, { token = it.take(512) }, label = { Text(t("رمز الوصول (اختياري)", "Access token (optional)")) }, singleLine = true, visualTransformation = PasswordVisualTransformation())
     ToggleRow(t("شبكة محلية (HTTP)", "Local network (HTTP)"), t("لعناوين LAN الخاصة فقط", "Private LAN addresses only"), lan) { lan = it }
    }
   },
   confirmButton = { TextButton(onClick = { a.add(name, url, token, lan); adding = false }, enabled = name.isNotBlank() && url.length > 8) { Text(t("حفظ", "Save")) } },
   dismissButton = { TextButton(onClick = { adding = false }) { Text(t("إلغاء", "Cancel")) } })
 }
}
