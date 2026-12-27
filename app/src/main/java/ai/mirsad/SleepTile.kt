package ai.mirsad

import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** زر في لوحة الإعدادات السريعة: يوقف مرصاد كله أو يشغّله من أي شاشة. */
class SleepTile : TileService() {
 private val graph get() = (application as MirsadApp).graph

 override fun onStartListening() { show(runBlocking { graph.settings.settings.first().asleep }) }

 override fun onClick() {
  graph.scope.launch {
   val asleep = !graph.settings.settings.first().asleep
   graph.sleep(asleep)
   show(asleep)
  }
 }

 private fun show(asleep: Boolean) {
  val t = qsTile ?: return
  val ar = java.util.Locale.getDefault().language == "ar"
  t.state = if (asleep) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
  t.label = getString(R.string.app_name)
  if (android.os.Build.VERSION.SDK_INT >= 29) t.subtitle = if (asleep) (if (ar) "متوقف" else "Off") else if (ar) "يعمل" else "On"
  t.icon = Icon.createWithResource(this, R.drawable.ic_notification)
  t.updateTile()
 }
}
