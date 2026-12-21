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
