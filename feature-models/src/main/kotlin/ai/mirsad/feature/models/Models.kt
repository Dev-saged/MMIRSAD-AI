package ai.mirsad.feature.models

import ai.mirsad.models.EngineStatus
import ai.mirsad.models.Limits
import ai.mirsad.models.ModelKind
import ai.mirsad.models.ModelState
import ai.mirsad.models.ModelStatus
import ai.mirsad.ui.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private fun gb(b: Long) = "%.2f GB".format(b / 1_073_741_824.0)

data class DeviceMemory(val totalMb: Long, val availMb: Long, val lowRam: Boolean)

/**
 * مدير النماذج المحلية: التنزيل والإيقاف والاستكمال والتحقق والحذف والتفعيل،
 * مع الحجم والذاكرة المطلوبة وحالة المحرك. لا أوزان داخل التطبيق.
 */
@Composable
fun ModelsScreen(
 statuses: List<ModelStatus>, active: String?, engine: EngineStatus, memory: DeviceMemory, wifiOnly: Boolean, testResult: String?,
 onBack: () -> Unit, onDownload: (String) -> Unit, onPause: (String) -> Unit, onDelete: (String) -> Unit,
 onActivate: (String?) -> Unit, onUnload: () -> Unit, onTest: () -> Unit, onImport: (sha: String) -> Unit,
) {
 var sha by remember { mutableStateOf("") }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item { ScreenHeader(t("النماذج المحلية", "Local models"), t("تعمل دون إنترنت بعد التنزيل", "Work offline once downloaded"), onBack) }
  item {
   SectionCard(t("الجهاز والمحرك", "Device & engine"), MirsadIcons.Chip) {
    Text(t("الذاكرة المتاحة: ", "Free RAM: ") + ltr("${memory.availMb} / ${memory.totalMb} MiB") + if (memory.lowRam) t(" · جهاز منخفض الذاكرة", " · low-RAM device") else "", style = MaterialTheme.typography.bodySmall)
    Text(t("المحمّل الآن: ", "Loaded now: ") + (engine.loaded ?: t("لا شيء", "nothing")) + (engine.lastLatencyMs?.let { " · " + ltr("$it ms") } ?: ""), style = MaterialTheme.typography.bodySmall)
    engine.error?.let { Text(t("آخر خطأ: ", "Last error: ") + it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
     OutlinedButton(onClick = onUnload, enabled = engine.loaded != null && !engine.busy) { Text(t("تفريغ من الذاكرة", "Unload")) }
     Button(onClick = onTest, enabled = active != null && !engine.busy) { Text(t("تجربة سريعة", "Quick test")) }
    }
    if (engine.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    testResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    if (wifiOnly) StatusChip(t("التنزيل عبر Wi-Fi فقط", "Downloads on Wi-Fi only"), MirsadIcons.Download, Tone.INFO)
   }
  }
  items(statuses, key = { it.model.id }) { st ->
   val m = st.model
   val fits = Limits.fits(m.size, memory.availMb * Limits.MiB + m.size, memory.lowRam) && memory.totalMb >= m.minRamMb
   SectionCard(m.name, when (m.kind) { ModelKind.LLM -> MirsadIcons.Chip; ModelKind.OCR -> MirsadIcons.Screen; else -> MirsadIcons.Wave }) {
    Text(ltr(gb(m.size)) + " · " + m.license + " · " + t("يتطلب ذاكرة ", "needs RAM ") + ltr("${m.minRamMb} MiB"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(m.note, style = MaterialTheme.typography.bodySmall)
    if (!fits && m.kind == ModelKind.LLM) StatusChip(t("قد لا يكفي هذا الجهاز", "May not fit this device"), tone = Tone.WARN)
    val pct = if (m.size > 0) (st.done * 100 / m.size).toInt() else 0
    when (st.state) {
     ModelState.DOWNLOADING, ModelState.QUEUED, ModelState.VERIFYING -> {
      LinearProgressIndicator({ pct / 100f }, Modifier.fillMaxWidth())
      Text(when (st.state) { ModelState.VERIFYING -> t("يتحقق من البصمة…", "Verifying checksum…"); ModelState.QUEUED -> t("بانتظار الشبكة…", "Waiting for network…"); else -> ltr("$pct%") }, style = MaterialTheme.typography.labelMedium)
      OutlinedButton(onClick = { onPause(m.id) }) { Text(t("إيقاف مؤقت", "Pause")) }
     }
     ModelState.READY -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      if (m.kind == ModelKind.LLM) {
       if (active == m.id) StatusChip(t("مفعّل", "Active"), MirsadIcons.Check, Tone.GOOD)
       else Button(onClick = { onActivate(m.id) }) { Text(t("تفعيل", "Activate")) }
      } else StatusChip(t("جاهز", "Ready"), MirsadIcons.Check, Tone.GOOD)
      TextButton(onClick = { onDelete(m.id) }) { Text(t("حذف", "Delete")) }
     }
     ModelState.PAUSED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(ltr("$pct%"), style = MaterialTheme.typography.labelMedium)
      Button(onClick = { onDownload(m.id) }) { Text(t("استكمال", "Resume")) }
      TextButton(onClick = { onDelete(m.id) }) { Text(t("حذف الجزء", "Delete part")) }
     }
     ModelState.FAILED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      StatusChip(t("فشل: ", "Failed: ") + (st.error ?: "?"), tone = Tone.BAD)
      Button(onClick = { onDownload(m.id) }) { Text(t("إعادة", "Retry")) }
     }
     ModelState.NOT_DOWNLOADED -> Button(onClick = { onDownload(m.id) }) { Icon(MirsadIcons.Download, null); Spacer(Modifier.width(6.dp)); Text(t("تنزيل", "Download")) }
    }
   }
  }
  item {
   SectionCard(t("استيراد نموذج موثوق", "Import a trusted model"), MirsadIcons.Lock) {
    Text(t("ملف .litertlm من مصدر تثق به، مع بصمة SHA-256 للتحقق.", "A .litertlm file you trust, with its SHA-256 for verification."), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(sha, { sha = it.trim().take(64) }, Modifier.fillMaxWidth(), label = { Text("SHA-256") }, singleLine = true)
    OutlinedButton(onClick = { onImport(sha) }, enabled = Limits.sha256Hex(sha)) { Text(t("اختيار الملف", "Choose file")) }
    if (active == "imported") StatusChip(t("النموذج المستورد مفعّل", "Imported model active"), tone = Tone.GOOD)
    if (active != null) TextButton(onClick = { onActivate(null) }) { Text(t("إلغاء تفعيل النموذج المحلي", "Deactivate local model")) }
   }
  }
 }
}
