package ai.mirsad

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.datastore.preferences.core.*
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity:ComponentActivity(){
 private val speaker by lazy { Speaker(this) }
 private var providers by mutableStateOf(false)
 private val voice by lazy { Voice(this) }
 private var listening by mutableStateOf(false)
 override fun onStop(){speaker.stop();voice.cancel();listening=false;super.onStop()}
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
  setContent { Dashboard() }
 }
 @Composable fun Dashboard(vm:AgentModel=viewModel()){
  val prefs by store.data.collectAsState(initial=null)
  val p=prefs?:return
  val ar=p[language]?: (Locale.getDefault().language=="ar")
  fun t(a:String,b:String)=if(ar)a else b
  val scope=rememberCoroutineScope()
  var error by remember {mutableStateOf("")}
  fun save(change:(MutablePreferences)->Unit){scope.launch {try{store.edit { change(it) }}catch(_:java.io.IOException){error=t("تعذر الحفظ","Storage error")}}}
  var edit by remember { mutableStateOf(p[assistant]==null) }
  var name by remember {mutableStateOf(p[assistant]?:t("مرصاد","Mirsad"))}
  var phrase by remember {mutableStateOf(p[wake]?:t("يا مرصاد","Hey Mirsad"))}
  var text by remember {mutableStateOf("")}
  var consent by remember {mutableStateOf(false)}
  val phase by vm.phase.collectAsState()
  val locales=if(ar)listOf("ar-SA","ar-EG","ar-PS","ar-AE","ar-MA") else listOf("en-US","en-GB","en-IN")
  val locale=p[dialect]?.takeIf {it in locales}?:locales.first()
  var grantedMic by remember{mutableStateOf(false)}
  DisposableEffect(vm){
   val listener=androidx.lifecycle.LifecycleEventObserver {_,event->
    if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME)grantedMic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED
    if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP && vm.phase.value==Phase.PLAN){consent=false;vm.stop()}
   }
   lifecycle.addObserver(listener);onDispose{lifecycle.removeObserver(listener)}
  }
  val microphone=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
   grantedMic=granted
   if(!granted)error=t("إذن الميكروفون مرفوض","Microphone denied") else {
    listening=true
    voice.listen(locale){s->listening=false
     if(s==null) error=t("التعرّف المحلي غير متاح أو لم يُفهم الصوت","Offline speech unavailable or not recognized")
     else if(s.lowercase() in listOf("stop","توقف","إيقاف"))vm.stop()
     else {text=s;consent=false;vm.preview(s)}
    }
   }
  }
  val gold=Color(0xFFC6A66B)
  val colors=if(isSystemInDarkTheme()) darkColorScheme(primary=gold,background=Color(0xFF101B2B),surface=Color(0xFF17263A),onPrimary=Color.Black) else lightColorScheme(primary=Color(0xFF805B1B),background=Color(0xFFF7F8FA))
  CompositionLocalProvider(LocalLayoutDirection provides if(ar)LayoutDirection.Rtl else LayoutDirection.Ltr){MaterialTheme(colorScheme=colors){
   Surface(Modifier.fillMaxSize(),color=colors.background){
    Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
     Row(verticalAlignment=Alignment.CenterVertically){Image(painterResource(R.drawable.logo),null,Modifier.size(50.dp));Text("  MIRSAD AI",Modifier.weight(1f),fontSize=21.sp);TextButton(onClick={save{it[language]=!ar}}){Text(t("English","العربية"))}}
     if(error.isNotEmpty() || vm.storageError.collectAsState().value) Text(error.ifEmpty {t("تعذر حفظ السجل","Log write failed")},color=colors.error)
     if(edit){
      Text(t("تخصيص المساعد","Personalize assistant"),fontSize=24.sp)
      OutlinedTextField(name,{name=it.take(30)},label={Text(t("اسم المساعد","Assistant name"))},singleLine=true)
      OutlinedTextField(phrase,{phrase=it.take(60)},label={Text(t("عبارة التنبيه","Wake phrase"))},singleLine=true)
      Text(t("تُحفظ العبارة كتفضيل فقط. لا يوجد استماع في الخلفية.","Phrase saved as a preference only. No background listening."))
      Button(onClick={save{it[assistant]=name;it[wake]=phrase};edit=false},enabled=name.isNotBlank()&&phrase.isNotBlank()){Text(t("حفظ","Save"))}
     } else {
      Column(Modifier.fillMaxWidth().background(Color(0xFF17263A),RoundedCornerShape(24.dp)).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
       Text(p[assistant].orEmpty(),color=gold,fontSize=26.sp)
       Text(t("مخطط محلي • راجع قبل التنفيذ","Local planner • review before running"),color=Color.White)
       Button(onClick={error="";speaker.stop();consent=false;vm.stop();microphone.launch(Manifest.permission.RECORD_AUDIO)},enabled=!listening,colors=ButtonDefaults.buttonColors(containerColor=gold,contentColor=Color.Black)){Text(if(listening)t("جارٍ الاستماع…","Listening…") else t("تحدث • ميكروفون محلي","Speak • offline microphone"))}
      }
      OutlinedTextField(text,{text=it.take(160);consent=false;vm.stop()},Modifier.fillMaxWidth(),label={Text(t("افتح واتساب أو ابحث عن …","Open WhatsApp or search for …"))},enabled=!listening)
      Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
       Button(onClick={consent=false;vm.preview(text)},enabled=!listening&&text.isNotBlank()){Text(t("معاينة الخطة","Dry run"))}
       OutlinedButton(onClick={voice.cancel();speaker.stop();listening=false;vm.stop();text=""}){Text(t("إيقاف","Stop"))}
      }
      TextButton(onClick={vm.stop();providers=true},enabled=!listening){Text(t("مزودو الذكاء • معاينة اختيارية","AI providers • optional preview"))}
      if(providers)ProvidersPanel(ar,text,{providers=false}){suggestion->text=suggestion;consent=false;vm.preview(suggestion)}
      val status=when(phase){
       Phase.FIELD_VERIFIED->t("تم التحقق من نص البحث فقط، لا من وجود المحادثة","Search text verified, not conversation results")
       Phase.COMPLETE->t("تم التحقق من فتح التطبيق","App opening verified")
       Phase.UNVERIFIED->t("النتيجة غير مؤكدة","Outcome unverified")
       Phase.BLOCKED->t("أمر غير مدعوم أو تعذر فتح التطبيق","Unsupported command or app unavailable")
       Phase.CANCELLED->t("متوقف • لا يعكس الإجراءات السابقة","Stopped • previous actions are not undone")
       Phase.PLAN->t("معاينة فقط","Preview only")
       Phase.IDLE->t("جاهز","Ready")
       else->t("جارٍ التحقق…","Verifying…")
      }
      Text(status)
      val path by vm.progress.collectAsState()
      if(path.isNotBlank())Text(path)
      if(phase==Phase.COMPLETE && vm.queue.index+1<vm.queue.actions.size)Button(onClick={vm.next()}){Text(t("مراجعة الخطوة التالية","Review next step"))}
      TextButton(onClick={speaker.speak(status,ar){error=t("لا يتوفر صوت محلي","No offline voice available")}},enabled=!listening){Text(t("نطق الحالة","Speak status"))}
      val a=vm.action
      if(a!=null && phase==Phase.PLAN){
       if(a is Action.FindChat) Row(verticalAlignment=Alignment.CenterVertically){Checkbox(consent,{consent=it});Text(t("أوافق على فتح واتساب والنقر على البحث وإدخال «${a.name}» في الحقل الفارغ والتحقق منه. يتطلب إمكانية الوصول. لا إرسال.","Open WhatsApp, click Search, fill the empty box with “${a.name}” and check it. Requires Accessibility. No sending."))} else Text(t("فتح ${a.destination.ar} ثم فحص حزمة النافذة فقط. لا تعديل.","Open ${a.destination.en}, then inspect window package only. No edits."))
       if(a is Action.Search)Row(verticalAlignment=Alignment.CenterVertically){Checkbox(consent,{consent=it});Text(t("أوافق على إرسال «${a.query}» إلى Google عبر Chrome. لن يتم التحقق من النتائج.","Send “${a.query}” to Google via Chrome. Results cannot be verified."))}
       Button(onClick={vm.run(this@MainActivity,consent,ar);consent=false},enabled=a is Action.Open || consent){Text(t("تنفيذ","Run"))}
      }
      Text(t("مثال تجريبي: افتح واتساب وابحث عن مثال","Experimental: search WhatsApp for example"))
      Text(Target.entries.joinToString(" • "){if(ar)it.ar else it.en})
      HorizontalDivider()
      Skills(ar,p,text,::save){s->voice.cancel();listening=false;text=s;consent=false;vm.preview(s)}
      HorizontalDivider()
      Text(t("الصوت والصلاحيات","Speech & permissions"),style=MaterialTheme.typography.titleLarge)
      Text(t("التعرّف على الجهاز فقط • يتطلب Android 12 وحزمة لغة محلية","On-device recognition only • requires Android 12 and local language data"))
      var choose by remember {mutableStateOf(false)}
      Box {
       OutlinedButton(onClick={choose=true},enabled=!listening){Text(t("لغة الصوت","Speech locale")+" · "+locale)}
       DropdownMenu(expanded=choose,onDismissRequest={choose=false}){locales.forEach { tag->
        DropdownMenuItem(text={Text(tag)},onClick={choose=false;save{it[dialect]=tag}})
       }}
      }
      Text(t("الميكروفون: ","Microphone: ")+if(grantedMic)t("مسموح","Allowed") else t("غير مسموح","Not granted"))
      TextButton(onClick={runCatching{startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))}.onFailure{error=t("الإعدادات غير متاحة","Settings unavailable")}}){Text(t("إدارة الصلاحيات","Manage permissions"))}
      Text(t("خدمة الوصول: ","Accessibility: ")+if(Observer.active!=null)t("متصلة","Connected") else t("غير متصلة","Disconnected"))
      Text(getString(R.string.purpose))
      TextButton(onClick={try{startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}catch(_:android.content.ActivityNotFoundException){error=t("الإعدادات غير متاحة","Settings unavailable")}}){Text(t("إعداد إمكانية الوصول","Accessibility settings"))}
      HorizontalDivider()
      Text(t("الخصوصية والسجل","Privacy & history"),style=MaterialTheme.typography.titleLarge)
      Row(verticalAlignment=Alignment.CenterVertically){Switch(p[saveLog]==true,{v->save{it[saveLog]=v}});Text(t("  سجل محلي • آخر 20 مهمة","  Local history • last 20 tasks"))}
      p[history]?.lines()?.filter {it.isNotBlank()}?.forEach { Text(it,fontSize=13.sp) }
      TextButton(onClick={save{it.remove(history)}}){Text(t("مسح السجل","Clear history"))}
      TextButton(onClick={edit=true}){Text(t("تفضيلات المساعد","Assistant preferences"))}
     }
    }
   }
  }}
 }
}
