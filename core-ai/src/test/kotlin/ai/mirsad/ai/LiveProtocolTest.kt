package ai.mirsad.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveProtocolTest {
 private val setup = LiveSetup("gpt-realtime", "cedar", "أنت بوب", listOf(LiveTool("phone", "do it", listOf("request" to "what"))))
 private fun obj(s: String) = Json.parseToJsonElement(s).jsonObject

 @Test fun openAiSessionShape() {
  val s = obj(OpenAiLive.setup(setup))
  assertEquals("session.update", s["type"]!!.jsonPrimitive.content)
  val session = s["session"]!!.jsonObject
  assertEquals("realtime", session["type"]!!.jsonPrimitive.content)
  assertEquals("24000", session["audio"]!!.jsonObject["input"]!!.jsonObject["format"]!!.jsonObject["rate"]!!.jsonPrimitive.content)
  assertEquals("cedar", session["audio"]!!.jsonObject["output"]!!.jsonObject["voice"]!!.jsonPrimitive.content)
  val tool = session["tools"]!!.jsonArray[0].jsonObject
  assertEquals("phone", tool["name"]!!.jsonPrimitive.content)
  assertEquals("request", tool["parameters"]!!.jsonObject["required"]!!.jsonArray[0].jsonPrimitive.content)
 }

 @Test fun openAiEvents() {
  assertEquals(listOf(LiveEvent.Ready), OpenAiLive.parse("""{"type":"session.updated","session":{}}"""))
  assertEquals(listOf(LiveEvent.Audio("AAA=")), OpenAiLive.parse("""{"type":"response.output_audio.delta","delta":"AAA="}"""))
  assertEquals(listOf(LiveEvent.UserSpeaking, LiveEvent.Interrupted), OpenAiLive.parse("""{"type":"input_audio_buffer.speech_started"}"""))
  val call = OpenAiLive.parse("""{"type":"response.function_call_arguments.done","call_id":"c1","name":"phone","arguments":"{\"request\":\"افتح واتساب\"}"}""").single() as LiveEvent.ToolCall
  assertEquals("c1", call.id); assertEquals("افتح واتساب", call.args["request"])
  val err = OpenAiLive.parse("""{"type":"error","error":{"type":"invalid_request_error","code":"invalid_api_key","message":"Incorrect API key"}}""").single() as LiveEvent.Failure
  assertEquals("auth", err.code)
 }

 @Test fun openAiToolResultThenResponse() {
  val r = OpenAiLive.toolResult("c1", "phone", "تم")
  assertEquals(2, r.size)
  assertEquals("c1", obj(r[0])["item"]!!.jsonObject["call_id"]!!.jsonPrimitive.content)
  assertEquals("response.create", obj(r[1])["type"]!!.jsonPrimitive.content)
 }

 @Test fun geminiSetupShape() {
  val s = obj(GeminiLive.setup(setup.copy(model = "gemini-live-1", voice = "Charon")))["setup"]!!.jsonObject
  assertEquals("models/gemini-live-1", s["model"]!!.jsonPrimitive.content)
  assertEquals("AUDIO", s["generationConfig"]!!.jsonObject["responseModalities"]!!.jsonArray[0].jsonPrimitive.content)
  val decl = s["tools"]!!.jsonArray[0].jsonObject["functionDeclarations"]!!.jsonArray[0].jsonObject
  assertEquals("phone", decl["name"]!!.jsonPrimitive.content)
  assertTrue(GeminiLive.url("gemini-live-1", "KEY").endsWith("?key=KEY"))
 }

 @Test fun geminiEvents() {
  assertEquals(listOf(LiveEvent.Ready), GeminiLive.parse("""{"setupComplete":{}}"""))
  val audio = GeminiLive.parse("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"BBB="}}]}}}""")
  assertEquals(listOf(LiveEvent.Audio("BBB=", 24_000)), audio)
  assertEquals(listOf(LiveEvent.UserSpeaking, LiveEvent.Interrupted), GeminiLive.parse("""{"serverContent":{"interrupted":true}}"""))
  val call = GeminiLive.parse("""{"toolCall":{"functionCalls":[{"id":"g1","name":"phone","args":{"request":"شغّل البلوتوث"}}]}}""").single() as LiveEvent.ToolCall
  assertEquals("g1", call.id); assertEquals("شغّل البلوتوث", call.args["request"])
  assertEquals(listOf(LiveEvent.TurnDone), GeminiLive.parse("""{"serverContent":{"turnComplete":true}}"""))
 }

 @Test fun geminiToolResponse() {
  val r = obj(GeminiLive.toolResult("g1", "phone", "تم")[0])
  val f = r["toolResponse"]!!.jsonObject["functionResponses"]!!.jsonArray[0].jsonObject
  assertEquals("g1", f["id"]!!.jsonPrimitive.content)
  assertEquals("تم", f["response"]!!.jsonObject["result"]!!.jsonPrimitive.content)
 }

 @Test fun textStartsATurn() {
  val o = OpenAiLive.text("افتح واتساب")
  assertEquals("input_text", obj(o[0])["item"]!!.jsonObject["content"]!!.jsonArray[0].jsonObject["type"]!!.jsonPrimitive.content)
  assertEquals("response.create", obj(o[1])["type"]!!.jsonPrimitive.content)
  val g = obj(GeminiLive.text("افتح واتساب")[0])["clientContent"]!!.jsonObject
  assertEquals("true", g["turnComplete"]!!.jsonPrimitive.content)
 }

 @Test fun errorClassification() {
  assertEquals("auth", LiveProtocol.classify("400", "API key not valid. Please pass a valid API key."))
  assertEquals("quota", LiveProtocol.classify("RESOURCE_EXHAUSTED", "quota exceeded"))
  assertEquals("not_found", LiveProtocol.classify("1008", "models/x is not found for API version v1beta"))
  assertEquals("other", LiveProtocol.classify(null, "socket reset"))
 }
}
