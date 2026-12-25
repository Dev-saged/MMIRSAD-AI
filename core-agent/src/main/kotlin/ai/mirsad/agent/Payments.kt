package ai.mirsad.agent

import ai.mirsad.common.TextSafety
import ai.mirsad.tools.ScreenState

/** عملية دفع كما تظهر على الشاشة: لمن وكم. الفارغ ما لم يُقرأ. */
data class PayOrder(val payee: String, val amount: String, val currency: String) {
 val known get() = amount.isNotBlank()
 val key get() = TextSafety.normalizeArabic("$payee|$amount|$currency")
 fun say(ar: Boolean): String {
  val money = "$amount $currency".trim()
  return if (ar) (if (known) "دفع $money" else "دفع مبلغ لم أستطع قراءته") + (if (payee.isNotBlank()) " إلى «$payee»" else "")
  else (if (known) "Pay $money" else "Pay an amount I couldn't read") + (if (payee.isNotBlank()) " to “$payee”" else "")
 }
}

/** يقرأ الجهة والمبلغ وحالة الدفع من الشاشة. */
object PayScreen {
 private const val CUR = "₪|\\$|€|£|شيكل|شيقل|دولار|دينار|درهم|ريال|جنيه|يورو|ils|nis|usd|eur|jod|aed|sar|egp|qar|kwd|د\\.ا|ر\\.س|د\\.إ"
 private val money = Regex("(?:($CUR)\\s*(\\d[\\d,]*(?:\\.\\d{1,3})?))|(?:(\\d[\\d,]*(?:\\.\\d{1,3})?)\\s*($CUR))(?=\\s|$|[^\\p{L}])", RegexOption.IGNORE_CASE)
 private val total = Regex("الاجمالي|المجموع|المبلغ|الكلي|المطلوب|total|amount|to pay|due", RegexOption.IGNORE_CASE)
 private val to = Regex("^(?:pay(?:ing)? to|to|merchant|recipient|beneficiary|الي|الى|لصالح|المستفيد|التاجر|الجهه|ادفع الي|المستلم)\\s*[:：]?\\s*(.*)$", RegexOption.IGNORE_CASE)
 private val verifyWords = Words.phrases("otp", "one time code", "verification code", "one time password", "رمز التحقق", "كود التحقق", "الرمز السري", "رقم سري", "كلمه المرور", "بصمه", "البصمه", "fingerprint", "face id", "touch the sensor", "confirm your identity", "تاكيد هويتك", "تحقق من هويتك", "biometric", "pin", "cvv", "cvc", "3d secure")
 private val paid = Regex("payment successful|payment complete|paid successfully|transaction approved|order confirmed|order placed|thank you for your (?:order|purchase)|تم الدفع|تمت عمليه الدفع|نجحت عمليه الدفع|تم السداد|تمت العمليه بنجاح|تم تاكيد طلبك|تم استلام طلبك|شكرا لطلبك")
 private val refused = Regex("payment failed|declined|transaction failed|insufficient|payment was not|فشل الدفع|فشلت عمليه الدفع|رفضت العمليه|تم رفض|رصيد غير كاف|لم تتم عمليه الدفع|لم يتم الدفع")

