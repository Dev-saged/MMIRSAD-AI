package ai.mirsad

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
 @Volatile private var ready = false

 private val graph get() = (application as MirsadApp).graph

 // الميكروفون يُغلق عند مغادرة التطبيق، أما كلامه فيكمل لأن المهمة تعمل في تطبيق آخر
 override fun onStop() { graph.voice.cancel(); super.onStop() }

 override fun onResume() { super.onResume(); WakeService.syncFromForeground(this); ai.mirsad.accessibility.Recorder.finishOnReturn() }

 override fun onCreate(savedInstanceState: Bundle?) {
  installSplashScreen().setKeepOnScreenCondition { !ready }
  super.onCreate(savedInstanceState)
  // الأشرطة شفافة والحزامان يُرسمان في SystemBarsFrame بلون التطبيق
  enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
  if (android.os.Build.VERSION.SDK_INT >= 29) { window.isNavigationBarContrastEnforced = false; window.isStatusBarContrastEnforced = false }
  // تصوير الشاشة مسموح افتراضياً؛ يُمنع فقط إن فعّل المستخدم «حماية الشاشة»
  lifecycleScope.launch {
   graph.settings.settings.collect { st ->
    if (st.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
   }
  }
  setContent { MirsadRoot(this, graph) { ready = true } }
 }
}
