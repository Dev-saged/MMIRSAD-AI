package ai.mirsad

import android.app.ActivityManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*

val skillsKey=stringSetPreferencesKey("launch_skills")
val memoryKey=booleanPreferencesKey("skills_enabled")

@Composable fun ProvidersPanel(ar:Boolean,text:String,close:()->Unit,preview:(String)->Unit){
 val ctx=LocalContext.current.applicationContext
 val scope=rememberCoroutineScope()
 fun t(a:String,b:String)=if(ar)a else b
 var mode by remember{mutableStateOf(Mode.LOCAL)}
 var provider by remember{mutableStateOf(Provider.OpenAI)}
 var open by remember{mutableStateOf(false)}
 var busy by remember{mutableStateOf(false)}
 var result by remember{mutableStateOf("")}
 var job by remember{mutableStateOf<Job?>(null)}
 fun cancel(){job?.cancel();close()}
 AlertDialog(onDismissRequest={cancel()},title={Text(t("مصدر التخطيط","Planning source"))},confirmButton={TextButton(onClick={cancel()}){Text(t("إغلاق وإيقاف","Close and stop"))}},text={
  Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
   Mode.entries.forEach {m->Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){RadioButton(mode==m,{mode=m;result=""},enabled=!busy);Text(when(m){Mode.LOCAL->t("محلي فقط • قواعد","Local only • rules");Mode.HYBRID->t("هجين • المحلي أولاً","Hybrid • local first");Mode.CLOUD->t("مزود خارجي فقط","Remote only")})}}
   val local=ProviderRouter.route(mode,Sequences.parse(text).isNotEmpty(),true)==Route.RULES
   if(mode!=Mode.LOCAL){
    Box {OutlinedButton(onClick={open=true},enabled=!busy){Text("${provider.name} ▾")};DropdownMenu(expanded=open,onDismissRequest={open=false}){Provider.entries.forEach{p->DropdownMenuItem(text={Text(p.name)},onClick={provider=p;open=false;result=""})}}}
    var slot by remember(provider){mutableIntStateOf(1)}
    Text(t("ملف المفتاح والنموذج","Key and model profile"))
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { (1..3).forEach { n->
     FilterChip(selected=slot==n,onClick={slot=n;result=""},label={Text("$n")},enabled=!busy)
    }}
    key(provider,slot){
     var url by remember{mutableStateOf(provider.endpoint)}
     var model by remember{mutableStateOf("")}
     var secret by remember{mutableStateOf("")}
     var stored by remember{mutableStateOf<Profile?>(null)}
     var ready by remember{mutableStateOf(false)}
     LaunchedEffect(provider){
      try {stored=Vault.read(ctx,provider,slot);stored?.let{url=it.url;model=it.model}}catch(e:Exception){ensureActive();result=t("فشل فك التشفير","Cannot decrypt profile")};ready=true
     }
     val enabled=ready && !busy
     fun submit(kind:Int){
      val saved=stored
      val value=Profile(url.trim(),model.trim(),secret.ifBlank{if(saved?.url==url.trim())saved.secret else ""})
      busy=true;result=""
      job=scope.launch {
       try {
        when(kind){
         0->{Vault.save(ctx,provider,value,slot);stored=value;secret="";result=t("حُفظ مشفراً","Saved encrypted")}
         1->{Vault.save(ctx,provider,null,slot);stored=null;secret="";url=provider.endpoint;model="";result=t("حُذف","Deleted")}
         2->{val reply=Suggestions.propose(mode,true,"Open Maps",provider,value);ensureActive();result=if(reply=="Open Maps")t("نجح اختبار الخرائط","Maps test passed") else t("رد غير مطابق","Unexpected answer")}
         else->{val reply=Suggestions.propose(mode,true,text,provider,value);ensureActive();preview(reply);close()}
        }
       }catch(e:retrofit2.HttpException){ensureActive();result=when(e.code()){
        401,403->t("تحقق من المفتاح وصلاحياته","Check API key and access")
        429->t("بلغت حد الاستخدام. انتظر أو راجع حصتك.","Rate limited. Wait or check quota.")
        404->t("تحقق من عنوان الخدمة واسم النموذج","Check endpoint and model ID")
        else->"HTTP ${e.code()}"
       }}catch(e:java.io.IOException){ensureActive();result=t("تعذر الاتصال أو قراءة البيانات","Connection or data error")}
       catch(e:Exception){ensureActive();result=t("تعذر إتمام الطلب أو رُفض الرد. تحقق من الاتصال والإعدادات.","Request failed or response rejected. Check connection and settings.")}
       finally{busy=false}
      }
     }
     OutlinedTextField(url,{url=it.take(240)},singleLine=true,enabled=enabled && provider.endpoint.isEmpty(),label={Text("HTTPS Base URL")})
     OutlinedTextField(model,{model=it.take(120)},singleLine=true,enabled=enabled,label={Text("Model ID")})
     OutlinedTextField(secret,{secret=it.take(512)},singleLine=true,enabled=enabled,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),visualTransformation=PasswordVisualTransformation(),label={Text(if(stored!=null && stored?.url==url && stored?.secret?.isNotEmpty()==true)t("مفتاح محفوظ • استبدال","Saved key • replace") else "API Key")})
     Row{TextButton(onClick={submit(0)},enabled=enabled){Text(t("حفظ","Save"))};TextButton(onClick={submit(1)},enabled=enabled){Text(t("حذف","Delete"))}}
     Text(t("لا تستخدم إلا عنواناً موثوقاً. قد توجد رسوم. الاختبار يرسل Open Maps. يقتصر الاقتراح الخارجي على فتح التطبيقات.","Use trusted URLs only. Charges may apply. Test sends Open Maps. Remote suggestions are launch-only."))
     if(mode==Mode.CLOUD)OutlinedButton(onClick={submit(2)},enabled=enabled){Text(t("اختبار النموذج","Test model"))}
     if(!local){Text(text);Button(onClick={submit(3)},enabled=enabled && text.isNotBlank()){Text(t("أوافق على إرسال الأمر للمعاينة","Send command for preview"))}}
    }
   }
   if(local)Button(onClick={preview(text);close()},enabled=text.isNotBlank()){Text(t("معاينة محلية","Preview locally"))}
   if(mode==Mode.LOCAL)ModelManager(ar,text){preview(it);close()}
   if(busy)LinearProgressIndicator()
   if(result.isNotEmpty())Text(result)
  }
 })
}

