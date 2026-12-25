package ai.mirsad.planner

import org.junit.Assert.*
import org.junit.Test

class ErrandsTest {
 private fun line(text: String): String = Errands.split(text) { it in setOf("سناب شات", "بنك فلسطين") }.let { r -> (if (r.sure) "" else "? ") + r.errands.joinToString(" > ") { e -> e.act.name.lowercase() + "[" + listOfNotNull(e.app, (if (e.act == Act.DO || e.act == Act.READ) e.said else e.value).ifBlank { null }).joinToString(":") + "]" } }

 private val corpus = listOf(
  "ممكن تفتح اليوتيوب وتبحث عن ساجد العبادلة وتقوم بتشغيل أي فيديو له بجودة 144 ثم تسمع أول 15 ثانية ثم تخرج وتقوم بدخول على متصفح كروم وتبحث عن ساجد العبادلة وتعطيني بعض معلومات عنه؟" to
   "open[youtube] > search[youtube:ساجد العبادلة] > play[youtube] > quality[youtube:144] > wait[youtube:15] > exit[youtube] > open[chrome] > search[chrome:ساجد العبادلة] > read[chrome:تعطيني بعض معلومات عنه]",
  "افتحلي الواتساب ودورلي على محادثة احمد واقرالي آخر رسالة وبعدين ارجع" to "open[whatsapp] > search[whatsapp:محادثة احمد] > read[whatsapp:اقرالي آخر رسالة] > back[whatsapp]",
  "بدي تفوت على الاعدادات وتشغل الوضع الداكن وبعدها تفتح الكاميرا" to "open[settings] > do[settings:تشغل الوضع الداكن] > open[camera]",
  "خش على خرائط جوجل وشوفلي اقرب صيدلية وبعدين افتح كروم ودور على رقمها" to "open[maps] > search[maps:اقرب صيدلية] > open[chrome] > search[chrome:رقم اقرب صيدلية]",
  "شغل سورة الكهف على اليوتيوب بأقل جودة لمدة 10 دقايق وبعدين سكر" to "search[youtube:سورة الكهف] > play[youtube] > quality[youtube:min] > wait[youtube:600] > exit[youtube]",
  "افتح المتجر وابحث عن تلجرام ثم ارجع" to "open[store] > search[store:تلجرام] > back[store]",
  "ابحث عن سعر الدولار اليوم وقولي كم" to "search[chrome:سعر الدولار اليوم] > read[chrome:قولي كم]",
  "روح ع اليوتيوب شوف فيديو عن الطبخ دقيقتين وبعدها اطلع منه" to "open[youtube] > search[youtube:الطبخ] > play[youtube] > wait[youtube:120] > exit[youtube]",
  "افتح الاعدادات وادخل على البطارية ثم اخرج" to "open[settings] > do[settings:ادخل على البطارية] > exit[settings]",
  "قم بفتح جيميل ثم قراءة آخر رسالة ثم الخروج" to "open[gmail] > read[gmail:قراءة آخر رسالة] > exit[gmail]",
  "افتح سناب شات وصور صورة" to "open[سناب شات] > do[سناب شات:صور صورة]",
  "لو سمحت ادخل كروم وابحث عن طقس غزة ولخصلي النتيجة وبعدين افتح الواتساب وابعت لمحمد انا جاي" to "open[chrome] > search[chrome:طقس غزة] > read[chrome:لخصلي النتيجة] > open[whatsapp] > do[whatsapp:ابعت لمحمد انا جاي]",
  "open youtube and search for lofi then play any video for 20 seconds then exit" to "open[youtube] > search[youtube:lofi] > play[youtube] > wait[youtube:20] > exit[youtube]",
  "اعطيني معلومات عن القدس من جوجل ثم افتح الخرائط وابحث عن القدس" to "open[chrome] > search[chrome:القدس] > read[chrome:اعطيني معلومات عن القدس من جوجل] > open[maps] > search[maps:القدس]",
  "افتح الفيسبوك وسجل اعجاب على اول منشور وبعدين روح عالانستا وشوف الرسائل" to "open[facebook] > do[facebook:سجل اعجاب على اول منشور] > open[instagram] > read[instagram:شوف الرسائل]",
  "دورلي بجوجل على وصفة مقلوبة واعطيني المكونات" to "search[chrome:وصفة مقلوبة] > read[chrome:اعطيني المكونات]",
  "ابي تدخل اليوتيوب وتشغل اغنية فيروز نص دقيقة وتسكره" to "open[youtube] > search[youtube:اغنية فيروز] > play[youtube] > wait[youtube:30] > exit[youtube]",
  "افتح بنك فلسطين ثم انتظر 5 ثواني ثم اخرج" to "open[بنك فلسطين] > wait[بنك فلسطين:5] > exit[بنك فلسطين]",
  "فوتلي عالفيس وعلق على اخر منشور بكلمة مبروك وبعدين سكره" to "open[facebook] > do[facebook:علق على اخر منشور بكلمة مبروك] > exit[facebook]",
  "افتح الإعدادات وفوت على Storage واقرالي كم المساحة المستخدمة" to "open[settings] > do[settings:فوت على Storage] > read[settings:اقرالي كم المساحة المستخدمة]",
  "دورلي بجوجل على عاصمة اليابان وقولي شو هي" to "search[chrome:عاصمة اليابان] > read[chrome:قولي شو هي]",
  "افتح الإعدادات وشغل الوضع الداكن وبعدين طفي البلوتوث ثم اخرج" to "open[settings] > do[settings:شغل الوضع الداكن] > do[settings:طفي البلوتوث] > exit[settings]",
  "افتح ملفاتي وادخل على سلة المحذوفات واحذف كل ما فيها وافرغها" to "open[files] > do[files:ادخل على سلة المحذوفات واحذف كل ما فيها وافرغها]",
  "عايزك تفتح الساعة وتضيف منبه الساعة 7 وبعدين تقفلها" to "open[clock] > do[clock:تضيف منبه الساعة 7] > exit[clock]",
  "افتح الآلة الحاسبة واحسب 25 ضرب 4 وقولي الناتج" to "open[calculator] > do[calculator:احسب 25 ضرب 4] > read[calculator:قولي الناتج]",
 )

