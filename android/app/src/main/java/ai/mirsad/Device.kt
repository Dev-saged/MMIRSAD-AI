package ai.mirsad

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
val language=booleanPreferencesKey("arabic")

class Observer:AccessibilityService(){
 companion object { var active:Observer?=null; private set }
 override fun onServiceConnected(){active=this}
 override fun onAccessibilityEvent(event:AccessibilityEvent?)=Unit
 override fun onInterrupt(){active=null}
 override fun onDestroy(){active=null;super.onDestroy()}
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
 fun preview(text:String){job?.cancel();token=engine.prepare(text);phase.value=engine.phase}
 fun stop(){job?.cancel();engine.cancel();phase.value=engine.phase}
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
  engine.execute(id,ContextCheck(activity.hasWindowFocus(),device.unlocked(),device.available(a),consent)){
   if(it is Action.FindChat && pip?.attach { if(token==id)stop() }!=true)false else device.dispatch(it)
  }
  phase.value=engine.phase
  job=viewModelScope.launch {
   try { while(engine.phase==Phase.VERIFY || engine.phase==Phase.RECOVER){
    delay(400)
    val unlocked=device.unlocked()
    val pkg=if(unlocked) runCatching { Observer.active?.foreground() }.getOrNull() else null
    pip?.progress(engine.step)
    val state=if(pkg==Target.WHATSAPP.pkg)search?.read(engine.step) else null
    engine.verify(id,pkg?.takeUnless { it==app.packageName },unlocked,state){step,window->
     isActive && token==id && device.unlocked() && search?.act(step,window)==true
    }
    phase.value=engine.phase
   }
   } finally {pip?.close()}
   val record="$start ${a.destination.en} ${engine.trace.joinToString(" → "){it.phase.name+":"+(it.time-engine.trace.first().time)}} ms"
   try { app.store.edit { if(it[saveLog]==true)it[history]=(listOf(record)+it[history].orEmpty().lines()).take(20).joinToString("\n") } } catch(_:java.io.IOException){storageError.value=true}
  }
 }
 val storageError=MutableStateFlow(false)
}
