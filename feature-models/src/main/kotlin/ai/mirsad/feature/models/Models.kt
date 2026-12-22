package ai.mirsad.feature.models

import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.models.EngineStatus
import ai.mirsad.models.Limits
import ai.mirsad.models.ModelKind
import ai.mirsad.models.ModelState
import ai.mirsad.models.ModelStatus
import ai.mirsad.ui.*
import ai.mirsad.ui.motion.shimmer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

private fun gb(b: Long) = "%.2f GB".format(b / 1_073_741_824.0)
private fun size(b: Long) = if (b >= 1_000_000_000) gb(b) else "%.0f MB".format(b / 1_048_576.0)

enum class ModelGroup { LISTEN, VOICE, SCREEN, PLAN }

private fun groupOf(k: ModelKind) = when (k) { ModelKind.LLM -> ModelGroup.PLAN; ModelKind.OCR -> ModelGroup.SCREEN; ModelKind.TTS -> ModelGroup.VOICE; else -> ModelGroup.LISTEN }

/** اختيار تلقائي حسب ذاكرة الجهاز: سماع وقراءة شاشة دائماً، ومخطط محلي فقط حين تتسع الذاكرة. */
fun recommendedFor(totalMb: Long): Set<String> = buildSet {
 add(if (totalMb >= 5500) "whisper-base-int8" else "whisper-tiny-int8")
 add("piper-ar-kareem")
 add("tessdata")
 if (totalMb >= 11000) add("gemma-4-e4b") else if (totalMb >= 5500) add("gemma-4-e2b")
}

@Composable
private fun ModelGroup.title() = when (this) {
 ModelGroup.LISTEN -> t("السماع", "Listening")
 ModelGroup.VOICE -> t("الصوت بلا إنترنت", "Offline voice")
 ModelGroup.SCREEN -> t("قراءة الشاشة بالصورة", "Reading the screen image")
 ModelGroup.PLAN -> t("التخطيط المحلي (اختياري)", "On-device planning (optional)")
}

@Composable
private fun ModelGroup.why() = when (this) {
 ModelGroup.LISTEN -> t("يحوّل صوتك إلى أمر دون إنترنت، ويشغّل عبارة التنبيه. تحتاج واحداً فقط.", "Turns your voice into a command offline and powers the wake phrase. You need only one.")
 ModelGroup.VOICE -> t("صوت عربي بشري يعمل بلا إنترنت، يُستخدم حين لا يتوفر الصوت السحابي بدل صوت الجهاز الآلي.", "A natural Arabic voice that works offline, used instead of the robotic device voice when the cloud voice isn't available.")
 ModelGroup.SCREEN -> t("يقرأ النص من صورة الشاشة حين لا تكشف التطبيقات عناصرها.", "Reads text from the screen image when apps hide their elements.")
 ModelGroup.PLAN -> t("يفهم الأوامر البسيطة بلا إنترنت. المهام الطويلة تحتاج مزوداً سحابياً.", "Understands simple commands offline. Long tasks need a cloud provider.")
}

@Composable
private fun arabicTitle(id: String, fallback: String) = when (id) {
 "piper-ar-kareem" -> t("صوت عربي محلي · كريم", "Local Arabic voice · Kareem")
 "gemma-4-e2b" -> t("العقل المحلي · Gemma 4", "Local brain · Gemma 4")
 "gemma-4-e4b" -> t("العقل المحلي الأقوى · Gemma 4 E4B", "Strongest local brain · Gemma 4 E4B")
 "qwen2.5-1.5b-q8" -> t("مخطِّط سريع · Qwen 2.5", "Fast planner · Qwen 2.5")
 "deepseek-r1-qwen-1.5b-q8" -> t("مخطِّط متأنٍّ · DeepSeek R1", "Careful planner · DeepSeek R1")
 "whisper-tiny-int8" -> t("سماع خفيف · Whisper Tiny", "Light listening · Whisper Tiny")
 "whisper-base-int8" -> t("سماع أدق · Whisper Base", "Accurate listening · Whisper Base")
 "tessdata" -> t("قارئ نصوص الشاشة · Tesseract", "Screen text reader · Tesseract")
 else -> fallback
}

