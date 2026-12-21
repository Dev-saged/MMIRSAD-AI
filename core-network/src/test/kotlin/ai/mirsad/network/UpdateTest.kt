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
}
