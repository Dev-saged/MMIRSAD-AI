package ai.mirsad.memory

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class AiMode { LOCAL, HYBRID, CLOUD }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class LowMemory { AUTO, ON, OFF }

data class AppSettings(
 val onboarded: Boolean = false,
 val arabic: Boolean = true,
 val assistantName: String = "مرصاد",
 val wakePhrase: String = "يا مرصاد",
 val aiMode: AiMode = AiMode.LOCAL,
 val theme: ThemeMode = ThemeMode.SYSTEM,
 val speechLocale: String = "ar-PS",
 val ttsRate: Float = 1f,
 val ttsPitch: Float = 1f,
 val historyEnabled: Boolean = true,
 val retentionDays: Int = 30,
 val disabledMemory: Set<String> = emptySet(),
 val lowMemory: LowMemory = LowMemory.AUTO,
 val wifiOnlyDownloads: Boolean = true,
 val reduceMotion: Boolean = false,
 val dryRunFirst: Boolean = true,
 val wakeEnabled: Boolean = false,
 val voiceLog: Boolean = false,
 val localModel: String = "",
 val shareScreenWithCloud: Boolean = false,
 val migrated: Boolean = false,
 val sttEngine: String = "auto",
 val ttsVoice: String = "",
 val wakeSensitivity: Float = 0.72f,
 val onlineVoice: Boolean = false,
 val trustAll: Boolean = false,
 val voiceEngine: String = "auto",
 val neuralVoice: String = "Charon",
 val voiceTone: String = "warm",
 val secureScreen: Boolean = false,
 val learnInBackground: Boolean = true,
 /** هياكل اسم المساعد كما يكتبها Whisper من صوت صاحبه. */
 val wakeLearned: Set<String> = emptySet(),
 /** المزود السحابي يراجع ما يقرره النموذج المحلي في «هجين». */
 val cloudReview: Boolean = true,
 /** معالج الرسوميات للنموذج المحلي حين تثبت التجربة أنه أسرع. */
 val gpu: Boolean = true,
 /** يفتح التطبيق المطلوب وصاحبه ما زال يكمل جملته. */
 val earlyStart: Boolean = true,
 /** يقبل أوامر من تطبيقات أخرى برمز سري. */
 val outside: Boolean = false,
 /** تطبيق المراسلة الذي اختاره حين سُئل، فلا يُسأل عنه كل مرة. */
 val chatApp: String = "",
 /** مرصاد متوقف: لا يسمع ندائه ولا ينفذ شيئاً وحده حتى يشغّله صاحبه. */
 val asleep: Boolean = false,
 /** المحادثة اللحظية السحابية هي الأساس متى وُجد مفتاح لها؛ المحلي احتياط. */
 val liveVoice: Boolean = true,
 /** صوت المحادثة اللحظية؛ فارغ = صوت المزود الافتراضي. */
 val liveVoiceName: String = "",
 /** رأى شاشة ربط المفتاح مرة، فلا تُفرض عليه ثانية. */
 val liveIntroSeen: Boolean = false,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsStore(context: Context) {
 private val store = context.applicationContext.settingsStore

 private object K {
  val onboarded = booleanPreferencesKey("onboarded")
  val arabic = booleanPreferencesKey("arabic")
  val name = stringPreferencesKey("assistant_name")
  val wake = stringPreferencesKey("wake_phrase")
  val mode = stringPreferencesKey("ai_mode")
  val theme = stringPreferencesKey("theme")
  val locale = stringPreferencesKey("speech_locale")
  val rate = floatPreferencesKey("tts_rate")
  val pitch = floatPreferencesKey("tts_pitch")
  val history = booleanPreferencesKey("history_enabled")
  val retention = intPreferencesKey("retention_days")
  val disabled = stringSetPreferencesKey("memory_disabled")
  val low = stringPreferencesKey("low_memory")
  val wifi = booleanPreferencesKey("wifi_only")
  val motion = booleanPreferencesKey("reduce_motion")
  val dry = booleanPreferencesKey("dry_run_first")
  val wakeOn = booleanPreferencesKey("wake_enabled")
  val voiceLog = booleanPreferencesKey("voice_log")
  val localModel = stringPreferencesKey("local_model")
  val shareScreen = booleanPreferencesKey("share_screen_cloud")
  val migrated = booleanPreferencesKey("migrated_v02")
  val stt = stringPreferencesKey("stt_engine")
  val ttsVoice = stringPreferencesKey("tts_voice")
  val wakeSens = floatPreferencesKey("wake_sensitivity")
  val onlineVoice = booleanPreferencesKey("online_voice")
  val trustAll = booleanPreferencesKey("trust_all")
  val voiceEngine = stringPreferencesKey("voice_engine")
  val neuralVoice = stringPreferencesKey("neural_voice")
  val voiceTone = stringPreferencesKey("voice_tone")
  val secureScreen = booleanPreferencesKey("secure_screen")
  val learn = booleanPreferencesKey("learn_background")
  val gpu = booleanPreferencesKey("local_gpu")
  val early = booleanPreferencesKey("early_start")
  val outside = booleanPreferencesKey("outside_commands")
  val chatApp = stringPreferencesKey("chat_app")
  val asleep = booleanPreferencesKey("asleep")
  val liveVoice = booleanPreferencesKey("live_voice")
  val liveVoiceName = stringPreferencesKey("live_voice_name")
  val liveIntroSeen = booleanPreferencesKey("live_intro_seen")
  val cloudReview = booleanPreferencesKey("cloud_review")
  val wakeLearned = androidx.datastore.preferences.core.stringSetPreferencesKey("wake_learned")
 }

 private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
  this[key]?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

 private fun read(p: Preferences): AppSettings {
  val d = AppSettings()
  return AppSettings(
   onboarded = p[K.onboarded] ?: false,
   arabic = p[K.arabic] ?: d.arabic,
   assistantName = p[K.name] ?: d.assistantName,
   wakePhrase = p[K.wake] ?: d.wakePhrase,
   aiMode = p.enum(K.mode, d.aiMode),
   theme = p.enum(K.theme, d.theme),
   speechLocale = p[K.locale] ?: d.speechLocale,
   ttsRate = p[K.rate] ?: d.ttsRate,
   ttsPitch = p[K.pitch] ?: d.ttsPitch,
   historyEnabled = p[K.history] ?: d.historyEnabled,
   retentionDays = p[K.retention] ?: d.retentionDays,
   disabledMemory = p[K.disabled] ?: d.disabledMemory,
   lowMemory = p.enum(K.low, d.lowMemory),
   wifiOnlyDownloads = p[K.wifi] ?: d.wifiOnlyDownloads,
   reduceMotion = p[K.motion] ?: d.reduceMotion,
   dryRunFirst = p[K.dry] ?: d.dryRunFirst,
   wakeEnabled = p[K.wakeOn] ?: d.wakeEnabled,
   voiceLog = p[K.voiceLog] ?: d.voiceLog,
   localModel = p[K.localModel] ?: d.localModel,
   shareScreenWithCloud = p[K.shareScreen] ?: d.shareScreenWithCloud,
   migrated = p[K.migrated] ?: d.migrated,
   sttEngine = p[K.stt] ?: d.sttEngine,
   ttsVoice = p[K.ttsVoice] ?: d.ttsVoice,
   wakeSensitivity = p[K.wakeSens] ?: d.wakeSensitivity,
   onlineVoice = p[K.onlineVoice] ?: d.onlineVoice,
   trustAll = p[K.trustAll] ?: d.trustAll,
   cloudReview = p[K.cloudReview] ?: d.cloudReview, gpu = p[K.gpu] ?: d.gpu, earlyStart = p[K.early] ?: d.earlyStart, outside = p[K.outside] ?: d.outside, chatApp = p[K.chatApp] ?: d.chatApp, asleep = p[K.asleep] ?: d.asleep, liveVoice = p[K.liveVoice] ?: d.liveVoice, liveVoiceName = p[K.liveVoiceName] ?: d.liveVoiceName, liveIntroSeen = p[K.liveIntroSeen] ?: d.liveIntroSeen,
   voiceEngine = p[K.voiceEngine] ?: d.voiceEngine, neuralVoice = p[K.neuralVoice] ?: d.neuralVoice, voiceTone = p[K.voiceTone] ?: d.voiceTone, secureScreen = p[K.secureScreen] ?: d.secureScreen, learnInBackground = p[K.learn] ?: d.learnInBackground, wakeLearned = p[K.wakeLearned] ?: d.wakeLearned,
  )
 }

 val settings: Flow<AppSettings> = store.data.map { read(it) }

 suspend fun update(change: (AppSettings) -> AppSettings) {
  store.edit { p ->
   val cur = read(p)
   val n = SettingsRules.sanitize(change(cur))
   p[K.onboarded] = n.onboarded; p[K.arabic] = n.arabic; p[K.name] = n.assistantName; p[K.wake] = n.wakePhrase
   p[K.mode] = n.aiMode.name; p[K.theme] = n.theme.name; p[K.locale] = n.speechLocale
   p[K.rate] = n.ttsRate; p[K.pitch] = n.ttsPitch; p[K.history] = n.historyEnabled
   p[K.retention] = n.retentionDays; p[K.disabled] = n.disabledMemory; p[K.low] = n.lowMemory.name
   p[K.wifi] = n.wifiOnlyDownloads; p[K.motion] = n.reduceMotion; p[K.dry] = n.dryRunFirst
   p[K.wakeOn] = n.wakeEnabled; p[K.voiceLog] = n.voiceLog
   p[K.localModel] = n.localModel; p[K.shareScreen] = n.shareScreenWithCloud; p[K.migrated] = n.migrated
   p[K.stt] = n.sttEngine; p[K.ttsVoice] = n.ttsVoice; p[K.wakeSens] = n.wakeSensitivity; p[K.onlineVoice] = n.onlineVoice; p[K.trustAll] = n.trustAll
   p[K.voiceEngine] = n.voiceEngine; p[K.neuralVoice] = n.neuralVoice; p[K.voiceTone] = n.voiceTone; p[K.secureScreen] = n.secureScreen; p[K.learn] = n.learnInBackground; p[K.wakeLearned] = n.wakeLearned; p[K.cloudReview] = n.cloudReview; p[K.gpu] = n.gpu; p[K.early] = n.earlyStart; p[K.outside] = n.outside; p[K.chatApp] = n.chatApp; p[K.asleep] = n.asleep; p[K.liveVoice] = n.liveVoice; p[K.liveVoiceName] = n.liveVoiceName; p[K.liveIntroSeen] = n.liveIntroSeen
  }
 }
}

/** حدود القيم المسموحة؛ تُطبق قبل كل حفظ. */
object SettingsRules {
 val sttEngines = listOf("auto", "whisper", "android", "online")
 val speechLocales = listOf("ar-PS", "ar-SA", "ar-EG", "ar-JO", "ar-AE", "ar-MA", "en-US", "en-GB")
 fun sanitize(s: AppSettings): AppSettings {
  val name = ai.mirsad.common.TextSafety.clean(s.assistantName, 30).ifBlank { "مرصاد" }
  val wake = ai.mirsad.common.TextSafety.clean(s.wakePhrase, 40).ifBlank { "يا $name" }
  return s.copy(
   assistantName = name,
   wakePhrase = wake,
   speechLocale = s.speechLocale.takeIf { it in speechLocales } ?: speechLocales.first(),
   ttsRate = s.ttsRate.coerceIn(0.5f, 2f),
   ttsPitch = s.ttsPitch.coerceIn(0.5f, 2f),
   retentionDays = s.retentionDays.coerceIn(1, 365),
   sttEngine = s.sttEngine.takeIf { it in sttEngines } ?: "auto",
   ttsVoice = ai.mirsad.common.TextSafety.clean(s.ttsVoice, 120),
   wakeSensitivity = s.wakeSensitivity.coerceIn(0.55f, 0.9f),
  )
 }
}
