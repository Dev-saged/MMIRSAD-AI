package ai.mirsad.agent

import org.junit.Assert.*
import org.junit.Test

class ClarifyTest {
 private val chats = listOf("واتساب", "تيليجرام")
 private fun g(s: String, c: List<String> = listOf("واتساب"), apps: (String) -> List<String> = { emptyList() }) = Clarify.gap(s, true, apps, c)

 @Test fun asksForTheMissingPart() {
  fun q(s: String, ask: String, answer: String, full: String, c: List<String> = listOf("واتساب")) { val r = g(s, c); assertNotNull(s, r); assertEquals(s, ask, r!!.ask); assertEquals(full, r.join(answer)) }
  q("ابعث رسالة", "لمن أرسلها؟", "أحمد", "ابعث رسالة إلى أحمد")
  q("ابعث رسالة على الواتساب", "لمن أرسلها؟", "أحمد", "ابعث رسالة على الواتساب إلى أحمد")
  q("ابعث لأحمد رسالة", "ماذا أكتب له؟", "أنا بالطريق", "ابعث لأحمد رسالة وقله أنا بالطريق")
  q("ابعث رسالة إلى أحمد", "ماذا أكتب له؟", "أنا بالطريق", "ابعث رسالة إلى أحمد وقله أنا بالطريق")
  q("ابعث لأحمد على الواتساب", "ماذا أكتب له؟", "وينك", "ابعث لأحمد على الواتساب وقله وينك")
  q("ابحث في يوتيوب", "عن ماذا أبحث؟", "تلاوة", "ابحث في يوتيوب عن تلاوة"); q("ابحث", "عن ماذا أبحث؟", "طقس غزة", "ابحث عن طقس غزة")
  q("افتح", "أي تطبيق أفتح؟", "يوتيوب", "افتح يوتيوب"); q("افتحلي تطبيق", "أي تطبيق أفتح؟", "يوتيوب", "افتحلي يوتيوب")
  q("ابعث لأحمد وقله أنا جاي", "على أي تطبيق؟", "تيليجرام", "ابعث لأحمد على تيليجرام وقله أنا جاي", chats)
 }

 @Test fun severalAppsWithTheSameName() {
  val r = g("افتح البنك") { listOf("بنك فلسطين", "البنك العربي") }
  assertEquals(listOf("بنك فلسطين", "البنك العربي"), r!!.options); assertEquals("افتح بنك فلسطين", r.join("بنك فلسطين"))
  assertNull(g("افتح لعبتي") { listOf("لعبتي", "لعبتي بلس") }); assertNull(g("افتح يوتيوب") { listOf("YouTube", "YouTube Music") })
 }

 @Test fun aClearCommandIsNotQuestioned() = listOf("ابعث لأحمد على الواتساب وقله أنا جاي", "ابعث لأحمد انا بالطريق", "ابحث عن مطاعم في غزة", "ابحث في يوتيوب عن تلاوة", "دور على فيروز في يوتيوب", "افتح واتساب", "افتح الإعدادات وادخل على البلوتوث", "شغل الواي فاي", "احكيلي نكتة", "ابعث رسالة لأحمد على الواتساب إني تأخرت").forEach { assertNull(it, g(it)) }

 @Test fun aNewOrderIsNotAnAnswer() {
  val r = g("ابعث رسالة")!!; assertTrue(Clarify.answers("أحمد", r)); assertFalse(Clarify.answers("افتح يوتيوب", r)); assertFalse(Clarify.answers("شغل الواي فاي", r))
 }

 @Test fun startsEarlyOnlyWhenTheNameIsComplete() {
  val has = setOf("youtube", "whatsapp", "يوتيوب ميوزك"); fun e(s: String) = Early.app(s) { it in has }
  assertEquals("youtube", e("افتح يوتيوب ودور")); assertEquals("whatsapp", e("افتحلي تطبيق الواتساب وابعث لأحمد")); assertEquals("youtube", e("open youtube and search"))
  listOf("افتح يوتيوب", "افتح يوتيوب ميوزك", "افتح يوتيوب ميوزك وشغل", "لا تفتح يوتيوب وسكر", "لما افتح يوتيوب وشغل", "احكيلي عن يوتيوب والناس", "افتح انستا وشوف").forEach { assertNull(it, e(it)) }
 }
}
