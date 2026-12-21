package ai.mirsad

import org.junit.Assert.*
import org.junit.Test

class StopWordsTest {
 @Test fun arabicAndEnglishStops() {
  for (s in listOf("توقف", "يا مرصاد توقف", "وقف", "إيقاف", "stop", "Mirsad stop", "خلص يا مرصاد"))
   assertTrue(s, StopWords.matches(s, if (s.contains("Mirsad")) "Mirsad" else "مرصاد"))
 }
 @Test fun commandsAreNotStops() {
  for (s in listOf("افتح الخرائط", "افتح بس الخرائط ثم التقويم", "stop watch app open now please"))
   assertFalse(s, StopWords.matches(s, "مرصاد"))
 }
 @Test fun phasesMapToStatuses() {
  assertEquals(ai.mirsad.memory.TaskStatus.COMPLETED, ai.mirsad.agent.AgentPhase.COMPLETED.status())
  assertEquals(ai.mirsad.memory.TaskStatus.WAITING_PERMISSION, ai.mirsad.agent.AgentPhase.WAITING_PERMISSION.status())
 }
}
