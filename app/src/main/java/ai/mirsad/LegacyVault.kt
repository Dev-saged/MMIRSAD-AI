package ai.mirsad

import ai.mirsad.ai.ProviderConfig
import ai.mirsad.ai.ProviderKind
import ai.mirsad.ai.Usage
import ai.mirsad.network.Connection
import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * ترحيل لمرة واحدة من خزنة الإصدار 0.2: يقرأ ملفات المزودين المشفرة القديمة وينقلها إلى المخزن الجديد،
 * وينقل النموذج المستورد سابقاً. لا يكتب شيئاً في الخزنة القديمة.
 */
object LegacyMigration {
 private const val ALIAS = "mirsad.profiles.v1"
 private val kinds = mapOf("OpenAI" to ProviderKind.OPENAI, "Gemini" to ProviderKind.GEMINI, "Anthropic" to ProviderKind.ANTHROPIC,
  "OpenRouter" to ProviderKind.OPENROUTER, "Groq" to ProviderKind.GROQ, "DeepSeek" to ProviderKind.DEEPSEEK,
  "Ollama" to ProviderKind.OLLAMA, "LMStudio" to ProviderKind.LM_STUDIO, "Custom" to ProviderKind.CUSTOM)

 private fun key(): SecretKey? = runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.getKey(ALIAS, null) as? SecretKey }.getOrNull()

 suspend fun run(ctx: Context, graph: AppGraph) {
  val prefs: Preferences = ctx.store.data.first()
  val k = key()
  if (k != null) for ((legacy, kind) in kinds) for (slot in 1..3) {
   val field = stringPreferencesKey("profile.$legacy" + if (slot == 1) "" else ".$slot")
   val blob = prefs[field] ?: continue
   runCatching {
    val bytes = Base64.decode(blob, Base64.NO_WRAP)
    val c = Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, bytes, 0, 12)); c.updateAAD(field.name.toByteArray())
    val a = Json.parseToJsonElement(String(c.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)).jsonArray
    val url = a[0].jsonPrimitive.content; val model = a[1].jsonPrimitive.content; val secret = a[2].jsonPrimitive.content
    val conn = if (url.startsWith("http://")) Connection.LAN else Connection.HTTPS
    val id = graph.providers.save(ProviderConfig("", kind, "${kind.label} $slot", url, model, conn, slot - 1, setOf(Usage.PLANNING), true))
    if (id != null && secret.isNotBlank()) graph.providers.addKey(id, secret)
   }
  }
  val old = File(ctx.noBackupFilesDir, "assistant.litertlm")
  if (old.isFile) {
   val dir = File(ctx.noBackupFilesDir, "models/imported").apply { mkdirs() }
   if (old.renameTo(File(dir, "model.litertlm"))) graph.settings.update { it.copy(localModel = "imported") }
  }
 }

 /** ينقل اختصارات الإصدار القديم (نصوص أوامر) إلى مهارات حقيقية ثم يحذفها من المخزن القديم. */
 suspend fun skills(ctx: Context, graph: AppGraph) {
  val key = stringSetPreferencesKey("launch_skills")
  val old = ctx.store.data.first()[key].orEmpty()
  if (old.isEmpty()) return
  for (text in old) {
   val plan = ai.mirsad.planner.RulePlanner.plan(text) ?: continue
   graph.skills.save(text.take(60), text, plan)
  }
  ctx.store.edit { it.remove(key); it.remove(androidx.datastore.preferences.core.booleanPreferencesKey("skills_enabled")) }
 }
}
