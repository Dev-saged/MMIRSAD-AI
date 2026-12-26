package ai.mirsad.agent

import ai.mirsad.tools.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LongDriverTest {
 private var n = 0
 private fun el(text: String, role: Role = Role.BUTTON, editable: Boolean = false) = UiElement(++n, role, text = text, bounds = Bounds(0, n * 70, 900, n * 70 + 60), clickable = role != Role.TEXT, editable = editable)
 private fun screen(vararg e: UiElement): ScreenState { n = 0; return ScreenState("com.whatsapp", 1, elements = e.toList(), width = 1080, height = 2300) }

 /** صندوق فيه رسالتان لم تُقرآ: يُفتح كل منهما ويُرد عليه ويُرجع، ثم ينتهي بلا رسالة ثالثة ولا محادثة جديدة. */
 private inner class Inbox : ScreenPort, ActionPort {
  val waiting = linkedMapOf("0599111222" to "بكم العطر؟", "سامي" to "في توصيل؟"); var open: String? = null; var typed = ""; val sent = mutableListOf<String>(); val other = mutableListOf<String>()
  override suspend fun observe(): ScreenState = open?.let { who ->
   val answered = sent.any { it.startsWith("$who:") }
   if (typed.isEmpty()) screen(el("Back"), el(who), el(waiting0[who]!!, Role.TEXT), el("Message", Role.INPUT, true).let { if (answered) it else it }) else screen(el("Back"), el(who), el(waiting0[who]!!, Role.TEXT), el(typed, Role.INPUT, true), el("Send"))
  } ?: screen(el("Search", Role.SEARCH, true), el("New chat"), *waiting0.keys.map { k -> el(k + ", " + if (k in waiting) waiting[k] + ", 1 unread message" else "You: تم", Role.LIST_ITEM) }.toTypedArray())
  val waiting0 = waiting.toMap()
  override fun unlocked() = true
  override suspend fun perform(action: AgentAction, target: UiElement?, second: UiElement?, screen: ScreenState?): Boolean {
   when (action) {
    is AgentAction.Tap -> when (val l = target!!.label) { "Send" -> { sent += "$open: $typed"; typed = "" }; "Back" -> open = null; else -> waiting0.keys.firstOrNull { l.startsWith(it) }?.let { open = it; waiting.remove(it) } ?: run { other += l } }
    is AgentAction.TypeText -> typed = action.text
    AgentAction.Back -> open = null
    else -> other += action.toString()
   }
   return true
  }
  override fun packagesFor(app: String) = setOf(app)
 }

 @Test fun answersEveryUnreadChatOnceAndStops() = runTest(StandardTestDispatcher()) {
  val box = Inbox(); val met = mutableListOf<String>(); val asks = mutableListOf<String>()
  val brain = LongDriver("افتح واتساب ورد على رسائل الزبائن الجديدة", "عطر أمواج بسعر 45 دينار", onContact = { met += it }) { sys, u ->
   assertTrue("long job" in sys); asks += u
   if ("\"Send\"" in u) """{"do":"tap","id":5}""" else """{"do":"type","id":4,"text":"${if ("بكم" in u.substringAfter("<screen")) "سعره 45 ديناراً" else "نعم يوجد توصيل"}"}"""
  }
  val m = MissionEngine(backgroundScope, box, box, brain, clock = { currentTime }, needsNetwork = false, brainTimeoutMs = 600_000)
  m.start("l", "g", MissionPermit(setOf("com.whatsapp"), allowSend = true, maxSends = 9)); advanceTimeBy(20 * 60_000)
  val end = m.state.value
  assertEquals(end.log.toString(), MissionPhase.FINISHED, end.phase)
  assertEquals(listOf("0599111222: سعره 45 ديناراً", "سامي: نعم يوجد توصيل"), box.sent)
  assertEquals(listOf("0599111222", "سامي"), met); assertTrue(box.other.toString(), box.other.isEmpty())
  assertTrue(asks.all { "OWNER: عطر أمواج" in it }); assertTrue(asks.none { "New chat" in it })
 }

 @Test fun knowsUnreadInBothLanguages() {
  fun new(t: String, r: Role = Role.LIST_ITEM) = LongDriver.isNew(el(t, r))
  listOf("omar.h, بكم؟, 5m, unread", "محمد، رسالة واحدة غير مقروءة", "Direct inbox, 2 new messages", "3 رسائل جديدة").forEach { assertTrue(it, new(it)) }
  listOf("New message", "رسالة جديدة", "sara, شكرا, 1h", "Chats").forEach { assertFalse(it, new(it)) }
  assertFalse(new("Chats, 2 unread", Role.TAB))
 }
}
