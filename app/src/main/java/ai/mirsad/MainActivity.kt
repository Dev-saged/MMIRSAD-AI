package ai.mirsad

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
 internal val speaker by lazy { Speaker(this) }
 internal val voice by lazy { Voice(this) }
 @Volatile private var ready = false

 override fun onStop() { speaker.stop(); voice.cancel(); super.onStop() }

 override fun onCreate(savedInstanceState: Bundle?) {
  installSplashScreen().setKeepOnScreenCondition { !ready }
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  val graph = (application as MirsadApp).graph
  setContent { MirsadRoot(this, graph) { ready = true } }
 }
}
