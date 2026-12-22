package ai.mirsad.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResumeTest {
 @Test fun startDecisions() {
  assertEquals(ResumePlan.Start.From(0), ResumePlan.start(0, 100))
  assertEquals(ResumePlan.Start.From(40), ResumePlan.start(40, 100))
  assertEquals(ResumePlan.Start.Verify, ResumePlan.start(100, 100))
  assertEquals(ResumePlan.Start.Restart, ResumePlan.start(120, 100))
 }

 @Test fun replyDecisions() {
  assertEquals(ResumePlan.Reply.APPEND, ResumePlan.reply(206, 40, 40))
  assertEquals(ResumePlan.Reply.OVERWRITE, ResumePlan.reply(206, 40, 0))
  assertEquals(ResumePlan.Reply.OVERWRITE, ResumePlan.reply(200, 40, null))
  assertEquals(ResumePlan.Reply.ALREADY_DONE, ResumePlan.reply(416, 100, null))
  assertEquals(ResumePlan.Reply.RETRY, ResumePlan.reply(503, 40, null))
  assertEquals(ResumePlan.Reply.RETRY, ResumePlan.reply(403, 40, null))
  assertEquals(ResumePlan.Reply.FAIL, ResumePlan.reply(404, 40, null))
 }

 @Test fun parsesContentRange() {
  assertEquals(100L, ResumePlan.rangeStart("bytes 100-199/200"))
  assertNull(ResumePlan.rangeStart(null))
  assertNull(ResumePlan.eta(50, 100, 0.5))
  assertEquals(10L, ResumePlan.eta(0, 100, 10.0))
 }
}
