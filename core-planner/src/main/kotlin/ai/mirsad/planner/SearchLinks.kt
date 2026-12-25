package ai.mirsad.planner

/** تطبيقات تفتح نتائج البحث برابط مباشر، فلا حاجة للبحث عن الحقل والكتابة فيه. */
object SearchLinks {
 val apps = setOf("youtube", "maps", "store", "chrome", "browser")

 /** الرابط بكلمات بحث مرمّزة، والحزمة التي تفتحه. */
 fun of(app: String, encoded: String): String = when (app) {
  "youtube" -> "https://www.youtube.com/results?search_query=$encoded"
  "maps" -> "geo:0,0?q=$encoded"
  "store" -> "market://search?q=$encoded&c=apps"
  else -> "https://www.google.com/search?q=$encoded"
 }
}
