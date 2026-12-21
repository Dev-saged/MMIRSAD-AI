package ai.mirsad.ai

import ai.mirsad.common.ErrorCode
import ai.mirsad.network.Connection

enum class Protocol { OPENAI_CHAT, ANTHROPIC_MESSAGES }
enum class Usage { PLANNING, VISION, VOICE }
enum class ConnectionStatus { CONNECTED, AVAILABLE, UNAVAILABLE, ERROR }

/** أنواع المزودين المدعومة. لا نفترض أن كلها تدعم الصور أو الأدوات أو البث؛ يُكتشف ذلك بالاختبار. */
enum class ProviderKind(val label: String, val defaultUrl: String, val protocol: Protocol, val needsKey: Boolean, val connection: Connection) {
 GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 OPENAI("OpenAI", "https://api.openai.com/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 ANTHROPIC("Anthropic", "https://api.anthropic.com/v1/", Protocol.ANTHROPIC_MESSAGES, true, Connection.HTTPS),
 OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 GROQ("Groq", "https://api.groq.com/openai/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 DEEPSEEK("DeepSeek", "https://api.deepseek.com/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 NVIDIA("NVIDIA NIM", "https://integrate.api.nvidia.com/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 SAMBANOVA("SambaNova", "https://api.sambanova.ai/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 CEREBRAS("Cerebras", "https://api.cerebras.ai/v1/", Protocol.OPENAI_CHAT, true, Connection.HTTPS),
 OLLAMA("Ollama", "http://192.168.1.10:11434/v1/", Protocol.OPENAI_CHAT, false, Connection.LAN),
 LM_STUDIO("LM Studio", "http://192.168.1.10:1234/v1/", Protocol.OPENAI_CHAT, false, Connection.LAN),
 OPENAI_COMPATIBLE("OpenAI-compatible", "https://", Protocol.OPENAI_CHAT, false, Connection.HTTPS),
 CUSTOM("Custom", "https://", Protocol.OPENAI_CHAT, false, Connection.HTTPS),
}

data class ProviderConfig(
 val id: String,
 val kind: ProviderKind,
 val name: String,
 val baseUrl: String,
 val modelId: String,
 val connection: Connection,
 val priority: Int = 0,
 val usages: Set<Usage> = setOf(Usage.PLANNING),
 val enabled: Boolean = true,
 val lastStatus: ConnectionStatus? = null,
 val capabilities: Capabilities = Capabilities(),
)

data class Capabilities(val streaming: Boolean? = null, val vision: Boolean? = null, val tools: Boolean? = null, val models: List<String> = emptyList())

typealias ProviderException = ai.mirsad.network.NetworkException

