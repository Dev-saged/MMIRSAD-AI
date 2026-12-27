package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

enum class SheetOp(val sign: String, val ar: String, val en: String) { ADD("+", "جمعت", "Added"), SUB("-", "طرحت", "Subtracted"), MUL("*", "ضربت", "Multiplied"), DIV("/", "قسمت", "Divided") }

/** عمود بترتيبه (من صفر) أو باسم عنوانه في أول صف. */
sealed interface Col {
 data class At(val i: Int) : Col
 data class Named(val name: String) : Col
}

/** «اجمع العمود الأول مع الثاني وحط النتيجة في الثالث» بعد فهمه. [out] فارغ يعني أول عمود بعد العمودين. [file] ما ذكره من اسم الملف. */
data class SheetOrder(val op: SheetOp, val a: Col, val b: Col, val out: Col?, val file: String?) {
 companion object {
  private val FILE = Regex("(?:^| )[وف]?(?:ملف|ملفي|الملف|اكسل|الاكسل|اكسيل|الاكسيل|excel|xlsx|csv|جدول|الجدول|شيت|الشيت|sheet|spreadsheet)(?: |$)")
  private val COLUMN = setOf("عمود", "العمود", "column", "col", "خانه", "الخانه")
  private val OPS = listOf(
   SheetOp.SUB to Regex("(?:^| )[وف]?[بيت]?(?:اطرح|طرح|ناقص|الفرق|فرق|subtract|minus|difference)"),
   SheetOp.MUL to Regex("(?:^| )[وف]?[بيت]?(?:اضرب|ضرب|حاصل ضرب|multiply|times|product)"),
   SheetOp.DIV to Regex("(?:^| )[وف]?[بيت]?(?:اقسم|قسم|قسمه|divide)"),
   SheetOp.ADD to Regex("(?:^| )[وف]?[بيت]?(?:اجمع|جمع|اجمعلي|مجموع|زائد|add|sum|plus)"),
  )
  private val ORD = mapOf("اول" to 0, "الاول" to 0, "اولاني" to 0, "ثاني" to 1, "الثاني" to 1, "التاني" to 1, "تاني" to 1, "ثالث" to 2, "الثالث" to 2, "التالت" to 2, "تالت" to 2,
   "رابع" to 3, "الرابع" to 3, "خامس" to 4, "الخامس" to 4, "سادس" to 5, "السادس" to 5, "سابع" to 6, "السابع" to 6, "ثامن" to 7, "الثامن" to 7, "تاسع" to 8, "التاسع" to 8, "عاشر" to 9, "العاشر" to 9,
   "first" to 0, "second" to 1, "third" to 2, "fourth" to 3, "fifth" to 4, "sixth" to 5)
  private val SKIP = setOf("مع", "و", "في", "ب", "علي", "الي", "من", "و", "with", "and", "in", "into", "to", "of", "the", "by", "from", "the", "a", "an")
  private val ENDS = setOf("واجمع", "اجمع", "وحط", "حط", "واكتب", "اكتب", "وضع", "ضع", "و", "مع", "في", "and", "then", "add", "sum")

  /** الكلام عن ملف جدول وحساب بين عمودين، أو null إن لم يكن كذلك. */
  fun of(text: String): SheetOrder? {
   val n = TextSafety.normalizeArabic(TextSafety.clean(text, 400)).replace(Regex("[،,؟?!:«»\"]|\\.(?!\\w)"), " ").replace(Regex("\\s+"), " ").trim()
   if (!FILE.containsMatchIn(n) && COLUMN.none { " $it " in " $n " }) return null
   val op = OPS.firstOrNull { it.second.containsMatchIn(n) }?.first ?: return null
   val w = n.split(' ')
   val refs = ArrayList<Col>()
   var afterColumn = false
   for (i in w.indices) {
    val raw = w[i]
    // «العمود A»: الحرف وحده اسم عمود، و«a» بعد غيره أداة تعريف
    if (afterColumn && raw in setOf("رقم", "number", "no")) continue
    if (raw in SKIP && !(afterColumn && raw.length == 1)) { afterColumn = false; continue }
    if (raw in COLUMN || raw in setOf("والعمود", "بالعمود", "للعمود", "عالعمود", "columns", "العمودين", "عمودين")) { afterColumn = true; continue }
    val t = raw.removePrefix("و").let { if (it in ORD) it else raw }.let { x -> if (x !in ORD && x.length > 3 && (x.startsWith("ب") || x.startsWith("ل") || x.startsWith("ف"))) x.drop(1) else x }
    val c: Col? = ORD[t]?.let { Col.At(it) } ?: ORD[raw]?.let { Col.At(it) }
     ?: if (afterColumn) letter(raw) ?: number(raw) ?: near(raw) ?: name(raw) else null
    if (c != null) { refs += c; afterColumn = false; continue }
    if (raw !in SKIP) afterColumn = false
   }
   val cols = refs.distinct()
   if (cols.size < 2) return null
   return SheetOrder(op, cols[0], cols[1], cols.getOrNull(2), file(w))
  }

  /** «ابثاني» كما يُكتب على عجل: حرف واحد مختلف عن ترتيب معروف. */
  private fun near(t: String) = if (t.length < 5) null else ORD.entries.firstOrNull { (k, _) -> k.length >= 5 && kotlin.math.abs(k.length - t.length) <= 1 && WordsDistance.of(k, t) <= 1 }?.let { Col.At(it.value) }

  private fun letter(t: String) = t.takeIf { it.matches(Regex("[a-z]{1,2}")) }?.let { Col.At(Sheets.index(it.uppercase())) }
  private fun number(t: String) = Sheets.digits(t).toIntOrNull()?.takeIf { it in 1..200 }?.let { Col.At(it - 1) }
  private fun name(t: String) = t.takeIf { it.length >= 2 && it !in SKIP && it !in ENDS && !it.startsWith("و") && it.none(Char::isDigit) }?.let { Col.Named(it) }

  /** «ملف المبيعات» أو «sales.xlsx»؛ «ملف الإكسل» وحده ليس اسماً. */
  private fun file(w: List<String>): String? {
   w.firstOrNull { it.matches(Regex(".+\\.(xlsx|xlsm|csv|xls)")) }?.let { return it }
   val i = w.indexOfFirst { it == "ملف" || it == "الملف" || it == "ملفي" || it == "file" }
   if (i < 0) return null
   val name = w.drop(i + 1).takeWhile { it !in ENDS && it !in COLUMN && OPS.none { o -> o.second.containsMatchIn(it) } && !it.startsWith("و") }
    .filterNot { it in setOf("اكسل", "الاكسل", "اكسيل", "الاكسيل", "excel", "الجدول", "جدول", "شيت", "الشيت", "اللي", "الي", "ال", "csv", "xlsx") }
   return name.take(3).joinToString(" ").ifBlank { null }
  }
 }
}

