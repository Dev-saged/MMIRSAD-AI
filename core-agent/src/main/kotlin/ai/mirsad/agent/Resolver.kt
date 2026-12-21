package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.Selector
import ai.mirsad.tools.UiElement

/**
 * يحل المحدد إلى عنصر في الشاشة الحالية. يعتمد على التسمية والدور ومعرف المورد، لا على الإحداثيات،
 * ليصمد أمام اختلاف حجم الشاشة وإصدار التطبيق.
 */
object Resolver {
 private val searchWords = listOf("بحث", "ابحث", "search", "find", "query")

 fun resolve(sel: Selector, screen: ScreenState): UiElement? {
  sel.id?.let { id -> return screen.byId(id) }
  val candidates = screen.elements.filter { it.enabled && matches(sel, it) }
  if (candidates.isEmpty()) return null
  val ranked = candidates.sortedWith(compareByDescending<UiElement> { score(sel, it) }.thenBy { it.bounds.top }.thenBy { it.bounds.left })
  return ranked.getOrNull(sel.nth) ?: ranked.first()
 }

 fun present(sel: Selector, screen: ScreenState) = resolve(sel, screen) != null

 /**
  * الحقل القابل للكتابة الذي يمثله المحدد: العنصر نفسه، أو أقرب سلف قابل للكتابة،
  * أو حقل يحتويه. في Compose تقع تسمية الحقل على عقدة ابن غير قابلة للكتابة.
  */
 fun resolveEditable(sel: Selector, screen: ScreenState): UiElement? {
  sel.id?.let { id -> return screen.byId(id)?.let { editableFor(it, screen) } }
  val candidates = screen.elements.filter { it.enabled && matches(sel, it) }
   .sortedWith(compareByDescending<UiElement> { score(sel, it) }.thenBy { it.bounds.top }.thenBy { it.bounds.left })
  val fields = candidates.mapNotNull { editableFor(it, screen) }.distinctBy { it.id }
  return fields.getOrNull(sel.nth) ?: fields.firstOrNull()
 }

 private fun editableFor(e: UiElement, screen: ScreenState): UiElement? {
  if (e.editable) return e
  var p = e.parent
  var hops = 0
  while (p != null && hops++ < 4) {
   val up = screen.byId(p) ?: break
   if (up.editable) return up
   p = up.parent
  }
  val b = e.bounds
  return screen.elements.filter { it.editable && it.bounds.left <= b.left && it.bounds.top <= b.top && it.bounds.right >= b.right && it.bounds.bottom >= b.bottom }
   .minByOrNull { (it.bounds.right - it.bounds.left).toLong() * (it.bounds.bottom - it.bounds.top) }
 }

 private fun norm(s: String) = TextSafety.normalizeArabic(s)

 private fun isSearch(e: UiElement): Boolean {
  val hay = norm(listOf(e.text, e.desc, e.hint, e.resourceId.orEmpty()).joinToString(" "))
  return searchWords.any { hay.contains(norm(it)) } || e.role == Role.SEARCH
 }

 private fun matches(sel: Selector, e: UiElement): Boolean {
  if (sel.resourceId != null && e.resourceId != sel.resourceId && e.resourceId?.endsWith("/" + sel.resourceId) != true) return false
  sel.role?.let { r ->
   val ok = when (r) {
    Role.SEARCH -> isSearch(e) && (e.clickable || e.editable)
    Role.INPUT -> e.editable
    Role.BUTTON -> e.clickable || e.role == Role.BUTTON
    else -> e.role == r
   }
   if (!ok) return false
  }
  sel.text?.let { t -> if (!labelMatch(norm(t), e)) return false }
  sel.desc?.let { d -> if (!norm(e.desc).contains(norm(d))) return false }
  return true
 }

 private fun labelMatch(t: String, e: UiElement): Boolean {
  if (t.isBlank()) return false
  val fields = listOf(e.text, e.desc, e.hint).map(::norm).filter { it.isNotBlank() }
  return fields.any { it == t || it.contains(t) || (t.length >= 4 && t.contains(it) && it.length >= 3) }
 }

 private fun score(sel: Selector, e: UiElement): Int {
  var s = 0
  val t = sel.text?.let(::norm)
  if (t != null) {
   if (norm(e.text) == t || norm(e.desc) == t) s += 50
   if (norm(e.hint) == t) s += 30
  }
  if (sel.role == Role.SEARCH && e.editable) s += 20
  if (e.clickable || e.editable) s += 10
  if (e.focused) s += 5
  return s
 }
}
