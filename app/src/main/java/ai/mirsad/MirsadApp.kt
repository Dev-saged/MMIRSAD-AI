package ai.mirsad

import ai.mirsad.database.MirsadDatabase
import ai.mirsad.memory.HistoryRepository
import ai.mirsad.memory.MemoryRepository
import ai.mirsad.memory.SecurityLog
import ai.mirsad.memory.SettingsStore
import ai.mirsad.security.Keys
import ai.mirsad.security.SecretBox
import ai.mirsad.security.asSealer
import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** حاوية الاعتماديات: تُنشأ مرة واحدة وتمرَّر للشاشات صراحةً. */
class AppGraph(val app: Application) {
 val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
 val db: MirsadDatabase by lazy { MirsadDatabase.open(app) }
 val settings = SettingsStore(app)
 val history by lazy { HistoryRepository(db.tasks(), SecretBox(Keys.HISTORY).asSealer(), enabled = { settings.settings.first().historyEnabled }) }
 val memory by lazy { MemoryRepository(db.memories(), SecretBox(Keys.MEMORY).asSealer(), disabled = { settings.settings.first().disabledMemory }) }
 val security by lazy { SecurityLog(db.security()) }
 val agent by lazy { AgentController(app, this) }

 fun applyRetention() = scope.launch {
  runCatching { history.applyRetention(settings.settings.first().retentionDays) }
 }
}

class MirsadApp : Application() {
 lateinit var graph: AppGraph
  private set

 override fun onCreate() {
  super.onCreate()
  graph = AppGraph(this)
  graph.applyRetention()
 }
}
