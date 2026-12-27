package ai.mirsad.ui

import androidx.compose.ui.graphics.Color

/** المصدر الوحيد لاسم العلامة وألوانها وحدودها القابلة للضبط. */
object BrandConfig {
 const val NAME_EN = "MIRSAD AI"
 const val NAME_AR = "مرصاد"
 /** يعرّف المساعد به نفسه حين يُسأل من صنعه. */
 const val MAKER = "ساجد العبادلة من غزة"
 const val REPO = "Dev-saged/MMIRSAD-AI"

 val Navy = Color(0xFF101B2B)
 val Midnight = Color(0xFF17263A)
 val Gold = Color(0xFFC6A66B)
 val GoldInk = Color(0xFF7A5A1E)
 val WarmWhite = Color(0xFFF7F8FA)
 val CoolGray = Color(0xFF8994A5)
 val Sky = Color(0xFF78BFE8)
 val SkyInk = Color(0xFF1F6A96)
 val EyeGlow = Color(0xFF9BD6F5)
 // هوية «حضور»: نيلي عميق، توهج بنفسجي وفيروزي وأوركيدي
 val Night = Color(0xFF0E0B22)
 /** حزام شريط الحالة: أغمق من رأس التطبيق في الوضعين، وأيقوناته فاتحة. */
 val BarsDark = Color(0xFF07051A)
 val Ink = Color(0xFF1B1640)
 val Moon = Color(0xFFF1EEFF)
 val Violet = Color(0xFF6D5DE8)
 val Lilac = Color(0xFFB9AEFF)
 val Aqua = Color(0xFF5EEAD4)
 val Orchid = Color(0xFFF0ABFC)
 val Danger = Color(0xFFC2413A)
 val DangerDark = Color(0xFFFF8A80)
 val Success = Color(0xFF2E7D57)
 val SuccessDark = Color(0xFF7ED9A6)
 // قلب الكرة لكل حالة، وعمقها
 val OrbIdle = Color(0xFF2E2766)
 val OrbListen = Color(0xFF3F338C)
 val OrbSpeak = Color(0xFF2E4F6B)
 val OrbWork = Color(0xFF4A2E7A)
 val OrbDeep = Color(0xFF1A1545)
 val OrbDeepest = Color(0xFF120F30)
 // الزر الرئيسي: تدرج يحفظ تباين النص الفاتح ≥ 4.5:1
 val ActionStart = Color(0xFF4E40CF)
 val ActionEnd = Color(0xFF6252DF)
 // خلفيات حبات الحالة
 val GoodSoftDark = Color(0xFF173A2B)
 val GoodSoftLight = Color(0xFFE3F3EA)
 val BadSoftDark = Color(0xFF3F1C1B)
 val BadSoftLight = Color(0xFFFBE6E4)
 // الشخصية القديمة
 val MascotHead = Color(0xFF2A3E5C)
 val MascotVisorTop = Color(0xFF0A1220)
 val MascotVisorBottom = Color(0xFF132238)
 val MascotCheek = Color(0xFFE8B98A)

 const val MAX_TASK_SECONDS = 120
 const val MAX_STEP_ATTEMPTS = 3
 const val MAX_PLAN_STEPS = 12
}
