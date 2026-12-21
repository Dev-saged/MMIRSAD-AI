package ai.mirsad

enum class Mode { LOCAL, HYBRID, CLOUD }
enum class Route { RULES, REMOTE, DENY }
object ProviderRouter {
 fun route(mode:Mode,known:Boolean,approved:Boolean):Route=when {
  mode==Mode.LOCAL || (mode==Mode.HYBRID && known) -> Route.RULES
  approved -> Route.REMOTE
  else -> Route.DENY
 }
}

enum class Risk { LOW, MEDIUM, HIGH }
data class Tool(val id:String,val input:String,val evidence:String,val risk:Risk,val permission:String,val timeoutMs:Long=5000)
object Registry {
 val open=Tool("open","Target","foreground package",Risk.LOW,"Run")
 val web=Tool("web_search","query:1..120","handoff only",Risk.MEDIUM,"Google consent")
 val chat=Tool("chat_search","name:1..60","field match",Risk.MEDIUM,"Accessibility + consent")
 fun tool(a:Action)=when(a){is Action.Open->open;is Action.Search->web;is Action.FindChat->chat}
}
object Sequences {
 fun safe(s:String)=s.isNotBlank() && s.none {it.isISOControl() || it.category==CharCategory.FORMAT}
 fun parse(text:String):List<Action> {
  if(text.length>160 || !safe(text))return emptyList()
  Planner.parse(text)?.let{return listOf(it)}
  val parts=text.trim().split(Regex(" +(?:ثم|وبعدين|then|and then) +",RegexOption.IGNORE_CASE))
  if(parts.size !in 2..5)return emptyList()
  val actions=parts.map {Planner.parse(it) as? Action.Open ?: return emptyList()}
  return actions.takeIf {it.distinct().size==it.size}.orEmpty()
 }
 // Untrusted output can only name distinct launch targets. Never parse prose as commands.
 fun proposed(raw:String):List<Action.Open> {
  if(raw.length !in 1..96 || !safe(raw))return emptyList()
  val tokens=raw.split(',')
  if(tokens.size>5 || tokens.distinct().size!=tokens.size)return emptyList()
  return tokens.map { key->Action.Open(Target.entries.singleOrNull{it.name==key}?:return emptyList()) }
 }
 fun command(actions:List<Action.Open>)=actions.joinToString(" then "){"Open ${it.target.en}"}
}
class TaskQueue {
 var actions:List<Action> = emptyList(); private set
 var index=0; private set
 fun load(input:String){actions=Sequences.parse(input);index=0}
 fun next(phase:Phase):Action.Open? {
  if(phase!=Phase.COMPLETE)return null
  val next=actions.getOrNull(index+1) as? Action.Open ?: return null
  index++
  return next
 }
}

object ModelLimits {
 fun header(prefix:ByteArray,size:Long):Boolean {
  if(prefix.size!=32 || size !in MiB..maxBytes || String(prefix,0,8,Charsets.US_ASCII)!="LITERTLM")return false
  val end=java.nio.ByteBuffer.wrap(prefix).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(24)
  return end in 40L until size
 }
 const val MiB=1048576L
 const val maxBytes=1536*MiB
 fun fits(bytes:Long,available:Long,low:Boolean)=bytes in MiB..maxBytes && available>bytes+640*MiB && (!low || bytes<=512*MiB)
 fun digest(value:String)=value.matches(Regex("[a-fA-F0-9]{64}"))
}