 private fun digits(s: String) = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else if (it == '٫') '.' else if (it == '٬') ',' else it }.joinToString("")
 private fun lines(s: ScreenState) = s.elements.filter { !it.password && !it.editable }.map { digits(it.label) to it }.filter { it.first.isNotBlank() }

 fun order(s: ScreenState, app: String, button: String = ""): PayOrder {
  val rows = lines(s)
  fun amount(t: String) = money.find(t)?.let { m -> (m.groupValues[2].ifEmpty { m.groupValues[3] }).replace(",", "") to m.groupValues[1].ifEmpty { m.groupValues[4] } }
  // المبلغ على زر الدفع نفسه أصدق، ثم سطر الإجمالي، ثم المبلغ الوحيد على الشاشة
  val found = amount(digits(button))
   ?: rows.indices.firstNotNullOfOrNull { i -> if (!total.containsMatchIn(TextSafety.normalizeArabic(rows[i].first))) null else amount(rows[i].first) ?: rows.getOrNull(i + 1)?.let { amount(it.first) } }
   ?: rows.mapNotNull { amount(it.first) }.distinct().singleOrNull()
  val payee = rows.indices.firstNotNullOfOrNull { i ->
   to.find(TextSafety.normalizeArabic(rows[i].first))?.let { m ->
    val tail = rows[i].first.substringAfter(':', "").trim().ifBlank { m.groupValues[1].takeIf { it.length > 1 && rows[i].first.contains(' ') }?.let { rows[i].first.substringAfter(' ').trim() }.orEmpty() }
    tail.ifBlank { rows.getOrNull(i + 1)?.first.orEmpty() }.takeIf { it.isNotBlank() && amount(it) == null && it.length <= 60 }
   }
  } ?: app
  return PayOrder(TextSafety.clean(payee, 60), found?.first.orEmpty(), found?.second.orEmpty())
 }

 /** البنك يطلب رمزاً أو بصمة: يدخلها صاحبها بيده. */
 fun asksOwner(s: ScreenState): Boolean = s.elements.any { it.password } || s.elements.any { Words.has(Words.of(listOf(it.text, it.desc, it.hint).joinToString(" ")), verifyWords) }

 fun result(s: ScreenState): Boolean? {
  val t = lines(s).joinToString("\n") { TextSafety.normalizeArabic(it.first) }
  return if (refused.containsMatchIn(t)) false else if (paid.containsMatchIn(t)) true else null
 }
}

enum class PayStatus { APPROVED, SENT, PAID, REFUSED }

/** سجل يبقى بعد إغلاق التطبيق، فلا يُدفع مرتين إن انقطع التشغيل. */
interface PayLedger {
 suspend fun find(key: String): PayStatus?
 suspend fun put(key: String, status: PayStatus)
}

class MemoryPayLedger : PayLedger {
 private val m = HashMap<String, PayStatus>()
 override suspend fun find(key: String) = m[key]
 override suspend fun put(key: String, status: PayStatus) { m[key] = status }
}

/**
 * موافقة واحدة على جهة ومبلغ تكفي لإكمال العملية كلها. يتغير أحدهما فتُطلب موافقة جديدة،
 * وما أُرسل ولم تُعرف نتيجته لا يُعاد حتى يتأكد صاحبه من حالته.
 */
class PayGuard(private val ledger: PayLedger, private val ask: suspend (PayOrder, before: PayStatus?) -> Boolean) {
 sealed interface Answer {
  data object Pay : Answer
  data object No : Answer
  /** رفضها قبل قليل: لا يُسأل عنها ثانية. */
  data object Declined : Answer
  /** دُفعت في هذه المهمة، أو أُرسلت ولا تُعرف نتيجتها. */
  data class Already(val paid: Boolean) : Answer
 }

 private var approved: PayOrder? = null
 private val declined = HashSet<String>()
 private val paid = HashSet<String>()
 private val unknown = HashSet<String>()

 suspend fun may(o: PayOrder): Answer {
  if (o.key in paid) return Answer.Already(true)
  if (o.key in unknown) return Answer.Already(false)
  if (o.key in declined) return Answer.Declined
  if (o.known && approved == o) return Answer.Pay
  // دفعة سابقة مثلها تماماً: يُسأل مع بيان ما حدث لها
  val before = if (o.known) ledger.find(o.key)?.takeIf { it == PayStatus.SENT || it == PayStatus.PAID } else null
  if (!ask(o, before)) { declined += o.key; return Answer.No }
  // مبلغ لم يُقرأ لا تُحفظ موافقته: قد يكون غيره في الشاشة التالية
  approved = o.takeIf { it.known }
  return Answer.Pay
 }

 /** يُسجَّل قبل الضغطة لا بعدها، فلو انطفأ الهاتف بينهما بقي الأثر. */
 suspend fun sending(o: PayOrder) = ledger.put(o.key, PayStatus.SENT)

 /** شاشة تأكيد أخرى للعملية نفسها: لم يُدفع شيء بعد. */
 suspend fun notYet(o: PayOrder) = ledger.put(o.key, PayStatus.APPROVED)

 suspend fun result(o: PayOrder, ok: Boolean?) {
  when (ok) {
   true -> { ledger.put(o.key, PayStatus.PAID); paid += o.key }
   false -> { ledger.put(o.key, PayStatus.REFUSED); approved = null }
   null -> unknown += o.key
  }
 }
}
