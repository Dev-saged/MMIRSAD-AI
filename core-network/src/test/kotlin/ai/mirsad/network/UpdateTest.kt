package ai.mirsad.network

import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
 @Test fun parsesVersionFile() {
  val r = UpdatePolicy.parse("""{"version":"0.9.0","versionCode": 10,"name":"MIRSAD AI"}""")!!
  assertEquals(10, r.code); assertTrue(UpdatePolicy.isNewer(r, 9)); assertFalse(UpdatePolicy.isNewer(r, 10))
  assertNull(UpdatePolicy.parse("""{"version":"x","versionCode":1}"""))
  assertNull(UpdatePolicy.parse("not json"))
 }
 @Test fun hostsAndSigners() {
  assertTrue(UpdatePolicy.allowedHost("https", "objects.githubusercontent.com"))
  assertFalse(UpdatePolicy.allowedHost("http", "github.com"))
  assertFalse(UpdatePolicy.allowedHost("https", "github.com.evil.io"))
  val pin = setOf(UpdatePolicy.CERT_SHA256)
  assertTrue(UpdatePolicy.signerOk(pin, pin))
  assertFalse(UpdatePolicy.signerOk(setOf("aa"), setOf("aa")))
  assertFalse(UpdatePolicy.signerOk(pin, setOf("bb")))
 }
 @org.junit.Test fun highlightsFromReleaseNotes() {
  val md = "# MIRSAD AI 1.4.0\n\n## الإضافات\n- **مزودون مجانيون بنقرة** (الذكاء): Gemini وGroq\n  - تفصيل داخلي\n- **صوت بشري**: 20 صوتاً\n\n## المميزات\n- شيء آخر\n"
  org.junit.Assert.assertEquals(listOf("مزودون مجانيون بنقرة", "صوت بشري"), UpdatePolicy.highlights(md))
 }
}
