package ai.mirsad.memory

import org.junit.Assert.*
import org.junit.Test

class SkillMatchTest {
 @Test fun exactAndPrefixedPhrases() {
  assertTrue(SkillMatch.matches("روتين الصباح", "روتين الصباح"))
  assertTrue(SkillMatch.matches("نفذ روتين الصباح!", "روتين الصباح"))
  assertTrue(SkillMatch.matches("Run morning routine", "morning routine"))
  assertFalse(SkillMatch.matches("روتين المساء", "روتين الصباح"))
  assertFalse(SkillMatch.matches("ا", "ا"))
 }
}
