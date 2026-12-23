package ai.mirsad.ui

import ai.mirsad.ui.motion.LocalShared
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier

/**
 * مكدّس تنقّل بسيط يحفظ حالة كل وجهة (التمرير والحقول) حتى يعود المستخدم إليها،
 * ويُحذف حال الوجهة فقط حين تُغلق بالرجوع.
 */
@Stable
class NavStack internal constructor(initial: List<String>) {
 private val keys = mutableStateListOf<String>().apply { addAll(initial) }
 internal var holder: SaveableStateHolder? = null
 internal var forward = true
  private set

 val current: String get() = keys.last()
 val depth: Int get() = keys.size
 val canPop: Boolean get() = keys.size > 1
 internal fun snapshot(): List<String> = keys.toList()

 fun push(key: String) {
  if (key == current) return
  forward = true
  keys.add(key)
 }

 fun pop(): Boolean {
  if (!canPop) return false
  forward = false
  val gone = keys.removeAt(keys.lastIndex)
  if (gone !in keys) holder?.removeState(gone)
  return true
 }

 /** يعود إلى الجذر، مع الإبقاء على حال الجذر نفسه. */
 fun popToRoot() { while (canPop) pop() }
}

@Composable
fun rememberNavStack(root: String): NavStack = rememberSaveable(
 saver = listSaver(save = { it.snapshot() }, restore = { NavStack(it) }),
) { NavStack(listOf(root)) }

/** يعرض الوجهة الحالية بانتقال يتبع اتجاه القراءة، ويحفظ حال كل وجهة على حدة. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NavHost(stack: NavStack, modifier: Modifier = Modifier, content: @Composable (String) -> Unit) {
 val holder = rememberSaveableStateHolder()
 stack.holder = holder
 val reduce = LocalMirsad.current.reduceMotion
 SharedTransitionLayout(modifier) { AnimatedContent(
  targetState = stack.current,
  transitionSpec = {
   if (reduce) fadeIn(tween(90)) togetherWith fadeOut(tween(90))
   else {
    val dir = if (stack.forward) SlideDirection.Start else SlideDirection.End
    (slideIntoContainer(dir, tween(320, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(220)) + scaleIn(tween(320), initialScale = 0.985f)) togetherWith
     (slideOutOfContainer(dir, tween(320, easing = FastOutSlowInEasing)) { it / 8 } + fadeOut(tween(160)))
   }
  },
  label = "nav",
 ) { key ->
  CompositionLocalProvider(LocalShared provides (this@SharedTransitionLayout to this@AnimatedContent)) {
   holder.SaveableStateProvider(key) { ai.mirsad.ui.motion.ProvideStagger(key) { content(key) } }
  }
 } }
}
