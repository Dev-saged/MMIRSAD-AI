package ai.mirsad

enum class Target(val pkg:String, val ar:String, val en:String) {
 WHATSAPP("com.whatsapp","واتساب","WhatsApp"), CHROME("com.android.chrome","كروم","Chrome"),
 YOUTUBE("com.google.android.youtube","يوتيوب","YouTube"), SETTINGS("com.android.settings","الإعدادات","Settings"),
 MAPS("com.google.android.apps.maps","الخرائط","Maps"), CALENDAR("com.google.android.calendar","التقويم","Calendar")
}
sealed interface Action {
 data class FindChat(val name:String):Action
 data class Open(val target:Target): Action
 data class Search(val query:String): Action
}
object Planner {
 fun parse(text:String):Action? {
  if(!Sequences.safe(text))return null
  val s=text.trim().replace(Regex(" +")," ").replaceFirst(Regex("^(?:please |من فضلك |لو سمحت )",RegexOption.IGNORE_CASE),"")
  if(s.length !in 3..160 || s.any { it.isISOControl() }) return null
  Regex("(?:افتح (?:واتساب|whatsapp) وابحث عن|ابحث في واتساب عن|search whatsapp for) (.{1,60})", RegexOption.IGNORE_CASE).matchEntire(s)?.let {return Action.FindChat(it.groupValues[1])}
  val app=Regex("(?:[اأ]فتح|فتح|شغل|شغّل|افتحلي|افتح لي|launch|open) (?:تطبيق )?(.+)",RegexOption.IGNORE_CASE).matchEntire(s)?.groupValues?.get(1)
  if(app!=null) return Target.entries.firstOrNull { app.equals(it.en,true)||app==it.ar||app==it.ar.replace('إ','ا')||(it==Target.WHATSAPP && app=="واتس اب") }?.let { Action.Open(it) }
  return Regex("(?:افتح المتصفح وابحث عن|دور على|دوّر على|ابحث لي عن|ابحث عن|search for|open browser and search for) (.{1,120})",RegexOption.IGNORE_CASE).matchEntire(s)?.groupValues?.get(1)?.let { Action.Search(it) }
 }
}
val Action.destination get()=when(this){is Action.Open->target;is Action.FindChat->Target.WHATSAPP;is Action.Search->Target.CHROME}

data class ContextCheck(val foreground:Boolean,val unlocked:Boolean,val available:Boolean,val confirmed:Boolean)
enum class Step { OPEN_SEARCH, FILL_SEARCH, CHECK_FIELD }
enum class Evidence { BUTTON, EMPTY, MATCH, UNKNOWN, CONFLICT }
data class Snapshot(val pkg:String,val window:Int,val evidence:Evidence)
object SecurityGate {
 fun scoped(step:Step, state:Snapshot, window:Int)=state.pkg==Target.WHATSAPP.pkg && window>=0 && state.window==window && state.evidence==when(step){
  Step.OPEN_SEARCH->Evidence.BUTTON
  Step.FILL_SEARCH->Evidence.EMPTY
  Step.CHECK_FIELD->Evidence.MATCH
 }
 fun allows(action:Action,check:ContextCheck)=check.foreground && check.unlocked && check.available && when(action){
  is Action.FindChat -> check.confirmed && Sequences.safe(action.name) && action.name.length<=60 && action.name.none {it.isISOControl()}
  is Action.Open -> true
  is Action.Search -> check.confirmed && Sequences.safe(action.query) && action.query.length<=120 && action.query.none { it.isISOControl() }
 }
}
enum class Phase { IDLE, UNDERSTAND, OBSERVE, PLAN, VALIDATE, EXECUTE, VERIFY, RECOVER, COMPLETE, FIELD_VERIFIED, UNVERIFIED, BLOCKED, CANCELLED }
data class Event(val phase:Phase,val time:Long)
// Confined to the UI thread. Only observations may be retried.
class Engine(private val clock:()->Long) {
 private var generation=0L
 private val events=mutableListOf<Event>()
 val trace get()=events.toList()
 val phase get()=events.lastOrNull()?.phase?:Phase.IDLE
 var plan:Action?=null; private set
 private var deadline=0L
 var step=Step.OPEN_SEARCH; private set
 private var window=-1
 private var attempts=0
 private fun mark(p:Phase){events.add(Event(p,clock()))}
 fun prepare(input:String):Long {
  step=Step.OPEN_SEARCH;window=-1
  generation++; events.clear(); mark(Phase.UNDERSTAND)
  plan=Planner.parse(input); mark(Phase.OBSERVE); mark(if(plan==null) Phase.BLOCKED else Phase.PLAN)
  deadline=clock()+60000; attempts=0
  return generation
 }
 fun cancel(){ generation++; plan=null; if(phase!=Phase.CANCELLED)mark(Phase.CANCELLED) }
 fun execute(id:Long,check:ContextCheck,dispatch:(Action)->Boolean){
  if(id!=generation || phase!=Phase.PLAN)return
  val a=plan?:return
  mark(Phase.VALIDATE)
  if(clock()>=deadline || !SecurityGate.allows(a,check)){ mark(Phase.BLOCKED);return }
  mark(Phase.EXECUTE); val sent=runCatching {dispatch(a)}.getOrDefault(false)
  if(id!=generation)return
  deadline=clock()+Registry.tool(a).timeoutMs
  mark(if(sent) Phase.VERIFY else Phase.BLOCKED)
 }
 fun verify(id:Long,pkg:String?,unlocked:Boolean,snapshot:Snapshot?=null,perform:(Step,Int)->Boolean={_,_->false}){
  if(id!=generation || phase !in listOf(Phase.VERIFY,Phase.RECOVER))return
  val a=plan?:return
  if(a is Action.FindChat && unlocked && clock()<deadline && (pkg==a.destination.pkg || window!=-1)){
   if(pkg!=a.destination.pkg || snapshot==null || snapshot.pkg!=pkg || snapshot.window<0 || (window!=-1 && window!=snapshot.window) || snapshot.evidence==Evidence.CONFLICT){mark(Phase.UNVERIFIED);return}
   window=snapshot.window
   if(!SecurityGate.scoped(step,snapshot,window)){
    mark(if(++attempts>=10)Phase.UNVERIFIED else Phase.RECOVER);return
   }
   if(step==Step.CHECK_FIELD){mark(Phase.FIELD_VERIFIED);return}
   mark(Phase.VALIDATE);mark(Phase.EXECUTE)
   val sent=runCatching {perform(step,window)}.getOrDefault(false)
   if(id!=generation)return
   step=if(step==Step.OPEN_SEARCH) Step.FILL_SEARCH else Step.CHECK_FIELD
   mark(if(sent)Phase.VERIFY else Phase.UNVERIFIED);return
  }
  mark(when {
   !unlocked || clock()>=deadline -> Phase.UNVERIFIED
   pkg==a.destination.pkg -> if(a is Action.Open) Phase.COMPLETE else Phase.UNVERIFIED
   pkg!=null || ++attempts>=10 -> Phase.UNVERIFIED
   else -> Phase.RECOVER
  })
 }
}
