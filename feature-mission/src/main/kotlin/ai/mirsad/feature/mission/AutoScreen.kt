package ai.mirsad.feature.mission

import ai.mirsad.agent.Auto
import ai.mirsad.agent.Rule
import ai.mirsad.agent.Trigger
import ai.mirsad.ui.*
import ai.mirsad.ui.motion.Reveal
import ai.mirsad.ui.motion.Swap
import ai.mirsad.ui.motion.entrance
import ai.mirsad.ui.motion.placed
import ai.mirsad.ui.motion.smoothSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class AutoView(
 val rules: List<Rule>,
 /** إذن قراءة الإشعارات ممنوح؟ */
 val notices: Boolean,
 val outside: Boolean,
 val token: String,
 /** آخر أمر حُذف، ليُستعاد. */
 val removed: Rule? = null,
)

class AutoActions(
 val back: () -> Unit,
 val save: (Rule) -> Unit,
 val toggle: (String, Boolean) -> Unit,
 val delete: (Rule) -> Unit,
 val undo: () -> Unit,
 val access: () -> Unit,
 val outside: (Boolean) -> Unit,
 val newToken: () -> Unit,
 val copy: (String) -> Unit,
)

/**
 * الأوامر التلقائية: جملة واحدة تُكتب كما تُقال، ويظهر فهم مرصاد لها قبل حفظها.
 * ما له موعد مرتب بساعته، وما ينتظر حدثاً تحته.
 */
@Composable
fun AutoScreen(v: AutoView, a: AutoActions) {
 val ar = LocalMirsad.current.arabic
 val (timed, events) = v.rules.partition { it.trigger is Trigger.At }
 LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
  item("head") { ScreenHeader(t("أوامر تلقائية", "Automatic commands"), t("قل متى وماذا، مرة واحدة. ما يحتاج الشاشة ينتظر حتى تفتح هاتفك، والحذف والدفع يبقيان بموافقتك. وتستطيع قولها لمرصاد مباشرة من أي مكان.", "Say when and what, once. Anything that needs the screen waits until you unlock; deleting and paying still ask you. You can also just say it to Mirsad anywhere."), a.back) }
  item("new") { NewRule(v.rules.isEmpty(), a.save) }
  if (!v.notices && (events.any { it.trigger is Trigger.Note } || v.rules.isEmpty())) item("access") { Access(a.access) }
  item("undo") { Reveal(v.removed != null) { Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(t("حذفت الأمر", "Command deleted"), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); TextButton(onClick = a.undo, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("استرجعه", "Undo")) } } } }
  if (timed.isNotEmpty()) {
   item("t1") { Heading(t("في مواعيدها", "On schedule")) }
   items(timed.sortedBy { r -> (r.trigger as Trigger.At).let { it.hour * 60 + it.minute } }, key = { it.id }) { r -> RuleRow(r, ar, a, placed()) { c -> val at = r.trigger as Trigger.At
    // الساعة لا تُقص مع الخط الكبير
    CappedFont { Column(Modifier.width(72.dp).alpha(c), horizontalAlignment = Alignment.CenterHorizontally) {
     val h = if (at.hour % 12 == 0) 12 else at.hour % 12
     Text("$h:${at.minute.toString().padStart(2, '0')}", style = MaterialTheme.typography.titleLarge.tabular(), maxLines = 1)
     Text(if (at.hour < 12) t("صباحاً", "AM") else t("مساءً", "PM"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } } } }
  }
  if (events.isNotEmpty()) {
   item("t2") { Heading(t("حين يحدث شيء", "When something happens")) }
   items(events, key = { it.id }) { r -> RuleRow(r, ar, a, placed()) { c -> Box(Modifier.width(72.dp).alpha(c), contentAlignment = Alignment.Center) { IconBadge(iconOf(r.trigger), if (r.on) Tone.INFO else Tone.NEUTRAL, 40) } } }
  }
  item("out") { Spacer(Modifier.height(10.dp)); Outside(v, a) }
 }
}

private fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")
private fun iconOf(t: Trigger): ImageVector = when (t) { is Trigger.Power -> MirsadIcons.Plug; is Trigger.Note -> MirsadIcons.Bell; is Trigger.At -> MirsadIcons.Clock }

@Composable
private fun Heading(text: String) = Text(text, Modifier.entrance().padding(top = 14.dp, start = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** جملة واحدة، وتحتها ما فهمه مرصاد منها لحظة بلحظة. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewRule(first: Boolean, save: (Rule) -> Unit) {
 val ar = LocalMirsad.current.arabic
 var text by rememberSaveable { mutableStateOf("") }
 val rule = remember(text) { Auto.parse(text, java.util.UUID.randomUUID().toString()) }
 val keep = { rule?.let { save(it); text = "" }; Unit }
 val hint = t("متى؟ وماذا أفعل؟", "When, and what should I do?")
 Column(Modifier.entrance().fillMaxWidth().glass(strong = true).smoothSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
  BasicTextField(text, { text = it.take(300) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = hint }, textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(BrandConfig.Aqua), maxLines = 4,
   keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { keep() }),
   decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (text.isEmpty()) Text(hint, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); inner() } })
  if (rule != null) {
   Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(iconOf(rule.trigger), null, Modifier.padding(top = 2.dp).size(20.dp), tint = BrandConfig.Aqua)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
     Text(Auto.whenText(rule.trigger, ar), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
     Text(Auto.doText(rule, ar), style = MaterialTheme.typography.bodyMedium)
    }
   }
   PrimaryButton(t("احفظ الأمر", "Save command"), Modifier.fillMaxWidth(), onClick = keep)
  } else if (text.isBlank()) {
   if (first) Text(t("مثلاً:", "For example:"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   if (first) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { examples(ar).forEach { e -> Text(e, Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small).pressable { text = e }.wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 4.dp), style = MaterialTheme.typography.bodyMedium) } }
  } else Text(t("ابدأ بالموعد أو بما ينتظره: «كل يوم الساعة 8…» أو «لما أشبك الشاحن…»", "Start with the time or the event: “every day at 8…” or “when I plug in the charger…”"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
 }
}

