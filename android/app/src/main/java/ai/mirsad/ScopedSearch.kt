package ai.mirsad
import android.app.KeyguardManager
import android.graphics.PixelFormat
import android.os.Bundle
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.widget.*

// A single scoped service instance is retained only while the session is running.
class ScopedSearch(private val service:Observer,private val action:Action.FindChat){
 private val pkg=Target.WHATSAPP.pkg
 private fun inspect(step:Step):Pair<Snapshot,Node?>? {
  if(service!==Observer.active || service.getSystemService(KeyguardManager::class.java)?.isDeviceLocked!=false)return null
  val root=service.rootInActiveWindow?:return null
  if(root.packageName?.toString()!=pkg)return null
  val button=step==Step.OPEN_SEARCH
  val id=pkg+":id/"+if(button)"menuitem_search" else "search_input"
  val node=root.findAccessibilityNodeInfosByViewId(id).singleOrNull()
  val evidence=when {
   node==null -> Evidence.UNKNOWN
   node.windowId!=root.windowId || node.packageName?.toString()!=pkg || node.viewIdResourceName!=id || !node.isVisibleToUser || !node.isEnabled || node.isPassword -> Evidence.CONFLICT
   button && node.isClickable && !node.isEditable -> Evidence.BUTTON
   button || !node.isEditable || node.className?.toString()!="android.widget.EditText" -> Evidence.CONFLICT
   node.isShowingHintText || node.text.isNullOrEmpty() -> Evidence.EMPTY
   step==Step.CHECK_FIELD && node.text?.toString()==action.name -> Evidence.MATCH
   else -> Evidence.CONFLICT
  }
  return Snapshot(pkg,root.windowId,evidence) to node
 }
 fun read(step:Step)=runCatching{inspect(step)?.first}.getOrNull()
 fun act(step:Step,window:Int):Boolean=runCatching {
  val (snapshot,node)=inspect(step)?:return false
  if(!SecurityGate.scoped(step,snapshot,window) || node==null)return false
  when(step){
   Step.OPEN_SEARCH->node.performAction(Node.ACTION_CLICK)
   Step.FILL_SEARCH->node.performAction(Node.ACTION_SET_TEXT,Bundle().apply {putCharSequence(Node.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,action.name)})
   Step.CHECK_FIELD->false
  }
 }.getOrDefault(false)
}
class Pip(private val service:Observer,private val ar:Boolean){
 private val wm=service.getSystemService(WindowManager::class.java)
 private var minimized=false
 private var stage=0
 private val label=object:TextView(service){
  override fun performClick():Boolean {
   super.performClick()
   minimized=!minimized
   refreshLabel()
   return true
  }
 }
 private fun refreshLabel(){label.text=when {
  minimized -> service.getString(R.string.compact)
  stage==0 -> service.getString(R.string.pip)
  else -> "$stage/3 · "+(if(ar)listOf("فتح البحث","إدخال","تحقق") else listOf("Search","Fill","Verify"))[stage-1]
 }}
 private val group=LinearLayout(service)
 private val params=WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply { gravity=Gravity.CENTER_VERTICAL or Gravity.END }
 fun attach(stop:()->Unit)=runCatching {
  group.setBackgroundColor(0xff152437.toInt());group.gravity=Gravity.CENTER_VERTICAL
  label.setTextColor(0xffedc985.toInt());label.setPadding(28,16,28,16);label.isClickable=true;refreshLabel()
  var x=0f;var y=0f;var moved=false
  label.setOnTouchListener { v,event->
   when(event.actionMasked){
    MotionEvent.ACTION_DOWN->{moved=false;x=event.rawX;y=event.rawY}
    MotionEvent.ACTION_MOVE->{val dx=event.rawX-x;val dy=event.rawY-y
     if(moved || dx*dx+dy*dy>64){
      moved=true
      params.x+=if(group.layoutDirection==View.LAYOUT_DIRECTION_RTL)dx.toInt() else -dx.toInt()
      params.y+=dy.toInt();x=event.rawX;y=event.rawY
      runCatching {wm?.updateViewLayout(group,params)}
     }}
    MotionEvent.ACTION_UP->if(!moved)v.performClick()
   };true
  }
  group.addView(label);group.addView(Button(service).apply {text=if(ar)"إيقاف" else "Stop";setOnClickListener{stop()}})
  group.addView(Button(service).apply {text=if(ar)"عودة" else "Return";setOnClickListener{
   stop();runCatching {service.startActivity(android.content.Intent(service,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP))}
  }})
  requireNotNull(wm).addView(group,params)
 }.isSuccess
 fun progress(step:Step){stage=step.ordinal+1;refreshLabel()}
 fun close(){runCatching {wm?.removeViewImmediate(group)}}
}
