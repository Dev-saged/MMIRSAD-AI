# تكامل MCP

- `core-mcp/McpClient`: Streamable HTTP (بروتوكول 2025-06-18)، JSON-RPC 2.0، ردود JSON أو SSE، جلسة `Mcp-Session-Id` مع إعادة التهيئة عند 404.
- `McpRegistry` (app): خوادم ورموز وصول مختومة في Keystore؛ HTTPS أو LAN خاص فقط.
- الاكتشاف: `tools/list` حتى 64 أداة بأسماء آمنة، مع readOnlyHint.
- الاستخدام: فعل `mcp_call(server, tool, args)` في المخطط المغلق؛ الأداة يجب أن تكون مكتشفة؛ HIGH دائماً فتحتاج موافقة صريحة.
- النتيجة نص حتى 4000 حرف يُعرض كجواب، ولا يُنفّذ منه أي شيء.
- الإعداد: تبويب «الذكاء» ← أدوات MCP.
