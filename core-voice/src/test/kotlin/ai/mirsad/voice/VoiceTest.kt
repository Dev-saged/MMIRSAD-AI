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
 @Test fun vadDetectsSpeechAndSilence() {
  val v = EnergyVad(hangoverFrames = 3, minSpeechFrames = 2)
  val quiet = FloatArray(480) { 0.001f }; val loud = FloatArray(480) { if (it % 2 == 0) 0.3f else -0.3f }
  repeat(10) { assertEquals(EnergyVad.Event.NONE, v.accept(quiet)) }
  val events = (0 until 6).map { v.accept(loud) } + (0 until 4).map { v.accept(quiet) }
  assertTrue(events.contains(EnergyVad.Event.START)); assertTrue(events.contains(EnergyVad.Event.END))
 }
}
