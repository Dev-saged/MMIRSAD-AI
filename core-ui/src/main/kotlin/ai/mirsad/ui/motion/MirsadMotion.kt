package ai.mirsad.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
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
    if (index == null) this else this.staggeredEntrance(index, enabled = !ai.mirsad.ui.LocalMirsad.current.reduceMotion)
}

/** تغيّر الحجم بنعومة، ويثبت فوراً مع «إزالة الحركات» في النظام أو تقليل الحركة داخل التطبيق. */
fun Modifier.smoothSize(): Modifier = composed {
    val motion = rememberMotionEnabled() && !ai.mirsad.ui.LocalMirsad.current.reduceMotion
    if (motion) Modifier.animateContentSize() else Modifier
}

/** يبدّل المحتوى بتلاشٍ وصعود خفيف؛ وفوراً مع تقليل الحركة. */
@Composable
fun <T> Swap(value: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    if (ai.mirsad.ui.LocalMirsad.current.reduceMotion) androidx.compose.foundation.layout.Box(modifier) { content(value) }
    else AnimatedContent(value, modifier, transitionSpec = {
        (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(260)) { it / 4 }) togetherWith (fadeOut(tween(120)) + slideOutVertically(tween(180)) { -it / 4 })
    }, label = "swap") { content(it) }
}

/** يظهر ويختفي بتمدد؛ وفوراً مع تقليل الحركة. */
@Composable
fun Reveal(visible: Boolean, modifier: Modifier = Modifier, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val still = ai.mirsad.ui.LocalMirsad.current.reduceMotion
    AnimatedVisibility(visible, modifier, if (still) EnterTransition.None else fadeIn() + expandVertically(), if (still) ExitTransition.None else fadeOut() + shrinkVertically(), label = "reveal", content = content)
}

/** لون يتحول بنعومة حين تتغير الحالة؛ وفوراً مع تقليل الحركة. */
@Composable
fun softColor(target: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color {
    val motion = rememberMotionEnabled() && !ai.mirsad.ui.LocalMirsad.current.reduceMotion
    val color by androidx.compose.animation.animateColorAsState(target, if (motion) tween(260) else androidx.compose.animation.core.snap(), label = "softColor")
    return color
}

/** يظهر حين توجد قيمة ويختفي بها، فلا يفرغ محتواه قبل أن ينتهي الاختفاء. */
@Composable
fun <T : Any> RevealOf(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    Reveal(value != null, modifier) { (last[0] as T?)?.let { content(it) } }
}

/** صف في قائمة طويلة: يدخل متتابعاً مع فتح الشاشة، ثم ينزلق إن تغيّر مكانه. */
@Composable
fun LazyItemScope.row(): Modifier = placed().entrance()

/** عنصر قائمة ينزلق لمكانه الجديد؛ ويثبت مع تقليل الحركة. */
@Composable
fun LazyItemScope.placed(): Modifier = if (ai.mirsad.ui.LocalMirsad.current.reduceMotion) Modifier else Modifier.animateItem()

@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalShared = staticCompositionLocalOf<Pair<SharedTransitionScope, AnimatedVisibilityScope>?> { null }

/** البطاقة نفسها تكبر لتصبح صفحة تفاصيلها؛ المفتاح نفسه على البطاقة وعلى رأس التفاصيل. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.hero(key: String): Modifier {
    val (shared, visibility) = LocalShared.current ?: return this
    if (ai.mirsad.ui.LocalMirsad.current.reduceMotion) return this
    return with(shared) { this@hero.sharedBounds(rememberSharedContentState(key), visibility) }
}
