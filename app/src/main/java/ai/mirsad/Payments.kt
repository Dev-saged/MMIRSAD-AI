package ai.mirsad

import ai.mirsad.agent.PayLedger
import ai.mirsad.agent.PayStatus
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.MessageDigest

private val Context.payStore by preferencesDataStore("payments")

/** حالة كل عملية دفع أسبوعاً، ببصمة لا بنصها. تُكتب قبل الضغطة فتبقى ولو أُغلق التطبيق بعدها. */
class PayStore(private val app: android.app.Application) : PayLedger {
 private fun name(key: String) = stringPreferencesKey(MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32))

 override suspend fun find(key: String): PayStatus? = app.payStore.data.first()[name(key)]?.split('|')?.takeIf { fresh(it) }?.let { runCatching { PayStatus.valueOf(it[0]) }.getOrNull() }

 override suspend fun put(key: String, status: PayStatus) {
  app.payStore.edit { p ->
   p.asMap().forEach { (k, v) -> if (!fresh(v.toString().split('|'))) p.remove(k) }
   p[name(key)] = "${status.name}|${System.currentTimeMillis()}"
  }
 }

 private fun fresh(v: List<String>) = (v.getOrNull(1)?.toLongOrNull() ?: 0) > System.currentTimeMillis() - 7 * 86_400_000L
}

/** زرّا «أوافق» و«أرفض» في إشعار الدفع. */
class PayAnswerReceiver : BroadcastReceiver() {
 override fun onReceive(context: Context, intent: Intent) {
  (context.applicationContext as MirsadApp).graph.shifts.respond(intent.getLongExtra("id", -1), intent.getBooleanExtra("ok", false))
 }
}