/** ما حدث للملف، بكلام يقال لصاحبه. */
sealed interface SheetOutcome {
 data class Done(val rows: Int, val out: Int, val example: String?, val skipped: Int, val sheet: String?) : SheetOutcome
 /** خانات في عمود النتيجة فيها بيانات سيُكتب فوقها. */
 data class Occupied(val cells: List<String>, val out: Int) : SheetOutcome
 data class Problem(val ar: String, val en: String) : SheetOutcome
}

/** يحسب بين عمودين ويكتب في ثالث داخل xlsx أو csv نفسه، ولا يغيّر شيئاً آخر في الملف. */
object Sheets {
 fun index(letters: String): Int = letters.fold(0) { a, c -> a * 26 + (c - 'A' + 1) } - 1
 fun letters(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { val r = (n - 1) % 26; sb.insert(0, 'A' + r); n = (n - 1) / 26 }; return sb.toString() }
 fun digits(s: String) = s.map { c -> when (c) { in '٠'..'٩' -> '0' + (c - '٠'); in '۰'..'۹' -> '0' + (c - '۰'); '٫' -> '.'; else -> c } }.joinToString("")

 /** رقم مكتوب كما يكتبه الناس: «٥»، «1,500»، « 7 ». null إن لم يكن رقماً. */
 fun number(raw: String?): BigDecimal? {
  val s = digits(raw ?: return null).trim().replace("\u200f", "").replace("\u200e", "")
  if (s.isEmpty()) return null
  val plain = if (s.matches(Regex("-?\\d{1,3}(,\\d{3})+(\\.\\d+)?"))) s.replace(",", "") else s
  return plain.takeIf { it.matches(Regex("-?\\d+(\\.\\d+)?([eE]-?\\d+)?")) }?.toBigDecimalOrNull()
 }

