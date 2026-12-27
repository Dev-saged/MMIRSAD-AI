package ai.mirsad.agent

import org.junit.Assert.*
import org.junit.Test

class QuickTalkTest {
 private fun r(s: String) = QuickTalk.reply(s, true, "بوب")
 @Test fun instantWhenTheWholeSentenceIsSmallTalk() {
  listOf("كيف حالك", "كيف حالك؟", "كيفك يا بوب", "شو أخبارك", "مرحبا", "السلام عليكم", "شكراً", "يسلمو", "انت معي؟", "صباح الخير", "how are you").forEach { assertNotNull(it, r(it)) }
  assertTrue(r("مين انت")!!.contains("بوب"))
  assertNotEquals(QuickTalk.reply("كيف حالك", true, "بوب", 0), QuickTalk.reply("كيف حالك", true, "بوب", 1))
 }
 @Test fun realQuestionsGoToTheBrain() = listOf("كيف حالك احكيلي قصة قصيرة", "كيف اعمل كيكة", "مرحبا افتح يوتيوب", "شكرا وافتح الواتساب", "كيف الطقس اليوم", "سلام افتح الإعدادات").forEach { assertNull(it, r(it)) }
 @Test fun statusQuestions() { listOf("شو بتعمل؟", "وين وصلت", "خلصت؟", "شو عم تعمل هلق").forEach { assertTrue(it, QuickTalk.asksStatus(it)) }; assertFalse(QuickTalk.asksStatus("افتح يوتيوب")) }
}
