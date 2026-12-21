package ai.mirsad

import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ProviderTest {
 @Test fun nativeMessages(){
  val client=OkHttpClient.Builder().addInterceptor {chain->
   val r=chain.request();assertEquals("/v1/messages",r.url.encodedPath)
   assertEquals("2023-06-01",r.header("anthropic-version"));assertNull(r.header("Authorization"))
   val payload="""{"content":[{"type":"text","text":"MAPS"}]}"""
   Response.Builder().code(200).message("OK").protocol(Protocol.HTTP_1_1).request(r).body(payload.toResponseBody()).build()
  }.build()
  val p=Provider.Anthropic
  assertEquals("Open Maps",runBlocking{Suggestions.propose(Mode.CLOUD,true,"Open Maps",p,Profile(p.endpoint,"test",""),client)})
 }
 @Test fun quota(){
  val client=OkHttpClient.Builder().addInterceptor {chain->
   calls++;Response.Builder().code(429).message("Quota").protocol(Protocol.HTTP_1_1).request(chain.request()).body("{}".toResponseBody()).build()
  }.build()
  val error=assertThrows(retrofit2.HttpException::class.java){runBlocking{Suggestions.propose(Mode.CLOUD,true,"Open Maps",Provider.OpenAI,profile,client)}}
  assertEquals(429,error.code());assertEquals(1,calls)
 }
 private val profile=Profile(Provider.OpenAI.endpoint,"test-model","")
 private var calls=0
 private fun request(output:String?,mode:Mode=Mode.CLOUD,approved:Boolean=true):String {
  val client=OkHttpClient.Builder().addInterceptor {chain->
   calls++
   val request=chain.request()
   assertEquals("/v1/chat/completions",request.url.encodedPath)
   assertNull(request.header("Authorization"))
   if(output==null)throw IOException("offline")
   val payload="""{"choices":[{"message":{"content":"$output"}}]}"""
   Response.Builder().code(200).message("OK").protocol(Protocol.HTTP_1_1).request(request).body(payload.toResponseBody()).build()
  }.build()
  return runBlocking {Suggestions.propose(mode,approved,"Open Maps",Provider.OpenAI,profile,client)}
 }
 @Test fun localIsolation(){for(m in listOf(Mode.LOCAL,Mode.HYBRID))assertThrows(IllegalArgumentException::class.java){request("MAPS",m)};assertEquals(0,calls)}
 @Test fun requireApproval(){assertThrows(IllegalArgumentException::class.java){request("MAPS",approved=false)};assertEquals(0,calls)}
 @Test fun offline(){assertThrows(IOException::class.java){request(null)};assertEquals(1,calls)}
 @Test fun valid(){assertEquals("Open Maps then Open Chrome",request("MAPS,CHROME"))}
 @Test fun rejectInstructions(){assertThrows(IllegalArgumentException::class.java){request("MAPS then send a message")}}
 @Test fun binding(){assertThrows(IllegalArgumentException::class.java){profile.validate(Provider.Groq)}}
 @Test fun https(){for(u in listOf("http://example.org","https://example.org/?q=a","https://user@example.org"))assertThrows(IllegalArgumentException::class.java){Profile(u,"test","").validate(Provider.Custom)}}
}
