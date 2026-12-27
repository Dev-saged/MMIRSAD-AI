package ai.mirsad.agent

import ai.mirsad.common.TextSafety

/**
 * ردود فورية لا تحتاج عقلاً: تحية، «كيف حالك»، شكر، «أنت معي؟». تُقال في جزء من الثانية حتى أثناء العمل.
 * الجملة كلها يجب أن تكون من هذا النوع؛ «كيف حالك احكيلي قصة» تذهب للمحادثة.
 */
object QuickTalk {
 private class Kind(val words: Regex, val ar: List<String>, val en: List<String>)
 private val kinds = listOf(
  Kind(Regex("(?:كيف|كيفك|كيفكم|شلونك|شلون|ازيك|ازيكم|كيف حالك|كيف الحال|كيف حالكم|شو اخبارك|شو الاخبار|شو اخبارك اليوم|كيف صحتك|انت منيح|انت تمام|كيف الصحه|عامل ايه|how are you|how r u|how is it going)(?: يا \\S+)?(?: اليوم)?"),
   listOf("تمام الحمد لله، وأنت كيفك؟", "بخير والحمد لله. تأمرني بشي؟", "منيح، جاهز لأي شي بدك ياه."), listOf("I'm good, thanks. How are you?", "All good. What can I do for you?")),
  Kind(Regex("(?:مرحبا|مرحبتين|اهلا|اهلين|هلا|هلا والله|هاي|السلام عليكم|سلام عليكم|سلام|hi|hello|hey)(?: يا \\S+)?"),
   listOf("أهلاً، تفضّل.", "وعليكم السلام، تفضّل.", "هلا، أنا معك."), listOf("Hi, go ahead.", "Hello, I'm here.")),
  Kind(Regex("(?:صباح الخير|صباحو|صباح النور|مساء الخير|مسا الخير|مساء النور|good morning|good evening)(?: يا \\S+)?"),
   listOf("صباح النور، تفضّل.", "أهلاً بك، تفضّل."), listOf("Good to hear you. Go ahead.")),
  Kind(Regex("(?:شكرا|شكرا الك|شكرا كتير|يسلمو|يسلمو ايديك|تسلم|مشكور|يعطيك العافيه|thanks|thank you|thx)(?: يا \\S+)?(?: كتير| جزيلا)?"),
   listOf("العفو، بالخدمة.", "ولو، أي وقت."), listOf("You're welcome.", "Anytime.")),
  Kind(Regex("(?:انت معي|انت هون|انت موجود|تسمعني|سامعني|بتسمعني|انت سامعني|are you there|can you hear me)(?: يا \\S+)?"),
   listOf("معك، أسمعك.", "أيوه، أنا هون."), listOf("I'm here, I can hear you.")),
 )
 private val who = Regex("(?:مين انت|من انت|شو اسمك|ما اسمك|عرفني على حالك|who are you|what is your name)(?: يا \\S+)?")

 /** رد فوري، أو null إن لم تكن الجملة كلها من هذا النوع. [turn] يغيّر الصيغة كي لا يكرر نفسه. */
 fun reply(text: String, ar: Boolean, name: String, turn: Int = 0): String? {
  val n = TextSafety.normalizeArabic(text).replace(Regex("[؟?!.,،]"), " ").replace(Regex("\\s+"), " ").trim()
  if (n.isEmpty() || n.split(' ').size > 6) return null
  if (who.matches(n)) return if (ar) "أنا $name، مساعدك على الهاتف. أفتح التطبيقات وأنفّذ وأرد عليك." else "I'm $name, your phone assistant."
  val k = kinds.firstOrNull { it.words.matches(n) } ?: return null
  val list = if (ar) k.ar else k.en
  return list[Math.floorMod(turn, list.size)]
 }

 /** ما يُنطق كثيراً؛ يُحضَّر صوته مسبقاً ليخرج فوراً. */
 fun common(ar: Boolean, name: String): List<String> = kinds.flatMap { if (ar) it.ar else it.en } + listOfNotNull(reply("مين انت", ar, name)) +
  if (ar) listOf("نعم؟", "أوقفت المهمة.", "تمام.", "لحظة.") else listOf("Yes?", "Task stopped.", "OK.", "One moment.")

 private val status = Regex("(?:شو بتعمل|شو عم تعمل|شو تعمل|وين وصلت|خلصت|لسه|لسا|كم باقي|شو صار|شو وضعك|شو الوضع|what are you doing|are you done|how far)(?: هلا| هلق| الحين| يا \\S+)?")
 /** سؤال عن العمل الجاري. */
 fun asksStatus(text: String) = status.matches(TextSafety.normalizeArabic(text).replace(Regex("[؟?!.,،]"), " ").replace(Regex("\\s+"), " ").trim())
}
