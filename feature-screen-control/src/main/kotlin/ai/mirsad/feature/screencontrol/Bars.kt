package ai.mirsad.feature.screencontrol

import android.content.Context
import android.os.Build
import android.view.WindowInsets
import android.view.WindowManager

/** حدود النظام لنوافذ الطبقة فوق التطبيقات: لا تدخل تحت شريط الحالة ولا تحت أزرار التنقل. */
internal object Bars {
 fun top(ctx: Context): Int = insets(ctx)?.first ?: res(ctx, "status_bar_height")
 fun bottom(ctx: Context): Int = insets(ctx)?.second ?: res(ctx, "navigation_bar_height")

 private fun insets(ctx: Context): Pair<Int, Int>? {
  if (Build.VERSION.SDK_INT < 30) return null
  val i = ctx.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.windowInsets ?: return null
  val b = i.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())
  val n = i.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
  return b.top to n.bottom
 }

 @android.annotation.SuppressLint("DiscouragedApi", "InternalInsetsDefinition")
 private fun res(ctx: Context, name: String): Int {
  val id = ctx.resources.getIdentifier(name, "dimen", "android")
  return if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
 }
}
