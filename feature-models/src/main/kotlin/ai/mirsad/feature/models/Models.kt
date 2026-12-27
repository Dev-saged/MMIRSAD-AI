package ai.mirsad.feature.models

import ai.mirsad.ui.motion.smoothSize
import ai.mirsad.models.EngineProblem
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

/** اختيار تلقائي حسب ذاكرة الجهاز: سماع وقراءة شاشة دائماً، ومخطط محلي فقط حين تتسع الذاكرة. */
fun recommendedFor(totalMb: Long): Set<String> = buildSet {
 add(if (totalMb >= 4000) "omnilingual-300m-int8" else "whisper-tiny-int8")
 add("piper-ar-kareem")
 add("tessdata")
 if (totalMb >= 11000) add("gemma-4-e4b") else if (totalMb >= 5500) add("gemma-4-e2b")
}

@Composable
private fun arabicTitle(id: String, fallback: String) = when (id) {
 "piper-ar-kareem" -> t("صوت عربي محلي · كريم", "Local Arabic voice · Kareem")
 "supertonic-3" -> t("أصوات طبيعية · سليم وفارس وليان وهالة", "Natural voices · Salim, Faris, Layan, Hala")
 "gemma-4-e2b" -> t("العقل المحلي · Gemma 4", "Local brain · Gemma 4")
 "gemma-4-e4b" -> t("العقل المحلي الأقوى · Gemma 4 E4B", "Strongest local brain · Gemma 4 E4B")
 "qwen2.5-1.5b-q8" -> t("مخطِّط سريع · Qwen 2.5", "Fast planner · Qwen 2.5")
 "deepseek-r1-qwen-1.5b-q8" -> t("مخطِّط متأنٍّ · DeepSeek R1", "Careful planner · DeepSeek R1")
 "omnilingual-300m-int8" -> t("سماع دقيق · Omnilingual", "Accurate listening · Omnilingual")
 "whisper-tiny-int8" -> t("سماع خفيف · Whisper Tiny", "Light listening · Whisper Tiny")
 "whisper-base-int8" -> t("سماع قديم · Whisper Base", "Older listening · Whisper Base")
 "tessdata" -> t("قارئ نصوص الشاشة · Tesseract", "Screen text reader · Tesseract")
 else -> fallback
}

