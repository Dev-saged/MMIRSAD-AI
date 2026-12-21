import ai.mirsad.memory.AppSettings
import ai.mirsad.memory.SensitiveFilter
import ai.mirsad.memory.SettingsRules
import org.junit.Assert.*
import org.junit.Test

class SensitiveFilterTest {
 @Test fun blocksSecrets() {
  for (s in listOf("كلمة السر 1234", "my password is x", "4111 1111 1111 1111", "482913", "token=abcdef123456"))
   assertTrue(s, SensitiveFilter.isSensitive(s))
 }
 @Test fun allowsPreferences() {
  for (s in listOf("أفضل فتح الخرائط صباحاً", "Open Maps then Calendar", "اسمي ساجد"))
   assertFalse(s, SensitiveFilter.isSensitive(s))
 }
 @Test fun sanitizesSettings() {
  val s = SettingsRules.sanitize(AppSettings(assistantName = "  ", speechLocale = "xx", ttsRate = 9f, retentionDays = 0))
  assertEquals("مرصاد", s.assistantName); assertEquals("ar-PS", s.speechLocale)
  assertEquals(2f, s.ttsRate); assertEquals(1, s.retentionDays)
 }
}