 @Test fun knowsAPlanFromTalk() {
  for (t in listOf(corpus[0].first, "ممكن تفتح اليوتيوب؟", "بدي تشغل فيديو عن الطبخ")) assertTrue(t, Errands.isPlan(t))
  for (t in listOf("كيف حالك اليوم؟", "احكيلي قصة قصيرة", "شو رأيك بالقهوة", "بحب ارجع على البيت بدري", "اعطيني نصيحة", "انا رحت على السوق وشفت محمد")) assertFalse(t, Errands.isPlan(t))
 }

 @Test fun rulesLeaveWhatTheyCannotDo() {
  for (t in listOf("دورلي بجوجل على عاصمة اليابان وقولي شو هي", "ابحث عن مساحة فلسطين واعطيني الجواب وبعدين افتح الإعدادات", corpus[0].first)) assertTrue(t, Errands.beyondRules(t))
  for (t in listOf("افتح يوتيوب وابحث عن تلاوة", "افتح الخرائط ثم افتح التقويم", "اقرا الشاشة", "ابحث عن طقس غزة")) assertFalse(t, Errands.beyondRules(t))
 }

 @Test fun namesTheTarget() {
  for ((t, w) in listOf("ادخل على Battery" to ("Battery" to null), "تفوت على صفحة التخزين" to ("التخزين" to null), "شغل الوضع الداكن" to ("الوضع الداكن" to true), "تطفي Dark theme" to ("Dark theme" to false), "اضغط على زر المتابعة" to ("المتابعة" to null))) assertEquals(t, w, Errands.named(t)?.let { it.name to it.on })
  for (t in listOf("سوي لايك على الفيديو", "ادخل على السلة وامسح ما فيها", "علق على اخر منشور بكلمة مبروك", "اكتب سامي", "افتح اول نتيجة")) assertNull(t, Errands.named(t))
 }

 @Test fun readsTimes() {
  for ((t, s) in listOf("أول ١٥ ثانية" to 15, "دقيقتين" to 120, "نص دقيقة" to 30, "خمس دقايق" to 300, "دقيقة" to 60, "15 seconds" to 15)) assertEquals(t, s, Errands.seconds(t))
  assertNull(Errands.seconds("فيديو قصير"))
 }

 @Test fun splitsDialectCommands() {
  val bad = corpus.map { (t, want) -> Triple(t, want, line(t)) }.filter { it.second != it.third }
  assertTrue(bad.joinToString("\n") { "${it.first}\n  want ${it.second}\n  got  ${it.third}" }, bad.isEmpty())
 }
}
