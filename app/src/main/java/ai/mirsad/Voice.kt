package ai.mirsad
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.*

class Voice(private val context:Context){
 private var current:SpeechRecognizer?=null
 private val handler=android.os.Handler(context.mainLooper)
 fun cancel(){
  handler.removeCallbacksAndMessages(null)
  val old=current;current=null
  runCatching{old?.cancel()};runCatching{old?.destroy()}
 }
 fun listen(locale:String,result:(String?)->Unit){
  cancel()
  try {
  if(Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)){result(null);return}
   val r=SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
   current=r
   r.setRecognitionListener(object:RecognitionListener {
    fun finish(s:String?){if(current===r){handler.removeCallbacksAndMessages(null);current=null;runCatching{r.destroy()};result(s)}}
    override fun onResults(data:Bundle?)=finish(data?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
    override fun onError(error:Int)=finish(null)
    override fun onBeginningOfSpeech()=Unit
    override fun onEndOfSpeech()=Unit
    override fun onReadyForSpeech(params:Bundle?)=Unit
    override fun onRmsChanged(rmsdB:Float)=Unit
    override fun onBufferReceived(buffer:ByteArray?)=Unit
    override fun onPartialResults(partialResults:Bundle?)=Unit
    override fun onEvent(eventType:Int,params:Bundle?)=Unit
   })
   handler.postDelayed({if(current===r){cancel();result(null)}},20000L)
   r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale))
  } catch(_:RuntimeException){cancel();result(null)}
 }
}

class Speaker(private val context:Context){
 private var tts:android.speech.tts.TextToSpeech?=null
 private var generation=0L
 fun stop(){generation++;tts?.stop();tts?.shutdown();tts=null}
 fun speak(text:String,ar:Boolean,rate:Float=1f,pitch:Float=1f,failed:()->Unit){
  stop();val id=generation
  tts=android.speech.tts.TextToSpeech(context){status->
   android.os.Handler(context.mainLooper).post {
    if(id!=generation)return@post
    val engine=tts?:return@post
    val voice=engine.voices?.firstOrNull{!it.isNetworkConnectionRequired && it.locale.language==(if(ar)"ar" else "en") && "notInstalled" !in it.features.orEmpty()}
    engine.setSpeechRate(rate);engine.setPitch(pitch)
    if(status!=0 || voice==null || engine.setVoice(voice)!=0 || engine.speak(text,0,null,"status")!=0)failed()
   }
  }
 }
}
