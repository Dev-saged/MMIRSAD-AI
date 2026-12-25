package ai.mirsad.ai

import ai.mirsad.common.ErrorCode
import ai.mirsad.network.Connection
import ai.mirsad.planner.ParseResult
import ai.mirsad.tools.PlanSource
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class AiTest {
 private fun fake(handler: (Request) -> Pair<Int, String>): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
  val r = chain.request(); val (code, body) = handler(r)
  Response.Builder().code(code).message("x").protocol(okhttp3.Protocol.HTTP_1_1).request(r).body(body.toResponseBody()).build()
 }.build()

 private val openai = ProviderConfig("1", ProviderKind.OPENAI, "o", ProviderKind.OPENAI.defaultUrl, "gpt-test", Connection.HTTPS)
 private val anthropic = ProviderConfig("2", ProviderKind.ANTHROPIC, "a", ProviderKind.ANTHROPIC.defaultUrl, "claude-test", Connection.HTTPS)

 @Test fun anthropicMessagesShape() = runBlocking {
  val c = ChatClient(fake { r ->
   assertEquals("/v1/messages", r.url.encodedPath); assertEquals("k", r.header("x-api-key")); assertNull(r.header("Authorization"))
   200 to """{"content":[{"type":"text","text":"OK"}]}"""
  })
  assertEquals("OK", c.complete(anthropic, "k", "s", "u").text)
 }

 @Test fun openAiToolCallsDetected() = runBlocking {
  val c = ChatClient(fake { r -> assertEquals("Bearer k", r.header("Authorization")); 200 to """{"choices":[{"message":{"content":null,"tool_calls":[{"id":"1"}]}}]}""" })
  assertTrue(c.complete(openai, "k", "s", "u", withTool = true).toolCalled)
 }

 @Test fun quotaFallsBackToNextProvider() = runBlocking {
  var calls = 0
  val (cfg, out) = Router.firstSuccess(listOf(openai, anthropic)) { p -> calls++; if (p.id == "1") throw ProviderException(ErrorCode.QUOTA, 429) else "ok" }
  assertEquals("2", cfg.id); assertEquals("ok", out); assertEquals(2, calls)
 }

 @Test fun anyRefusalMovesToTheNextProvider() = runBlocking {
  for (e in listOf(ProviderException(ErrorCode.UNKNOWN, 400), ProviderException(ErrorCode.NOT_FOUND, 404))) {
   val failed = mutableListOf<String>()
   val (cfg, _) = Router.firstSuccess(listOf(openai, anthropic), { c, _ -> failed += c.id }) { p -> if (p.id == "1") throw e else "ok" }
   assertEquals("2", cfg.id); assertEquals(listOf("1"), failed)
  }
  assertThrows(ProviderException::class.java) { runBlocking { Router.firstSuccess(listOf(openai, anthropic)) { throw ProviderException(ErrorCode.UNKNOWN, 400) } } }
  Unit
 }

 @Test fun aRetiredModelIsNamedAsSuch() = runBlocking {
  val c = ChatClient(fake { 400 to """{"error":{"code":"model_decommissioned","message":"The model `llama-3.3-70b-versatile` has been decommissioned and is no longer supported."}}""" })
  val e = runCatching { c.complete(openai, "sk-abcdefghijklmnopqrstuvwxyz", "s", "u") }.exceptionOrNull() as ProviderException
  assertEquals(ErrorCode.NOT_FOUND, e.code); assertTrue(e.message!!.contains("decommissioned"))
  val leak = ChatClient(fake { 401 to """{"error":{"message":"Bad key gsk_abcdefghijklmnopqrstuvwxyz0123"}}""" })
  assertFalse((runCatching { leak.complete(openai, "k", "s", "u") }.exceptionOrNull()!!.message!!).contains("gsk_abc"))
 }

 @Test fun thinkingModelsGetRoomAndNoTemperature() = runBlocking {
  var body = ""
  val c = ChatClient(fake { r -> body = okio.Buffer().also { r.body!!.writeTo(it) }.readUtf8(); 200 to """{"choices":[{"message":{"content":"{}"}}]}""" })
  c.complete(openai.copy(kind = ProviderKind.GEMINI, modelId = "gemini-3.5-flash-lite"), "k", "s", "u", maxTokens = 500, json = true)
  assertFalse(body, body.contains("temperature")); assertTrue(body, body.contains("\"max_tokens\":2000") && body.contains("reasoning_effort") && body.contains("json_object"))
  c.complete(openai, "k", "s", "u", maxTokens = 500)
  assertTrue(body, body.contains("temperature") && !body.contains("reasoning_effort"))
 }

 @Test fun routerRespectsUsageAndVision() {
  val v = openai.copy(capabilities = Capabilities(vision = false))
  assertTrue(Router.candidates(listOf(v), Usage.PLANNING, needVision = true).isEmpty())
  assertEquals(1, Router.candidates(listOf(v.copy(capabilities = Capabilities())), Usage.PLANNING, true).size)
  assertTrue(Router.candidates(listOf(openai.copy(enabled = false)), Usage.PLANNING, false).isEmpty())
 }

 @Test fun testerReportsKeyRejected() = runBlocking {
  val t = ProviderTester(ChatClient(fake { r -> if (r.url.encodedPath.endsWith("models")) 401 to "{}" else 200 to "{}" }))
  val rep = t.run(openai, "bad", false, false, false)
  assertEquals(ConnectionStatus.ERROR, rep.status); assertEquals(CheckStatus.FAIL, rep.of("key")?.status)
 }

 @Test fun testerFullPass() = runBlocking {
  val t = ProviderTester(ChatClient(fake { r ->
   when {
    r.url.encodedPath.endsWith("models") -> 200 to """{"data":[{"id":"gpt-test"}]}"""
    else -> 200 to """{"choices":[{"message":{"content":"OK"}}]}"""
   }
  }))
  val rep = t.run(openai, "k", false, false, false)
  assertEquals(ConnectionStatus.CONNECTED, rep.status); assertEquals(CheckStatus.PASS, rep.of("model")?.status); assertNotNull(rep.latencyMs)
 }

 @Test fun testerRejectsInsecureUrl() = runBlocking {
  val rep = ProviderTester(ChatClient(fake { 200 to "{}" })).run(openai.copy(baseUrl = "http://api.example.com"), "k", false, false, false)
  assertEquals(CheckStatus.FAIL, rep.of("url")?.status)
 }

 @Test fun modelPlannerGoesThroughStrictParser() = runBlocking {
  val ok = ModelPlanner({ _, _ -> """{"steps":[{"verb":"open_app","app":"YouTube"}]}""" }, PlanSource.CLOUD_MODEL).plan("open youtube", null, emptyList(), false)
  assertTrue(ok is ParseResult.Ok)
  val bad = ModelPlanner({ _, _ -> """{"steps":[{"verb":"run_shell","cmd":"x"}]}""" }, PlanSource.CLOUD_MODEL).plan("x", null, emptyList(), false)
  assertTrue(bad is ParseResult.Rejected)
 }
}
