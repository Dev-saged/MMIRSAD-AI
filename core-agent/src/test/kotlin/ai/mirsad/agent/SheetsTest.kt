package ai.mirsad.agent

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class SheetsTest {
 private fun copy(name: String): File { val f = File.createTempFile("sheet", "." + name.substringAfterLast('.')); javaClass.getResourceAsStream("/sheets/$name")!!.use { i -> f.outputStream().use { i.copyTo(it) } }; return f }
 private fun sheet(f: File) = ZipFile(f).use { z -> z.getInputStream(z.getEntry("xl/worksheets/sheet1.xml")).readBytes().toString(Charsets.UTF_8) }
 private val add = SheetOrder(SheetOp.ADD, Col.At(0), Col.At(1), Col.At(2), null)

 @Test fun understandsHowHeSaysIt() {
  fun o(s: String) = SheetOrder.of(s)
  assertEquals(add, o("افتح ملف الاكسل واجمع ما في العمود الأول مع العمود الثاني وحط النتيجة في العمود الثالث"))
  assertEquals(add, o("اجمع العمود الاول والتاني بالعمود التالت في الإكسل"))
  // كما كتبها ساجد حرفياً
  assertEquals(add, o("اخبرة انه يقوم بفتح ملف الاكسل وييقوم بجمع ما في العمود الاول مع العمود ابثاني ويحط النتيجة في العمود الثالث"))
  assertEquals(add.copy(out = null), o("اجمع العمود الأول مع الثاني في الشيت"))
  assertEquals(SheetOrder(SheetOp.MUL, Col.At(1), Col.At(2), Col.At(3), "المبيعات"), o("افتح ملف المبيعات واضرب العمود الثاني في العمود الثالث وحط الناتج في العمود الرابع"))
  assertEquals(SheetOrder(SheetOp.ADD, Col.At(0), Col.At(1), Col.At(2), null), o("في الإكسل اجمع العمود A مع العمود B في العمود C"))
  assertEquals(SheetOrder(SheetOp.SUB, Col.At(0), Col.At(1), Col.At(4), null), o("اطرح العمود 1 من العمود 2 وحط الفرق بالعمود ٥"))
  assertEquals(SheetOrder(SheetOp.ADD, Col.Named("الكميه"), Col.Named("السعر"), Col.Named("المجموع"), "sales.xlsx"), o("في sales.xlsx اجمع عمود الكمية مع عمود السعر في عمود المجموع"))
  assertEquals(add, o("open the excel file and add the first column to the second column and put the result in the third column"))
  listOf("افتح الإكسل", "اجمعلي الأخبار", "افتح ملف المبيعات", "شو مجموع 5 و6", "اجمع العمود الأول").forEach { assertNull(it, o(it)) }
 }

 @Test fun numbersAsPeopleWriteThem() {
  assertEquals("11", Sheets.show(Sheets.compute(SheetOp.ADD, Sheets.number("٥")!!, Sheets.number(" 6 ")!!)!!))
  assertEquals("0.3", Sheets.show(Sheets.compute(SheetOp.ADD, Sheets.number("0.1")!!, Sheets.number("0.2")!!)!!))
  assertEquals("1520", Sheets.show(Sheets.compute(SheetOp.ADD, Sheets.number("1,500")!!, Sheets.number("20")!!)!!))
  assertEquals("2.5", Sheets.show(Sheets.compute(SheetOp.DIV, Sheets.number("5")!!, Sheets.number("2")!!)!!))
  assertNull(Sheets.compute(SheetOp.DIV, Sheets.number("5")!!, Sheets.number("0")!!)); assertNull(Sheets.number("الكمية")); assertNull(Sheets.number("1,5"))
  assertEquals("AA", Sheets.letters(26)); assertEquals(27, Sheets.index("AB"))
 }

 @Test fun fillsTheThirdColumnRowByRow() {
  val f = copy("plain.xlsx")
  val r = Sheets.run(f, add, false) as SheetOutcome.Done
  assertEquals(listOf(5, 2, "5 + 6 = 11", 1), listOf(r.rows, r.out, r.example, r.skipped))
  val x = sheet(f)
  listOf("<c r=\"C1\"><f>A1+B1</f><v>11</v></c>", "<c r=\"C2\"><f>A2+B2</f><v>30</v></c>", "<v>3.75</v>", "<v>70</v>", "<c r=\"C7\"><f>A7+B7</f><v>0.3</v></c>", "<dimension ref=\"A1:C7\"/>").forEach { assertTrue(it, it in x) }
  assertFalse("C5" in x); assertFalse("C6" in x)
 }

 @Test fun headersSharedStringsAndOtherCellsStayAsTheyWere() {
  val f = copy("excel.xlsx"); val before = sheet(f)
  val r = Sheets.run(f, add, false) as SheetOutcome.Done
  assertEquals(listOf(3, "5 + 6 = 11"), listOf(r.rows, r.example))
  val x = sheet(f)
  assertTrue(x, "<row r=\"2\"><c r=\"A2\"><v>5</v></c><c r=\"B2\"><v>6</v></c><c r=\"C2\"><f>A2+B2</f><v>11</v></c></row>" in x)
  // «12» مكتوب نصاً مقسوماً بخطين، وخلية D3 تبقى بعد الجديدة
  assertTrue(x, "<c r=\"C3\"><v>20</v></c><c r=\"D3\"><v>1</v></c>" in x)
  assertTrue(x, "<c r=\"C4\"><f>A4+B4</f><v>7.5</v></c>" in x)
  assertTrue(before.substringBefore("<sheetData>") == x.substringBefore("<sheetData>").replace("A1:C4", "A1:B4"))
  assertTrue(x.substringAfter("</sheetData>") == before.substringAfter("</sheetData>"))
  assertTrue("<row r=\"1\" spans=\"1:2\">" in x)
 }

 @Test fun namedColumnsAndTheFirstSheet() {
  val f = copy("header.xlsx")
  val o = SheetOrder.of("اجمع عمود الكمية مع عمود السعر في عمود المجموع")!!
  assertEquals("المبيعات", (Sheets.run(f, o, false) as SheetOutcome.Done).sheet)
  val x = sheet(f); assertTrue(x, "<c r=\"C2\"><f>A2+B2</f><v>15</v></c>" in x); assertTrue("<c r=\"C4\"><f>A4+B4</f><v>52</v></c>" in x)
  // عنوان «المجموع» في C1 لم يُلمس
  assertTrue(x, "<c r=\"C1\" s=\"2\" t=\"inlineStr\">" in x)
 }

 @Test fun asksBeforeWritingOverData() {
  val f = copy("text.xlsx")
  val busy = Sheets.run(f, add, false) as SheetOutcome.Occupied
  assertEquals(listOf("C2"), busy.cells); assertFalse("<f>" in sheet(f))
  val done = Sheets.run(f, add, true) as SheetOutcome.Done
  assertEquals("5 + 6 = 11", done.example); assertTrue("<v>20</v>" in sheet(f))
 }

 @Test fun csvKeepsItsShape() {
  val f = copy("plain.csv"); assertEquals(3, (Sheets.run(f, add, false) as SheetOutcome.Done).rows)
  val b = f.readBytes(); assertEquals(0xEF.toByte(), b[0]); assertEquals("5,6,11\n10,20,30\n\"3\",4,7\n".replace("\"3\"", "3"), String(b, 3, b.size - 3))
  val s = copy("semi.csv"); Sheets.run(s, add, false)
  assertEquals("الكمية;السعر;الناتج\r\n2;3;5\r\n4;5;9\r\n", s.readText())
 }

 @Test fun oldAndBrokenFilesSayWhy() {
  assertTrue((Sheets.run(File.createTempFile("xbad", ".xls"), add, false) as SheetOutcome.Problem).ar.contains("xlsx"))
  val bad = File.createTempFile("xbad", ".xlsx").apply { writeText("not a zip") }
  assertTrue(Sheets.run(bad, add, false) is SheetOutcome.Problem)
 }
}
