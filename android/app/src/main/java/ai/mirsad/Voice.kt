package ai.mirsad
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.*

class Voice(private val context:Context){
 private var current:SpeechRecognizer?=null
 fun cancel(){val old=current;current=null;old?.cancel();old?.destroy()}
 fun listen(ar:Boolean,result:(String?)->Unit){
  cancel()
  if(Build.VERSION.SDK_INT<31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)){result(null);return}
  try {
   val r=SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
   current=r
   r.setRecognitionListener(object:RecognitionListener {
    fun finish(s:String?){if(current===r){current=null;r.destroy();result(s)}}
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
   r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,if(ar)"ar-PS" else "en-US"))
  } catch(_:RuntimeException){cancel();result(null)}
 }
}

class Speaker(private val context:Context){
 private var tts:android.speech.tts.TextToSpeech?=null
 private var generation=0L
 fun stop(){generation++;tts?.stop();tts?.shutdown();tts=null}
 fun speak(text:String,ar:Boolean,failed:()->Unit){
  stop();val id=generation
  tts=android.speech.tts.TextToSpeech(context){status->
   android.os.Handler(context.mainLooper).post {
    if(id!=generation)return@post
    val engine=tts?:return@post
    val voice=engine.voices?.firstOrNull{!it.isNetworkConnectionRequired && it.locale.language==(if(ar)"ar" else "en") && "notInstalled" !in it.features.orEmpty()}
    if(status!=0 || voice==null || engine.setVoice(voice)!=0 || engine.speak(text,0,null,"status")!=0)failed()
   }
  }
 }
}
