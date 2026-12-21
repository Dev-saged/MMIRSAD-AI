package ai.mirsad.tools

/** إذن نظامي تحتاجه الأداة لتعمل. */
enum class Capability { NONE, ACCESSIBILITY, LAUNCHER, BROWSER, SCREEN_CAPTURE, MICROPHONE, NETWORK }

/** وصف أداة موحد: المدخلات والمخرجات والصلاحيات والخطورة والمهلة وقابلية الإلغاء وإعادة المحاولة. */
data class ToolSpec(
 val id: String,
 val ar: String,
 val en: String,
 val input: String,
 val output: String,
 val capability: Capability,
 val baseRisk: Risk,
 val timeoutMs: Long,
 val cancellable: Boolean = true,
 val idempotent: Boolean,
)

object ToolRegistry {
 val all: List<ToolSpec> = listOf(
  ToolSpec("open_app", "فتح تطبيق", "Open app", "app: name or package", "foreground package", Capability.LAUNCHER, Risk.LOW, 6000, idempotent = true),
  ToolSpec("tap", "نقر", "Tap", "target: selector", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 4000, idempotent = false),
  ToolSpec("long_press", "ضغط مطوّل", "Long press", "target: selector", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 4000, idempotent = false),
  ToolSpec("double_tap", "نقر مزدوج", "Double tap", "target: selector", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 4000, idempotent = false),
  ToolSpec("type", "كتابة", "Type", "target: editable selector, text 1..500", "field value", Capability.ACCESSIBILITY, Risk.MEDIUM, 4000, idempotent = true),
  ToolSpec("scroll", "تمرير", "Scroll", "direction, optional container", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 3000, idempotent = false),
  ToolSpec("swipe", "سحب", "Swipe", "direction", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 3000, idempotent = false),
  ToolSpec("drag", "سحب وإفلات", "Drag and drop", "from, to selectors", "screen change", Capability.ACCESSIBILITY, Risk.MEDIUM, 5000, idempotent = false),
  ToolSpec("back", "رجوع", "Back", "-", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 3000, idempotent = false),
  ToolSpec("home", "الشاشة الرئيسية", "Home", "-", "launcher foreground", Capability.ACCESSIBILITY, Risk.LOW, 3000, idempotent = true),
  ToolSpec("recents", "التطبيقات الأخيرة", "Recents", "-", "screen change", Capability.ACCESSIBILITY, Risk.LOW, 3000, idempotent = true),
  ToolSpec("wait_for", "انتظار عنصر", "Wait for element", "target, timeout ≤ 15s", "element visible", Capability.ACCESSIBILITY, Risk.LOW, 15000, idempotent = true),
  ToolSpec("read_screen", "قراءة الشاشة", "Read screen", "summarize flag", "visible text summary", Capability.ACCESSIBILITY, Risk.LOW, 4000, idempotent = true),
  ToolSpec("web_search", "بحث ويب", "Web search", "query 1..120", "browser handoff", Capability.BROWSER, Risk.MEDIUM, 6000, idempotent = true),
  ToolSpec("mcp_call", "أداة MCP", "MCP tool", "server, tool, args: JSON object as string (only tools listed under MCP TOOLS)", "tool result text", Capability.NETWORK, Risk.HIGH, 30000, idempotent = false),
  ToolSpec("done", "إنهاء", "Finish", "optional answer", "-", Capability.NONE, Risk.LOW, 0, idempotent = true),
 )
 private val byId = all.associateBy { it.id }
 fun spec(id: String) = byId[id]
 fun of(a: AgentAction): ToolSpec = requireNotNull(byId[idOf(a)])

 fun idOf(a: AgentAction) = when (a) {
  is AgentAction.OpenApp -> "open_app"; is AgentAction.Tap -> "tap"; is AgentAction.LongPress -> "long_press"
  is AgentAction.DoubleTap -> "double_tap"; is AgentAction.TypeText -> "type"; is AgentAction.Scroll -> "scroll"
  is AgentAction.Swipe -> "swipe"; is AgentAction.Drag -> "drag"; AgentAction.Back -> "back"; AgentAction.Home -> "home"
  AgentAction.Recents -> "recents"; is AgentAction.WaitFor -> "wait_for"; is AgentAction.ReadScreen -> "read_screen"
  is AgentAction.WebSearch -> "web_search"; is AgentAction.Done -> "done"; is AgentAction.McpCall -> "mcp_call"
 }

 /** وصف مختصر للمخطط اللغوي، يُدرج في تعليمات النموذج. */
 fun schemaForModel(): String = all.joinToString("\n") { "- ${it.id}: ${it.input}" }
}