@Composable fun Skills(ar:Boolean,p:Preferences,text:String,save:((MutablePreferences)->Unit)->Unit,load:(String)->Unit){
 fun t(a:String,b:String)=if(ar)a else b
 val list=p[skillsKey].orEmpty()
 var filter by remember{mutableStateOf("")}
 var editing by remember{mutableStateOf<String?>(null)}
 val actions=Sequences.parse(text).filterIsInstance<Action.Open>()
 val canonical=Sequences.command(actions)
 val enabled=p[memoryKey]==true
 Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){Switch(enabled,{v->save{it[memoryKey]=v}});Text(t("  مهارات فتح التطبيقات","  Launch shortcuts"))}
 if(enabled){
  Text(t("مثال: افتح الخرائط ثم افتح التقويم. تُحفظ أسماء التطبيقات فقط. راجع كل خطوة بعد العودة.","Example: Open Maps then Open Calendar. Only app names are stored. Return to review each step."))
  if(actions.isNotEmpty())Text(canonical)
  Button(enabled=canonical.isNotBlank() && canonical !in list && (list.size<20 || editing!=null),onClick={val old=editing;save{it[skillsKey]=(list-old.orEmpty())+canonical};editing=null}){Text(if(editing==null)t("حفظ الخطة","Save plan") else t("تحديث الخطة","Update plan"))}
  if(editing!=null)TextButton(onClick={editing=null}){Text(t("إلغاء التعديل","Cancel edit"))}
  if(list.isNotEmpty())OutlinedTextField(filter,{filter=it.take(60)},label={Text(t("بحث","Search"))})
  list.filter {it.contains(filter,true)}.forEach {s->Text(s);Row{
   TextButton(onClick={editing=null;load(s)}){Text(t("معاينة","Preview"))}
   TextButton(onClick={editing=s;load(s)}){Text(t("تعديل","Edit"))}
   TextButton(onClick={editing=null;save{it[skillsKey]=list-s}}){Text(t("حذف","Delete"))}
  }}
 }
 val ctx=LocalContext.current
 var info by remember{mutableStateOf("")}
 TextButton(onClick={val m=ActivityManager.MemoryInfo();ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(m);info="API ${android.os.Build.VERSION.SDK_INT} · ${m.availMem/1048576} / ${m.totalMem/1048576} MiB · Accessibility: ${ai.mirsad.accessibility.AccessibilityHub.connected}"}){Text(t("تحديث تشخيص الجهاز","Refresh device diagnostics"))}
 if(info.isNotEmpty())Text(info)
}