@Composable
private fun arabicNote(id: String, note: String) = when (id) {
 "piper-ar-kareem" -> t("يتكلم به مرصاد بلا إنترنت", "Mirsad speaks with it offline")
 "supertonic-3" -> t("أوضح وأقرب للبشر، بلا إنترنت", "Clearer and more human, offline")
 "gemma-4-e2b" -> t("يحادثك وينفّذ بلا إنترنت · هاتف 6GB فأكثر", "Talks and acts offline · 6GB+ phone")
 "gemma-4-e4b" -> t("أذكى وأبطأ · هاتف 12GB", "Smarter and slower · 12GB phone")
 "qwen2.5-1.5b-q8" -> t("سريع للأوامر اليومية · هاتف 6GB", "Fast for daily commands · 6GB phone")
 "deepseek-r1-qwen-1.5b-q8" -> t("أدق وأبطأ من Qwen", "More careful and slower than Qwen")
 "omnilingual-300m-int8" -> t("يفهم اللهجات وأسرع، ولا يقص آخر الكلام · هاتف 4GB", "Understands dialects, faster, keeps the last words · 4GB phone")
 "whisper-tiny-int8" -> t("خفيف للهواتف محدودة الذاكرة", "Light, for phones with little memory")
 "whisper-base-int8" -> t("أضعف من Omnilingual، يمكنك حذفه", "Weaker than Omnilingual; you can delete it")
 "tessdata" -> t("يقرأ الشاشات التي تخفي عناصرها", "Reads screens that hide their elements")
 else -> note
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelBody(
 st: ModelStatus, active: String?, memory: DeviceMemory, recommended: Boolean,
 onDownload: (String) -> Unit, onPause: (String) -> Unit, onDelete: (String) -> Unit, onActivate: (String?) -> Unit,
) {
 val m = st.model
 val fits = Limits.fits(m.size, memory.availMb * Limits.MiB + m.size, memory.lowRam) && memory.totalMb >= m.minRamMb
 Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   IconBadge(when (m.kind) { ModelKind.LLM -> MirsadIcons.Chip; ModelKind.OCR -> MirsadIcons.Screen; ModelKind.TTS -> MirsadIcons.Speaker; else -> MirsadIcons.Wave })
   Text(arabicTitle(m.id, m.name), style = MaterialTheme.typography.titleMedium)
  }
  Text(arabicNote(m.id, m.note) + " · " + ltr(size(m.size)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  if (!fits && m.kind == ModelKind.LLM) StatusChip(t("أكبر من ذاكرة جهازك", "Too big for this phone"), tone = Tone.WARN)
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
   ModelState.READY -> FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
  item { ScreenHeader(t("النماذج المحلية", "Local models"),
   t("تعمل دون إنترنت بعد التنزيل: السماع يحوّل صوتك إلى أمر ويكفيك نموذج واحد، والأصوات هي ما يتكلم به مرصاد بلا إنترنت، وقارئ الشاشة للتطبيقات التي تخفي عناصرها، والعقل المحلي يحادثك وينفذ الأوامر البسيطة. المهام الطويلة تحتاج مزوداً سحابياً من تبويب «العقل».\n\n«حدّث نماذجي» يتحقق من سلامة كل نموذج، يعيد تنزيل التالف، يكمل الناقص من حيث توقف، ويحذف المخلفات.",
    "They work offline once downloaded: listening turns your voice into a command and one model is enough, the voices are how Mirsad speaks offline, the screen reader is for apps that hide their elements, and the local brain chats and handles simple commands. Long tasks need a cloud provider from the Brain tab.\n\n“Update my models” checks every model, re-downloads damaged ones, resumes unfinished ones where they stopped, and removes leftovers."), onBack) }
  item {
   // صيانة بلمسة: يتحقق من كل نموذج، يصلح التالف، يكمل الناقص، وينظف المخلفات
   Column(Modifier.fillMaxWidth().glass(strong = true).padding(18.dp).smoothSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
     Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(t("نماذجك تشغل ", "Your models use ") + ltr(size(used)), style = MaterialTheme.typography.titleMedium)
      val ready = statuses.count { it.state == ModelState.READY }
      Text(ltr("$ready") + t(" جاهز", " ready") + (if (leftovers > 0) t(" · مخلفات تنزيل ", " · download leftovers ") + ltr(size(leftovers)) else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
     }
    }
    PrimaryButton(t("حدّث نماذجي", "Update my models"), Modifier.fillMaxWidth(), MirsadIcons.Refresh, busy = maintaining, onClick = onMaintain)
    maintenance?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
   }
  }
  val missing = statuses.filter { it.model.id in recommended && it.state != ModelState.READY }
  if (missing.isNotEmpty()) item {
   SectionCard(t("ينقص هاتفك", "Your phone still needs"), MirsadIcons.Sparkle) {
    missing.forEach { Text(arabicTitle(it.model.id, it.model.name), style = MaterialTheme.typography.bodyMedium) }
    FilledTonalButton(onClick = { onDownloadMany(missing.map { it.model.id }) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
     Icon(MirsadIcons.Download, null); Spacer(Modifier.width(8.dp)); Text(t("نزّل الموصى به", "Download recommended") + " · " + ltr(size(missing.sumOf { it.model.size - it.done })))
    }
   }
  }
  item {
   // التنظيف: ما نزل ولا يحتاجه هذا الهاتف يُعرض بحجمه ويُحذف بلمسة واحدة بعد التأكيد
   val extra = statuses.filter { it.model.id !in recommended && (it.state == ModelState.READY || it.done > 0) && it.model.id != active }
   var confirm by remember { mutableStateOf(false) }
   if (extra.isNotEmpty()) SectionCard(t("نظّف المساحة", "Free up space"), MirsadIcons.Trash) {
    extra.forEach { Text(arabicTitle(it.model.id, it.model.name) + " · " + ltr(size(maxOf(it.done, if (it.state == ModelState.READY) it.model.size else 0L))), style = MaterialTheme.typography.bodySmall) }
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
  // ما على هاتفك أو يحتاجه أولاً، والباقي خلف سطر واحد
  val (mine, others) = statuses.partition { it.model.id in recommended || it.state != ModelState.NOT_DOWNLOADED }
  items(mine, key = { it.model.id }) { st -> SectionCard { ModelBody(st, active, memory, st.model.id in recommended, onDownload, onPause, onDelete, onActivate) } }
  if (others.isNotEmpty()) item {
   MoreSection(t("نماذج أخرى", "Other models"), ltr("${others.size}"), MirsadIcons.Layers) {
    others.forEachIndexed { i, st -> if (i > 0) HorizontalDivider(); ModelBody(st, active, memory, false, onDownload, onPause, onDelete, onActivate) }
   }
  }
  item {
   MoreSection(t("الجهاز والمحرك", "Device & engine"), ltr("%.0f GB".format(memory.totalMb / 1024.0)), MirsadIcons.Chip) {
    Text(t("الذاكرة المتاحة: ", "Free RAM: ") + ltr("${memory.availMb} / ${memory.totalMb} MiB") + if (memory.lowRam) t(" · جهاز منخفض الذاكرة", " · low-RAM device") else "", style = MaterialTheme.typography.bodySmall)
    Text(t("المحمّل الآن: ", "Loaded now: ") + (engine.loaded ?: t("لا شيء", "nothing")) + (engine.lastLatencyMs?.let { " · " + ltr("$it ms") } ?: ""), style = MaterialTheme.typography.bodySmall)
    engine.problem?.let { Text(engineProblem(it, engine.detail, LocalMirsad.current.arabic), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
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
   MoreSection(t("استيراد نموذج موثوق", "Import a trusted model"), null, MirsadIcons.Lock) {
    Text(t("ملف .litertlm من مصدر تثق به، مع بصمة SHA-256 للتحقق.", "A .litertlm file you trust, with its SHA-256 for verification."), style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(sha, { sha = it.trim().take(64) }, Modifier.fillMaxWidth(), label = { Text("SHA-256") }, singleLine = true)
    OutlinedButton(onClick = { onImport(sha) }, enabled = Limits.sha256Hex(sha)) { Text(t("اختيار الملف", "Choose file")) }
    if (active == "imported") StatusChip(t("النموذج المستورد مفعّل", "Imported model active"), tone = Tone.GOOD)
    if (active != null) TextButton(onClick = { onActivate(null) }) { Text(t("إلغاء تفعيل النموذج المحلي", "Deactivate local model")) }
   }
  }
 }
}

/** سبب تعذّر النموذج المحلي بلغة مفهومة وما الذي يحلّه. */
fun engineProblem(p: EngineProblem, detail: String, ar: Boolean): String = when (p) {
 EngineProblem.MEMORY -> { val (free, need) = detail.split('/').let { it.first() to it.last() }
  if (ar) "ذاكرة الهاتف ممتلئة: المتاح $free م.ب والنموذج يحتاج $need. أغلق بعض التطبيقات وأعد المحاولة." else "Phone memory is full: $free MB free, the model needs $need. Close some apps and try again." }
 EngineProblem.MISSING -> if (ar) "ملف النموذج غير موجود. اضغط «حدّث نماذجي»." else "The model file is missing. Tap “Update my models”."
 EngineProblem.DEVICE -> if (ar) "النموذج المحلي يحتاج هاتفاً بمعالج 64 بت." else "The local model needs a 64-bit phone."
 EngineProblem.OPEN -> if (ar) "المحرك لم يستطع فتح النموذج. اضغط «حدّث نماذجي» ليفحصه. ($detail)" else "The engine couldn't open the model. Tap “Update my models” to check it. ($detail)"
 EngineProblem.SLOW -> if (ar) "النموذج استغرق أكثر من دقيقتين. أغلق التطبيقات الثقيلة أو استخدم نموذجاً أخف." else "The model took over two minutes. Close heavy apps or use a lighter model."
 EngineProblem.OTHER -> (if (ar) "تعذّر تشغيل النموذج: " else "The model couldn't run: ") + detail
}
