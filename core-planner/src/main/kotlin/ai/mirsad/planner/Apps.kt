package ai.mirsad.planner

import ai.mirsad.common.TextSafety

/** أسماء التطبيقات الشائعة بالعربية والإنجليزية مع حزمها المعروفة. غير الموجود هنا يُحل بالاسم الظاهر على الجهاز. */
data class AppAlias(val key: String, val ar: String, val en: String, val names: List<String>, val packages: List<String>)

object Apps {
 val known = listOf(
  AppAlias("whatsapp", "واتساب", "WhatsApp", listOf("واتساب", "واتس اب", "واتس", "الواتس", "whatsapp", "whats app"), listOf("com.whatsapp", "com.whatsapp.w4b")),
  AppAlias("chrome", "كروم", "Chrome", listOf("كروم", "جوجل كروم", "المتصفح", "متصفح", "chrome", "browser"), listOf("com.android.chrome")),
  AppAlias("youtube", "يوتيوب", "YouTube", listOf("يوتيوب", "اليوتيوب", "youtube"), listOf("com.google.android.youtube")),
  AppAlias("settings", "الإعدادات", "Settings", listOf("الاعدادات", "اعدادات", "الضبط", "settings"), listOf("com.android.settings", "com.google.android.settings.intelligence", "com.android.settings.intelligence")),
  AppAlias("maps", "الخرائط", "Maps", listOf("الخرائط", "خرائط", "خرائط جوجل", "maps", "google maps"), listOf("com.google.android.apps.maps")),
  AppAlias("calendar", "التقويم", "Calendar", listOf("التقويم", "تقويم", "الرزنامه", "calendar"), listOf("com.google.android.calendar", "com.samsung.android.calendar", "com.android.calendar")),
  AppAlias("gmail", "جيميل", "Gmail", listOf("جيميل", "الجيميل", "البريد", "الايميل", "gmail", "email"), listOf("com.google.android.gm")),
  AppAlias("telegram", "تيليجرام", "Telegram", listOf("تيليجرام", "تلغرام", "تلجرام", "telegram"), listOf("org.telegram.messenger")),
  AppAlias("facebook", "فيسبوك", "Facebook", listOf("فيسبوك", "فيس بوك", "الفيس", "facebook"), listOf("com.facebook.katana")),
  AppAlias("instagram", "إنستغرام", "Instagram", listOf("انستغرام", "انستجرام", "انستا", "instagram"), listOf("com.instagram.android")),
  AppAlias("photos", "الصور", "Photos", listOf("الصور", "المعرض", "الاستوديو", "photos", "gallery"), listOf("com.google.android.apps.photos", "com.sec.android.gallery3d")),
  AppAlias("files", "الملفات", "Files", listOf("الملفات", "ملفات", "ملفاتي", "مدير الملفات", "files", "my files"), listOf("com.google.android.apps.nbu.files", "com.google.android.documentsui", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.fileexplorer", "com.coloros.filemanager", "com.huawei.filemanager", "com.transsion.filemanagerx")),
  AppAlias("clock", "الساعة", "Clock", listOf("الساعه", "المنبه", "clock", "alarm"), listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage")),
  AppAlias("calculator", "الحاسبة", "Calculator", listOf("الحاسبه", "الاله الحاسبه", "calculator"), listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator")),
  AppAlias("store", "متجر Play", "Play Store", listOf("المتجر", "متجر بلاي", "جوجل بلاي", "play store", "store"), listOf("com.android.vending")),
  AppAlias("contacts", "جهات الاتصال", "Contacts", listOf("جهات الاتصال", "الاسماء", "contacts"), listOf("com.google.android.contacts", "com.samsung.android.app.contacts")),
  AppAlias("phone", "الهاتف", "Phone", listOf("الهاتف", "الاتصال", "المكالمات", "phone", "dialer"), listOf("com.google.android.dialer", "com.samsung.android.dialer")),
  AppAlias("messages", "الرسائل", "Messages", listOf("الرسائل", "رسائل", "messages", "sms"), listOf("com.google.android.apps.messaging", "com.samsung.android.messaging")),
  AppAlias("camera", "الكاميرا", "Camera", listOf("الكاميرا", "كاميرا", "camera"), emptyList()),
  AppAlias("mirsad", "مرصاد", "Mirsad", listOf("مرصاد", "mirsad"), listOf("ai.mirsad")),
 )

 private val index: Map<String, AppAlias> = known.flatMap { a -> a.names.map { TextSafety.normalizeArabic(it) to a } }.toMap()

 fun find(name: String): AppAlias? {
  val n = TextSafety.normalizeArabic(name).removePrefix("تطبيق ").removePrefix("برنامج ").removePrefix("app ").trim()
  return index[n] ?: index[n.removePrefix("ال")] ?: known.firstOrNull { it.key == n }
 }

 fun byPackage(pkg: String) = known.firstOrNull { pkg in it.packages }
}
