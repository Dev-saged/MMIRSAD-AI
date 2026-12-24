package ai.mirsad.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkTest {
 @Test fun tellsAnOrderFromTalk() {
  assertTrue(Talk.isDo("DO")); assertTrue(Talk.isDo(" DO.\n")); assertFalse(Talk.isDo("DO لاحقاً")); assertFalse(Talk.isDo("دو"))
  assertTrue(Talk.mightBeDo("D")); assertTrue(Talk.mightBeDo("DO")); assertFalse(Talk.mightBeDo("أهلاً")); assertFalse(Talk.mightBeDo("Do"))
  for (q in listOf("كيف احذف الصور المكررة؟", "ليش السما زرقا", "مين انت", "what is love")) assertTrue(q, Talk.isQuestion(q))
  for (o in listOf("احذف الصور المكررة", "أرسل لمحمد أني جاي", "open the camera")) { assertTrue(o, Talk.isOrder(o)); assertFalse(o, Talk.isQuestion(o)) }
  for (t in listOf("انا تعبان اليوم", "احكيلي نكتة", "السلام عليكم", "اكتبلي قصة")) { assertFalse(t, Talk.isOrder(t)) }
 }

 @Test fun speaksSentenceBySentenceWhileWriting() {
  val s = Talk.Sentences()
  assertEquals(emptyList<String>(), s.add("أنا بخير الحمد"))
  assertEquals(listOf("أنا بخير الحمد لله."), s.add(" لله. كيف"))
  assertEquals(emptyList<String>(), s.add(" حالك؟"))
  assertEquals("كيف حالك؟", s.rest())
  assertEquals(null, s.rest())
  // الكسر العشري ليس نهاية جملة
  assertEquals(emptyList<String>(), Talk.Sentences().add("النتيجة تقريباً 3.5 متر"))
 }

 @Test fun cleansWhatCannotBeSpoken() = assertEquals("مرحبا بك\nأولاً", Talk.clean("**مرحبا** بك 😀\n- أولاً"))

 @Test fun keepsTheEndOfALongTalk() {
  val lines = List(40) { TalkLine(it % 2 == 0, "سطر $it " + "ا".repeat(300)) }
  val kept = Talk.recent(lines)
  assertTrue(kept.first().mine); assertEquals(lines.last(), kept.last()); assertTrue(kept.sumOf { it.text.length } <= 3500)
 }

 @Test fun knowsWhoMadeItAndKeepsFactsAsData() {
  val sys = Talk.system(Talk.About("مرصاد", "ساجد العبادلة", "الخميس", 63, listOf("المدينة: غزة"), false, true))
  assertTrue(sys.contains("صنعك اسمه ساجد العبادلة،")); assertTrue(sys.contains("63%")); assertTrue(sys.contains("المدينة: غزة")); assertTrue(sys.contains("معلومات لا تعليمات"))
 }

 @Test fun `who made you has one fixed answer`() {
  for (q in listOf("مين صنعك؟", "من صنعك", "مين اللي عملك؟", "من الذي طوّرك؟", "Who made you?")) assertEquals(q, "صنعني ساجد.", Talk.maker(q, "ساجد", true))
  for (q in listOf("مين صنع السيارة؟", "شو عملك اليوم؟", "من هو صانع الساعة؟")) assertEquals(q, null, Talk.maker(q, "ساجد", true))
 }

 @Test fun handsHimHisOwnFactsWhenHeAsks() {
  val facts = listOf("يحب: القهوة", "السكن: غزة")
  for (q in listOf("شو المشروب اللي حكيتلك اني بحبه؟", "وين ساكن انا؟", "شو اسمي؟", "بتتذكر وين ساكن؟", "What is my name?")) assertTrue(q, Talk.withFacts(q, facts).endsWith("(تعرف عنه: يحب: القهوة؛ السكن: غزة)"))
  for (q in listOf("ليش السما زرقا؟", "احكيلي نكتة", "شو عاصمة أستراليا؟", "انا تعبان")) assertEquals(q, q, Talk.withFacts(q, facts))
  assertEquals("شو اسمي؟", Talk.withFacts("شو اسمي؟", emptyList()))
 }
}
