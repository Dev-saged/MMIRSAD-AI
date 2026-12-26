package ai.mirsad.execution

import ai.mirsad.accessibility.AccessibilityHub
import ai.mirsad.agent.ActionPort
import ai.mirsad.agent.ApprovalPort
import ai.mirsad.agent.ScreenPort
import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Apps
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Direction
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.net.Uri
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import android.accessibilityservice.AccessibilityService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class AndroidScreen(private val context: Context, private val vision: (suspend (ScreenState) -> List<ai.mirsad.tools.UiElement>)? = null) : ScreenPort {
 override suspend fun settle(quietMs: Long, maxMs: Long): ai.mirsad.agent.Settle {
  val start = android.os.SystemClock.uptimeMillis()
  var last = AccessibilityHub.lastChangeAt
  var changes = 0; var firstChange = 0L
  while (true) {
   kotlinx.coroutines.delay(50)
   val now = android.os.SystemClock.uptimeMillis()
   val seen = AccessibilityHub.lastChangeAt
   if (seen != last) { if (changes == 0) firstChange = seen; changes++; last = seen }
   val quiet = now - maxOf(seen, start) >= quietMs
   if (quiet || now - start >= maxMs) {
    val loading = (runCatching { AccessibilityHub.service.value?.snapshot()?.state }.getOrNull() ?: AccessibilityHub.lastSnapshot?.state)?.elements?.any { e -> e.className?.contains("ProgressBar") == true } == true
    val gap = if (changes > 1) (last - firstChange) / (changes - 1) else null
    return ai.mirsad.agent.Settle(now - start, gap, loading, quiet)
   }
  }
 }

 override fun online(): Boolean = runCatching {
  val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
  cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
 }.getOrDefault(true)

 override suspend fun observe(): ScreenState? = withContext(Dispatchers.Default) {
  var snap = runCatching { AccessibilityHub.service.value?.snapshot() }.getOrNull() ?: return@withContext null
  // نافذة «التطبيق لا يستجيب» من النظام تحجب الشاشة: نختار «انتظار» ونكمل بدل أن تفشل المهمة
  snap.state.elements.firstOrNull { it.resourceId == "android:id/aerr_wait" }?.let { wait ->
   AccessibilityHub.expectEvents(2000)
   snap.node(wait.id)?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
   kotlinx.coroutines.delay(700)
   snap = runCatching { AccessibilityHub.service.value?.snapshot() }.getOrNull() ?: return@withContext null
  }
  val st = snap.state
  // حين تكشف شجرة الوصول أقل من ثلاثة عناصر مسماة، نقرأ صورة الشاشة محلياً
  if (vision == null || st.elements.count { it.label.isNotBlank() } >= 3) return@withContext st
  val extra = runCatching { vision.invoke(st) }.getOrDefault(emptyList())
  if (extra.isEmpty()) st else st.copy(elements = st.elements + extra, fromVision = true)
 }
 override fun unlocked() = context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked == false
}

/** يحل اسم التطبيق إلى حزمة مثبتة: الأسماء المعروفة أولاً ثم الاسم الظاهر في المشغّل. */
class AppResolver(private val context: Context) {
 private val pm get() = context.packageManager

 fun installed(pkg: String) = runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)

 fun launchables(): List<Pair<String, String>> = runCatching {
  pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
   .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }.distinctBy { it.first }
 }.getOrDefault(emptyList())

 fun browser(): String? = runCatching {
  pm.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
 }.getOrNull()?.takeIf { it != "android" }

 fun packagesFor(app: String): Set<String> {
  val out = LinkedHashSet<String>()
  Apps.find(app)?.packages?.let(out::addAll)
  if (app.contains('.') && !app.contains(' ')) out += app
  val n = TextSafety.normalizeArabic(app)
  launchables().filter { (_, label) -> TextSafety.normalizeArabic(label) == n || TextSafety.normalizeArabic(label).contains(n) && n.length >= 3 }.forEach { out += it.first }
  if (Apps.find(app)?.key == "chrome") browser()?.let(out::add)
  return out
 }

 fun resolve(app: String): String? = packagesFor(app).firstOrNull { installed(it) }

 /** أسماء التطبيقات المثبتة التي يطابقها ما قاله، كما تظهر على الهاتف. */
 fun labelsFor(name: String): List<String> { val p = packagesFor(name); return launchables().filter { it.first in p }.map { it.second }.distinct() }
}

