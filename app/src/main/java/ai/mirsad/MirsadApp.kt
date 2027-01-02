package ai.mirsad

import kotlinx.coroutines.withContext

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
 val providers by lazy { ai.mirsad.memory.ProviderStore(db.providers(), SecretBox(Keys.PROVIDERS).asSealer()) }
 val models by lazy { ai.mirsad.models.ModelStore(app, db.models()) }
 val engine by lazy { ai.mirsad.models.LocalEngine(app, scope) }
 val chat by lazy { ai.mirsad.ai.ChatClient() }
 val tester by lazy { ai.mirsad.ai.ProviderTester(chat) }
 val planner by lazy { PlanningService(this) }
 val voice by lazy { VoiceHub(app, scope) { this } }
 val updater by lazy { Updater(app) }
 val vision by lazy { VisionReader(app) }
 val mcp by lazy { McpRegistry(app, SecretBox(Keys.MCP).asSealer()) }
 val missions by lazy { MissionController(app, this) }
 val brains by lazy { Brains(this) }
 val payments by lazy { PayStore(app) }
 val templates by lazy { TemplateController(app, this) }
 val atlas by lazy { AtlasHub(app, scope) { this } }
 val shifts by lazy { ShiftController(app, this) }
 val quick by lazy { QuickActions(app, this) }
 val talk by lazy { TalkHub(app, this) }
 val keeper by lazy { Keeper(this) }
 val hold by lazy { SendHold(app, this) }
 val files by lazy { FilesHub(app) }
 val notes by lazy { NotesHub(app, this) }
 val auto by lazy { AutoHub(app, this) }
 val desk by lazy { Desk(this) }
 val live by lazy { Live(this) }
 val skills by lazy { ai.mirsad.memory.SkillRepository(db.skills(), SecretBox(Keys.SKILLS).asSealer()) }

 /** زر الإيقاف وكلمة «توقف» يوقفان كل شيء: الكلام والرد والمهمة والقالب. */
 /** يوقف مرصاد كله أو يشغّله: الاستماع للنداء والأوامر التلقائية وأوامر التطبيقات الأخرى. */
 suspend fun sleep(on: Boolean) {
  settings.update { it.copy(asleep = on) }
  if (on) withContext(Dispatchers.Main) { stopAll("asleep"); voice.cancel(); app.stopService(android.content.Intent(app, WakeService::class.java)) }
  else withContext(Dispatchers.Main) { WakeService.syncFromForeground(app) }
  runCatching { android.service.quicksettings.TileService.requestListeningState(app, android.content.ComponentName(app, SleepTile::class.java)) }
 }

 fun stopAll(reason: String) { hold.cancel(); desk.stop(); voice.stopSpeaking(); agent.stop(reason); if (templates.active) templates.stop() }

 fun applyRetention() = scope.launch {
  runCatching { history.applyRetention(settings.settings.first().retentionDays) }
 }
}

class MirsadApp : Application() {
 override fun onTrimMemory(level: Int) {
  super.onTrimMemory(level)
  // UI_HIDDEN ليس ضغط ذاكرة: مرصاد يغيب عن الشاشة كلما فتح تطبيقاً لينفذ مهمة، والنموذج يلزمه في الخطوة التالية
  if (level < TRIM_MEMORY_RUNNING_LOW || level == TRIM_MEMORY_UI_HIDDEN) return
  if (!graph.templates.active) graph.engine.onMemoryPressure()
  graph.voice.local.release(); graph.vision.release()
 }

 private fun processName(): String = getProcessName()

 lateinit var graph: AppGraph
  private set

 override fun onCreate() {
  super.onCreate()
  graph = AppGraph(this)
  // عملية تجربة معالج الرسوميات لا تلمس بيانات التطبيق ولا تبدأ مهامه
  if (processName().endsWith(ai.mirsad.models.GpuProbeService.PROCESS)) return
  graph.engine.gpuStore.checkLastCrash()
  graph.applyRetention()
  TeachSession.install(this)
  graph.atlas.start()
  graph.shifts.restore()
  graph.auto.start()
  graph.updater.cleanup()
  // ملفات espeak لم يعد «كريم» يقرؤها، وهي باقية عند من نزّله قبل 1.19
  graph.scope.launch(Dispatchers.IO) { runCatching { java.io.File(ai.mirsad.models.ModelFiles.dir(this@MirsadApp, LocalVoice.ID), "espeak-ng-data").deleteRecursively() } }
  graph.updater.observe(graph.scope)
  // صوت الردود القصيرة المتكررة يُحضَّر بعد الإقلاع بقليل كي تخرج فوراً
  graph.scope.launch(Dispatchers.Default) { kotlinx.coroutines.delay(20_000); val s = graph.settings.settings.first(); runCatching { graph.voice.warm(ai.mirsad.agent.QuickTalk.common(s.arabic, s.assistantName), s) } }
  graph.scope.launch { runCatching { if (!graph.settings.settings.first().migrated) { LegacyMigration.run(this@MirsadApp, graph); graph.settings.update { it.copy(migrated = true) } } } }
  graph.scope.launch { runCatching { LegacyMigration.skills(this@MirsadApp, graph) } }
 }
}
