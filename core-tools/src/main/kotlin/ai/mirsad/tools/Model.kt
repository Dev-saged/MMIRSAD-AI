package ai.mirsad.tools

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** دور العنصر كما يُستنتج من شجرة الوصول. */
@Serializable
enum class Role { BUTTON, TEXT, INPUT, SEARCH, IMAGE, CHECKBOX, SWITCH, TAB, LIST, LIST_ITEM, LINK, MENU, CONTAINER, OTHER }

@Serializable
data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
 val centerX get() = (left + right) / 2
 val centerY get() = (top + bottom) / 2
 val width get() = right - left
 val height get() = bottom - top
 val area get() = width.coerceAtLeast(0).toLong() * height.coerceAtLeast(0)
}

/** عنصر واجهة مرقّم داخل جدول الشاشة. النصوص هنا بيانات غير موثوقة. */
@Serializable
data class UiElement(
 val id: Int,
 val role: Role,
 val text: String = "",
 val desc: String = "",
 val hint: String = "",
 val resourceId: String? = null,
 val className: String? = null,
 val bounds: Bounds,
 val clickable: Boolean = false,
 val longClickable: Boolean = false,
 val editable: Boolean = false,
 val scrollable: Boolean = false,
 val checkable: Boolean = false,
 val checked: Boolean = false,
 val selected: Boolean = false,
 val enabled: Boolean = true,
 val focused: Boolean = false,
 val password: Boolean = false,
 val depth: Int = 0,
 val parent: Int? = null,
) {
 /** أفضل تسمية مقروءة للعنصر دون كشف محتوى الحقول السرية. */
 val label: String get() = if (password) "" else listOf(text, desc, hint).firstOrNull { it.isNotBlank() } ?: resourceId?.substringAfter('/').orEmpty()
}

@Serializable
data class ScreenState(
 val pkg: String,
 val windowId: Int,
 val activity: String? = null,
 val elements: List<UiElement>,
 val width: Int = 0,
 val height: Int = 0,
 val capturedAt: Long = 0,
 val fromVision: Boolean = false,
) {
 /** بصمة بنيوية لاكتشاف تغيّر الشاشة دون مقارنة الصور. */
 val signature: Int by lazy {
  var h = pkg.hashCode() * 31 + windowId
  for (e in elements) h = h * 31 + (e.role.ordinal * 7 + e.label.hashCode() + e.bounds.centerY / 8 + (if (e.checked) 1 else 0))
  h
 }
 fun byId(id: Int) = elements.firstOrNull { it.id == id }
}

@Serializable
enum class Direction { UP, DOWN, LEFT, RIGHT }

/** محدد عنصر: إما رقم من جدول الشاشة الحالية أو وصف مستقر يصمد أمام تغيّر الحجم والإصدار. */
@Serializable
data class Selector(
 val id: Int? = null,
 val text: String? = null,
 val desc: String? = null,
 val role: Role? = null,
 val resourceId: String? = null,
 val nth: Int = 0,
) {
 val isEmpty get() = id == null && text == null && desc == null && role == null && resourceId == null
}

/** مجموعة الأفعال المغلقة؛ أي فعل خارجها يُرفض قبل الوصول إلى بوابة الأمان. */
@Serializable
sealed interface AgentAction {
 @Serializable @SerialName("open_app") data class OpenApp(val app: String) : AgentAction
 @Serializable @SerialName("tap") data class Tap(val target: Selector) : AgentAction
 @Serializable @SerialName("long_press") data class LongPress(val target: Selector) : AgentAction
 @Serializable @SerialName("double_tap") data class DoubleTap(val target: Selector) : AgentAction
 @Serializable @SerialName("type") data class TypeText(val target: Selector, val text: String, val submit: Boolean = false) : AgentAction
 @Serializable @SerialName("scroll") data class Scroll(val direction: Direction, val target: Selector? = null) : AgentAction
 @Serializable @SerialName("swipe") data class Swipe(val direction: Direction) : AgentAction
 @Serializable @SerialName("drag") data class Drag(val from: Selector, val to: Selector) : AgentAction
 @Serializable @SerialName("back") data object Back : AgentAction
 @Serializable @SerialName("home") data object Home : AgentAction
 @Serializable @SerialName("recents") data object Recents : AgentAction
 @Serializable @SerialName("wait_for") data class WaitFor(val target: Selector, val timeoutMs: Long = 4000) : AgentAction
 @Serializable @SerialName("read_screen") data class ReadScreen(val summarize: Boolean = true) : AgentAction
 @Serializable @SerialName("web_search") data class WebSearch(val query: String, val app: String? = null) : AgentAction
 @Serializable @SerialName("mcp_call") data class McpCall(val server: String, val tool: String, val args: String = "{}") : AgentAction
 @Serializable @SerialName("done") data class Done(val answer: String? = null) : AgentAction
}

@Serializable
enum class Risk { LOW, MEDIUM, HIGH }

/** ما يجب أن يحدث بعد الخطوة ليُعتبر ناجحاً. */
@Serializable
sealed interface Expectation {
 @Serializable @SerialName("app") data class AppForeground(val app: String) : Expectation
 @Serializable @SerialName("visible") data class Visible(val target: Selector) : Expectation
 @Serializable @SerialName("field") data class FieldEquals(val target: Selector, val text: String) : Expectation
 @Serializable @SerialName("changed") data object ScreenChanged : Expectation
 @Serializable @SerialName("none") data object None : Expectation
}

@Serializable
data class PlannedStep(
 val action: AgentAction,
 val expect: Expectation = Expectation.ScreenChanged,
 val risk: Risk = Risk.LOW,
 val note: String = "",
 val optional: Boolean = false,
)

@Serializable
enum class PlanSource { RULES, LOCAL_MODEL, CLOUD_MODEL, SKILL }

@Serializable
data class Plan(
 val goal: String,
 val steps: List<PlannedStep>,
 val source: PlanSource,
 val app: String? = null,
 val scope: String? = null,
)
