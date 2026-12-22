package ai.mirsad.arena

import ai.mirsad.agent.Achievement
import ai.mirsad.agent.JournalEntry
import ai.mirsad.agent.ShiftLibrary
import ai.mirsad.agent.ShiftPlan
import ai.mirsad.agent.ShiftTask
import ai.mirsad.agent.TaskCategory
import ai.mirsad.feature.home.Chip
import ai.mirsad.feature.home.HomeActions
import ai.mirsad.feature.home.HomeScreen
import ai.mirsad.feature.home.HomeUiState
import ai.mirsad.feature.mission.ReadyItem
import ai.mirsad.feature.mission.ShiftActions
import ai.mirsad.feature.mission.ShiftScreen
import ai.mirsad.feature.mission.ShiftView
import ai.mirsad.feature.models.DeviceMemory
import ai.mirsad.feature.models.ModelsScreen
import ai.mirsad.feature.settings.SettingsScreen
import ai.mirsad.feature.voice.EngineRow
import ai.mirsad.feature.voice.VoiceActions
import ai.mirsad.feature.voice.VoiceScreen
import ai.mirsad.feature.voice.VoiceUiState
import ai.mirsad.memory.AppSettings
import ai.mirsad.models.EngineStatus
import ai.mirsad.models.ModelCatalog
import ai.mirsad.models.ModelState
import ai.mirsad.models.ModelStatus
import ai.mirsad.ui.AuroraBackground
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.MirsadTheme
import ai.mirsad.ui.Tone
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * لقطات التوافق: تعرض الشاشات الرئيسية ببيانات واقعية وحجم خط محدد، ليصورها اختبار المحاكي على
 * الخط العادي والكبير والأكبر. غير مُصدَّرة: لا تُفتح إلا من adb على المحاكي.
 */
class ShotsActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  val screen = intent.getStringExtra("screen") ?: "home"
  val scale = intent.getIntExtra("scale", 100) / 100f
  val s = AppSettings(onboarded = true)
  val now = System.currentTimeMillis()
  setContent {
   val d = LocalDensity.current
   CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
    MirsadTheme(arabic = true) {
     AuroraBackground { androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) {
      when (screen) {
       "settings" -> SettingsScreen(s, {}, {}, {}, version = "1.14.1", voiceLine = "صوت «كريم» · سرعة 1.0", wakeLine = "يسمعك وأنت تناديه", wakeLive = true,
        brainLine = "هجين · Gemini يعمل", updateLine = "أنت على آخر إصدار", storageLine = "النماذج تشغل 2.4 GB")
       "voice" -> VoiceScreen(
        VoiceUiState(s, listOf(EngineRow("whisper", "Whisper", "على الجهاز", true, true)), "whisper", true, 0f, false, null, true, true, wakeStatus = "يسمعك", wakeHeard = "مرصاد افتح يوتيوب", kareemReady = true),
        VoiceActions({}, {}, {}, {}, {}, {}, {}, {}))
       "models" -> ModelsScreen(
        ModelCatalog.models.take(6).mapIndexed { i, m -> ModelStatus(m, when (i) { 0 -> ModelState.READY; 1 -> ModelState.DOWNLOADING; 2 -> ModelState.QUEUED; else -> ModelState.NOT_DOWNLOADED }, if (i in 1..2) m.size / 3 else 0, null) },
        ModelCatalog.models.firstOrNull()?.id, EngineStatus(), DeviceMemory(8192, 3500, false), false, null,
        {}, {}, {}, {}, {}, {}, {}, {}, used = 2_600_000_000, leftovers = 120_000_000)
       "shift" -> ShiftScreen(
        ShiftView(ShiftPlan("main", "ورديتي", tasks = ShiftLibrary.all.take(2).map { ShiftTask(it.template.id, it.category, it.minutes) }), true, true, false,
         "رسائل إنستغرام", "يرد على محادثة سارة", listOf(Achievement(now - 600_000, TaskCategory.MESSAGES, "رسائل إنستغرام: أرسل 6 ردود")), emptyList(), null, ShiftLibrary.all,
         listOf(JournalEntry(now - 900_000, JournalEntry.TASK, "بدأ «رسائل إنستغرام» لمدة 30 دقيقة")), null,
         listOf(ReadyItem("بلا قيود بطارية", "كي لا يوقفه النظام في منتصف الوردية", false) {})),
        ShiftActions({}, {}, {}, {}, {}, { _, _ -> }))
       else -> HomeScreen(
        HomeUiState("مرصاد", MascotMood.IDLE, "جاهز", false, false, "", emptyList(), null, false, false, "", listOf(Chip("هجين", Tone.GOOD), Chip("الوصول مفعّل", Tone.GOOD)), emptyList(), null,
         listOf("افتح يوتيوب", "شو أنجزت اليوم؟", "اقرأ آخر الرسائل"), wakeText = "يسمعك وأنت تناديه", wakeLive = true),
        HomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, missionLive = "الوردية · رسائل إنستغرام · إنجازات 6"))
      }
      LaunchedEffect(screen, scale) { Log.i("MIRSAD_SHOT", "ready $screen $scale") }
     } }
    }
   }
  }
 }
}
