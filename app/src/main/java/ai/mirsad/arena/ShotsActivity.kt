package ai.mirsad.arena

import ai.mirsad.agent.Achievement
import ai.mirsad.agent.JournalEntry
import ai.mirsad.agent.ShiftLibrary
import ai.mirsad.agent.ShiftPlan
import ai.mirsad.agent.ShiftTask
import ai.mirsad.agent.TaskCategory
import ai.mirsad.feature.home.HomeActions
import ai.mirsad.feature.home.HomeScreen
import ai.mirsad.feature.home.HomeUiState
import ai.mirsad.feature.home.StatusRow
import ai.mirsad.feature.home.TalkActions
import ai.mirsad.feature.home.TalkBubble
import ai.mirsad.feature.home.TalkScreen
import ai.mirsad.feature.home.TalkUi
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import ai.mirsad.ui.MascotMood
import ai.mirsad.ui.MirsadIcons
import ai.mirsad.ui.MirsadTheme
import ai.mirsad.ui.Tone
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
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
  enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
  if (android.os.Build.VERSION.SDK_INT >= 29) { window.isNavigationBarContrastEnforced = false; window.isStatusBarContrastEnforced = false }
  val screen = intent.getStringExtra("screen") ?: "home"
  val scale = intent.getIntExtra("scale", 100) / 100f
  val light = intent.getStringExtra("theme") == "light"
  val s = AppSettings(onboarded = true, liveIntroSeen = true, aiMode = ai.mirsad.memory.AiMode.HYBRID)
  val now = System.currentTimeMillis()
  setContent {
   val d = LocalDensity.current
   CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
    // الشاشة الفاتحة ترسم أحزمتها بلونها، فالحزام السفلي بلون سطحها
    MirsadTheme(arabic = true, dark = if (light || screen == "livekey") false else null) {
     ai.mirsad.ui.SystemBarsFrame { AuroraBackground { androidx.compose.foundation.layout.Box(Modifier.statusBarsPadding()) {
      when (screen) {
       "settings" -> SettingsScreen(s, {}, {}, {}, version = "1.20.0", voiceLine = "سليم · دافئ", wakeLine = "يسمع الآن", wakeLive = true,
        brainLine = "Gemini يعمل", updateLine = "أنت على آخر إصدار")
       "voice" -> VoiceScreen(
        VoiceUiState(s, listOf(EngineRow("whisper", "Whisper", "على الجهاز", true, true)), "whisper", true, 0f, false, null, true, true, wakeStatus = "يسمعك", wakeHeard = "مرصاد افتح يوتيوب", offline = ai.mirsad.LocalVoice.voices.map { ai.mirsad.feature.voice.OfflineRow(it.id, it.male, it.ar, it.traitAr, true) }, speaker = "natural-salim"),
        VoiceActions({}, {}, {}, {}, {}, {}, {}))
       "talk" -> TalkScreen(
        TalkUi(listOf(TalkBubble("1", true, "انا تعبان شوي من الشغل"), TalkBubble("2", false, "سلامتك. خذلك نص ساعة راحة واشرب إشي بارد، وبعدها بترجع أنشط."), TalkBubble("3", true, "كم 15% من 240؟"), TalkBubble("4", false, "الناتج 36."), TalkBubble("5", true, "طيب ذكرني بعد ربع ساعة أشرب مي"), TalkBubble("6", false, "بدأ المؤقت: 15 دقيقة.")),
         null, false, false, false, false, "", "على هاتفك · بلا إنترنت", true, null, emptyList(), saved = "العمل: مبرمج، يحب: القهوة"), TalkActions({}, {}, {}, {}, {}, {}, {}))
       "live" -> TalkScreen(
        TalkUi(listOf(TalkBubble("1", true, "ليش السما زرقا؟")), "لأن ضوء الشمس يتشتت في الهواء، والأزرق أكثر لون يتشتت فيوصل لعينك من كل جهة.", false, true, false, true, "", "على هاتفك · بلا إنترنت", true, null, emptyList()), TalkActions({}, {}, {}, {}, {}, {}, {}))
       "auto", "auto-new" -> ai.mirsad.feature.mission.AutoScreen(
        ai.mirsad.feature.mission.AutoView(if (screen == "auto-new") emptyList() else listOf(
         "كل يوم الساعة 11 بالليل حط الهاتف على الصامت" to "حوّلت الهاتف إلى الاهتزاز.", "كل جمعة الساعة 10 افتح يوتيوب ودور على تلاوة" to "", "لما أشبك الشاحن طفي البلوتوث" to "أطفأت البلوتوث.",
         "لما توصل رسالة من أحمد على الواتساب رد عليه وقله أنا بالاجتماع بحكيك بعدين" to "", "لما توصل رسالة من أم محمد رد عليها" to "").mapIndexedNotNull { i, (said, last) -> ai.mirsad.agent.Auto.parse(said, "$i")?.copy(lastResult = last, on = i != 2) }, screen == "auto", false, ""),
        ai.mirsad.feature.mission.AutoActions({}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}))
       "assist" -> ai.mirsad.AssistSheet(ai.mirsad.ui.OrbState.LISTENING, "أسمعك", "ابعث لأحمد وقله أنا جاي", { 0f }, {}, {}) { ai.mirsad.feature.home.QuestionCard("على أي تطبيق؟", listOf("واتساب", "تيليجرام", "الرسائل"), onDismiss = {}) {} }
       "hold" -> androidx.compose.foundation.layout.Column(Modifier.statusBarsPadding().padding(androidx.compose.ui.unit.Dp(20f)), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(androidx.compose.ui.unit.Dp(24f))) {
        ai.mirsad.feature.screencontrol.HoldView(ai.mirsad.feature.screencontrol.HoldCard("يرسل إلى أحمد على واتساب", "أنا جاي، بوصل خلال عشر دقائق", 2_100, 3_000)) {}
        ai.mirsad.feature.home.QuestionCard("ماذا أكتب له؟", emptyList(), onDismiss = {}) {} }
       "thinking" -> ai.mirsad.feature.settings.SettingsSubPage(ai.mirsad.feature.settings.SettingsPage.AI_PRIVACY, s, {}, {}) {}
       "memory" -> ai.mirsad.feature.memory.MemoryScreen(
        ai.mirsad.feature.memory.MemoryUiState(listOf(
         ai.mirsad.memory.MemoryItem(1, ai.mirsad.memory.MemoryType.PREFERENCE, "يحب", "القهوة، كرة القدم", "talk", now, now, null, 3, "planning: اطلب قهوة", true),
         ai.mirsad.memory.MemoryItem(2, ai.mirsad.memory.MemoryType.FACT, "العمل", "مبرمج تطبيقات", "talk", now, now, null, 0, null, false)), emptySet(), emptyList(), false, 0, null, null, true),
        ai.mirsad.feature.memory.MemoryActions({}, {}, { _, _, _, _ -> }, { _, _ -> }, {}, { _, _ -> }, {}, {}, { _, _, _ -> }, {}, {}, { _, _ -> }, {}))
       "livekey" -> MirsadTheme(arabic = true, dark = false) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) {
        ai.mirsad.feature.providers.LiveKeyScreen(ai.mirsad.feature.providers.LiveKeyState(ai.mirsad.ai.ProviderKind.GEMINI, false, "جاهز! صوت مرصاد الحي يعمل — مفتاحان يعملان معاً.", true, mapOf(ai.mirsad.ai.ProviderKind.GEMINI to 2)),
         null, {}, {}, { _, _ -> }, {}, {})
       } }
       "connect" -> ai.mirsad.feature.providers.QuickConnectScreen(
        ai.mirsad.feature.providers.QuickState(ai.mirsad.ai.FreeProviders.all.first().kind, true, "أختبر المفتاح…"), setOf(ai.mirsad.ai.FreeProviders.all.first().kind), null, {}, {}, {}, { _, _ -> }, {})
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
        HomeUiState("مرصاد", MascotMood.IDLE, "جاهز", false, false, "", emptyList(), null, false, false, "", listOf(StatusRow("العقل", "هجين · معاينة أولاً", MirsadIcons.Chip, Tone.INFO) {}), null,
         listOf("افتح يوتيوب", "شو أنجزت اليوم؟", "اقرأ آخر الرسائل"), wakeText = "يسمعك وأنت تناديه", wakeLive = true),
        HomeActions({}, {}, {}, {}, {}, {}, {}, {}, missionLive = "الوردية · رسائل إنستغرام"))
      }
      LaunchedEffect(screen, scale) {
       Log.i("MIRSAD_SHOT", "ready $screen $scale")
       // دليل أن التشكيل يعمل داخل نسخة الإصدار بعد التصغير
       if (screen == "voice") Log.i("MIRSAD_SHOT", "tashkeel " + runCatching { ai.mirsad.voice.Tashkeel(assets.open("tashkeel.bin")).diacritize("أنهيت كل المهام.").count { it in ai.mirsad.voice.Tashkeel.MARKS } }.getOrDefault(0))
      }
     } } }
    }
   }
  }
 }
}
