package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.planner.Act
import ai.mirsad.planner.Apps
import ai.mirsad.planner.Errand
import ai.mirsad.planner.Errands
import ai.mirsad.planner.Itinerary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * تقسيم الأمر إلى خطوات: الكود أولاً، والنموذج المحلي فقط لما لم تُفهم كل جمله.
 * رد النموذج يُقبل إن غطّى كل فعل عرفه الكود بترتيبه، ولم يأتِ بكلام من عنده.
 */
object Splitter {
 val SYSTEM = """
Split a phone owner's command (Arabic, any dialect) into ordered steps for a phone agent. Reply with one JSON object per line and nothing else:
{"app":"<app>","do":"<open|search|play|quality|wait|read|exit|do>","value":"<words from the command>"}
Rules:
- Every action he said is one step, in his order. Never add or drop one.
- search: value is only the search words. quality: the number. wait: the seconds. read: what he wants to know. do: any other action, value is his own words for it.
- exit leaves the app.
""".trim()

 private val json = Json { ignoreUnknownKeys = true; isLenient = true }
 private val line = Regex("\\{[^{}]*\\}")

 fun parse(raw: String, command: String): List<Errand>? {
  val known = Words.of(command).toSet()
  val out = ArrayList<Errand>()
  for (m in line.findAll(raw).take(Errands.MAX)) {
   val o = runCatching { json.parseToJsonElement(m.value) as JsonObject }.getOrNull() ?: return null
   fun str(k: String) = runCatching { o[k]?.jsonPrimitive?.contentOrNull }.getOrNull()?.let { TextSafety.clean(it, 200) }.orEmpty()
   val act = runCatching { Act.valueOf(str("do").uppercase()) }.getOrNull() ?: return null
   val app = str("app").takeIf { it.isNotBlank() && it.lowercase() !in setOf("same", "none", "null") }?.let { Apps.find(it)?.key ?: it } ?: out.lastOrNull()?.app
   var value = str("value")
   when (act) {
    Act.QUALITY -> value = Regex("\\d{3,4}").find(value)?.value ?: return null
    Act.WAIT -> value = (Regex("\\d+").find(value)?.value?.toInt() ?: Errands.seconds(value) ?: return null).coerceIn(1, 3600).toString()
    Act.OPEN, Act.EXIT, Act.BACK, Act.PLAY -> value = ""
    else -> {
     // كلمات لم يقلها صاحبه لا تدخل الخطة
     val w = Words.of(value); if (w.isEmpty() || w.count { it in known } * 10 < w.size * 7) return null
    }
   }
   if (act == Act.OPEN && app == null) return null
   out += Errand(act, app, value, if (act == Act.DO || act == Act.READ) value else "")
  }
  return out.takeIf { it.isNotEmpty() }
 }

 /** الأفعال التي عرفها الكود يجب أن تظهر كلها بترتيبها. */
 fun covers(found: List<Errand>, got: List<Errand>): List<Act> {
  val must = found.map { it.act }.filter { it != Act.DO }
  var i = 0
  for (g in got) if (i < must.size && g.act == must[i]) i++
  return must.drop(i)
 }

 suspend fun plan(command: String, installed: (String) -> Boolean, local: (suspend (String, String) -> String?)?): Itinerary {
  val mine = Errands.split(command, installed)
  if (mine.sure || local == null) return mine
  var ask = "COMMAND: ${TextSafety.clean(command, 600)}"
  repeat(2) {
   val raw = local(SYSTEM, ask) ?: return mine
   val got = parse(raw, command)
   val missing = got?.let { covers(mine.errands, it) }
   if (got != null && missing!!.isEmpty()) return Itinerary(got, true)
   ask += if (got == null) "\nYour last reply was not valid. Use only the JSON lines, and only his own words in value." else "\nYou dropped: ${missing!!.joinToString(", ") { it.name.lowercase() }}. Reply again with every step."
  }
  return mine
 }
}
