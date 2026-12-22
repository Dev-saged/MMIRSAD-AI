package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.Role
import ai.mirsad.tools.ScreenState
import ai.mirsad.tools.UiElement
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

@Serializable
data class AtlasElement(val key: String, val label: String, val role: String, val x: Int, val y: Int, val w: Int, val h: Int)

@Serializable
data class AtlasScreen(val sig: String, val pkg: String, val activity: String? = null, val width: Int = 0, val height: Int = 0,
 val elements: List<AtlasElement> = emptyList(), val seen: Int = 1, val lastSeen: Long = 0)

/** انتقال تعلّمه: من شاشة، بضغط عنصر بعينه، إلى شاشة أخرى. */
@Serializable
data class AtlasEdge(val from: String, val label: String, val to: String, val count: Int = 1, val lastAt: Long = 0)

/** طريق محفوظ: في هذه الشاشة ولهذا الهدف، هذه الخطوة نجحت من قبل فتُنفَّذ دون سؤال أي نموذج. */
@Serializable
data class AtlasRoute(val goal: String, val sig: String, val action: String, val ok: Int = 0, val fail: Int = 0, val lastAt: Long = 0)

@Serializable
data class AtlasData(val screens: Map<String, AtlasScreen> = emptyMap(), val edges: List<AtlasEdge> = emptyList(),
 val routes: List<AtlasRoute> = emptyList(), val samples: List<String> = emptyList())

/**
 * أطلس التطبيقات: يحفظ بصمة كل شاشة يمر بها مرصاد أو المستخدم، وعناصرها وأماكنها،
 * والانتقالات بينها، والطرق التي نجحت. الشاشة المعروفة تُنفَّذ خطوتها مباشرة فيصير أسرع مع كل يوم.
 */
class AppAtlas(initial: AtlasData = AtlasData(), private val clock: () -> Long = System::currentTimeMillis) {
 companion object {
  const val MAX_SCREENS = 1500
  const val MAX_EDGES = 6000
  const val MAX_ROUTES = 3000
  const val MAX_SAMPLES = 200
  private val json = Json { ignoreUnknownKeys = true }
  private val digits = Regex("[0-9٠-٩]+")

  /** مفتاح ثابت للعنصر: معرّف المورد إن وجد، وإلا دوره ونصه بلا أرقام متغيرة. */
  fun keyOf(e: UiElement): String = e.resourceId?.takeIf { it.isNotBlank() } ?: (e.role.name + ":" + label(e))
  fun label(e: UiElement): String = TextSafety.clean(e.text.ifBlank { e.desc }.ifBlank { e.hint }, 40).replace(digits, "#")

  /** بصمة بنيوية: الحزمة والنشاط وعناصر التحكم الثابتة، لا المحتوى المتغير كالمنشورات والرسائل. */
  fun signature(s: ScreenState): String {
   val stable = s.elements.filter { it.clickable || it.editable || it.role == Role.TAB || it.role == Role.BUTTON }
    .map(::keyOf).filter { it.length > 2 }.distinct().sorted().take(24)
   val raw = s.pkg + "|" + (s.activity ?: "") + "|" + stable.joinToString(",")
   return MessageDigest.getInstance("SHA-1").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
  }

  fun goalKey(goal: String): String = TextSafety.normalizeArabic(goal).lowercase().replace(digits, "#").replace(Regex("\\s+"), " ").trim().take(120)

  fun decode(text: String): AtlasData = runCatching { json.decodeFromString(AtlasData.serializer(), text) }.getOrDefault(AtlasData())
 }

 private val screens = LinkedHashMap(initial.screens)
 private val edges = ArrayList(initial.edges)
 private val routes = ArrayList(initial.routes)
 private val samples = ArrayList(initial.samples)
 @Volatile var dirty = false; private set

 @Synchronized fun observe(s: ScreenState): String {
  val sig = signature(s)
  val els = s.elements.filter { it.clickable || it.editable || it.scrollable }.take(60).map {
   AtlasElement(keyOf(it), label(it), it.role.name, it.bounds.left, it.bounds.top, it.bounds.right - it.bounds.left, it.bounds.bottom - it.bounds.top)
  }
  val old = screens[sig]
  screens[sig] = AtlasScreen(sig, s.pkg, s.activity, s.width, s.height, els, (old?.seen ?: 0) + 1, clock())
  if (screens.size > MAX_SCREENS) screens.entries.minByOrNull { it.value.lastSeen }?.let { screens.remove(it.key) }
  dirty = true
  return sig
 }

 @Synchronized fun edge(from: String, label: String, to: String) {
  if (from == to || label.isBlank()) return
  val i = edges.indexOfFirst { it.from == from && it.label == label && it.to == to }
  if (i >= 0) edges[i] = edges[i].copy(count = edges[i].count + 1, lastAt = clock()) else edges += AtlasEdge(from, label, to, 1, clock())
  if (edges.size > MAX_EDGES) edges.removeAt(edges.indices.minBy { edges[it].lastAt })
  dirty = true
 }

 /** يسجّل نتيجة خطوة نُفّذت لهدف في شاشة؛ النجاح يقوّي الطريق والفشل يضعفه. */
 @Synchronized fun learn(goal: String, sig: String, action: String, ok: Boolean) {
  val g = goalKey(goal)
  val i = routes.indexOfFirst { it.goal == g && it.sig == sig && it.action == action }
  if (i >= 0) routes[i] = routes[i].let { if (ok) it.copy(ok = it.ok + 1, lastAt = clock()) else it.copy(fail = it.fail + 1, lastAt = clock()) }
  else routes += AtlasRoute(g, sig, action, if (ok) 1 else 0, if (ok) 0 else 1, clock())
  if (routes.size > MAX_ROUTES) routes.removeAt(routes.indices.minBy { routes[it].lastAt })
  dirty = true
 }

 /** طريق موثوق لهذا الهدف في هذه الشاشة: نجح وفاق نجاحه ضعف فشله. */
 @Synchronized fun route(goal: String, sig: String): String? {
  val g = goalKey(goal)
  return routes.filter { it.goal == g && it.sig == sig && it.ok >= 1 && it.ok > it.fail * 2 }.maxByOrNull { it.ok - it.fail }?.action
 }

 @Synchronized fun next(from: String, label: String): String? = edges.filter { it.from == from && it.label == label }.maxByOrNull { it.count }?.to

 @Synchronized fun screen(sig: String) = screens[sig]

 /** عيّنات من ردود المستخدم بأسلوبه، تُستخدم أمثلة حين يرد نيابة عنه. */
 @Synchronized fun sample(text: String) {
  val t = TextSafety.clean(text, 300).trim()
  if (t.length < 2 || samples.lastOrNull() == t) return
  samples += t
  while (samples.size > MAX_SAMPLES) samples.removeAt(0)
  dirty = true
 }

 @Synchronized fun styleSamples(n: Int = 12): List<String> = samples.takeLast(n)

 @Synchronized fun stats() = Triple(screens.size, edges.size, routes.count { it.ok > it.fail * 2 && it.ok >= 1 })

 @Synchronized fun snapshot(): AtlasData { dirty = false; return AtlasData(LinkedHashMap(screens), ArrayList(edges), ArrayList(routes), ArrayList(samples)) }

 fun encode(): String = json.encodeToString(AtlasData.serializer(), snapshot())

 @Synchronized fun clear() { screens.clear(); edges.clear(); routes.clear(); samples.clear(); dirty = true }
}