 fun compute(op: SheetOp, a: BigDecimal, b: BigDecimal): BigDecimal? = when (op) {
  SheetOp.ADD -> a + b; SheetOp.SUB -> a - b; SheetOp.MUL -> a * b
  SheetOp.DIV -> if (b.signum() == 0) null else a.divide(b, MathContext.DECIMAL64)
 }.let { r -> r?.round(MathContext(15))?.stripTrailingZeros()?.let { if (it.scale() < 0) it.setScale(0) else it } }

 fun show(v: BigDecimal) = v.toPlainString()

 fun run(file: File, o: SheetOrder, overwrite: Boolean): SheetOutcome = when (file.extension.lowercase()) {
  "xlsx", "xlsm" -> Xlsx(file).run(o, overwrite)
  "csv" -> Csv(file).run(o, overwrite)
  "xls" -> SheetOutcome.Problem("الملف بصيغة xls القديمة. احفظه بصيغة xlsx من تطبيق الجداول ثم أعد الطلب.", "This is an old .xls file. Save it as .xlsx in your spreadsheet app, then ask again.")
  else -> SheetOutcome.Problem("هذا ليس ملف جداول أعرفه.", "That isn't a spreadsheet file I can read.")
 }

 /** صف بخلاياه المقروءة: عمود ← نص. */
 internal class Row(val number: Int, val values: Map<Int, String>)

 /** يحل أعمدة الأمر على الصفوف: الأسماء من صف العناوين. */
 internal fun resolve(o: SheetOrder, rows: List<Row>): Triple<Int, Int, Int>? {
  val head = rows.firstOrNull { r -> r.values.values.any { number(it) == null && it.isNotBlank() } }
  fun col(c: Col): Int? = when (c) {
   is Col.At -> c.i
   is Col.Named -> head?.values?.entries?.firstOrNull { (_, v) -> TextSafety.normalizeArabic(v).let { h -> h == c.name || h.removePrefix("ال") == c.name.removePrefix("ال") || h.split(' ').any { it == c.name } } }?.key
  }
  val a = col(o.a) ?: return null; val b = col(o.b) ?: return null
  val out = o.out?.let { col(it) } ?: (maxOf(a, b) + 1)
  return Triple(a, b, out).takeIf { out != a && out != b }
 }

 /** الحساب لكل صف فيه رقمان؛ العناوين والصفوف الناقصة تُترك. */
 internal fun plan(o: SheetOrder, rows: List<Row>, a: Int, b: Int): Pair<Map<Int, BigDecimal>, Int> {
  val out = LinkedHashMap<Int, BigDecimal>(); var skipped = 0
  for (r in rows) {
   val x = number(r.values[a]); val y = number(r.values[b])
   if (x == null || y == null) { if (x != null || y != null) skipped++; continue }
   compute(o.op, x, y)?.let { out[r.number] = it } ?: skipped++
  }
  return out to skipped
 }

 internal fun missing(o: SheetOrder) = SheetOutcome.Problem(
  "لم أجد العمود " + listOf(o.a, o.b, o.out).filterIsInstance<Col.Named>().joinToString("، ") { "«${it.name}»" } + " بين عناوين الصف الأول.",
  "I couldn't find that column among the first row's titles.")

 internal fun none() = SheetOutcome.Problem("لم أجد صفاً فيه رقمان في العمودين. تأكد أن الأرقام في أول عمودين أو قل اسم العمود.", "No row has numbers in both columns. Check the columns or say their titles.")
}

private class Xlsx(private val file: File) {
 private fun decode(s: String) = s.replace(Regex("&#x([0-9a-fA-F]+);")) { String(Character.toChars(it.groupValues[1].toInt(16))) }
  .replace(Regex("&#(\\d+);")) { String(Character.toChars(it.groupValues[1].toInt())) }
  .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")

 private fun attr(attrs: String, name: String) = Regex("(?:^|\\s)$name=\"([^\"]*)\"").find(attrs)?.groupValues?.get(1)

