package ai.mirsad.voice

import org.junit.Assert.*
import org.junit.Test

/** اسم المساعد «بوب»: ثلاثة حروف، والسماع يخطئ في حرفه الأوسط. */
class ShortNameTest {
 private fun m(h: String) = WakeMatcher.match(h, "يا بوب", "بوب")

 @Test fun hearsHisNameTheWaysItIsMisheard() {
  mapOf("يا بوب افتح يوتيوب" to "افتح يوتيوب", "يا بيب افتح يوتيوب" to "افتح يوتيوب", "يا ببب كيف حالك" to "كيف حالك", "يابوب شغل الواي فاي" to "شغل الواي فاي",
   "يابود افتح الساعة" to "افتح الساعه", "يا بوبي توقف" to "توقف", "بوب افتح الإعدادات" to "افتح الاعدادات", "يا بوب" to "").forEach { (h, rest) -> assertEquals(h, rest, m(h)) }
 }

 @Test fun ordinaryTalkDoesNotWakeIt() = listOf("بدي اروح عالبيت", "يا ريت تيجي بكرا", "بس خلص", "افتح الباب يا ولد", "يا حبيبي كيف حالك", "شو بدك").forEach { assertNull(it, m(it)) }
}
