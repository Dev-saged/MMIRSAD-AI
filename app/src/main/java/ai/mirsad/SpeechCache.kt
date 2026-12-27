package ai.mirsad

import ai.mirsad.voice.Speech
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

/** صوت الجمل القصيرة المتكررة محفوظ على الهاتف: «نعم؟» و«تمام الحمد لله» تخرج فوراً بلا توليد. */
class SpeechCache(ctx: Context) {
 private val dir = File(ctx.cacheDir, "voice").apply { mkdirs() }

 fun key(text: String, voice: String, tone: String, rate: Float) = MessageDigest.getInstance("SHA-1").digest("$voice|$tone|$rate|${text.trim()}".toByteArray()).joinToString("") { "%02x".format(it) }

 fun fits(text: String) = text.trim().length in 1..MAX_CHARS

 suspend fun get(key: String): Speech? = withContext(Dispatchers.IO) {
  val f = File(dir, "$key.pcm").takeIf { it.isFile } ?: return@withContext null
  runCatching {
   DataInputStream(f.inputStream().buffered()).use { i ->
    val rate = i.readInt(); val n = i.readInt(); val pcm = ShortArray(n) { i.readShort() }
    f.setLastModified(System.currentTimeMillis())
    Speech(rate, flow { var at = 0; while (at < pcm.size) { val end = minOf(pcm.size, at + rate / 2); emit(pcm.copyOfRange(at, end)); at = end } })
   }
  }.getOrNull()
 }

 /** يمرر الكلام كما هو ويحفظ نسخة منه إن اكتمل. */
 fun keep(key: String, speech: Speech): Speech {
  val parts = ArrayList<ShortArray>()
  return Speech(speech.rate, speech.chunks.onEach { parts += it }.onCompletion { e ->
   if (e == null && speech.lost() == null && parts.isNotEmpty()) withContext(Dispatchers.IO) { save(key, speech.rate, parts) }
  }, speech.lost)
 }

 private fun save(key: String, rate: Int, parts: List<ShortArray>) = runCatching {
  val tmp = File(dir, "$key.tmp")
  DataOutputStream(tmp.outputStream().buffered()).use { o -> o.writeInt(rate); o.writeInt(parts.sumOf { it.size }); parts.forEach { p -> p.forEach { o.writeShort(it.toInt()) } } }
  tmp.renameTo(File(dir, "$key.pcm"))
  dir.listFiles { f -> f.extension == "pcm" }?.sortedByDescending { it.lastModified() }?.drop(MAX_FILES)?.forEach { it.delete() }
 }

 fun has(key: String) = File(dir, "$key.pcm").isFile

 private companion object { const val MAX_CHARS = 90; const val MAX_FILES = 80 }
}
