package ai.mirsad.ai

import org.junit.Assert.*
import org.junit.Test

class FreeProvidersTest {
 @Test fun detectsKeysByPrefix() {
  assertEquals(ProviderKind.GEMINI, FreeProviders.detect("AIzaSyA1234567890abcdefghijklmnopqrstu")?.first?.kind)
  assertEquals(ProviderKind.GROQ, FreeProviders.detect("  gsk_abcdefghijklmnopqrstuvwxyz0123 ")?.first?.kind)
  assertEquals(ProviderKind.OPENROUTER, FreeProviders.detect("sk-or-v1-abcdef0123456789abcdef0123")?.first?.kind)
  assertNull(FreeProviders.detect("hello world this is not a key"))
  assertNull(FreeProviders.detect(null))
 }

 @Test fun picksChatModelsFromLiveList() {
  val gemini = listOf("models/embedding-001", "models/gemini-2.0-flash", "models/gemini-2.5-flash", "models/imagen-3", "models/gemini-2.5-flash-preview-tts")
  assertEquals("gemini-3.5-flash-lite", FreeProviders.best(ProviderKind.GEMINI, gemini + "models/gemini-3.5-flash-lite" + "models/gemini-3.8-flash"))
  assertEquals("openai/gpt-oss-120b", FreeProviders.best(ProviderKind.GROQ, listOf("llama-3.3-70b-versatile", "whisper-large-v3", "openai/gpt-oss-20b", "openai/gpt-oss-120b")))
  assertFalse(FreeProviders.chatModels(ProviderKind.GEMINI, gemini).any { it.contains("embedding") || it.contains("tts") })
  val or = listOf("openai/gpt-5", "deepseek/deepseek-chat-v3:free", "meta-llama/llama-4-maverick:free")
  assertEquals(listOf("deepseek/deepseek-chat-v3:free", "meta-llama/llama-4-maverick:free"), FreeProviders.chatModels(ProviderKind.OPENROUTER, or))
 }

 @Test fun cooldownMovesProviderLast() {
  Cooldown.clear()
  val a = ProviderConfig("a", ProviderKind.GROQ, "A", ProviderKind.GROQ.defaultUrl, "m", ProviderKind.GROQ.connection, priority = 0)
  val b = a.copy(id = "b", name = "B", priority = 1)
  Cooldown.hit("a")
  assertEquals(listOf("b", "a"), Router.candidates(listOf(a, b), Usage.PLANNING, false).map { it.id })
  Cooldown.clear()
 }
}
