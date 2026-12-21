package ai.mirsad.ui

import androidx.compose.foundation.isSystemInDarkTheme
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

val Plex = FontFamily(
 Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Normal),
 Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
 Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
 Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
)

private val lightScheme = lightColorScheme(
 primary = BrandConfig.Navy, onPrimary = BrandConfig.WarmWhite,
 primaryContainer = Color(0xFFE6EBF2), onPrimaryContainer = BrandConfig.Navy,
 secondary = BrandConfig.GoldInk, onSecondary = Color.White,
 secondaryContainer = Color(0xFFF3EADA), onSecondaryContainer = Color(0xFF3D2D0F),
 tertiary = BrandConfig.SkyInk, onTertiary = Color.White,
 tertiaryContainer = Color(0xFFDDEFFA), onTertiaryContainer = Color(0xFF0B3550),
 background = BrandConfig.WarmWhite, onBackground = BrandConfig.Navy,
 surface = Color.White, onSurface = BrandConfig.Navy,
 surfaceVariant = Color(0xFFEDF0F5), onSurfaceVariant = Color(0xFF4A5568),
 surfaceContainer = Color(0xFFF1F3F7), surfaceContainerHigh = Color(0xFFE9EDF3),
 outline = Color(0xFFB9C1CE), outlineVariant = Color(0xFFDDE2EA),
 error = BrandConfig.Danger, onError = Color.White,
)

private val darkScheme = darkColorScheme(
 primary = BrandConfig.Gold, onPrimary = BrandConfig.Navy,
 primaryContainer = Color(0xFF2A3A52), onPrimaryContainer = BrandConfig.WarmWhite,
 secondary = BrandConfig.Gold, onSecondary = BrandConfig.Navy,
 secondaryContainer = Color(0xFF3A3120), onSecondaryContainer = Color(0xFFF3E3C2),
 tertiary = BrandConfig.Sky, onTertiary = BrandConfig.Navy,
 tertiaryContainer = Color(0xFF173B55), onTertiaryContainer = Color(0xFFD5ECFA),
 background = Color(0xFF0B131F), onBackground = BrandConfig.WarmWhite,
 surface = BrandConfig.Navy, onSurface = BrandConfig.WarmWhite,
 surfaceVariant = BrandConfig.Midnight, onSurfaceVariant = Color(0xFFB8C2D1),
 surfaceContainer = Color(0xFF142034), surfaceContainerHigh = Color(0xFF1B2A41),
 outline = Color(0xFF4C5D77), outlineVariant = Color(0xFF2A3A52),
 error = BrandConfig.DangerDark, onError = BrandConfig.Navy,
)

private fun style(size: Int, weight: FontWeight, line: Int) =
 TextStyle(fontFamily = Plex, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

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
 val isDark = dark ?: isSystemInDarkTheme()
 CompositionLocalProvider(
  LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
  LocalMirsad provides MirsadEnv(arabic, reduceMotion, isDark),
 ) {
  MaterialTheme(colorScheme = if (isDark) darkScheme else lightScheme, typography = MirsadTypography, shapes = MirsadShapes, content = content)
 }
}
