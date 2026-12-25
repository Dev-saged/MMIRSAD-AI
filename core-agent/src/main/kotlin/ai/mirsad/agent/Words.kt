package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.Role
import ai.mirsad.tools.UiElement

/**
 * مطابقة بالكلمة الكاملة لا بجزء منها: «رد» ليست في «البريد الوارد»، و«pin» ليست في «Shipping».
 * تُفصل كلمات المعرّفات (sendButton وsend_button) والأرقام الملتصقة، وتُنزع أدوات التعريف والعطف والجر.
 */
object Words {
 private val glued = Regex("(?<=\\p{Ll})(?=\\p{Lu})|(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})")
 private val prefix = Regex("^(?:وال|بال|فال|كال|لل|ال)(?=\\p{L}{2,})")

 private fun bare(w: String) = w.replace(prefix, "")

 fun of(text: String?): List<String> =
  if (text.isNullOrBlank()) emptyList()
  else TextSafety.normalizeArabic(text.replace(glued, " ")).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.map(::bare)

 /** عبارات جاهزة للمطابقة: كل عبارة كلمات متتالية. */
 fun phrases(vararg p: String): List<List<String>> = p.map(::of)

 fun has(words: List<String>, phrases: List<List<String>>): Boolean = phrases.any { p ->
  p.isNotEmpty() && words.size >= p.size && (0..words.size - p.size).any { i -> words.subList(i, i + p.size) == p }
 }

 private val search = phrases("بحث", "ابحث", "search", "find", "query")

 fun isSearchLabel(e: UiElement): Boolean = has(of(listOf(e.text, e.desc, e.resourceId?.substringAfter('/').orEmpty()).joinToString(" ")), search)

 /** حقل بحث: الإدخال فيه يبحث ولا يرسل شيئاً لأحد. */
 fun isSearchField(e: UiElement?): Boolean = e != null && (e.role == Role.SEARCH || e.editable && has(of(listOf(e.hint, e.desc, e.resourceId?.substringAfter('/').orEmpty()).joinToString(" ")), search))
}
