package ai.mirsad.voice

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class SpeechTest {
 private val tashkeel by lazy { Tashkeel(File("src/main/assets/tashkeel.bin").inputStream()) }

 // متجهات محفوظة من النموذج الأصلي على ONNX Runtime
 @Test fun matchesTheOriginalModel() {
  val lines = javaClass.getResourceAsStream("/tashkeel-vectors.txt")!!.bufferedReader().readLines().filter { it.isNotBlank() }
  assertTrue(lines.size >= 5)
  for (l in lines) {
   val (ids, want) = l.split('|').map { p -> p.split(' ').map { it.toInt() }.toIntArray() }
   assertArrayEquals(want, tashkeel.predict(ids))
  }
 }

 @Test fun marksArabicAndKeepsTheRest() {
  val src = "أهلاً، أنا مرصاد. فتحت YouTube الساعة 10:12.\nتم"
  val out = tashkeel.diacritize(src)
  assertTrue(out.count { it in Tashkeel.MARKS } > 10)
  assertEquals(src.filter { it !in Tashkeel.MARKS }, out.filter { it !in Tashkeel.MARKS })
  assertEquals("Hello 12", tashkeel.diacritize("Hello 12"))
  assertEquals(1, tashkeel.diacritize("شيئاً").count { it == '\u064B' })
  assertTrue(tashkeel.diacritize("م\u064Fح\u064Eم\u064E\u0651د هنا").startsWith("م\u064Fح\u064Eم\u0651\u064Eد"))
  assertTrue(tashkeel.diacritize("أوقفت المهمة.").endsWith("ه."))
  assertFalse("shadda first", Regex("[\u064B-\u0650]\u0651").containsMatchIn(tashkeel.diacritize("أنهيت كل المهام ورددت على سارة")))
 }

 @Test fun polishNeverClipsAndFadesEdges() {
  val rate = 22_050
  val loud = FloatArray(rate) { 0.3f + 1.4f * sin(2 * PI * 220 * it / rate).toFloat() }
  val out = PcmPolish.polish(loud, rate)
  assertEquals(0, out[0].toInt())
  assertEquals(0, out[rate - 1].toInt())
  assertTrue(out.maxOf { abs(it.toInt()) } in 25_000..28_000)
  assertTrue(abs(out.slice(rate / 2 until rate / 2 + 2205).average()) < 300)
  assertEquals(0, PcmPolish.polish(FloatArray(0), rate).size)
 }

 @Test fun readsLittleEndianPcm() { assertEquals(-1f, PcmPolish.floats(byteArrayOf(0, 0x80.toByte()))[0], 0f) }
}
