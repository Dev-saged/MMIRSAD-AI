package ai.mirsad.common

import org.junit.Assert.*
import org.junit.Test

class TextTest {
 @Test fun rejectsControlAndBidi() {
  assertFalse(TextSafety.safe("a\u202eb"))
  assertFalse(TextSafety.safe("a\nb"))
  assertTrue(TextSafety.safe("افتح الخرائط"))
 }
 @Test fun cleanTrimsAndBounds() = assertEquals("ab c", TextSafety.clean("  ab\u200f   c  ", 10))
 @Test fun normalizesArabic() = assertEquals("افتح الساعه", TextSafety.normalizeArabic("إفْتَح السّاعة"))
 @Test fun redactsKeys() {
  val s = Redact.text("Authorization: Bearer sk-abcdefghijklmnopqrstuvwxyz123456 failed")
  assertFalse(s.contains("abcdefghij"))
  assertTrue(Redact.text("api_key=XYZ123456").contains("[redacted]"))
 }
 @Test fun outcomeMapsErrors() {
  assertEquals(ErrorCode.NETWORK, (outcome { throw java.io.IOException("x") } as Outcome.Err).code)
  assertEquals(ErrorCode.INVALID_INPUT, (outcome { require(false) } as Outcome.Err).code)
  assertEquals(3, (outcome { 3 } as Outcome.Ok).value)
 }
}
