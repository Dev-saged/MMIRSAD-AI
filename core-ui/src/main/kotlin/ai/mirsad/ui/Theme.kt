package ai.mirsad.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** خط هوية «حضور»: Alexandria (رخصة OFL، مجاني للاستخدام التجاري). */
val Alexandria = FontFamily(
 Font(R.font.alexandria_regular, FontWeight.Normal),
 Font(R.font.alexandria_medium, FontWeight.Medium),
 Font(R.font.alexandria_semibold, FontWeight.SemiBold),
 Font(R.font.alexandria_bold, FontWeight.Bold),
)

private val lightScheme = lightColorScheme(
 primary = BrandConfig.Violet, onPrimary = Color.White,
 primaryContainer = Color(0xFFE9E5FF), onPrimaryContainer = Color(0xFF221A5C),
 secondary = Color(0xFF0F766E), onSecondary = Color.White,
 secondaryContainer = Color(0xFFD5F5EF), onSecondaryContainer = Color(0xFF053B36),
 tertiary = Color(0xFFA21CAF), onTertiary = Color.White,
 tertiaryContainer = Color(0xFFFAE3FD), onTertiaryContainer = Color(0xFF4A0752),
 background = Color(0xFFF6F4FF), onBackground = BrandConfig.Ink,
 surface = Color(0xFFFFFFFF), onSurface = BrandConfig.Ink,
 surfaceVariant = Color(0xFFEDEAFB), onSurfaceVariant = Color(0xFF4B4670),
 surfaceContainer = Color(0xFFF1EEFE), surfaceContainerHigh = Color(0xFFE8E4FA),
 outline = Color(0xFFB6B0D6), outlineVariant = Color(0xFFDCD8F0),
 error = BrandConfig.Danger, onError = Color.White,
 errorContainer = Color(0xFFFCE4E2), onErrorContainer = Color(0xFF5C0F0B),
)

private val darkScheme = darkColorScheme(
 primary = BrandConfig.Lilac, onPrimary = BrandConfig.Night,
 primaryContainer = Color(0xFF2E2766), onPrimaryContainer = Color(0xFFE9E5FF),
 secondary = BrandConfig.Aqua, onSecondary = BrandConfig.Night,
 secondaryContainer = Color(0xFF123B3A), onSecondaryContainer = Color(0xFFCCFBF1),
 tertiary = BrandConfig.Orchid, onTertiary = BrandConfig.Night,
 tertiaryContainer = Color(0xFF4A1F57), onTertiaryContainer = Color(0xFFFAE3FD),
 background = BrandConfig.Night, onBackground = BrandConfig.Moon,
 surface = Color(0xFF161233), onSurface = BrandConfig.Moon,
 surfaceVariant = Color(0xFF221D45), onSurfaceVariant = Color(0xFFB7B0DC),
 surfaceContainer = Color(0xFF1A1639), surfaceContainerHigh = Color(0xFF241F4A),
 outline = Color(0xFF5A5388), outlineVariant = Color(0xFF332D5E),
 error = BrandConfig.DangerDark, onError = BrandConfig.Night,
 errorContainer = Color(0xFF4A1A22), onErrorContainer = Color(0xFFFFD9D6),
)

private fun style(size: Int, weight: FontWeight, line: Int) =
 TextStyle(fontFamily = Alexandria, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

val MirsadTypography = Typography(
 displaySmall = style(32, FontWeight.Bold, 42),
 headlineMedium = style(26, FontWeight.Bold, 36),
 headlineSmall = style(22, FontWeight.SemiBold, 31),
 titleLarge = style(19, FontWeight.SemiBold, 27),
 titleMedium = style(16, FontWeight.SemiBold, 24),
 titleSmall = style(14, FontWeight.SemiBold, 21),
 bodyLarge = style(16, FontWeight.Normal, 25),
 bodyMedium = style(14, FontWeight.Normal, 22),
 bodySmall = style(12, FontWeight.Normal, 18),
 labelLarge = style(14, FontWeight.SemiBold, 20),
 labelMedium = style(12, FontWeight.Medium, 17),
 labelSmall = style(11, FontWeight.Medium, 15),
)

val MirsadShapes = Shapes(
 extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
 medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(26.dp), extraLarge = RoundedCornerShape(34.dp),
)

data class MirsadEnv(val arabic: Boolean, val reduceMotion: Boolean, val dark: Boolean)

val LocalMirsad = staticCompositionLocalOf { MirsadEnv(arabic = true, reduceMotion = false, dark = false) }

/** يختار النص حسب لغة الواجهة. */
@Composable fun t(ar: String, en: String) = if (LocalMirsad.current.arabic) ar else en

@Composable
fun MirsadTheme(arabic: Boolean, dark: Boolean? = null, reduceMotion: Boolean = false, content: @Composable () -> Unit) {
 // «حضور» ليلية افتراضياً؛ الوضع الفاتح يبقى متاحاً عند اختياره صراحة
 val isDark = dark ?: true
 // «إزالة الحركات» في إعدادات أندرويد توقف كل حركة واهتزاز في التطبيق، كاختيار المستخدم داخله
 val still = reduceMotion || !ai.mirsad.ui.motion.rememberMotionEnabled()
 CompositionLocalProvider(
  LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
  LocalMirsad provides MirsadEnv(arabic, still, isDark),
 ) {
  MaterialTheme(colorScheme = if (isDark) darkScheme else lightScheme, typography = MirsadTypography, shapes = MirsadShapes, content = content)
 }
}
