package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.AgentAction
import ai.mirsad.tools.Expectation
import ai.mirsad.tools.PlannedStep
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.Selector
import ai.mirsad.tools.UiElement

/**
 * عقل المهمة الطويلة والوردية على النموذج المحلي: ما يُعرف من الشاشة يقرره الكود (رسالة غير مقروءة تُفتح، بعد الإرسال رجوع، لا جديد فانتهينا)،
 * والنموذج يختار ما عداه ويكتب الردود من معلومات صاحب العمل وحدها.
 */
class LongDriver(
 private val goal: String,
 private val owner: String,
 private val contacted: () -> List<String> = { emptyList() },
 private val style: List<String> = emptyList(),
 private val onContact: (String) -> Unit = {},
 complete: suspend (String, String) -> String?,
) : MissionBrain {
 private val replies = REPLY.containsMatchIn(Words.of(goal).joinToString(" "))
 private val onlyReplies = replies && !MORE.containsMatchIn(Words.of(goal).joinToString(" "))
 private val model = LocalDriver(goal, null, LocalDriver.SYSTEM + "\n" + RULES, ::facts, { if (replies && isNew(it)) " NEW" else "" }, complete)
 private var sent = 0
 /** داخل محادثة مفتوحة: أسماء من تواصلنا معهم تربك الكتابة فيخاطب غير صاحبها. */
 private var inChat = false

 private fun facts() = buildString {
  if (owner.isNotBlank()) appendLine("OWNER: ${TextSafety.clean(owner, 700)}")
  if (style.isNotEmpty()) appendLine("HOW OWNER WRITES (style only): " + style.takeLast(3).joinToString(" | ") { TextSafety.clean(it, 100) })
  contacted().takeLast(25).takeIf { !inChat && it.isNotEmpty() }?.let { appendLine("CONTACTED: " + it.joinToString(", ") { n -> TextSafety.clean(n, 30) }) }
 }

 override suspend fun next(ctx: MissionContext): MissionMove? {
  val s = ctx.screen
  val field = s.elements.firstOrNull { it.editable && !it.password && !Words.isSearchField(it) }
  inChat = field != null
  if (ctx.counters.sends > sent) {
   sent = ctx.counters.sends
   // أُرسل والحقل فرغ: لا شيء يُكتب هنا ثانية
   if (field != null) return go(AgentAction.Back)
  }
  if (replies) {
   s.elements.firstOrNull { isNew(it) && it.id !in ctx.dead }?.let { onContact(it.label.substringBefore(',').substringBefore('،').trim().take(40)); return go(AgentAction.Tap(Selector(id = it.id))) }
   if (onlyReplies && sent > 0 && field == null) return MissionMove.Finish("رددت على كل الرسائل الجديدة: $sent")
  }
  // زر «رسالة جديدة» يفتح محادثة فارغة، والمطلوب رد على من كتب
  return model.next(if (onlyReplies) ctx.copy(screen = s.copy(elements = s.elements.filterNot { COMPOSE.matches(TextSafety.normalizeArabic(it.label).lowercase().trim()) })) else ctx)
 }

 private fun go(a: AgentAction) = MissionMove.Act(PlannedStep(a, Expectation.ScreenChanged, note = "long"))

 companion object {
  val RULES = """
This is a long job. GOAL is repeated for every new item until none is left:
- A line that ends with NEW is waiting for a reply: tap it.
- An open chat whose last message is from the other person and whose INPUT is empty: type the reply. Answer what he asked, in his dialect, in one or two polite sentences, using only the facts in OWNER. Never invent a price or a promise.
- An INPUT that already has the reply: tap Send. After sending, go back for the next item.
- Never start a chat with anyone in CONTACTED.
- In a list of chats where no line ends with NEW, everything is answered: reply finish.
""".trim()
  private val REPLY = Regex("(?:^| )[وف]?(?:رد|جاوب|اجب|reply|answer)(?: |$)")
  private val MORE = Regex("(?:^| )[وف]?(?:ابحث|دور|تعليقات|علق|انشر|تابع|search|comments?|post|follow)(?: |$)")
  private val COMPOSE = Regex("new (?:message|chat)|compose|start chat|رساله جديده|محادثه جديده|بدء محادثه|انشاء")
  private val UNREAD = Regex("\\bunread\\b|غير مقروء|\\d+ new messages?|\\d+ (?:رساله|رسائل) جديده")
  /** عنصر يقول إن فيه رسالة لم تُقرأ. التبويب المفتوح الآن ليس محادثة. */
  fun isNew(e: UiElement) = e.role != Role.TAB && !e.selected && !e.editable && UNREAD.containsMatchIn(TextSafety.normalizeArabic(e.label + " " + e.desc).lowercase())
 }
}
