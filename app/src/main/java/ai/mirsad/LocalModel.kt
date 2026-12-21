package ai.mirsad

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Engine as Inference
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest
import ai.mirsad.ModelLimits.MiB

object LocalModel {
 private val lock=Mutex()
 fun file(ctx:Context)=File(ctx.noBackupFilesDir,"assistant.litertlm")
 suspend fun remove(ctx:Context)=withContext(Dispatchers.IO){lock.withLock{check(file(ctx).delete())}}
 suspend fun install(ctx:Context,uri:Uri,expected:String)=withContext(Dispatchers.IO){lock.withLock {
  require(ModelLimits.digest(expected) && uri.scheme=="content")
  val temp=File(ctx.noBackupFilesDir,"import.part")
  try {
   val sha=MessageDigest.getInstance("SHA-256")
   requireNotNull(ctx.contentResolver.openInputStream(uri)).use {input->temp.outputStream().use {output->
    val buffer=ByteArray(64*1024);var size=0L
    while(true){ensureActive();val n=input.read(buffer);if(n<0)break;require(n>0)
     size+=n;require(size<=ModelLimits.maxBytes);sha.update(buffer,0,n);output.write(buffer,0,n)
    }
    require(size>=MiB);output.fd.sync()
   }}
   val actual=sha.digest().joinToString(""){"%02x".format(it)}
   require(actual.equals(expected,true))
   val prefix=ByteArray(32)
   java.io.DataInputStream(temp.inputStream()).use {it.readFully(prefix)}
   require(ModelLimits.header(prefix,temp.length()))
   ensureActive();check(temp.renameTo(file(ctx)))
  }finally{temp.delete()}
 }}
 suspend fun ask(ctx:Context,text:String,low:Boolean)=withContext(Dispatchers.Default){lock.withLock {
  require(Sequences.safe(text) && text.length<=160 && android.os.Process.is64Bit())
  val info=ActivityManager.MemoryInfo();val manager=requireNotNull(ctx.getSystemService(ActivityManager::class.java));manager.getMemoryInfo(info)
  val model=file(ctx);require(!info.lowMemory && ModelLimits.fits(model.length(),info.availMem,low || manager.isLowRamDevice))
  val config=EngineConfig(modelPath=model.path,backend=Backend.CPU(if(low)1 else 2),maxNumTokens=if(low)256 else 512)
  Inference(config).use {engine->engine.initialize();ensureActive()
   engine.createConversation().use {conversation->
    val prompt="Return only requested app IDs separated by commas without spaces: MAPS,CALENDAR,CHROME,SETTINGS,YOUTUBE,WHATSAPP. For anything except opening apps, return NONE. Request: $text"
    val output=StringBuilder()
    try {withTimeout(45000){conversation.sendMessageAsync(prompt).collect{output.append(it.toString());require(output.length<=96)}}}
    catch(e:Exception){conversation.cancelProcess();throw e}
    ensureActive();val actions=Sequences.proposed(output.toString().trim());require(actions.isNotEmpty());Sequences.command(actions)
   }
  }
 }}
}

@Composable fun ModelManager(ar:Boolean,text:String,accept:(String)->Unit){
 val ctx=LocalContext.current.applicationContext
 val scope=rememberCoroutineScope()
 var size by remember{mutableLongStateOf(LocalModel.file(ctx).length())}
 var checksum by remember{mutableStateOf("")}
 var busy by remember{mutableStateOf(false)}
 var error by remember{mutableStateOf(false)}
 var low by remember{mutableStateOf(true)}
 fun t(a:String,b:String)=if(ar)a else b
 fun work(task:suspend ()->Unit){busy=true;error=false;scope.launch {
  try {task();ensureActive();size=LocalModel.file(ctx).length()}
  catch(e:Exception){ensureActive();error=true}catch(_:LinkageError){error=true}catch(_:OutOfMemoryError){error=true}
  finally{busy=false}
 }}
 val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)work{LocalModel.install(ctx,uri,checksum)}}
 HorizontalDivider()
 Text("LiteRT-LM · CPU · ${size/MiB} MiB")
 Text(t("ملف موثوق بامتداد .litertlm فقط. حد الاستيراد 1536 MiB، والذاكرة المتاحة المطلوبة حجم الملف + 640 MiB على الأقل. لا توجد أوزان مضمّنة.","Trusted .litertlm only. Import up to 1536 MiB. Requires at least model size + 640 MiB free RAM. No weights included."))
 if(busy)LinearProgressIndicator()
 if(error)Text(t("تعذر الاستيراد أو الاستدلال. راجع البصمة والتوافق والذاكرة.","Import or inference failed. Check digest, compatibility and memory."))
 OutlinedTextField(checksum,{checksum=it.trim()},enabled=!busy,singleLine=true,label={Text("SHA-256")})
 OutlinedButton(onClick={picker.launch(arrayOf("*/*"))},enabled=!busy && ModelLimits.digest(checksum)){Text(t("استيراد واستبدال","Import and replace"))}
 if(size>0){
  Text(t("ذاكرة منخفضة • حتى 512 MiB","Low memory • up to 512 MiB"));Switch(low,{low=it},enabled=!busy)
  Button(onClick={work{val command=LocalModel.ask(ctx,text,low);currentCoroutineContext().ensureActive();accept(command)}},enabled=!busy && text.isNotBlank()){Text(t("اقتراح فتح محلي","Suggest launches offline"))}
  TextButton(onClick={work{LocalModel.remove(ctx)}},enabled=!busy){Text(t("حذف النموذج","Delete model"))}
 }
}
