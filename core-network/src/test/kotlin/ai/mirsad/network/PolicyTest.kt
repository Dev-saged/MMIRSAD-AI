package ai.mirsad.network

import org.junit.Assert.*
import org.junit.Test

class PolicyTest {
 /** بلا إنترنت: من يعالج IOException يجب أن يلتقط خطأ الشبكة، وإلا سقط التطبيق عند الفتح. */
 @Test fun lostNetworkIsAnIOException() {
  val refused = okhttp3.Request.Builder().url("http://127.0.0.1:1/version.json").build()
  val caught = try { kotlinx.coroutines.runBlocking { Http.client().newCall(refused).await() }; null } catch (e: java.io.IOException) { e }
  assertTrue(caught.toString(), caught is NetworkException)
 }
 @Test fun httpsRequired() {
  assertNotNull(EndpointPolicy.validate("https://api.openai.com/v1", Connection.HTTPS))
  assertNull(EndpointPolicy.validate("http://api.openai.com/v1", Connection.HTTPS))
  assertNull(EndpointPolicy.validate("http://example.org", Connection.LAN))
 }
 @Test fun lanOnlyPrivate() {
  for (u in listOf("http://192.168.1.10:11434/v1", "http://10.0.0.5:1234", "http://localhost:1234/v1", "http://pc.local:11434")) assertNotNull(u, EndpointPolicy.validate(u, Connection.LAN))
  assertNull(EndpointPolicy.validate("http://172.32.0.1", Connection.LAN))
 }
 @Test fun noCredentialsOrQuery() {
  for (u in listOf("https://user:pw@example.org", "https://example.org/?k=1", "https://example.org/#x")) assertNull(u, EndpointPolicy.validate(u, Connection.HTTPS))
 }
 @Test fun keysAndModels() {
  assertTrue(EndpointPolicy.validKey("sk-abc_123")); assertFalse(EndpointPolicy.validKey("a b")); assertFalse(EndpointPolicy.validModel("gpt 4"))
 }
}