private fun examples(ar: Boolean) = if (ar) listOf("كل يوم الساعة 11 بالليل حط الهاتف على الصامت", "لما أشبك الشاحن طفي البلوتوث", "لما توصل رسالة من أحمد اقرألي ياها")
else listOf("Every day at 11 pm turn on airplane mode", "When I plug in the charger turn off bluetooth", "When Ahmad messages me read it")

/** سطر أمر: متى في أوله، وماذا بعده. الضغط يكشف آخر ما فعله وحذفه. */
@Composable
private fun RuleRow(r: Rule, ar: Boolean, a: AutoActions, modifier: Modifier, lead: @Composable (Float) -> Unit) {
 var open by rememberSaveable(r.id) { mutableStateOf(false) }
 val dim = if (r.on) 1f else 0.55f
 Column(modifier.entrance().fillMaxWidth().glass(MaterialTheme.shapes.medium).smoothSize()) {
  Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable { open = !open }.padding(start = 8.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
   lead(dim)
   Column(Modifier.weight(1f).alpha(dim), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(Auto.doText(r, ar), style = MaterialTheme.typography.titleSmall, maxLines = if (open) 6 else 2, overflow = TextOverflow.Ellipsis)
    val at = r.trigger as? Trigger.At
    val sub = when { at == null -> Auto.whenText(r.trigger, ar); at.once -> if (at.days.isEmpty()) t("غداً فقط", "Tomorrow only") else t("مرة واحدة", "Once"); at.days.size == 7 -> t("كل يوم", "Every day"); else -> Auto.whenText(at, ar).substringBefore(if (ar) " الساعة" else " at") }
    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
   }
   val name = Auto.doText(r, ar)
   Switch(r.on, { a.toggle(r.id, it) }, Modifier.semantics { contentDescription = name })
  }
  if (open) Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
   Text(if (r.lastResult.isBlank()) t("لم يعمل بعد", "Hasn't run yet") else t("آخر مرة: ", "Last time: ") + r.lastResult, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   TextButton(onClick = { a.delete(r) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("احذفه", "Delete"), color = MaterialTheme.colorScheme.error) }
  }
 }
}

@Composable
private fun Access(open: () -> Unit) {
 Row(Modifier.entrance().fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
  Icon(MirsadIcons.Bell, null, Modifier.size(22.dp), tint = BrandConfig.Lilac)
  Text(t("ليقرأ رسائلك ويرد عليها يحتاج إذن الإشعارات", "To read and answer messages it needs notification access"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
  TextButton(onClick = open, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("فعّله", "Turn on")) }
 }
}

/** لمن يستعمل Tasker: مطوي لأنه لا يلزم غيره. */
@Composable
private fun Outside(v: AutoView, a: AutoActions) {
 MoreSection(t("أوامر من تطبيقات أخرى", "Commands from other apps"), if (v.outside) t("مفتوح", "On") else t("مغلق", "Off"), MirsadIcons.Layers) {
  ToggleRow(t("استقبل أوامر Tasker", "Accept Tasker commands"), t("بالرمز السري فقط", "With the secret code only"), v.outside, onChange = a.outside)
  if (v.outside) {
   Text(t("في Tasker اختر Send Intent، واجعل Target على Broadcast Receiver، واملأ:", "In Tasker choose Send Intent, set Target to Broadcast Receiver, and fill in:"), style = MaterialTheme.typography.bodyMedium)
   Copy("Action", "ai.mirsad.action.RUN", a.copy)
   Copy("Package", "ai.mirsad", a.copy)
   Copy("Extra", "token:${v.token}", a.copy, secret = true)
   Copy("Extra", t("command:شغل الكشاف", "command:turn on the flashlight"), a.copy)
   TextButton(onClick = a.newToken, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("غيّر الرمز السري", "Change the secret code")) }
  }
 }
}

@Composable
private fun Copy(label: String, value: String, copy: (String) -> Unit, secret: Boolean = false) {
 var shown by remember { mutableStateOf(!secret) }
 Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
  Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
   Text(ltr(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
   Swap(shown) { s -> Text(ltr(if (s) value else value.substringBefore(':') + ":••••••••"), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis) }
  }
  if (secret) TextButton(onClick = { shown = !shown }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (shown) t("أخفِ", "Hide") else t("أظهر", "Show")) }
  TextButton(onClick = { copy(value) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(t("انسخ", "Copy")) }
 }
}
