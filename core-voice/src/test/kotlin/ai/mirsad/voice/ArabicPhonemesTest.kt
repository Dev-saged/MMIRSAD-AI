package ai.mirsad.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArabicPhonemesTest {
 private fun assertSaid(sounds: String, text: String) = assertEquals(text, sounds, ArabicPhonemes.of(text))

 /** أصوات المحوّل الذي دُرّب الصوت معه. */
 @Test fun matchesTheVoiceTraining() {
  assertSaid("ʔˈahlan", "أَهْلًا")
  assertSaid("hˈaðaː", "هَذَا")
  assertSaid("qˈaːla", "قَالَ")
  assertSaid("ʕˈalaː", "عَلَى")
  assertSaid("jˈaumˌun", "يَوْمٌ")
  assertSaid("χˈuð", "خُذْ")
  assertSaid("mˈin", "مِنْ")
 }

 @Test fun articleAndItsPrefixes() {
  assertSaid("was̪ːˈa.fħatˌi", "وَالصَّفْحَةِ")
  assertTrue(ArabicPhonemes.of("بِالْإِنْتَرْنِت").startsWith("bilʔ"))
  assertTrue(ArabicPhonemes.of("الِاتِّصَال").startsWith("ʔal"))
 }

 @Test fun pausesSurvive() = assertEquals(",?.".toList(), ArabicPhonemes.of("نَعَمْ، أَنَا؟ تَمَّ.").filter { it in ",.?" }.toList())

 /** كل رمز يخرج يجب أن يعرفه الصوت، وكل كلمة يجب أن تُنطق. */
 @Test fun onlySoundsTheVoiceKnows() {
  val known = " ,.:;?!abdfghijklmnpqrstuvwzðħŋɣʃʒʔʕθχˈˌːˤ̪".toSet()
  val tashkeel = Tashkeel(File("src/main/assets/tashkeel.bin").inputStream())
  for (t in listOf("أهلاً، أنا مرصاد. هذا صوتي.", "البطارية 45% والساعة 7:30 مساءً", "وصلتك 3 رسائل على WhatsApp", "الإصدار 1.17 حجمه 2,583", "رقمه 0597857250", "ملف Kotlin والـ API", "إ ئ ؤ ء آ ى ة", "ٱلله")) {
   val said = ArabicPhonemes.of(tashkeel.diacritize(SpokenText.of(t)))
   assertTrue(t, said.any { it.isLetter() })
   assertTrue("$t: ${said.toSet() - known}", (said.toSet() - known).isEmpty())
  }
 }

 private fun plain(t: String) = SpokenText.of(t).filter { it !in '\u064b'..'\u0652' }

 @Test fun numbersBecomeWords() {
  assertEquals("خمسه وأربعون بالمئه", plain("45%"))
  assertEquals("خمسه وأربعون", plain("٤٥"))
  assertEquals("السابعه والنصف", plain("7:30"))
  assertEquals("العاشره واثنا عشر دقيقه", plain("10:12"))
  assertEquals("ألفان وخمسمئه وثلاثه وثمانون", plain("2,583"))
  assertEquals("ثلاثه آلاف", plain("3000"))
  assertEquals("مليون", plain("1000000"))
  assertEquals("صفر خمسه تسعه", plain("059"))
  assertEquals("واحد فاصله سبعه عشر", plain("1.17").replace("سبعة", "سبعه"))
  assertEquals("واتساب", plain("WhatsApp"))
 }
}
