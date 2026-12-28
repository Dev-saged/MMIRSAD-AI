package ai.mirsad.ai

import ai.mirsad.common.ErrorCode
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class RealtimeTest {
 private fun p(id: String, kind: ProviderKind, keys: Int, priority: Int = 0, status: ConnectionStatus? = null, model: String = "") =
  RtProviderState(id, kind, model, keys, true, priority, status)

 @Before fun setup() { Cooldown.clear() }
 @After fun tearDown() { Cooldown.clear() }

 @Test fun onlyRealtimeProvidersWithKeys() {
  val plan = RealtimeRouter.plan(listOf(
   p("a", ProviderKind.GROQ, 2),        // لا يدعم اللحظي
   p("b", ProviderKind.OPENAI, 0),      // بلا مفاتيح
   p("c", ProviderKind.GEMINI, 1),
  ))
  assertEquals(listOf("c"), plan.map { it.providerId })
 }

 @Test fun everyKeyBecomesAnAttemptProviderMajor() {
  val plan = RealtimeRouter.plan(listOf(
   p("openai", ProviderKind.OPENAI, 3, priority = 0),
   p("gemini", ProviderKind.GEMINI, 2, priority = 1),
  ))
  assertEquals(
   listOf("openai#0", "openai#1", "openai#2", "gemini#0", "gemini#1"),
   plan.map { it.coolId },
  )
 }

 @Test fun defaultModelAndTransportFilled() {
  val a = RealtimeRouter.plan(listOf(p("g", ProviderKind.GEMINI, 1))).first()
  assertEquals("gemini-live-2.5-flash-preview", a.model)
  assertEquals(RtTransport.WEBSOCKET, a.transport)
  val o = RealtimeRouter.plan(listOf(p("o", ProviderKind.OPENAI, 1))).first()
  assertEquals(RtTransport.WEBRTC, o.transport)
 }

 @Test fun exhaustedKeyIsSkippedNotTheProvider() {
  val a0 = RtAttempt("o", ProviderKind.OPENAI, "gpt-realtime", 0, RtTransport.WEBRTC)
  assertEquals(RtRetry.NEXT_KEY, RealtimeRouter.classify(a0, ProviderException(ErrorCode.QUOTA)))
  val plan = RealtimeRouter.plan(listOf(p("o", ProviderKind.OPENAI, 2)))
  assertEquals(listOf("o#1"), plan.map { it.coolId })   // المفتاح 0 مبرَّد، 1 يبقى
 }

 @Test fun deadProviderCoolsWholeProvider() {
  val a = RtAttempt("o", ProviderKind.OPENAI, "bad", 0, RtTransport.WEBRTC)
  assertEquals(RtRetry.NEXT_PROVIDER, RealtimeRouter.classify(a, ProviderException(ErrorCode.NOT_FOUND)))
  val plan = RealtimeRouter.plan(listOf(p("o", ProviderKind.OPENAI, 3), p("g", ProviderKind.GEMINI, 1)))
  assertEquals(listOf("g"), plan.map { it.providerId })  // المزود كله مبرَّد
 }

 @Test fun networkRetriesSameAttempt() {
  val a = RtAttempt("g", ProviderKind.GEMINI, "m", 0, RtTransport.WEBSOCKET)
  assertEquals(RtRetry.RETRY, RealtimeRouter.classify(a, ProviderException(ErrorCode.NETWORK)))
  assertTrue(!Cooldown.cooling(a.coolId))  // الشبكة لا تبرّد المفتاح
 }

 @Test fun erroredProviderGoesLast() {
  val plan = RealtimeRouter.plan(listOf(
   p("bad", ProviderKind.OPENAI, 1, priority = 0, status = ConnectionStatus.ERROR),
   p("ok", ProviderKind.GEMINI, 1, priority = 5),
  ))
  assertEquals(listOf("ok", "bad"), plan.map { it.providerId })
 }

 @Test fun realtimeModelDetection() {
  assertTrue(Realtime.isRealtimeModel(ProviderKind.OPENAI, "gpt-realtime"))
  assertTrue(Realtime.isRealtimeModel(ProviderKind.GEMINI, "models/gemini-live-2.5-flash-preview"))
  assertTrue(!Realtime.isRealtimeModel(ProviderKind.OPENAI, "gpt-4o"))
 }
}
