package ai.mirsad.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectionTest {
 private fun fix(before: String, said: String) = (Correction.of(before, said) as? Correction.Result.Command)?.text

 @Test fun swapsWhatHeCorrected() {
  assertEquals("افتح تلجرام", fix("افتح واتساب", "لا، قصدي تلجرام"))
  assertEquals("شغل البلوتوث", fix("شغل الواي فاي", "قصدي البلوتوث"))
  assertEquals("خلي الصوت علي 70", fix("خلي الصوت على 50", "لا 70"))
  assertEquals("ابحث عن كلاب في يوتيوب", fix("ابحث عن قطط في يوتيوب", "مش قطط، كلاب"))
  assertEquals("ابحث عن كلاب في يوتيوب", fix("ابحث عن قطط في يوتيوب", "قصدي كلاب مش قطط"))
  assertEquals("افتح تلجرام", fix("ابحث عن قطط في يوتيوب", "لا افتح تلجرام"))
  assertEquals("افتح ملفاتي وادخل علي التنزيلات", fix("افتح ملفاتي وادخل على الصور", "لا التنزيلات"))
  assertTrue(Correction.of("افتح انستغرام وادخل على الرسائل", "قصدي واتساب") is Correction.Result.Rewrite)
  assertEquals("open safari", fix("open maps", "no wait, I mean safari"))
 }

 @Test fun repeatsOnRequest() {
  assertEquals("افتح واتساب", fix("افتح واتساب", "جرب مرة ثانية"))
  assertEquals("Open Maps", fix("Open Maps", "try again"))
 }

 @Test fun leavesOtherTalkAlone() {
  for (s in listOf("لا شكراً", "لا خلص", "شو الطقس؟", "افتح الكاميرا", "لا ما بدي", "مش فاهم عليك", "قصدي شو؟", "لا والله انا كنت بحكي مع صاحبي عن الشغل", "احكيلي نكتة", "لا تبعت الرسالة")) assertEquals(s, null, Correction.of("افتح واتساب", s))
 }

 @Test fun asksTheModelOnlyWhenThePlaceIsUnclear() {
  val r = Correction.of("ابعت لمحمد اني جاي", "قصدي احمد") as Correction.Result.Rewrite
  assertEquals("ابعت لاحمد اني جاي", Correction.accept(r.copy(said = "قصدي لاحمد"), "ابعت لاحمد اني جاي"))
  assertEquals(null, Correction.accept(r, "ابعت لمحمود ان يحذف الصور"))
  assertEquals(null, Correction.accept(r, "ابعت لمحمد اني جاي"))
  assertTrue(Correction.user(r).contains("قصدي احمد"))
 }
}
