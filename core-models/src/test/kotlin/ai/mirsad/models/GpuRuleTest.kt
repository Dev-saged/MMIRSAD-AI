package ai.mirsad.models

import org.junit.Assert.*
import org.junit.Test

class GpuRuleTest {
 private val right = "{\"do\":\"tap\",\"id\":10}"

 @Test fun takenOnlyWhenRightAndFaster() {
  assertEquals(GpuVerdict.GOOD, GpuRule.decide(4_000, 1_000, right, null).verdict)
  assertEquals(4.0, GpuRule.decide(4_000, 1_000, right, null).times, 0.01)
  assertEquals(GpuVerdict.SLOWER, GpuRule.decide(4_000, 3_900, right, null).verdict)
  assertEquals(GpuVerdict.SLOWER, GpuRule.decide(1_000, 5_000, right, null).verdict)
 }

 @Test fun garbageAndErrorsAreRefused() {
  listOf("<pad><pad><pad>", "", "{\"do\":\"tap\",\"id\":1}", "{\"do\":\"tap\",\"id\":100}").forEach { assertEquals(it, GpuVerdict.FAILED, GpuRule.decide(4_000, 100, it, null).verdict) }
  val r = GpuRule.decide(0, 0, null, "Can not find OpenCL library on this device"); assertEquals(GpuVerdict.FAILED, r.verdict); assertTrue("OpenCL" in r.detail)
 }

 @Test fun memoryIsNotRisked() {
  val e2b = 2_480L * Limits.MiB
  assertTrue(GpuRule.fits(e2b, 3_000 * Limits.MiB)); assertFalse(GpuRule.fits(e2b, 1_500 * Limits.MiB))
 }

 @Test fun theKnownAnswerIsReallyOnThatLine() = assertTrue("#10 LIST_ITEM \"Bluetooth\"" in GpuRule.ask)
}
