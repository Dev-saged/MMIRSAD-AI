package ai.mirsad.ui.motion

import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

/** ساعة دخول لكل وجهة: العناصر التي تظهر في أول لحظاتها تصل متتابعة، وما يظهر بالتمرير لاحقاً يظهر فوراً. */
class StaggerClock {
    private val start = System.nanoTime()
    private var count = 0
    fun next(): Int? = if ((System.nanoTime() - start) / 1_000_000 < 900) count++ else null
}

val LocalStagger = androidx.compose.runtime.staticCompositionLocalOf<StaggerClock?> { null }

/** يمنح الوجهة ساعة دخول جديدة، فتتتابع بطاقاتها عند فتحها. */
@androidx.compose.runtime.Composable
fun ProvideStagger(key: Any?, content: @androidx.compose.runtime.Composable () -> Unit) {
    val clock = remember(key) { StaggerClock() }
    androidx.compose.runtime.CompositionLocalProvider(LocalStagger provides clock, content = content)
}

/** دخول متتابع تلقائي للمكونات المشتركة؛ يحترم إزالة الحركات عبر staggeredEntrance. */
fun Modifier.entrance(): Modifier = composed {
    val clock = LocalStagger.current
    val index = remember { clock?.next() }
    if (index == null) this else this.staggeredEntrance(index)
}

/** تغيّر الحجم بنعومة، ويثبت فوراً مع «إزالة الحركات» في النظام أو تقليل الحركة داخل التطبيق. */
fun androidx.compose.ui.Modifier.smoothSize(): androidx.compose.ui.Modifier = androidx.compose.ui.composed {
    val motion = rememberMotionEnabled() && !ai.mirsad.ui.LocalMirsad.current.reduceMotion
    if (motion) this.then(androidx.compose.ui.Modifier.animateContentSize()) else this
}
