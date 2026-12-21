package ai.mirsad

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.view.accessibility.AccessibilityEvent
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

val Context.store by preferencesDataStore("local")
val assistant=stringPreferencesKey("assistant")
val wake=stringPreferencesKey("wake")
val history=stringPreferencesKey("history")
val saveLog=booleanPreferencesKey("saveLog")
val dialect=stringPreferencesKey("voiceLocale")
val language=booleanPreferencesKey("arabic")

class Observer:AccessibilityService(){
 companion object { var active by androidx.compose.runtime.mutableStateOf<Observer?>(null); private set }
 override fun onServiceConnected(){active=this}
 var interruptTask:(()->Unit)?=null
 override fun onAccessibilityEvent(event:AccessibilityEvent?){
  if(event?.eventType==AccessibilityEvent.TYPE_TOUCH_INTERACTION_START || event?.eventType==AccessibilityEvent.TYPE_VIEW_LONG_CLICKED)interruptTask?.invoke()
 }
 override fun onInterrupt(){interruptTask?.invoke()}
 override fun onUnbind(intent:Intent?):Boolean{interruptTask?.invoke();if(active===this)active=null;return super.onUnbind(intent)}
 override fun onDestroy(){interruptTask?.invoke();if(active===this)active=null;super.onDestroy()}
 fun foreground()=rootInActiveWindow?.packageName?.toString()
}
class Device(private val activity:Activity){
 fun unlocked()=activity.getSystemService(KeyguardManager::class.java)?.isDeviceLocked==false
 private fun intent(a:Action):Intent?=when(a){
  is Action.FindChat -> activity.packageManager.getLaunchIntentForPackage(a.destination.pkg)
  is Action.Open -> activity.packageManager.getLaunchIntentForPackage(a.target.pkg)
  is Action.Search -> Intent(Intent.ACTION_VIEW,"https://www.google.com/search".toUri().buildUpon().appendQueryParameter("q",a.query).build()).setPackage(Target.CHROME.pkg)
 }
 fun available(a:Action)=intent(a)?.resolveActivity(activity.packageManager)?.packageName==a.destination.pkg
 fun dispatch(a:Action):Boolean=runCatching {
  require(unlocked() && activity.hasWindowFocus() && available(a))
  activity.startActivity(requireNotNull(intent(a)));true
 }.getOrDefault(false)
}
class AgentModel:ViewModel(){
 private val engine=Engine(android.os.SystemClock::elapsedRealtime)
 val phase=MutableStateFlow(Phase.IDLE)
 val action get()=engine.plan
 private var job:Job?=null
 private var token=0L
 private var session=""
 val queue=TaskQueue()
 val progress=MutableStateFlow("")
 val storageError=MutableStateFlow(false)
 private var cleanup:(()->Unit)?=null
 private fun clear(){job?.cancel();job=null;cleanup?.invoke();cleanup=null}
 fun preview(text:String){
  stop();session=java.util.UUID.randomUUID().toString();queue.load(text)
  val first=queue.actions.firstOrNull()
  token=engine.prepare(if(first is Action.Open)"Open ${first.target.en}" else if(first==null)"" else text)
  progress.value=queue.actions.joinToString(" → "){it.destination.en};phase.value=engine.phase
 }
 fun next(){
  val a=queue.next(engine.phase)?:return
  token=engine.prepare("Open ${a.target.en}");phase.value=engine.phase
  progress.value="${queue.index+1}/${queue.actions.size} · ${a.target.en}"
 }
 fun stop(){engine.cancel();token++;clear();queue.load("");progress.value="";phase.value=engine.phase}
 override fun onCleared(){stop();super.onCleared()}
 fun run(activity:Activity, consent:Boolean, ar:Boolean){
  val id=token
  val a=action?:return
  if(engine.phase!=Phase.PLAN)return
  val app=activity.applicationContext
  val device=Device(activity)
  val start=System.currentTimeMillis()
  val service=Observer.active
  val search=if(a is Action.FindChat && service!=null)ScopedSearch(service,a) else null
  val pip=if(search!=null && service!=null)Pip(service,ar) else null
  val halt:()->Unit={if(token==id)stop()}
  val prefix="$start $session ${queue.index+1}/${queue.actions.size} ${Registry.tool(a).id} ${a.destination.en} consent=$consent"
  cleanup={
   if(service?.interruptTask===halt)service.interruptTask=null
   pip?.close()
   val trace=engine.trace
   val record="$prefix ${trace.joinToString(" → "){it.phase.name+":"+(it.time-trace.first().time)}} ms"
   viewModelScope.launch {
    try {app.store.edit {if(it[saveLog]==true)it[history]=(listOf(record)+it[history].orEmpty().lines()).take(20).joinToString("\n")}}
    catch(_:java.io.IOException){storageError.value=true}
   }
  }
  engine.execute(id,ContextCheck(activity.hasWindowFocus(),device.unlocked(),runCatching{device.available(a)}.getOrDefault(false),consent)){
   if(it is Action.FindChat && pip?.attach(halt)!=true)false else device.dispatch(it)
  }
  phase.value=engine.phase
  if(engine.phase!=Phase.VERIFY){clear();return}
  service?.interruptTask=halt
  job=viewModelScope.launch {
   try { while(isActive && token==id && (engine.phase==Phase.VERIFY || engine.phase==Phase.RECOVER)){
    delay(400)
    val unlocked=app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked==false
    val pkg=if(unlocked) runCatching { Observer.active?.foreground() }.getOrNull() else null
    pip?.progress(engine.step)
    val state=if(pkg==Target.WHATSAPP.pkg)search?.read(engine.step) else null
    engine.verify(id,pkg?.takeUnless {it==app.packageName},unlocked,state){step,window->
     isActive && token==id && app.getSystemService(KeyguardManager::class.java)?.isDeviceLocked==false && search?.act(step,window)==true
    }
    phase.value=engine.phase
   }} finally {if(token==id){cleanup?.invoke();cleanup=null}}
  }
 }
}
