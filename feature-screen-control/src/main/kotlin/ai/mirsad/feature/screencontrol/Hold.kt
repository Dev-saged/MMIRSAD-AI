package ai.mirsad.feature.screencontrol

import ai.mirsad.ui.BrandConfig
import ai.mirsad.ui.MirsadTheme
import ai.mirsad.ui.t
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** رسالة على وشك أن تُرسل، والوقت الباقي لإلغائها. */
data class HoldCard(val title: String, val text: String, val leftMs: Long, val totalMs: Long)

/** بطاقة مهلة الإرسال: النص كما سيُرسل، حلقة تفرغ، وزر واحد يلغي. */
@Composable
fun HoldView(c: HoldCard, modifier: Modifier = Modifier, onCancel: () -> Unit) {
 val shape = RoundedCornerShape(24.dp)
 Row(modifier.fillMaxWidth().clip(shape).background(BrandConfig.Ink).border(1.dp, BrandConfig.Lilac.copy(alpha = 0.35f), shape).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
  Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
   Canvas(Modifier.fillMaxSize()) {
    val w = 4.dp.toPx(); val d = size.minDimension - w
    drawArc(BrandConfig.Lilac.copy(alpha = 0.2f), 0f, 360f, false, Offset(w / 2, w / 2), Size(d, d), style = Stroke(w))
    drawArc(BrandConfig.Aqua, -90f, 360f * (c.leftMs.toFloat() / c.totalMs).coerceIn(0f, 1f), false, Offset(w / 2, w / 2), Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
   }
   Text("${(c.leftMs + 999) / 1000}", style = MaterialTheme.typography.titleLarge, color = BrandConfig.Moon)
  }
  Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
   Text(c.title, style = MaterialTheme.typography.titleSmall, color = BrandConfig.Lilac, maxLines = 2, overflow = TextOverflow.Ellipsis)
   Text(c.text, style = MaterialTheme.typography.bodyMedium, color = BrandConfig.Moon, maxLines = 3, overflow = TextOverflow.Ellipsis)
  }
  Button(onClick = onCancel, colors = ButtonDefaults.buttonColors(containerColor = BrandConfig.Moon, contentColor = BrandConfig.Night), modifier = Modifier.heightIn(min = 48.dp)) { Text(t("ألغِ", "Cancel")) }
 }
}

/** يعرض [HoldView] فوق أي تطبيق بنافذة خدمة الوصول، أعلى الشاشة بعيداً عن زر الإرسال. */
class HoldOverlay(private val context: Context, private val arabic: Boolean) {
 private val wm = context.getSystemService(WindowManager::class.java)
 private var view: ComposeView? = null
 private var owner: OverlayOwner? = null
 private val card = mutableStateOf<HoldCard?>(null)

 fun show(c: HoldCard, onCancel: () -> Unit): Boolean = runCatching {
  card.value = c
  if (view != null) return true
  val o = OverlayOwner().also { it.start() }; owner = o
  val v = ComposeView(context).apply {
   setViewTreeLifecycleOwner(o); setViewTreeSavedStateRegistryOwner(o)
   // ui-audit-ok: نافذة طبقة فوق تطبيق آخر، موضعها تحت شريط الحالة عبر Bars
   setContent { MirsadTheme(arabic = arabic, dark = true) { card.value?.let { HoldView(it, Modifier.padding(horizontal = 14.dp), onCancel) } } }
  }
  requireNotNull(wm).addView(v, WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
   .apply { gravity = Gravity.TOP; y = Bars.top(context) + (8 * context.resources.displayMetrics.density).toInt() })
  view = v; true
 }.getOrDefault(false)

 fun hide() { runCatching { view?.let { wm?.removeViewImmediate(it) } }; view = null; owner?.stop(); owner = null }
}
