package ai.mirsad.screen

import ai.mirsad.tools.Bounds
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** لقطة شجرة الوصول: جدول العناصر المرقّم مع مراجع العقد الحية لتنفيذ الأفعال عليها. */
class Snapshot(val state: ScreenState, private val nodes: Map<Int, AccessibilityNodeInfo>) {
 fun node(id: Int): AccessibilityNodeInfo? = nodes[id]
}

/**
 * يحوّل شجرة الوصول إلى جدول عناصر محدود الحجم. حقول كلمات المرور تُدرج بلا نص،
 * والعقد غير المرئية تُتجاهل.
 */
object NodeMapper {
 const val MAX_NODES = 400
 const val MAX_DEPTH = 40
 private val searchWords = listOf("search", "بحث", "ابحث", "query", "find")

 fun roleOf(className: String, n: NodeFlags): Role {
  val c = className.substringAfterLast('.')
  val hay = (n.hint + " " + n.desc + " " + n.resourceId).lowercase()
  return when {
   n.editable || c.contains("EditText") || c.contains("AutoComplete") -> if (searchWords.any { hay.contains(it) }) Role.SEARCH else Role.INPUT
   c.contains("Switch") || c.contains("Toggle") -> Role.SWITCH
   n.checkable || c.contains("CheckBox") || c.contains("RadioButton") -> Role.CHECKBOX
   c.contains("Tab") -> Role.TAB
   c.contains("RecyclerView") || c.contains("ListView") || c.contains("GridView") -> Role.LIST
   c.contains("Button") || c.contains("ImageButton") -> if (searchWords.any { hay.contains(it) }) Role.SEARCH else Role.BUTTON
   n.clickable && searchWords.any { hay.contains(it) } -> Role.SEARCH
   n.clickable -> Role.BUTTON
   c.contains("ImageView") -> Role.IMAGE
   c.contains("TextView") -> Role.TEXT
   c.contains("Layout") || c.contains("ViewGroup") || c.contains("FrameLayout") -> Role.CONTAINER
   else -> Role.OTHER
  }
 }

 data class NodeFlags(val editable: Boolean, val clickable: Boolean, val checkable: Boolean, val hint: String, val desc: String, val resourceId: String)

 fun map(root: AccessibilityNodeInfo, windowId: Int, width: Int, height: Int, now: Long): Snapshot {
  val elements = ArrayList<UiElement>()
  val nodes = HashMap<Int, AccessibilityNodeInfo>()
  val queue = ArrayDeque<Triple<AccessibilityNodeInfo, Int, Int?>>()
  queue.add(Triple(root, 0, null))
  val rect = Rect()
  while (queue.isNotEmpty() && elements.size < MAX_NODES) {
   val (n, depth, parent) = queue.removeFirst()
   if (!n.isVisibleToUser) continue
   n.getBoundsInScreen(rect)
   val password = n.isPassword
   val text = if (password) "" else n.text?.toString().orEmpty().take(300)
   val desc = n.contentDescription?.toString().orEmpty().take(200)
   val hint = (if (android.os.Build.VERSION.SDK_INT >= 26) n.hintText?.toString() else null).orEmpty().take(120)
   val rid = n.viewIdResourceName.orEmpty()
   val flags = NodeFlags(n.isEditable, n.isClickable, n.isCheckable, hint, desc, rid)
   val role = roleOf(n.className?.toString().orEmpty(), flags)
   val useful = text.isNotBlank() || desc.isNotBlank() || hint.isNotBlank() || n.isClickable || n.isEditable || n.isScrollable || n.isCheckable || password || n.className?.contains("ProgressBar") == true
   var myId: Int? = parent
   if (useful && rect.width() > 0 && rect.height() > 0) {
    val id = elements.size + 1
    elements += UiElement(
     id = id, role = role, text = if (n.isShowingHintText) "" else text, desc = desc, hint = if (n.isShowingHintText && hint.isBlank()) text.take(120) else hint, resourceId = rid.ifBlank { null },
     className = n.className?.toString(), bounds = Bounds(rect.left, rect.top, rect.right, rect.bottom),
     clickable = n.isClickable, longClickable = n.isLongClickable, editable = n.isEditable, scrollable = n.isScrollable,
     checkable = n.isCheckable, checked = n.isChecked, selected = n.isSelected, enabled = n.isEnabled, focused = n.isFocused,
     password = password, depth = depth, parent = parent,
    )
    nodes[id] = n
    myId = id
   }
   if (depth < MAX_DEPTH) for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(Triple(it, depth + 1, myId)) }
  }
  val state = ScreenState(pkg = root.packageName?.toString().orEmpty(), windowId = windowId, elements = labelFields(elements), width = width, height = height, capturedAt = now)
  return Snapshot(state, nodes)
 }
}

/**
 * يمنح الحقول الخالية من أي تسمية تسميةَ أقرب نص مرتبط بها: عنصر يحتويها أو داخلها، أو نص فوقها مباشرة
 * ضمن الأب نفسه. شائع في واجهات Compose حيث يُرسم عنوان الحقل كعقدة منفصلة.
 */
internal fun labelFields(elements: List<UiElement>): List<UiElement> {
 fun area(b: Bounds) = (b.right - b.left).toLong() * (b.bottom - b.top)
 fun inside(a: Bounds, b: Bounds) = a.left >= b.left && a.top >= b.top && a.right <= b.right && a.bottom <= b.bottom
 return elements.map { e ->
  if (!e.editable || e.password || e.text.isNotBlank() || e.desc.isNotBlank() || e.hint.isNotBlank()) return@map e
  val named = elements.filter { it !== e && !it.editable && (it.desc.isNotBlank() || it.text.isNotBlank()) }
  val overlap = named.filter { inside(it.bounds, e.bounds) || inside(e.bounds, it.bounds) }.minByOrNull { kotlin.math.abs(area(it.bounds) - area(e.bounds)) }
  val above = named.filter { it.parent == e.parent && it.bounds.bottom <= e.bounds.top && e.bounds.top - it.bounds.bottom < 96 && it.bounds.right > e.bounds.left && it.bounds.left < e.bounds.right }
   .maxByOrNull { it.bounds.bottom }
  val label = (overlap ?: above)?.let { it.desc.ifBlank { it.text } }?.take(120)
  if (label.isNullOrBlank()) e else e.copy(hint = label)
 }
}

/**
 * بوابة تغيّر الإطار: تقارن صوراً مصغرة رمادية 96×60 وتعتبر الشاشة متغيرة إذا تجاوز متوسط الفرق العتبة.
 */
class ChangeGate(private val threshold: Double = 1.5) {
 private var last: IntArray? = null
 fun changed(gray: IntArray): Boolean {
  val prev = last
  last = gray
  if (prev == null || prev.size != gray.size) return true
  var sum = 0L
  for (i in gray.indices) sum += kotlin.math.abs(gray[i] - prev[i])
  return sum.toDouble() / gray.size > threshold
 }
 fun reset() { last = null }
}
