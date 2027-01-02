package ai.mirsad.ai

import ai.mirsad.common.ErrorCode

/** كيف يُبثّ الصوت للمزود اللحظي: WebRTC لـ OpenAI، WebSocket ثنائي الاتجاه لـ Gemini Live. */
enum class RtTransport { WEBRTC, WEBSOCKET }

/** مزود لحظي يفهم الصوت ويرد صوتاً في اتصال واحد مستمر. */
data class RtKind(
 val kind: ProviderKind,
 val transport: RtTransport,
 val defaultModel: String,
 val voices: List<String>,
 val defaultVoice: String,
) {
 /** عنوان الإشارة للجلسة. النموذج يُمرَّر لأن لكل مزود صيغته. */
 fun signalUrl(model: String): String = when (kind) {
  ProviderKind.OPENAI -> "https://api.openai.com/v1/realtime?model=$model"
  ProviderKind.GEMINI -> "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
  else -> ""
 }
}

/**
 * سجلّ المزودين اللحظيين. فقط من يدعم الصوت الحيّ ثنائي الاتجاه.
 * قوائم النماذج الحية تُجلب من المزود بعد لصق المفتاح؛ هذه الافتراضات للإقلاع فقط.
 */
object Realtime {
 val kinds = listOf(
  RtKind(ProviderKind.OPENAI, RtTransport.WEBRTC, "gpt-realtime",
   listOf("alloy", "ash", "ballad", "coral", "echo", "sage", "shimmer", "verse", "cedar", "marin"), "cedar"),
  RtKind(ProviderKind.GEMINI, RtTransport.WEBSOCKET, "gemini-live-1",
   listOf("Puck", "Charon", "Kore", "Fenrir", "Aoede", "Leda", "Orus", "Zephyr"), "Charon"),
 )

 fun of(kind: ProviderKind): RtKind? = kinds.firstOrNull { it.kind == kind }
 fun supports(kind: ProviderKind) = of(kind) != null

 /** هل نموذج المزود نموذج لحظي (حيّ)؟ يُستخدم لفرز قائمة النماذج المجلوبة. */
 fun isRealtimeModel(kind: ProviderKind, id: String): Boolean {
  val m = FreeProviders.normalize(id).lowercase()
  return when (kind) {
   ProviderKind.OPENAI -> m.contains("realtime")
   ProviderKind.GEMINI -> (m.contains("live") && !m.contains("duplex")) || m.contains("native-audio")
   else -> false
  }
 }
}

/** حالة مزود لحظي عند التخطيط: معرّفه، نوعه، نموذجه، عدد مفاتيحه، وآخر حالة. */
data class RtProviderState(
 val id: String,
 val kind: ProviderKind,
 val model: String,
 val keyCount: Int,
 val enabled: Boolean = true,
 val priority: Int = 0,
 val lastStatus: ConnectionStatus? = null,
)

/** محاولة اتصال واحدة: مزود بعينه ومفتاح بعينه. */
data class RtAttempt(
 val providerId: String,
 val kind: ProviderKind,
 val model: String,
 val keyIndex: Int,
 val transport: RtTransport,
) {
 /** مفتاح التبريد لهذا المفتاح تحديداً، فلا يُعاقَب باقي مفاتيح المزود. */
 val coolId get() = "$providerId#$keyIndex"
}

/** ماذا نفعل بعد فشل محاولة. */
enum class RtRetry {
 /** جرّب المفتاح التالي لنفس المزود: هذا المفتاح نفد أو رُفض. */
 NEXT_KEY,

 /** انتقل للمزود التالي: النموذج أو المزود نفسه لا يعمل. */
 NEXT_PROVIDER,

 /** مشكلة شبكة عابرة: أعد المحاولة نفسها. */
 RETRY,

 /** توقف: لا جدوى (مدخلات غير صالحة أو إلغاء). */
 STOP,
}

