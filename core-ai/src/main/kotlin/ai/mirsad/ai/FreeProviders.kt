package ai.mirsad.ai

/** مزود له طبقة مجانية: صفحة المفتاح، بادئة المفتاح للتعرف عليه من الحافظة، وتفضيل النماذج. */
data class FreeProvider(
 val kind: ProviderKind,
 val keyPage: String,
 val keyPrefix: Regex?,
 val noteAr: String,
 val noteEn: String,
 val fallbackModel: String,
 val prefer: List<String>,
)

/**
 * دليل المزودين المجانيين. قوائم النماذج لا تُكتب هنا: تُجلب حية من المزود بعد لصق المفتاح،
 * ويُختار أفضلها بالترتيب المفضّل، ويُعلَّم المجاني منها.
 */
object FreeProviders {
 val all = listOf(
  FreeProvider(ProviderKind.GEMINI, "https://aistudio.google.com/apikey", Regex("^AIza[0-9A-Za-z_\\-]{30,}$"),
   "الأقوى للعربية والمهام المركّبة، مجاني بحدود يومية، ويدعم الرؤية.", "Strongest for Arabic and staged tasks, free with daily limits, sees images.",
   "gemini-2.5-flash", listOf("gemini-3-flash", "gemini-2.5-flash", "gemini-flash-latest", "gemini-2.5-flash-lite", "gemini-2.0-flash")),
  FreeProvider(ProviderKind.GROQ, "https://console.groq.com/keys", Regex("^gsk_[0-9A-Za-z]{20,}$"),
   "سريع جداً، مجاني بحدود في الدقيقة، ممتاز للأوامر اليومية.", "Very fast, free with per-minute limits, great for everyday commands.",
   "llama-3.3-70b-versatile", listOf("openai/gpt-oss-120b", "llama-3.3-70b-versatile", "moonshotai/kimi-k2", "qwen/qwen3-32b", "llama-3.1-8b-instant")),
  FreeProvider(ProviderKind.OPENROUTER, "https://openrouter.ai/settings/keys", Regex("^sk-or-[0-9A-Za-z\\-]{20,}$"),
   "بوابة لعشرات النماذج؛ نختار فقط المجانية المنتهية بـ :free.", "Gateway to many models; only the :free ones are picked.",
   "deepseek/deepseek-chat-v3-0324:free", listOf("deepseek", "qwen3", "llama-4", "gemma-3", "mistral")),
  FreeProvider(ProviderKind.CEREBRAS, "https://cloud.cerebras.ai/platform", Regex("^csk-[0-9A-Za-z]{20,}$"),
   "سرعة عالية جداً ضمن حدود يومية.", "Extremely fast within daily limits.",
   "llama-3.3-70b", listOf("gpt-oss-120b", "qwen-3", "llama-3.3-70b", "llama3.1-8b")),
  FreeProvider(ProviderKind.NVIDIA, "https://build.nvidia.com/settings/api-keys", Regex("^nvapi-[0-9A-Za-z_\\-]{20,}$"),
   "نماذج كبيرة مجاناً للتجربة بحد للطلبات.", "Large models free for trial with request limits.",
   "meta/llama-3.3-70b-instruct", listOf("deepseek", "qwen3", "llama-3.3-70b", "llama-4")),
  FreeProvider(ProviderKind.SAMBANOVA, "https://cloud.sambanova.ai/apis", null,
   "نماذج مفتوحة كبيرة بحدود مجانية.", "Large open models with free limits.",
   "Meta-Llama-3.3-70B-Instruct", listOf("DeepSeek-V3", "Llama-4", "Meta-Llama-3.3-70B", "Qwen3")),
 )

 fun of(kind: ProviderKind) = all.firstOrNull { it.kind == kind }

 /** يتعرف على المزود من نص الحافظة دون الاحتفاظ به. */
 fun detect(clip: String?): Pair<FreeProvider, String>? {
  val k = clip?.trim()?.takeIf { it.length in 20..300 && !it.contains(' ') } ?: return null
  return all.firstOrNull { it.keyPrefix?.matches(k) == true }?.let { it to k }
 }

 fun normalize(id: String) = id.removePrefix("models/")

 fun isFree(kind: ProviderKind, id: String): Boolean = when (kind) {
  ProviderKind.OPENROUTER -> id.endsWith(":free")
  ProviderKind.GEMINI, ProviderKind.GROQ, ProviderKind.CEREBRAS, ProviderKind.NVIDIA, ProviderKind.SAMBANOVA -> true
  else -> false
 }

 private val notChat = Regex("embed|whisper|tts|audio|image|imagen|veo|vision-preview|guard|moderation|rerank|aqa|learnlm|transcribe|live|native-audio|robotics|computer-use", RegexOption.IGNORE_CASE)

 /** نماذج المحادثة فقط، المجانية أولاً، مرتبة حسب التفضيل. */
 fun chatModels(kind: ProviderKind, ids: List<String>): List<String> {
  val prefer = of(kind)?.prefer.orEmpty()
  return ids.map(::normalize).distinct().filterNot { notChat.containsMatchIn(it) }
   .filter { kind != ProviderKind.OPENROUTER || isFree(kind, it) }
   .sortedWith(compareBy<String> { id -> prefer.indexOfFirst { id.contains(it, true) }.let { if (it < 0) Int.MAX_VALUE else it } }.thenBy { it.contains("preview", true) || it.contains("exp", true) }.thenBy { it })
 }

 fun best(kind: ProviderKind, ids: List<String>): String? = chatModels(kind, ids).firstOrNull()
}

/** تبريد المزود بعد حد الاستخدام، فينتقل الطلب التالي لغيره تلقائياً. */
object Cooldown {
 private val until = java.util.concurrent.ConcurrentHashMap<String, Long>()
 var clock: () -> Long = System::currentTimeMillis
 fun hit(id: String, ms: Long = 60_000) { until[id] = clock() + ms }
 fun cooling(id: String) = (until[id] ?: 0L) > clock()
 fun clear() = until.clear()
}