 private class CellAt(val col: Int, val start: Int, val end: Int, val attrs: String, val body: String?)

 fun run(o: SheetOrder, overwrite: Boolean): SheetOutcome {
  val entries = LinkedHashMap<String, ByteArray>(); val times = HashMap<String, Long>()
  try {
   ZipFile(file).use { z -> z.entries().asSequence().forEach { e -> if (!e.isDirectory) { entries[e.name] = z.getInputStream(e).readBytes(); times[e.name] = e.time } } }
  } catch (e: Exception) { return SheetOutcome.Problem("تعذّر فتح الملف: يبدو تالفاً أو محمياً بكلمة مرور.", "I couldn't open the file: it seems damaged or password protected.") }
  val (path, sheetName) = firstSheet(entries) ?: return SheetOutcome.Problem("لم أجد ورقة داخل الملف.", "There is no sheet inside the file.")
  val xml = entries[path]?.toString(Charsets.UTF_8) ?: return SheetOutcome.Problem("لم أجد ورقة داخل الملف.", "There is no sheet inside the file.")
  val shared = entries["xl/sharedStrings.xml"]?.toString(Charsets.UTF_8)?.let { s -> Regex("<(?:\\w+:)?si>(.*?)</(?:\\w+:)?si>", RegexOption.DOT_MATCHES_ALL).findAll(s).map { si -> Regex("<(?:\\w+:)?t(?:\\s[^>]*)?>(.*?)</(?:\\w+:)?t>", RegexOption.DOT_MATCHES_ALL).findAll(si.groupValues[1]).joinToString("") { decode(it.groupValues[1]) } }.toList() }.orEmpty()
  val p = Regex("<(\\w+:)?sheetData\\b").find(xml)?.groupValues?.get(1).orEmpty()
  val q = Regex.escape(p)
  val dataStart = xml.indexOf("<${p}sheetData"); val dataEnd = xml.indexOf("</${p}sheetData>")
  if (dataStart < 0) return SheetOutcome.Problem("الورقة فارغة.", "The sheet is empty.")
  val rowRe = Regex("<${q}row\\b([^>]*?)(/>|>(.*?)</${q}row>)", RegexOption.DOT_MATCHES_ALL)
  val cellRe = Regex("<${q}c\\b([^>]*?)(?:/>|>(.*?)</${q}c>)", RegexOption.DOT_MATCHES_ALL)
  data class RowAt(val number: Int, val range: IntRange, val attrs: String, val inner: String?, val innerStart: Int, val cells: List<CellAt>)
  val rows = ArrayList<RowAt>(); var next = 1
  val region = if (dataEnd > dataStart) xml.substring(0, dataEnd) else xml
  for (m in rowRe.findAll(region, dataStart)) {
   val n = attr(m.groupValues[1], "r")?.toIntOrNull() ?: next
   next = n + 1
   val inner = m.groups[3]?.value
   val innerStart = m.groups[3]?.range?.first ?: m.range.last
   var col = -1
   val cells = if (inner == null) emptyList() else cellRe.findAll(inner).map { c ->
    col = attr(c.groupValues[1], "r")?.let { Sheets.index(it.takeWhile(Char::isLetter)) } ?: (col + 1)
    CellAt(col, c.range.first, c.range.last + 1, c.groupValues[1], c.groups[2]?.value)
   }.toList()
   rows += RowAt(n, m.range, m.groupValues[1], inner, innerStart, cells)
  }
  fun value(c: CellAt): String? {
   val v = c.body?.let { Regex("<${q}v>(.*?)</${q}v>", RegexOption.DOT_MATCHES_ALL).find(it)?.groupValues?.get(1) }?.let(::decode)
   return when (attr(c.attrs, "t")) {
    "s" -> v?.toIntOrNull()?.let { shared.getOrNull(it) }
    "inlineStr" -> c.body?.let { b -> Regex("<${q}t(?:\\s[^>]*)?>(.*?)</${q}t>", RegexOption.DOT_MATCHES_ALL).findAll(b).joinToString("") { decode(it.groupValues[1]) } }
    "b", "e" -> null
    else -> v
   }
  }
  val table = rows.map { r -> Sheets.Row(r.number, r.cells.associate { it.col to value(it).orEmpty() }) }
  val (a, b, out) = Sheets.resolve(o, table) ?: return Sheets.missing(o)
  val (results, skipped) = Sheets.plan(o, table, a, b)
  if (results.isEmpty()) return Sheets.none()
  if (!overwrite) {
   val taken = rows.filter { it.number in results }.mapNotNull { r -> r.cells.firstOrNull { it.col == out && !value(it).isNullOrBlank() }?.let { "${Sheets.letters(out)}${r.number}" } }
   if (taken.isNotEmpty()) return SheetOutcome.Occupied(taken, out)
  }
  // يُعاد بناء الصفوف التي تتغير فقط؛ كل ما عداها يبقى حرفاً بحرف
  val sb = StringBuilder(); var at = 0
  for (r in rows) {
   val v = results[r.number] ?: continue
   val ref = "${Sheets.letters(out)}${r.number}"
   val formula = "${Sheets.letters(a)}${r.number}${o.op.sign}${Sheets.letters(b)}${r.number}"
   val old = r.cells.firstOrNull { it.col == out }
   val style = old?.let { attr(it.attrs, "s") }?.let { " s=\"$it\"" }.orEmpty()
   // رقم مكتوب نصاً يحسبه Excel في المعادلة ولا يحسبه كل تطبيق؛ تُكتب له النتيجة وحدها
   val typed = listOf(a, b).all { k -> r.cells.firstOrNull { it.col == k }?.let { attr(it.attrs, "t") ?: "n" } == "n" }
   val cell = "<${p}c r=\"$ref\"$style>" + (if (typed) "<${p}f>$formula</${p}f>" else "") + "<${p}v>${Sheets.show(v)}</${p}v></${p}c>"
   val inner = r.inner!!
   val newInner = if (old != null) inner.substring(0, old.start) + cell + inner.substring(old.end)
   else { val after = r.cells.firstOrNull { it.col > out }; val pos = after?.start ?: inner.length; inner.substring(0, pos) + cell + inner.substring(pos) }
   // «spans» تلميح لعرض الصف، والخلية الجديدة قد تقع خارجه
   val attrs = r.attrs.replace(Regex("\\s+spans=\"[^\"]*\""), "")
   sb.append(xml, at, r.range.first).append("<${p}row").append(attrs).append('>').append(newInner).append("</${p}row>")
   at = r.range.last + 1
  }
  sb.append(xml, at, xml.length)
  var sheet = sb.toString()
  val maxRow = rows.maxOf { it.number }
  sheet = sheet.replace(Regex("(<${q}dimension\\s+ref=\")([A-Z]+)(\\d+)(?::([A-Z]+)(\\d+))?(\")")) { m ->
   val last = maxOf(Sheets.index(m.groupValues[4].ifEmpty { m.groupValues[2] }), out)
   val endRow = m.groupValues[5].toIntOrNull()?.let { maxOf(it, maxRow) } ?: maxRow
   "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}:${Sheets.letters(last)}$endRow${m.groupValues[6]}"
  }
  entries[path] = sheet.toByteArray(Charsets.UTF_8)
  val tmp = File(file.parentFile, ".${file.name}.mirsad")
  try {
   ZipOutputStream(tmp.outputStream().buffered()).use { z -> entries.forEach { (name, bytes) -> z.putNextEntry(ZipEntry(name).apply { time = times[name] ?: System.currentTimeMillis() }); z.write(bytes); z.closeEntry() } }
   if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
  } catch (e: Exception) { tmp.delete(); return SheetOutcome.Problem("لم أستطع حفظ الملف: قد يكون مفتوحاً للقراءة فقط.", "I couldn't save the file; it may be read-only.") }
  val first = results.entries.first()
  val row = table.first { it.number == first.key }
  return SheetOutcome.Done(results.size, out, "${Sheets.show(Sheets.number(row.values[a])!!)} ${o.op.sign} ${Sheets.show(Sheets.number(row.values[b])!!)} = ${Sheets.show(first.value)}", skipped, sheetName)
 }