/**
 * موجّه المزودين اللحظيين: يرتّب كل محاولات (مزود، مفتاح) بالترتيب الأقوى،
 * فإن نفد مفتاح انتقل لتاليه، وإن سقط مزود انتقل لغيره — كلها تعمل معاً.
 * يتخطى المبرَّد على مستوى المزود وعلى مستوى المفتاح.
 */
object RealtimeRouter {
 /** آخر (مزود، مفتاح) نجح، لعرض «من يعمل الآن». */
 val working = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

 /** كل المحاولات الممكنة بالترتيب: مزود حسب الأولوية ثم الحالة، ومفاتيحه بالترتيب، متخطياً المبرَّد. */
 fun plan(providers: List<RtProviderState>): List<RtAttempt> {
  val ready = providers
   .filter { it.enabled && Realtime.supports(it.kind) && it.keyCount > 0 && !Cooldown.cooling(it.id) }
   .sortedWith(
    compareBy<RtProviderState> { it.lastStatus == ConnectionStatus.ERROR }
     .thenBy { it.priority }
     .thenBy { it.kind.label }
   )
  val out = ArrayList<RtAttempt>()
  for (p in ready) {
   val rt = Realtime.of(p.kind) ?: continue
   val model = p.model.ifBlank { rt.defaultModel }
   for (i in 0 until p.keyCount) {
    val a = RtAttempt(p.id, p.kind, model, i, rt.transport)
    if (!Cooldown.cooling(a.coolId)) out += a
   }
  }
  return out
 }

 /** يصنّف الخطأ ويبرّد ما يلزم، ويقول ماذا بعد. */
 fun classify(a: RtAttempt, error: Throwable?): RtRetry {
  val code = (error as? ProviderException)?.code
  return when (code) {
   ErrorCode.CANCELLED, ErrorCode.INVALID_INPUT -> RtRetry.STOP
   ErrorCode.AUTH -> { Cooldown.hit(a.coolId, 10 * 60_000); RtRetry.NEXT_KEY }   // مفتاح غير صالح: برّده طويلاً
   ErrorCode.QUOTA -> { Cooldown.hit(a.coolId, 60_000); RtRetry.NEXT_KEY }       // نفد حدّ المفتاح: جرّب التالي
   ErrorCode.NOT_FOUND, ErrorCode.UNSUPPORTED, ErrorCode.PERMISSION -> { Cooldown.hit(a.providerId, 5 * 60_000); RtRetry.NEXT_PROVIDER }
   ErrorCode.NETWORK, ErrorCode.TIMEOUT -> RtRetry.RETRY
   else -> RtRetry.NEXT_KEY
  }
 }

 fun succeeded(a: RtAttempt, name: String) { working.value = name }
}

/**
 * مفاتيح الصوت اللحظي: Gemini مجاني من AI Studio، وOpenAI مدفوع. يُتعرّف على المفتاح من الحافظة.
 * Gemini أولاً لأنه مجاني ويدعم العربية بقوة.
 */
object LiveKeys {
 val openAi = FreeProvider(ProviderKind.OPENAI, "https://platform.openai.com/api-keys", Regex("^sk-[0-9A-Za-z_\\-]{20,}$"),
  "صوت لحظي قوي جداً، مدفوع حسب الدقائق.", "Very strong live voice, paid per minute.",
  "gpt-4.1-mini", listOf("gpt-5-mini", "gpt-4.1-mini", "gpt-4o-mini"))
 val all: List<FreeProvider> = listOfNotNull(FreeProviders.of(ProviderKind.GEMINI), openAi)
 fun of(kind: ProviderKind) = all.firstOrNull { it.kind == kind }

 fun detect(clip: String?): Pair<FreeProvider, String>? {
  val k = clip?.trim()?.takeIf { it.length in 20..300 && !it.contains(' ') } ?: return null
  return all.firstOrNull { it.keyPrefix?.matches(k) == true }?.let { it to k }
 }
}
