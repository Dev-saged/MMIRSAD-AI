package ai.mirsad.agent

import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import kotlin.math.abs

/** يجد في لقطة جديدة العنصر الذي قُصد في لقطة أقدم، أو يعترف أنه لم يعد موجوداً. */
object Anchor {
 private fun id(e: UiElement) = e.resourceId.orEmpty()

 /** نفس العنصر بهويته لا برقمه؛ ونص الحقل يتغير بالكتابة فلا يدخل في هويته. */
 private fun same(a: UiElement, b: UiElement) = a.role == b.role && a.editable == b.editable && a.password == b.password && id(a) == id(b) &&
  if (a.editable) a.hint == b.hint && a.desc == b.desc else a.label == b.label

 private fun near(a: UiElement, b: UiElement) = abs(a.bounds.centerX - b.bounds.centerX) + abs(a.bounds.centerY - b.bounds.centerY)

 fun find(e: UiElement, old: ScreenState, now: ScreenState): UiElement? {
  if (old.pkg != now.pkg) return null
  val hits = now.elements.filter { same(e, it) && it.enabled }
  hits.firstOrNull { it.bounds == e.bounds }?.let { return it }
  // بلا اسم ولا معرّف لا يُعرف إلا بمكانه
  if (e.label.isBlank() && id(e).isEmpty() && !e.editable) return null
  val before = old.elements.filter { same(e, it) }.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
  return when {
   hits.size == 1 && before.size == 1 -> hits[0]
   // عدة عناصر متطابقة تحركت معاً: يُحفظ الترتيب ما دام عددها لم يتغير
   hits.isNotEmpty() && hits.size == before.size -> hits.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))[before.indexOfFirst { it.id == e.id }.coerceAtLeast(0)].takeIf { near(it, e) < 1_200 }
   else -> null
  }
 }

 /** هل ما زالت الشاشة هي نفسها رغم تغيّر جزء منها، كرقم في آلة حاسبة أو علامة في مربع؟ */
 fun sameScreen(old: ScreenState, now: ScreenState): Boolean {
  if (old.pkg != now.pkg) return false
  if (old.signature == now.signature) return true
  val solid = old.elements.filter { (it.clickable || it.editable) && (it.label.isNotBlank() || id(it).isNotEmpty()) }
  if (solid.isEmpty()) return false
  return solid.count { e -> now.elements.any { same(e, it) } } * 10 >= solid.size * 7
 }

 fun key(e: UiElement) = "${e.role}|${id(e)}|${if (e.editable) e.hint else e.label}|${e.bounds.centerX / 24},${e.bounds.centerY / 24}"
}