@Composable
private fun arabicNote(id: String, note: String) = when (id) {
 "piper-ar-kareem" -> t("صوت رجالي عربي طبيعي يعمل على الهاتف بلا إنترنت، حجمه نحو 64MB.", "A natural Arabic male voice that runs on the phone offline, about 64MB.")
 "gemma-4-e2b" -> t("أحدث نموذج من Google للهاتف: عربية أقوى وفهم أدق للأوامر بلا إنترنت. هاتف بذاكرة 6GB أو أكثر. الأوامر متعددة المراحل تبقى للمزود السحابي.", "Google's newest phone model: better Arabic and command understanding offline. 6GB+ phone. Multi-stage tasks still use a cloud provider.")
 "gemma-4-e4b" -> t("أذكى عقل محلي متاح، لكنه يحتاج هاتفاً بذاكرة 12GB وأبطأ قليلاً.", "The smartest local brain available; needs a 12GB phone and is a bit slower.")
 "qwen2.5-1.5b-q8" -> t("الأفضل للأوامر اليومية بلا إنترنت: افتح، ابحث، اكتب. يحتاج هاتفاً بذاكرة 6GB.", "Best for everyday offline commands: open, search, type. Needs a 6GB phone.")
 "deepseek-r1-qwen-1.5b-q8" -> t("يفكّر قبل الإجابة فيكون أدق لكنه أبطأ. نزّله فقط إن لم يكفك الأول.", "Thinks before answering: more accurate but slower. Get it only if the first isn't enough.")
 "whisper-tiny-int8" -> t("سريع وخفيف، مناسب للأجهزة ذات الذاكرة المحدودة.", "Fast and light, for phones with limited memory.")
 "whisper-base-int8" -> t("يفهم العربية واللهجات أفضل، ويحتاج ذاكرة أكبر قليلاً.", "Understands Arabic and dialects better, needs a little more memory.")
 "tessdata" -> t("صغير جداً (5MB) للعربية والإنجليزية. يعمل على Android 11 فما فوق.", "Tiny (5MB), Arabic and English. Works on Android 11 and later.")
 else -> note
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(
 st: ModelStatus, active: String?, memory: DeviceMemory, recommended: Boolean,
 onDownload: (String) -> Unit, onPause: (String) -> Unit, onDelete: (String) -> Unit, onActivate: (String?) -> Unit,
) {
 val m = st.model
 val fits = Limits.fits(m.size, memory.availMb * Limits.MiB + m.size, memory.lowRam) && memory.totalMb >= m.minRamMb
 SectionCard(arabicTitle(m.id, m.name), when (m.kind) { ModelKind.LLM -> MirsadIcons.Chip; ModelKind.OCR -> MirsadIcons.Screen; ModelKind.TTS -> MirsadIcons.Speaker; else -> MirsadIcons.Wave }) {
  FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
   if (recommended) StatusChip(t("موصى به لجهازك", "Recommended"), MirsadIcons.Sparkle, Tone.GOOD)
   if (!fits && m.kind == ModelKind.LLM) StatusChip(t("أكبر من ذاكرة جهازك", "Too big for this phone"), tone = Tone.WARN)
  }
  Text(arabicNote(m.id, m.note), style = MaterialTheme.typography.bodyMedium)
  Text(ltr(size(m.size)) + " · " + t("ذاكرة ", "RAM ") + ltr("%.1f GB".format(m.minRamMb / 1024.0)) + " · " + ltr(m.license), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  val pct = if (m.size > 0) (st.done * 100 / m.size).toInt() else 0
  when (st.state) {
   ModelState.DOWNLOADING, ModelState.QUEUED, ModelState.VERIFYING -> {
    LinearProgressIndicator({ pct / 100f }, Modifier.fillMaxWidth())
    Text(when (st.state) {
     ModelState.VERIFYING -> t("نزل كاملاً، يتحقق من سلامته…", "Fully downloaded, verifying…")
     ModelState.QUEUED -> if (st.done > 0) t("ينتظر الإنترنت، ويكمل من ", "Waiting for internet, resumes from ") + ltr(size(st.done)) else t("ينتظر الإنترنت…", "Waiting for internet…")
     else -> ltr("$pct%") + " · " + ltr(size(st.done) + " / " + size(m.size))
    }, style = MaterialTheme.typography.labelMedium)
    OutlinedButton(onClick = { onPause(m.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("إيقاف مؤقت", "Pause")) }
   }
   ModelState.READY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (m.kind == ModelKind.LLM) {
     if (active == m.id) StatusChip(t("مفعّل", "Active"), MirsadIcons.Check, Tone.GOOD)
     else Button(onClick = { onActivate(m.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("تفعيل", "Activate")) }
    } else StatusChip(t("جاهز ويعمل", "Ready"), MirsadIcons.Check, Tone.GOOD)
    TextButton(onClick = { onDelete(m.id) }) { Text(t("حذف", "Delete")) }
   }
   ModelState.PAUSED -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(t("محفوظ ", "Saved ") + ltr(size(st.done)), style = MaterialTheme.typography.labelMedium)
    Button(onClick = { onDownload(m.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("أكمل", "Resume")) }
    TextButton(onClick = { onDelete(m.id) }) { Text(t("حذف الجزء", "Delete part")) }
   }
   ModelState.FAILED -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    StatusChip(when {
     st.error == "checksum" -> t("الملف وصل تالفاً", "The file arrived damaged")
     st.error == "storage" -> t("المساحة لا تكفي", "Not enough storage")
     st.error?.startsWith("http") == true -> t("الخادم رفض الطلب", "The server refused")
     else -> t("توقف", "Stopped")
    }, tone = Tone.BAD)
    Button(onClick = { onDownload(m.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (st.done > 0) t("أكمل من ", "Resume from ") + ltr(size(st.done)) else t("أعد التنزيل", "Download again")) }
   }
   ModelState.NOT_DOWNLOADED -> if (recommended) Button(onClick = { onDownload(m.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Download, null); Spacer(Modifier.width(6.dp)); Text(t("تنزيل", "Download")) }
    else OutlinedButton(onClick = { onDownload(m.id) }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(MirsadIcons.Download, null); Spacer(Modifier.width(6.dp)); Text(t("تنزيل", "Download")) }
  }
 }
}

data class DeviceMemory(val totalMb: Long, val availMb: Long, val lowRam: Boolean)

/**
 * مدير النماذج المحلية: التنزيل والإيقاف والاستكمال والتحقق والحذف والتفعيل،
 * مع الحجم والذاكرة المطلوبة وحالة المحرك. لا أوزان داخل التطبيق.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelsScreen(
 statuses: List<ModelStatus>, active: String?, engine: EngineStatus, memory: DeviceMemory, wifiOnly: Boolean, testResult: String?,
 onBack: () -> Unit, onDownload: (String) -> Unit, onPause: (String) -> Unit, onDelete: (String) -> Unit,
 onActivate: (String?) -> Unit, onUnload: () -> Unit, onTest: () -> Unit, onImport: (sha: String) -> Unit,
 onDownloadMany: (List<String>) -> Unit = { ids -> ids.forEach(onDownload) },
 maintenance: String? = null, maintaining: Boolean = false, onMaintain: () -> Unit = {}, used: Long = 0, leftovers: Long = 0,
) {
 var sha by remember { mutableStateOf("") }
 val recommended = remember(memory.totalMb) { recommendedFor(memory.totalMb) }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item { ScreenHeader(t("النماذج المحلية", "Local models"), t("تعمل دون إنترنت بعد التنزيل", "Work offline once downloaded"), onBack) }
  item {
   // صيانة بلمسة: يتحقق من كل نموذج، يصلح التالف، يكمل الناقص، وينظف المخلفات
   Column(Modifier.fillMaxWidth().glass(strong = true).padding(18.dp).smoothSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
     Column(Modifier.weight(1f)) {
      Text(t("نماذجك تشغل ", "Your models use ") + ltr(size(used)), style = MaterialTheme.typography.titleMedium)
      val ready = statuses.count { it.state == ModelState.READY }
      Text(ltr("$ready") + t(" جاهز", " ready") + (if (leftovers > 0) t(" · مخلفات تنزيل ", " · download leftovers ") + ltr(size(leftovers)) else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    PrimaryButton(t("حدّث نماذجي", "Update my models"), Modifier.fillMaxWidth(), MirsadIcons.Refresh, busy = maintaining, onClick = onMaintain)
    Text(maintenance ?: t("يتحقق من سلامة كل نموذج، يعيد تنزيل التالف، يكمل الناقص من حيث توقف، ويحذف المخلفات.", "Checks every model, re-downloads damaged ones, resumes unfinished ones where they stopped, and removes leftovers."),
     style = MaterialTheme.typography.bodySmall, color = if (maintenance != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
   }
  }
  item {
   val missing = statuses.filter { it.model.id in recommended && it.state != ModelState.READY }
   val bytes = missing.sumOf { it.model.size - it.done }
   SectionCard(t("الموصى به لجهازك", "Recommended for your phone"), MirsadIcons.Sparkle) {
    Text(t("ذاكرة جهازك ", "Your phone has ") + ltr("%.1f GB".format(memory.totalMb / 1024.0)) + t(". هذا ما تحتاجه فعلاً:", ". This is what you actually need:"), style = MaterialTheme.typography.bodyMedium)
    statuses.filter { it.model.id in recommended }.forEach { st ->
     Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Icon(if (st.state == ModelState.READY) MirsadIcons.Check else MirsadIcons.Download, null, tint = if (st.state == ModelState.READY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
      Text(arabicTitle(st.model.id, st.model.name) + " · " + ltr(size(st.model.size)), style = MaterialTheme.typography.bodyMedium)
     }
    }
    Text(t("المهام الطويلة والمعقدة (مثل متابعة الرسائل لساعات) تحتاج مزوداً سحابياً من «الذكاء ← المزودون». النموذج المحلي للأوامر البسيطة بلا إنترنت.",
     "Long, complex tasks (like handling messages for hours) need a cloud provider under AI → Providers. The local model is for simple offline commands."),
     style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (missing.isEmpty()) StatusChip(t("كل الموصى به جاهز", "Everything recommended is ready"), MirsadIcons.Check, Tone.GOOD)
    else FilledTonalButton(onClick = { onDownloadMany(missing.map { it.model.id }) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
     Icon(MirsadIcons.Download, null); Spacer(Modifier.width(8.dp)); Text(t("نزّل الموصى به", "Download recommended") + " · " + ltr(size(bytes)))
    }
   }
  }
  item {
   // التنظيف: ما نزل ولا يحتاجه هذا الهاتف يُعرض بحجمه ويُحذف بلمسة واحدة بعد التأكيد
   val extra = statuses.filter { it.model.id !in recommended && (it.state == ModelState.READY || it.done > 0) && it.model.id != active }
   var confirm by remember { mutableStateOf(false) }
   if (extra.isNotEmpty()) SectionCard(t("نظّف المساحة", "Free up space"), MirsadIcons.Trash) {
    Text(t("نماذج منزّلة لا يحتاجها مرصاد على هاتفك، لأن الموصى به يقوم بعملها:", "Downloaded models Mirsad doesn't need on your phone, because the recommended set covers them:"), style = MaterialTheme.typography.bodyMedium)
    extra.forEach { Text("· " + arabicTitle(it.model.id, it.model.name) + " · " + ltr(size(maxOf(it.done, if (it.state == ModelState.READY) it.model.size else 0L))), style = MaterialTheme.typography.bodySmall) }
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
     Text(t("احذفها ووفّر ", "Delete them and free ") + ltr(size(extra.sumOf { maxOf(it.done, if (it.state == ModelState.READY) it.model.size else 0L) })))
    }
   }
   if (confirm) AlertDialog(onDismissRequest = { confirm = false },
    confirmButton = { TextButton(onClick = { confirm = false; extra.forEach { onDelete(it.model.id) } }) { Text(t("احذف", "Delete")) } },
    dismissButton = { TextButton(onClick = { confirm = false }) { Text(t("إلغاء", "Cancel")) } },
    title = { Text(t("حذف النماذج الزائدة؟", "Delete extra models?")) },
    text = { Text(t("يمكنك تنزيل أي منها لاحقاً.", "You can download any of them again later.")) })
  }
  // هيكل وميض إلى أن تصل حالات النماذج
  if (statuses.isEmpty()) items(3) {
   val base = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f); val shine = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
   Column(Modifier.fillMaxWidth().glass().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Box(Modifier.fillMaxWidth(0.5f).heightIn(min = 18.dp).clip(MaterialTheme.shapes.small).shimmer(base, shine))
    Box(Modifier.fillMaxWidth().heightIn(min = 12.dp).clip(MaterialTheme.shapes.small).shimmer(base, shine))
    Box(Modifier.fillMaxWidth(0.3f).heightIn(min = 44.dp).clip(MaterialTheme.shapes.medium).shimmer(base, shine))
   }
  }
  ModelGroup.entries.forEach { g ->
   val inGroup = statuses.filter { groupOf(it.model.kind) == g }
   if (inGroup.isEmpty()) return@forEach
   item(key = "g-" + g.name) {
    Column(Modifier.padding(top = 10.dp, bottom = 2.dp)) {
     Text(g.title(), style = MaterialTheme.typography.titleMedium)
     Text(g.why(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
   }
   items(inGroup, key = { it.model.id }) { st -> ModelCard(st, active, memory, st.model.id in recommended, onDownload, onPause, onDelete, onActivate) }
  }
  item {
   SectionCard(t("الجهاز والمحرك", "Device & engine"), MirsadIcons.Chip) {
    Text(t("الذاكرة المتاحة: ", "Free RAM: ") + ltr("${memory.availMb} / ${memory.totalMb} MiB") + if (memory.lowRam) t(" · جهاز منخفض الذاكرة", " · low-RAM device") else "", style = MaterialTheme.typography.bodySmall)
    Text(t("المحمّل الآن: ", "Loaded now: ") + (engine.loaded ?: t("لا شيء", "nothing")) + (engine.lastLatencyMs?.let { " · " + ltr("$it ms") } ?: ""), style = MaterialTheme.typography.bodySmall)
    engine.error?.let { Text(t("آخر خطأ: ", "Last error: ") + it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
     OutlinedButton(onClick = onUnload, enabled = engine.loaded != null && !engine.busy) { Text(t("تفريغ من الذاكرة", "Unload")) }
     Button(onClick = onTest, enabled = active != null && !engine.busy) { Text(t("تجربة سريعة", "Quick test")) }
    }
    if (engine.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    testResult?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    if (wifiOnly) StatusChip(t("التنزيل عبر Wi-Fi فقط", "Downloads on Wi-Fi only"), MirsadIcons.Download, Tone.INFO)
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
