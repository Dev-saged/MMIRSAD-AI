package ai.mirsad.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * تشفير AES-GCM بمفتاح لا يغادر Android Keystore.
 * الـAAD يربط النص المشفر بمكانه فلا يمكن نقله لحقل آخر.
 */
class SecretBox(private val alias: String) {
 @Synchronized private fun key(): SecretKey {
  val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
  (store.getKey(alias, null) as? SecretKey)?.let { return it }
  return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
   init(
    KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
     .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
     .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
     .setKeySize(256)
     .build()
   )
  }.generateKey()
 }

 fun seal(plain: ByteArray, aad: String): String {
  val c = Cipher.getInstance("AES/GCM/NoPadding")
  c.init(Cipher.ENCRYPT_MODE, key())
  c.updateAAD(aad.toByteArray())
  return Base64.encodeToString(c.iv + c.doFinal(plain), Base64.NO_WRAP)
 }

 fun open(blob: String, aad: String): ByteArray {
  val bytes = Base64.decode(blob, Base64.NO_WRAP)
  require(bytes.size > 28)
  val c = Cipher.getInstance("AES/GCM/NoPadding")
  c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
  c.updateAAD(aad.toByteArray())
  return c.doFinal(bytes, 12, bytes.size - 12)
 }

 fun sealText(text: String, aad: String) = seal(text.toByteArray(Charsets.UTF_8), aad)
 fun openText(blob: String, aad: String) = String(open(blob, aad), Charsets.UTF_8)

 /** حذف المفتاح يجعل كل البيانات المشفرة به غير قابلة للقراءة (مسح تشفيري). */
 fun destroy() {
  val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
  if (store.containsAlias(alias)) store.deleteEntry(alias)
 }
}

/** أسماء المفاتيح المعتمدة لكل نوع بيانات. */
object Keys {
 const val PROVIDERS = "mirsad.providers.v2"
 const val HISTORY = "mirsad.history.v1"
 const val MEMORY = "mirsad.memory.v1"
 const val SKILLS = "mirsad.skills.v1"
 const val MCP = "mirsad.mcp.v1"
 const val AUTO = "mirsad.auto.v1"
}

/** واجهة مختصرة تسمح باختبار المستودعات دون Keystore. */
interface TextSealer {
 fun seal(text: String, aad: String): String
 fun open(blob: String, aad: String): String
}

fun SecretBox.asSealer() = object : TextSealer {
 override fun seal(text: String, aad: String) = sealText(text, aad)
 override fun open(blob: String, aad: String) = openText(blob, aad)
}
