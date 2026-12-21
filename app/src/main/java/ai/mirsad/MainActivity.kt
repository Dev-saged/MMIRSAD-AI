package ai.mirsad

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {
 @Volatile private var ready = false

 private val graph get() = (application as MirsadApp).graph

 override fun onStop() { graph.voice.stopSpeaking(); graph.voice.cancel(); super.onStop() }

 override fun onResume() { super.onResume(); WakeService.syncFromForeground(this); ai.mirsad.accessibility.Recorder.finishOnReturn() }

 override fun onCreate(savedInstanceState: Bundle?) {
  installSplashScreen().setKeepOnScreenCondition { !ready }
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  setContent { MirsadRoot(this, graph) { ready = true } }
 }
}
