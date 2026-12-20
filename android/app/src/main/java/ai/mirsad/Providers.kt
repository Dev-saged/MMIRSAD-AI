package ai.mirsad

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.*
import retrofit2.Retrofit
import retrofit2.http.*
import java.util.concurrent.TimeUnit

enum class Provider(val endpoint:String){
 OpenAI("https://api.openai.com/v1/"), Gemini("https://generativelanguage.googleapis.com/v1beta/openai/"),
 Anthropic("https://api.anthropic.com/v1/"), OpenRouter("https://openrouter.ai/api/v1/"),
 Groq("https://api.groq.com/openai/v1/"), DeepSeek("https://api.deepseek.com/v1/"),
 Ollama(""), LMStudio(""), Custom("")
}
class Profile(val url:String,val model:String,val secret:String){
 fun validate(provider:Provider):HttpUrl {
  val base=(url.trimEnd('/')+"/").toHttpUrl()
  require(base.isHttps && base.username.isEmpty() && base.password.isEmpty() && base.query==null && base.fragment==null)
  require(provider.endpoint.isEmpty() || base.toString()==provider.endpoint)
  require(model.length in 1..120 && Sequences.safe(model) && secret.length<=512 && secret.all {it.code in 33..126})
  return base
 }
}
object Vault {
 private const val alias="mirsad.profiles.v1"
 @Synchronized private fun key():SecretKey {
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  return store.getKey(alias,null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
   init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
  }.generateKey()
 }
 private fun field(p:Provider)=stringPreferencesKey("profile.${p.name}")
 suspend fun save(ctx:Context,p:Provider,value:Profile?)=withContext(Dispatchers.IO){
  val f=field(p)
  if(value==null){ctx.store.edit {it.remove(f)};return@withContext}
  value.validate(p)
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());c.updateAAD(f.name.toByteArray())
  val data=JSONArray(listOf(value.url,value.model,value.secret)).toString().toByteArray()
  val blob=Base64.encodeToString(c.iv+c.doFinal(data),Base64.NO_WRAP)
  ctx.store.edit {it[f]=blob};Unit
 }
 suspend fun read(ctx:Context,p:Provider):Profile?=withContext(Dispatchers.IO){
  val f=field(p);val blob=ctx.store.data.first()[f]?:return@withContext null
  val bytes=Base64.decode(blob,Base64.NO_WRAP)
  val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes,0,12));c.updateAAD(f.name.toByteArray())
  val a=JSONArray(String(c.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8))
  Profile(a.getString(0),a.getString(1),a.getString(2))
 }
}
interface CompletionApi {
 @POST("chat/completions")
 suspend fun chat(@Header("Authorization") auth:String?,@Body body:RequestBody):ResponseBody
}
object Suggestions {
 private val client by lazy {OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
  .callTimeout(20,TimeUnit.SECONDS).addInterceptor {chain->
   val r=chain.proceed(chain.request())
   r.use {
    val b=requireNotNull(r.body)
    if(b.source().request(65537))throw java.io.IOException("response limit")
    r.newBuilder().body(b.bytes().toResponseBody(b.contentType())).build()
   }
  }.build()}
 suspend fun propose(mode:Mode,approved:Boolean,text:String,p:Provider,profile:Profile,transport:OkHttpClient=client):String=withContext(Dispatchers.IO){
  require(Sequences.safe(text) && text.length<=160)
  require(ProviderRouter.route(mode,Sequences.parse(text).isNotEmpty(),approved)==Route.REMOTE)
  val api=Retrofit.Builder().baseUrl(profile.validate(p)).client(transport).build().create(CompletionApi::class.java)
  fun msg(role:String,s:String)=JSONObject().put("role",role).put("content",s)
  val prompt="Classify app launch requests only. Return one to five distinct IDs separated by commas, no spaces, from ${Target.entries.joinToString { it.name }}. Return NONE for all other requests including edits, sending or purchases."
  val data=JSONObject().put("model",profile.model).put("messages",JSONArray().put(msg("system",prompt)).put(msg("user",text)))
  val response=api.chat(profile.secret.takeIf{it.isNotEmpty()}?.let{"Bearer $it"},data.toString().toRequestBody("application/json".toMediaType()))
  val raw=response.use {JSONObject(it.string()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")}
  val actions=Sequences.proposed(raw);require(actions.isNotEmpty());Sequences.command(actions)
 }
}
