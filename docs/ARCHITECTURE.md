# البنية

## الطبقات
`feature-*` (Compose) ← `app` (التركيب والتوجيه وAppGraph) ← وحدات `core*`.

| الوحدة | النوع | المسؤولية |
|---|---|---|
| core-common | JVM | TextSafety، Redact، ErrorCode، Outcome |
| core-tools | JVM | AgentAction (مجموعة أفعال مغلقة)، Selector، Plan، ScreenState، ToolRegistry، DemoEvent |
| core-planner | JVM | RulePlanner، Apps، ActionParser، PromptBuilder، Demonstration |
| core-agent | JVM | AgentRuntime، SecurityGate، DecisionEngine، Resolver، Describe، DryRun |
| core-network | JVM | EndpointPolicy، Http، UpdatePolicy |
| core-ai | JVM | ChatClient، ProviderTester، Router، ModelPlanner |
| core-mcp | JVM | McpClient (Streamable HTTP، JSON-RPC) |
| core-database | Android | Room v2 (مهام، خطوات، ذاكرة، مهارات، مزودون، نماذج، أحداث أمنية) |
| core-security | Android | SecretBox (AES-GCM في Keystore) |
| core-memory | Android | الإعدادات، السجل، الذاكرة، المهارات، المزودون |
| core-screen / core-accessibility / core-execution | Android | NodeMapper، خدمة الوصول، Recorder، AndroidScreen، AndroidActions، ApprovalCenter |
| core-models | Android | الكتالوج المثبت، التنزيل المستأنف، LiteRT-LM |
| core-voice | Android | VAD، الالتقاط، المحركات، النطق، مطابقة التنبيه |
| core-ui | Android | BrandConfig، Theme، Icons، Mascot، Components |

## التبعيات
- لا Hilt: `AppGraph` في `MirsadApp.kt` يبني كل شيء يدوياً وبكسل (lazy).
- لا WebView. لا مفاتيح في المصدر. لا كتابة على الشبكة دون EndpointPolicy.
- الوحدات JVM تُختبر بسرعة دون محاكي؛ وحدات Android تُختبر في CI والمحاكي.

## مسار الأمر
1. Home/صوت/تنبيه/مهارة ← `AgentController.preview`.
2. `PlanningService`: مهارة مطابقة ← قواعد ← نموذج محلي (إن وُجد والوضع ليس سحابياً) ← سحابة عبر Router (إن سُمح).
3. `AgentRuntime.start` بدورة الوكيل؛ كل خطوة تمر بـ `SecurityGate` ثم `AndroidActions` ثم `DecisionEngine.verify`.
4. السجل (مشفّر) وPIP والإشعار يتبعون الحالة عبر StateFlow.