/**
 * منفذ الأفعال على Android. يفضّل أفعال عقد الوصول، ويلجأ للإيماءات عند غيابها.
 * قبول النظام للحدث لا يعني النجاح؛ التحقق يتم لاحقاً في دورة الوكيل.
 */
class AndroidActions(private val context: Context, private val apps: AppResolver = AppResolver(context), private val mcp: (suspend (AgentAction.McpCall) -> String?)? = null) : ActionPort {
 override suspend fun call(action: AgentAction.McpCall): String? = mcp?.invoke(action)

 override fun packagesFor(app: String) = apps.packagesFor(app)
 fun labelsFor(name: String) = apps.labelsFor(name)
 fun installed(app: String) = apps.resolve(app) != null

 private fun start(intent: Intent): Boolean {
  intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
  AccessibilityHub.expectEvents(2500)
  val host: Context = AccessibilityHub.service.value ?: context
  return runCatching { host.startActivity(intent); true }.getOrDefault(false)
 }

 override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean {
  val service = AccessibilityHub.service.value
  return when (action) {
   is AgentAction.OpenApp -> {
    val pkg = apps.resolve(action.app) ?: return false
    val intent = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
    // الإعدادات تعود إلى الصفحة الداخلية التي تُركت عليها، فتُفتح من أولها
    if (pkg == "com.android.settings") intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
    start(intent)
   }
   is AgentAction.WebSearch -> {
    val app = action.app ?: "chrome"
    val pkg = if (app == "chrome" || app == "browser") "com.android.chrome".takeIf(apps::installed) else apps.resolve(app) ?: return false
    val byQuery = Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(android.app.SearchManager.QUERY, action.query)
    // يوتيوب يستقبل طلب البحث نفسه، وهو أسرع من الرابط
    if (app == "youtube" && context.packageManager.resolveActivity(byQuery, 0) != null) return start(byQuery)
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(ai.mirsad.planner.SearchLinks.of(app, Uri.encode(action.query))))
    if (pkg != null) intent.setPackage(pkg)
    start(intent)
   }
   AgentAction.Back -> service?.global(AccessibilityService.GLOBAL_ACTION_BACK) == true
   AgentAction.Home -> service?.global(AccessibilityService.GLOBAL_ACTION_HOME) == true
   AgentAction.Recents -> service?.global(AccessibilityService.GLOBAL_ACTION_RECENTS) == true
   is AgentAction.Tap -> tap(target, long = false)
   is AgentAction.LongPress -> tap(target, long = true)
   is AgentAction.DoubleTap -> tap(target, long = false) && run { delay(90); tap(target, long = false) }
   is AgentAction.TypeText -> type(target, action.text, action.submit)
   is AgentAction.Scroll -> scroll(action.direction, target, screen)
   is AgentAction.Swipe -> swipe(action.direction)
   is AgentAction.Drag -> drag(target, second)
   is AgentAction.WaitFor, is AgentAction.ReadScreen, is AgentAction.Done -> true
   is AgentAction.McpCall -> false
  }
 }

 /** العقدة الحية للعنصر: من آخر لقطة إن بقيت صالحة، وإلا يُبحث عنها من جديد بالموضع والنوع. */
 private fun node(e: UiElement?): AccessibilityNodeInfo? {
  e ?: return null
  AccessibilityHub.lastSnapshot?.node(e.id)?.let { n -> if (runCatching { n.refresh() }.getOrDefault(false)) return n }
  val root = AccessibilityHub.service.value?.rootInActiveWindow ?: return null
  val rect = android.graphics.Rect()
  val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
  var seen = 0
  while (queue.isNotEmpty() && seen++ < 600) {
   val n = queue.removeFirst()
   n.getBoundsInScreen(rect)
   if (rect.left == e.bounds.left && rect.top == e.bounds.top && rect.right == e.bounds.right && rect.bottom == e.bounds.bottom &&
    n.isEditable == e.editable && n.isClickable == e.clickable) return n
   for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
  }
  return null
 }

 /** ما وُجد من الشريط في آخر محاولة، للتشخيص. */
 var lastSlide = ""; private set

 /** يحرّك شريطاً ظاهراً اسمه من [words] إلى [fraction] من مداه: بأمر الوصول، أو [byFinger] بسحبه لمن لا يستجيب للأمر. */
 suspend fun slide(words: List<String>, fraction: Float, byFinger: Boolean): Boolean {
  val service = AccessibilityHub.service.value ?: return false
  val root = service.rootInActiveWindow ?: return false
  val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
  val hits = ArrayList<AccessibilityNodeInfo>()
  var seen = 0
  while (queue.isNotEmpty() && seen++ < 600) {
   val n = queue.removeFirst()
   val name = ai.mirsad.common.TextSafety.normalizeArabic("${n.contentDescription ?: ""} ${n.text ?: ""} ${n.viewIdResourceName ?: ""}")
   if (n.isVisibleToUser && words.any { it in name }) hits += n
   for (i in 0 until n.childCount) n.getChild(i)?.let(queue::add)
  }
  // الشريط نفسه قبل الإطار الذي يحمل اسمه
  val n = hits.maxByOrNull { (if (it.rangeInfo != null) 2 else 0) + (if (it.className?.contains("SeekBar") == true) 1 else 0) }
  val b = android.graphics.Rect().also { n?.getBoundsInScreen(it) }
  val range = n?.rangeInfo
  lastSlide = "hits=${hits.size} class=${n?.className} range=${range?.min}..${range?.max}@${range?.current} bounds=$b finger=$byFinger"
  if (n == null || b.width() < 40) return false
  val to = fraction.coerceIn(0f, 1f)
  AccessibilityHub.expectEvents()
  if (!byFinger) {
   if (range == null || range.max <= range.min) return false
   val args = android.os.Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, range.min + (range.max - range.min) * to) }
   return n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, args)
  }
  val rtl = android.text.TextUtils.getLayoutDirectionFromLocale(java.util.Locale.getDefault()) == android.view.View.LAYOUT_DIRECTION_RTL
  val x = b.left + b.width() * (0.02f + 0.96f * (if (rtl) 1 - to else to))
  val y = b.exactCenterY()
  return service.gesture(Path().apply { moveTo(if (x > b.exactCenterX()) b.left + b.width() * 0.2f else b.right - b.width() * 0.2f, y); lineTo(x, y) }, 450)
 }

 private fun focusedInput(): AccessibilityNodeInfo? =
  AccessibilityHub.service.value?.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable && !it.isPassword }

 private fun clickableAncestor(n: AccessibilityNodeInfo, long: Boolean): AccessibilityNodeInfo? {
  var cur: AccessibilityNodeInfo? = n
  repeat(6) {
   val c = cur ?: return null
   if (if (long) c.isLongClickable else c.isClickable) return c
   cur = c.parent
  }
  return null
 }

 private suspend fun tap(e: UiElement?, long: Boolean): Boolean {
  e ?: return false
  AccessibilityHub.beforeTap?.invoke(e.bounds.centerX.toFloat(), e.bounds.centerY.toFloat())
  val n = node(e)
  if (n != null && !n.isPassword) {
   val c = clickableAncestor(n, long)
   if (c != null) {
    AccessibilityHub.expectEvents()
    if (c.performAction(if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK)) return true
   }
  }
  val s = AccessibilityHub.service.value ?: return false
  val p = Path().apply { moveTo(e.bounds.centerX.toFloat(), e.bounds.centerY.toFloat()) }
  return s.gesture(p, if (long) 700 else 60)
 }

 private suspend fun type(e: UiElement?, text: String, submit: Boolean): Boolean {
  val n = node(e)
  if (n != null && (n.isPassword || !n.isEditable)) return false
  if (e == null || e.password) return false
  AccessibilityHub.expectEvents(3000)
  val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
  var done = n?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) == true
  if (!done) {
   // بعض الواجهات تتطلب التركيز أولاً: نقر على الحقل ثم الكتابة في الحقل المركّز
   if (n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) {
    val s = AccessibilityHub.service.value ?: return false
    s.gesture(Path().apply { moveTo(e.bounds.centerX.toFloat(), e.bounds.centerY.toFloat()) }, 60)
   }
   delay(250)
   val f = focusedInput() ?: node(e)
   done = f?.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) == true
  }
  if (!done) return false
  if (submit && android.os.Build.VERSION.SDK_INT >= 30) {
   delay(150)
   (focusedInput() ?: node(e))?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
  }
  return true
 }

 private suspend fun scroll(d: Direction, target: UiElement?, screen: ScreenState?): Boolean {
  val container = target ?: screen?.elements?.filter { it.scrollable }?.maxByOrNull { it.bounds.area }
  val n = node(container)
  if (n != null) {
   AccessibilityHub.expectEvents()
   val act = if (d == Direction.DOWN || d == Direction.RIGHT) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
   if (n.performAction(act)) return true
  }
  return swipe(when (d) { Direction.DOWN -> Direction.UP; Direction.UP -> Direction.DOWN; Direction.LEFT -> Direction.RIGHT; Direction.RIGHT -> Direction.LEFT })
 }

 /** إيماءة سحب بالإصبع في الاتجاه المطلوب عبر منتصف الشاشة. */
 private suspend fun swipe(d: Direction): Boolean {
  val s = AccessibilityHub.service.value ?: return false
  val (w, h) = s.screenSize()
  val cx = w / 2f; val cy = h / 2f
  val dx = w * 0.3f; val dy = h * 0.3f
  val p = Path().apply {
   when (d) {
    Direction.UP -> { moveTo(cx, cy + dy); lineTo(cx, cy - dy) }
    Direction.DOWN -> { moveTo(cx, cy - dy); lineTo(cx, cy + dy) }
    Direction.LEFT -> { moveTo(cx + dx, cy); lineTo(cx - dx, cy) }
    Direction.RIGHT -> { moveTo(cx - dx, cy); lineTo(cx + dx, cy) }
   }
  }
  return s.gesture(p, 320)
 }

 private suspend fun drag(from: UiElement?, to: UiElement?): Boolean {
  val s = AccessibilityHub.service.value ?: return false
  if (from == null || to == null) return false
  val p = Path().apply { moveTo(from.bounds.centerX.toFloat(), from.bounds.centerY.toFloat()); lineTo(to.bounds.centerX.toFloat(), to.bounds.centerY.toFloat()) }
  return s.gesture(p, 1200)
 }
}