 /** أول ورقة كما يرتبها الملف، مع مسارها داخله واسمها. */
 private fun firstSheet(entries: Map<String, ByteArray>): Pair<String, String?>? {
  val wb = entries["xl/workbook.xml"]?.toString(Charsets.UTF_8)
  val rels = entries["xl/_rels/workbook.xml.rels"]?.toString(Charsets.UTF_8)
  if (wb != null && rels != null) {
   val sheet = Regex("<(?:\\w+:)?sheet\\b([^>]*)/?>").find(wb)?.groupValues?.get(1)
   val id = sheet?.let { Regex("r:id=\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
   val name = sheet?.let { Regex("name=\"([^\"]*)\"").find(it)?.groupValues?.get(1) }?.let(::decode)
   val target = id?.let { Regex("<Relationship\\b[^>]*>").findAll(rels).map { it.value }.firstOrNull { r -> "Id=\"$it\"" in r } }?.let { Regex("Target=\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
   if (target != null) {
    val path = if (target.startsWith("/")) target.drop(1) else "xl/" + target.removePrefix("./")
    if (path in entries) return path to name
   }
  }
  return entries.keys.filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }.minOrNull()?.let { it to null }
 }
}

private class Csv(private val file: File) {
 fun run(o: SheetOrder, overwrite: Boolean): SheetOutcome {
  val bytes = file.readBytes()
  val bom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
  val text = String(bytes, if (bom) 3 else 0, bytes.size - if (bom) 3 else 0, Charsets.UTF_8)
  val nl = if ("\r\n" in text) "\r\n" else "\n"
  val lines = text.split(nl).let { if (it.lastOrNull() == "") it.dropLast(1) else it }
  val sep = listOf(';', '\t', ',').maxBy { s -> lines.take(5).sumOf { l -> l.count { it == s } } }
  val cells = lines.map { split(it, sep).toMutableList() }
  val table = cells.mapIndexed { i, r -> Sheets.Row(i + 1, r.withIndex().associate { (k, v) -> k to v }) }
  val (a, b, out) = Sheets.resolve(o, table) ?: return Sheets.missing(o)
  val (results, skipped) = Sheets.plan(o, table, a, b)
  if (results.isEmpty()) return Sheets.none()
  if (!overwrite) { val taken = results.keys.filter { !cells[it - 1].getOrNull(out).isNullOrBlank() }.map { "${Sheets.letters(out)}$it" }; if (taken.isNotEmpty()) return SheetOutcome.Occupied(taken, out) }
  results.forEach { (n, v) -> val r = cells[n - 1]; while (r.size <= out) r += ""; r[out] = Sheets.show(v) }
  val body = cells.joinToString(nl) { r -> r.joinToString(sep.toString()) { c -> if (c.any { it == sep || it == '"' || it == '\n' }) "\"" + c.replace("\"", "\"\"") + "\"" else c } } + if (text.endsWith(nl)) nl else ""
  try { file.writeBytes((if (bom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) else ByteArray(0)) + body.toByteArray(Charsets.UTF_8)) }
  catch (e: Exception) { return SheetOutcome.Problem("لم أستطع حفظ الملف: قد يكون للقراءة فقط.", "I couldn't save the file; it may be read-only.") }
  val first = results.entries.first(); val row = table[first.key - 1]
  return SheetOutcome.Done(results.size, out, "${Sheets.show(Sheets.number(row.values[a])!!)} ${o.op.sign} ${Sheets.show(Sheets.number(row.values[b])!!)} = ${Sheets.show(first.value)}", skipped, null)
 }

 private fun split(line: String, sep: Char): List<String> {
  val out = ArrayList<String>(); val sb = StringBuilder(); var quoted = false; var i = 0
  while (i < line.length) {
   val c = line[i]
   when {
    quoted && c == '"' && line.getOrNull(i + 1) == '"' -> { sb.append('"'); i++ }
    c == '"' -> quoted = !quoted
    c == sep && !quoted -> { out += sb.toString(); sb.clear() }
    else -> sb.append(c)
   }
   i++
  }
  out += sb.toString(); return out
 }
}

internal object WordsDistance {
 fun of(a: String, b: String): Int {
  val d = IntArray(b.length + 1) { it }
  for (i in 1..a.length) { var p = d[0]; d[0] = i; for (j in 1..b.length) { val t = d[j]; d[j] = minOf(d[j] + 1, d[j - 1] + 1, p + if (a[i - 1] == b[j - 1]) 0 else 1); p = t } }
  return d[b.length]
 }
}
