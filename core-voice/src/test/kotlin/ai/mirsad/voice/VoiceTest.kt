package ai.mirsad.voice

import org.junit.Assert.*
import org.junit.Test

class VoiceTest {
 @Test fun wakePhraseVariants() {
  assertEquals("افتح الخرائط", WakeMatcher.match("يا مرصاد افتح الخرائط", "يا مرصاد", "مرصاد"))
  assertNotNull(WakeMatcher.match("ya mirsad", "ya mirsad", "mirsad"))
  assertNotNull(WakeMatcher.match("يا مرصاض", "يا مرصاد", "مرصاد"))
  assertNull(WakeMatcher.match("افتح الخرائط", "يا مرصاد", "مرصاد"))
 }
 // نصوص حقيقية كتبها Whisper حين نودي «مرصاد»
 @Test fun phoneticCatchesWhisperMisspellings() {
  for (h in listOf("مرصادة في تيرتي", "نعم مرسة شوينز", "المرصة جوينز", "يا مرساج", "مرست على", "مرساتة في ت")) assertNotNull(h, WakeMatcher.match(h, "يا مرصاد", "مرصاد"))
  assertEquals("افتح يوتيوب", WakeMatcher.match("مرست افتح يوتيوب", "يا مرصاد", "مرصاد"))
  for (h in listOf("مصر أم الدنيا", "مرحبا كيف حالك", "مسار جديد", "افتح يوتيوب", "نصر الله", "مصباح الغرفة")) assertNull(h, WakeMatcher.match(h, "يا مرصاد", "مرصاد"))
 }

 @Test fun learnedSkeletonFromOwnersVoice() {
  val learned = setOf(WakeMatcher.skeleton("نسر"))
  assertEquals("افتح يوتيوب", WakeMatcher.match("نسر افتح يوتيوب", "يا مرصاد", "مرصاد", learned = learned))
  assertNull(WakeMatcher.match("الطقس اليوم جميل جدا نسر", "يا مرصاد", "مرصاد", learned = learned))
 }

 @Test fun vadDetectsSpeechAndSilence() {
  val v = EnergyVad(hangoverFrames = 3, minSpeechFrames = 2)
  val quiet = FloatArray(480) { 0.001f }; val loud = FloatArray(480) { if (it % 2 == 0) 0.3f else -0.3f }
  repeat(10) { assertEquals(EnergyVad.Event.NONE, v.accept(quiet)) }
  val events = (0 until 6).map { v.accept(loud) } + (0 until 4).map { v.accept(quiet) }
  assertTrue(events.contains(EnergyVad.Event.START)); assertTrue(events.contains(EnergyVad.Event.END))
 }
}