data class ApprovalRequest(val id: Long, val step: PlannedStep, val reason: String, val label: String?)

/** مركز الموافقات: الوكيل ينتظر هنا، والواجهة داخل التطبيق أو اللوحة العائمة تجيب. */
object ApprovalCenter : ApprovalPort {
 private val _request = MutableStateFlow<ApprovalRequest?>(null)
 val request: StateFlow<ApprovalRequest?> = _request
 private var pending: CompletableDeferred<Boolean>? = null
 private var counter = 0L

 override suspend fun approve(step: PlannedStep, reason: String, targetLabel: String?): Boolean = ask(step, reason, targetLabel, 120_000)

 suspend fun ask(step: PlannedStep, reason: String, targetLabel: String?, timeoutMs: Long): Boolean {
  val d = CompletableDeferred<Boolean>()
  synchronized(this) { pending?.complete(false); pending = d; _request.value = ApprovalRequest(++counter, step, reason, targetLabel) }
  return try { withTimeoutOrNull(timeoutMs) { d.await() } ?: false } finally {
   synchronized(this) { if (pending === d) { pending = null; _request.value = null } }
  }
 }

 fun respond(id: Long, ok: Boolean) = synchronized(this) {
  if (_request.value?.id == id) pending?.complete(ok)
 }

 fun clear() = synchronized(this) { pending?.complete(false) }
}
