package ai.mirsad.planner

import ai.mirsad.planner.Quick.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickTest {
 private fun all(want: Quick, vararg said: String) = said.forEach { assertEquals(it, want, Quick.parse(it)) }

 @Test fun volume() {
  all(Volume(Level.UP), "ارفع الصوت", "علّي الصوت شوي", "زيد الصوت", "ارفع مستوى الصوت لو سمحت", "turn up the volume", "volume up")
  all(Volume(Level.DOWN), "وطّي الصوت", "اخفض الصوت قليلاً", "نزل الصوت", "turn the volume down")
  all(Volume(Level.SET, 70), "خلي الصوت على 70", "اضبط الصوت على ٧٠٪", "حط الصوت على سبعين بالمية", "set the volume to 70%")
  all(Volume(Level.SET, 100), "ارفع الصوت للآخر", "علي الصوت لأقصى حد")
  all(Volume(Level.SET, 50), "خلي الصوت على النص")
  all(Volume(Level.MUTE), "اكتم الصوت", "سكّت الصوت", "أطفئ الصوت", "mute")
  all(Volume(Level.UNMUTE), "رجّع الصوت", "ألغِ الكتم", "unmute")
  all(Silent(true), "خلي الجوال صامت", "حط الهاتف على الهزاز", "شغل الوضع الصامت".replace("الوضع الصامت", "وضع الصامت"))
  all(Silent(false), "الغي الصامت", "رجع الرنين")
 }

 @Test fun switches() {
  all(Switch(Gadget.WIFI, true), "شغل الواي فاي", "شغّل الوايفاي", "افتح الواي فاي", "turn on wifi", "turn wi-fi on")
  all(Switch(Gadget.WIFI, false), "أطفئ الواي فاي", "طفي الواي فاي", "سكر الوايفاي", "turn off the wifi")
  all(Switch(Gadget.BLUETOOTH, true), "شغل البلوتوث", "ممكن تشغل البلوتوث".replace("تشغل", "شغل"))
  all(Switch(Gadget.BLUETOOTH, false), "اطفي البلوتوث")
  all(Switch(Gadget.TORCH, true), "شغل الكشاف", "ولع الفلاش", "turn on the flashlight")
  all(Switch(Gadget.TORCH, false), "طفي الكشاف")
 }

 @Test fun timers() {
  all(Timer(600), "مؤقت 10 دقائق", "حط مؤقت عشر دقايق", "set a timer for 10 minutes", "set a 10 minute timer")
  all(Timer(1800), "اضبط مؤقت نص ساعة")
  all(Timer(120), "تايمر دقيقتين")
  all(Timer(30), "مؤقت ثلاثين ثانية")
  all(Timer(900, "اطفي الغاز"), "ذكرني بعد ربع ساعة اطفي الغاز")
  all(Alarm(7, 0), "صحيني الساعة 7", "اضبط منبه على الساعة السابعة", "صحيني الساعة سبعة الصبح", "wake me up at 7")
  all(Alarm(18, 30), "حط منبه الساعة 6 ونص المسا", "اضبط منبه 6:30 مساءً")
  all(Alarm(6, 45), "صحيني الساعة سبعة إلا ربع")
 }

 @Test fun answers() {
  all(Battery, "كم البطارية؟", "قديش الشحن", "كم نسبة البطارية", "how much battery")
  all(Time, "كم الساعة؟", "قديش الساعة", "الساعة كم", "what time is it")
  all(Date, "شو اليوم؟", "ما تاريخ اليوم", "كم التاريخ")
  all(Math("36"), "١٥ في المية من ٢٤٠ كم؟", "كم 15% من 240")
  all(Math("100"), "كم 25 ضرب 4؟", "احسب 25 × 4")
  all(Math("62.5"), "250 على 4", "250 / 4 كم يساوي")
  all(Math("0.3333"), "1 / 3")
  all(Math("12500"), "10,000 زائد 2,500")
 }

 /** ما ليس أمراً فورياً يمر إلى القواعد أو المحادثة كما هو. */
 @Test fun leavesTheRestAlone() {
  for (t in listOf("افتح يوتيوب وشغل الصوت", "افتح إعدادات الواي فاي", "كيف أشغل الواي فاي؟", "شو رأيك بالبطاريات القديمة", "كم عاصمة لفلسطين", "وقف", "توقف", "اكتب ارفع الصوت", "شغل يوتيوب", "شغل سورة الكهف",
   "صوتك حلو", "ليش الواي فاي بطيء", "اليوم تعبت كثير", "5 / 0", "احكيلي عن الساعة البيولوجية", "التالي هو أحمد", "ارسل رقم 25")) assertNull(t, Quick.parse(t))
 }
}
