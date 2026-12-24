package ai.mirsad.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsTest {
 private fun said(s: String) = Facts.of(s).map { "${it.slot}=${it.value}" }

 @Test fun keepsWhatHeSaysAboutHimself() {
  val cases = mapOf(
   "السلام عليكم، اسمي ساجد وبحب القهوة" to listOf("NAME=ساجد", "LIKES=القهوة"),
   "أنا من غزة وعمري 25 سنة" to listOf("FROM=غزة", "AGE=25"),
   "ساكن في خان يونس" to listOf("HOME=خان يونس"),
   "انا ساكنة بغزة" to listOf("HOME=غزة"),
   "بشتغل مبرمج تطبيقات" to listOf("WORK=مبرمج تطبيقات"),
   "عندي حساسية من الفستق" to listOf("ALLERGY=الفستق"),
   "عندي بنتين وولد" to listOf("FAMILY=بنتين وولد"),
   "ابني اسمه كريم" to listOf("FAMILY=ابنه كريم"),
   "اسم زوجتي سارة" to listOf("FAMILY=زوجته سارة"),
   "ما بحب البصل" to listOf("DISLIKES=البصل"),
   "بحبّ كرة القدم كتير بس بكرهش السباحة" to listOf("LIKES=كرة القدم"),
   "My name is Sam and I love football" to listOf("NAME=Sam", "LIKES=football"),
  )
  for ((s, want) in cases) assertEquals(s, want, said(s))
 }

 @Test fun leavesEverythingElse() {
  for (s in listOf("هل بحب القهوة؟", "شو بحب؟", "بحب أعرف كيف بتشتغل", "أفضل مطعم في غزة", "بكره عندي امتحان", "بدرس لامتحان الرياضيات", "عندي صداع", "محمد بقول بحب الشاي",
   "شغلي الراديو", "لو كنت ساكن في روما", "انا تعبان", "بحبك", "انا من زمان ما نمت", "ساكن في الفندق اليوم", "اعمل لي منبه", "احكيلي نكتة", "بحب هيك")) assertEquals(s, emptyList<String>(), said(s))
 }

 @Test fun readsMemoryOrders() {
  assertEquals(Facts.Order.Recall, Facts.order("شو بتعرف عني؟"))
  assertEquals(Facts.Order.Recall, Facts.order("ماذا تعرف عنّي"))
  assertEquals(Facts.Order.Remember(listOf(Fact(Fact.Slot.LIKES, "الشاي"))), Facts.order("تذكر اني بحب الشاي"))
  assertEquals(Facts.Order.Remember(listOf(Fact(Fact.Slot.NOTE, "رقم موقف السيارة 14 ب", "رقم موقف السيارة 14"))), Facts.order("تذكر ان رقم موقف السيارة 14 ب"))
  assertEquals(Facts.Order.Forget("بحب القهوة"), Facts.order("انسى اني بحب القهوة"))
  assertEquals(Facts.Order.ForgetAll, Facts.order("انسى كل شي عني"))
  for (s in listOf("ذكرني بعد 5 دقائق", "احفظ الصورة", "بتتذكر اسمي؟", "لا تنسى تبعت الرسالة")) assertEquals(s, null, Facts.order(s))
 }

 @Test fun mergesAndChangesHisMind() {
  val now = mapOf("يحب" to "القهوة، المشي", "السكن" to "غزة")
  assertEquals(listOf(FactChange("يحب", "القهوة، المشي، الشاي", true)), Facts.merge(now, listOf(Fact(Fact.Slot.LIKES, "الشاي")), true))
  assertTrue(Facts.merge(now, listOf(Fact(Fact.Slot.LIKES, "قهوة")), true).isEmpty())
  assertEquals(listOf(FactChange("يحب", "المشي", true), FactChange("لا يحب", "القهوة", true)), Facts.merge(now, listOf(Fact(Fact.Slot.DISLIKES, "القهوة")), true))
  assertEquals(listOf(FactChange("السكن", "رفح", false)), Facts.merge(now, listOf(Fact(Fact.Slot.HOME, "رفح")), true))
 }

 @Test fun forgetsOnlyWhatHeNames() {
  val now = mapOf("يحب" to "القهوة، المشي", "الاسم" to "ساجد", "رقم الموقف" to "14")
  assertEquals(listOf(FactChange("يحب", "المشي", true)), Facts.forget(now, "بحب القهوة"))
  assertEquals(listOf(FactChange("الاسم", null, false)), Facts.forget(now, "اسمي"))
  assertEquals(listOf(FactChange("رقم الموقف", null, false)), Facts.forget(now, "رقم الموقف"))
  assertTrue(Facts.forget(now, "الموضوع").isEmpty())
 }

 @Test fun saysWhatItKnows() {
  assertEquals("اسمك ساجد. تحب القهوة، المشي. عائلتك: ابنك كريم، بنتين. رقم الموقف: 14.", Facts.recall(mapOf("يحب" to "القهوة، المشي", "الاسم" to "ساجد", "رقم الموقف" to "14", "العائلة" to "ابنه كريم، بنتين"), true))
  assertTrue(Facts.recall(emptyMap(), true).startsWith("لا أعرف"))
  assertEquals(listOf("LIKES=تركيا"), said("بحب تركيا"))
 }
}
