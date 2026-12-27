package ai.mirsad.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView

/**
 * حدود النظام: لا يُرسم شيء تحت شريط الحالة ولا تحت أزرار التنقل.
 * لكل شريط حزام صلب، والمحتوى يستهلك الهوامش مرة واحدة فلا تتضاعف في الصفحات والأوراق ولوحة المفاتيح.
 */
@Composable
fun SystemBarsFrame(content: @Composable () -> Unit) {
 val dark = LocalMirsad.current.dark
 val view = LocalView.current
 val bottom = MaterialTheme.colorScheme.surface
 if (!view.isInEditMode) SideEffect {
  (view.context as? Activity)?.window?.let { w ->
   // الحزام العلوي غامق دائماً فأيقوناته فاتحة؛ السفلي بلون سطح التطبيق فأيقوناته تتبع الوضع
   if (android.os.Build.VERSION.SDK_INT >= 30) w.insetsController?.setSystemBarsAppearance(
    if (dark) 0 else android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
    android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
   else @Suppress("DEPRECATION") w.decorView.run {
    val clear = systemUiVisibility and (android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).inv()
    systemUiVisibility = if (dark) clear else clear or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
   }
  }
 }
 val top = WindowInsets.statusBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
 val sides = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)
 Column(Modifier.fillMaxSize().background(bottom)) {
  Spacer(Modifier.fillMaxWidth().background(BrandConfig.BarsDark).windowInsetsTopHeight(top))
  Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(sides).consumeWindowInsets(top).consumeWindowInsets(WindowInsets.navigationBars)) { content() }
  Spacer(Modifier.fillMaxWidth().background(bottom).windowInsetsBottomHeight(WindowInsets.navigationBars))
 }
}
