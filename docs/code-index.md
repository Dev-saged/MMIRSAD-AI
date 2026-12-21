# code-index (يُولَّد تلقائياً — لا تقرأه كاملاً)

> الاستعمال: `Grep "اسم_الرمز" docs/code-index.md` ثم Read بنطاق أسطر من الملف الناتج.

<!-- repomap:auto:start (tools/repomap.py — لا تعدّل يدوياً) -->
## Code index (auto)
> 222 ملفاً · 24662 سطراً. للتفاصيل: Grep باسم الرمز ثم Read بنطاق أسطر، لا تقرأ الملفات الكبيرة كاملة.
> الأكبر: package-lock.json 8494 · MASTER_PROMPT.md 922 · Dashboard.tsx 800 · globals.css 792 · Runtime.kt 331 · Settings.kt 295 · AndroidPorts.kt 276 · Mission.kt 274

### ./
- ACCEPTANCE.md (55)
- ACCESSIBILITY.md (7)
- ACTION_EXECUTOR.md (12)
- AGENT_ENGINE.md (13)
- API_PROVIDERS.md (10)
- ARCHITECTURE.md (33)
- BUILD.md (9)
- CHANGELOG.md (39)
- CLAUDE.md (27)
- CONTINUATION_STATUS.md (4)
- FEATURES.md (14)
- LOCAL_MODELS.md (14)
- MCP_INTEGRATION.md (9)
- MEMORY_SYSTEM.md (7)
- PERFORMANCE.md (9)
- PERMISSIONS.md (13)
- PLANNER_ENGINE.md (9)
- PRIVACY.md (10)
- README.md (21)
- ROADMAP.md (12)
- SCREEN_OBSERVER.md (8)
- SECURITY.md (16)
- SECURITY_GATE.md (18)
- TASK_LEARNING.md (15)
- TESTING.md (8)
- VOICE_ENGINE.md (12)
- WAKE_WORD.md (15)
- build.gradle.kts (25)
- settings.gradle.kts (16)
- version.json (2)
### .github/workflows/
- android-release.yml (171)
- housekeeping.yml (25)
- repomap.yml (41)
- unpack-zip.yml (176)
### app/
- build.gradle.kts (91)
### app/src/main/
- AndroidManifest.xml (25)
### app/src/main/java/ai/mirsad/
- Agent.kt (254): AgentPhase.status, AgentState.mood, AgentController, StopReceiver
- AiRoute.kt (213): AiRoute
- HomeRoute.kt (204): HomeRoute, StopWords
- LegacyStore.kt (16)
- LegacyVault.kt (71): LegacyMigration
- MainActivity.kt (27): MainActivity
- McpStore.kt (82): McpRegistry
- MemoryRoute.kt (119): TeachSession, MemoryRoute
- MirsadApp.kt (65): AppGraph, MirsadApp
- MissionRoute.kt (39): MissionRoute
- Missions.kt (231): cloudComplete, MissionDraft, MissionTemplates, MissionController, MissionStopReceiver
- NeuralVoice.kt (108): NeuralSpeaker
- Planning.kt (114): PlanOutcome, PlanningService
- QuickConnect.kt (88): quickConnect, QuickConnectRoute
- Root.kt (188): Tab, MirsadRoot
- Routes.kt (110): PermissionsRoute, Permissions, Diagnostics
- TemplateRoute.kt (56): TemplateRunCard, TemplateStudioRoute
- Templates.kt (174): StageStatus, RunPhase, TemplateRun, TemplateController
- Updates.kt (149): UpdateState, Updater, InstallReceiver
- Vision.kt (97): VisionReader
- Voice.kt (137): WhisperRecognizer, VoiceHub
- VoiceRoute.kt (67): VoiceRoute
- WakeService.kt (173): WakeService
### app/src/main/java/ai/mirsad/arena/
- TestArenaActivity.kt (141): TestArenaActivity
### app/src/main/res/drawable/
- ic_launcher_foreground.xml (7)
- ic_launcher_monochrome.xml (7)
- ic_notification.xml (7)
- ic_splash.xml (7)
### app/src/main/res/mipmap-anydpi/
- ic_launcher.xml (6)
- ic_launcher_round.xml (6)
### app/src/main/res/values/
- colors.xml (6)
- strings.xml (8)
- themes.xml (13)
### app/src/main/res/values-ar/
- strings.xml (5)
### app/src/main/res/values-night/
- themes.xml (8)
### app/src/main/res/xml/
- extraction.xml (2)
### app/src/test/java/ai/mirsad/
- StopWordsTest.kt (20): StopWordsTest
### core-accessibility/
- build.gradle.kts (8)
### core-accessibility/src/main/
- AndroidManifest.xml (9)
### core-accessibility/src/main/kotlin/ai/mirsad/accessibility/
- Recorder.kt (68): Recorder
- Service.kt (110): AccessibilityHub, MirsadAccessibilityService
### core-accessibility/src/main/res/values/
- strings.xml (6)
### core-accessibility/src/main/res/values-ar/
- strings.xml (6)
### core-accessibility/src/main/res/xml/
- mirsad_accessibility.xml (11)
### core-agent/
- build.gradle.kts (11)
### core-agent/src/main/kotlin/ai/mirsad/agent/
- Decision.kt (81): Verdict, Recovery, DecisionEngine, ScreenReader
- Describe.kt (70): Describe, DryRunReport, DryRun
- Gate.kt (73): GateContext, GateDecision, SecurityGate
- Mission.kt (274): MissionPermit, MissionPhase, MissionCounters, MissionState, MissionMove, MissionContext, interface +2
- MissionPrompt.kt (74): MissionPrompt
- Pacer.kt (35): Pacer
- Resolver.kt (94): Resolver
- Runtime.kt (331): AgentPhase, StepReport, AgentState, Settle, ScreenPort, ActionPort, ApprovalPort +3
- Stages.kt (109): Stage, TaskTemplate, TemplatePrompt
### core-agent/src/test/kotlin/ai/mirsad/agent/
- DecisionTest.kt (29): DecisionTest
- MissionTest.kt (87): MissionTest
- RuntimeTest.kt (162): RuntimeTest
- StagesTest.kt (69): StagesTest
### core-ai/
- build.gradle.kts (12)
### core-ai/src/main/kotlin/ai/mirsad/ai/
- ChatClient.kt (126): Completion, ChatClient
- CloudVoice.kt (96): NeuralVoice, VoiceTone, CloudVoice
- FreeProviders.kt (77): FreeProvider, FreeProviders, Cooldown
- ModelPlanner.kt (24): interface, ModelPlanner, ParseResult.planOrNull
- Providers.kt (45): Protocol, Usage, ConnectionStatus, ProviderKind, ProviderConfig, Capabilities
- Tester.kt (94): CheckStatus, Check, TestReport, ProviderTester, Router
### core-ai/src/test/kotlin/ai/mirsad/ai/
- AiTest.kt (83): AiTest
- FreeProvidersTest.kt (32): FreeProvidersTest
### core-common/
- build.gradle.kts (3)
### core-common/src/main/kotlin/ai/mirsad/common/
- Text.kt (70): TextSafety, Redact, ErrorCode, Outcome, outcome, ErrorText
### core-common/src/test/kotlin/ai/mirsad/common/
- TextTest.kt (25): TextTest
### core-database/
- build.gradle.kts (19)
### core-database/src/main/kotlin/ai/mirsad/database/
- Daos.kt (75): TaskDao, MemoryDao, SkillDao, ProviderDao, ModelDao, SecurityDao
- Entities.kt (109): TaskEntity, TaskStepEntity, MemoryEntity, SkillEntity, ProviderEntity, LocalModelEntity, SecurityEventEntity
- MirsadDatabase.kt (38): MirsadDatabase
### core-execution/
- build.gradle.kts (8)
### core-execution/src/main/kotlin/ai/mirsad/execution/
- AndroidPorts.kt (276): AndroidScreen, AppResolver, AndroidActions, ApprovalRequest, ApprovalCenter
### core-mcp/
- build.gradle.kts (9)
### core-mcp/src/main/kotlin/ai/mirsad/mcp/
- Mcp.kt (131): McpServer, McpTool, McpClient
### core-mcp/src/test/kotlin/ai/mirsad/mcp/
- McpTest.kt (47): McpTest
### core-memory/
- build.gradle.kts (16)
### core-memory/src/main/kotlin/ai/mirsad/memory/
- ProviderStore.kt (99): KeyView, ProviderStore
- Repositories.kt (137): TaskStatus, TaskView, HistoryRepository, MemoryType, MemoryItem, RememberResult, MemoryRepository +2
- Settings.kt (164): AiMode, ThemeMode, LowMemory, AppSettings, SettingsStore, SettingsRules
- Skills.kt (79): Skill, SkillSave, SkillMatch, SkillRepository
### core-memory/src/test/kotlin/
- SensitiveFilterTest.kt (22): SensitiveFilterTest
### core-memory/src/test/kotlin/ai/mirsad/memory/
- SkillMatchTest.kt (15): SkillMatchTest
### core-models/
- build.gradle.kts (10)
### core-models/src/main/kotlin/ai/mirsad/models/
- Catalog.kt (83): ModelFile, ModelKind, CatalogModel, ModelCatalog, Limits
- Downloads.kt (146): ModelFiles, ModelDownloadWorker, ModelState, ModelStatus, ModelStore
- LocalEngine.kt (97): EngineStatus, LocalEngine
### core-models/src/test/kotlin/ai/mirsad/models/
- CatalogTest.kt (20): CatalogTest
### core-network/
- build.gradle.kts (9)
### core-network/src/main/kotlin/ai/mirsad/network/
- Network.kt (70): Connection, NetworkException, EndpointPolicy, Http, Call.await
- Update.kt (33): UpdatePolicy
### core-network/src/test/kotlin/ai/mirsad/network/
- PolicyTest.kt (23): PolicyTest
- UpdateTest.kt (23): UpdateTest
### core-planner/
- build.gradle.kts (9)
### core-planner/src/main/kotlin/ai/mirsad/planner/
- Apps.kt (41): AppAlias, Apps
- Demonstration.kt (79): Demonstration
- ModelPlans.kt (122): ModelPlan, ParseResult, ActionParser, PromptBuilder
- RulePlanner.kt (211): Goal, Understanding, RulePlanner
### core-planner/src/test/kotlin/ai/mirsad/planner/
- DemonstrationTest.kt (42): DemonstrationTest
- PlannerTest.kt (78): PlannerTest
### core-screen/
- build.gradle.kts (7)
### core-screen/src/main/kotlin/ai/mirsad/screen/
- Capture.kt (22): Frames
- NodeMapper.kt (116): Snapshot, NodeMapper, labelFields, ChangeGate
### core-screen/src/test/kotlin/ai/mirsad/screen/
- ChangeGateTest.kt (20): ChangeGateTest
- LabelFieldsTest.kt (20): LabelFieldsTest
### core-security/
- build.gradle.kts (11)
### core-security/src/main/kotlin/ai/mirsad/security/
- SecretBox.kt (76): SecretBox, Keys, TextSealer, SecretBox.asSealer
### core-tools/
- build.gradle.kts (10)
### core-tools/src/main/kotlin/ai/mirsad/tools/
- Demo.kt (10): DemoEvent
- Model.kt (137): Role, Bounds, UiElement, ScreenState, Direction, Selector, AgentAction +5
- Registry.kt (54): Capability, ToolSpec, ToolRegistry
### core-tools/src/test/kotlin/ai/mirsad/tools/
- ModelTest.kt (31): ModelTest
### core-ui/
- build.gradle.kts (16)
### core-ui/src/main/kotlin/ai/mirsad/ui/
- BrandConfig.kt (29): BrandConfig
- Components.kt (138): ltr, Tone, toneColors, StatusChip, SectionCard, IconBadge, NavRow +3
- Icons.kt (63): MirsadIcons
- Mascot.kt (206): MascotMood, Mascot
- Navigation.kt (79): NavStack, rememberNavStack, NavHost
- Theme.kt (100): MirsadEnv, t, MirsadTheme
### core-voice/
- build.gradle.kts (8)
### core-voice/src/main/kotlin/ai/mirsad/voice/
- Audio.kt (86): EnergyVad, AudioCapture
- Speech.kt (135): EngineId, Recognizer, AndroidRecognizer, VoiceRouter, Speaker, WakeMatcher
### core-voice/src/test/kotlin/ai/mirsad/voice/
- VoiceTest.kt (21): VoiceTest
### docs/
- MASTER_PROMPT.md (922)
- repo-map.md (39)
### docs/evidence/
- TEST-ai.mirsad.BoundaryTest.xml (9)
- TEST-ai.mirsad.EngineTest.xml (24)
### docs/evidence/0.2.0/
- TEST-ai.mirsad.BoundaryTest.xml (9)
- TEST-ai.mirsad.EngineTest.xml (24)
- TEST-ai.mirsad.PlanningTest.xml (24)
- TEST-ai.mirsad.ProviderTest.xml (14)
### docs/evidence/0.2.1/
- TEST-ai.mirsad.BoundaryTest.xml (9)
- TEST-ai.mirsad.EngineTest.xml (24)
- TEST-ai.mirsad.PlanningTest.xml (26)
- TEST-ai.mirsad.ProviderTest.xml (16)
### extras/web-dashboard/
- drizzle.config.json (8)
- eslint.config.mjs (9)
- next.config.ts (6)
- package-lock.json (8494)
- package.json (35)
- postcss.config.mjs (8)
- tsconfig.json (43)
### extras/web-dashboard/public/
- MIRSAD-AI-ACCEPTANCE-REPORT.md (22)
### extras/web-dashboard/src/app/
- Release.tsx (38): Android, Release
- globals.css (5)
- layout.tsx (16): Layout
- page.tsx (18): Home
### extras/web-dashboard/src/app/api/health/
- route.ts (14): GET
### extras/web-dashboard/src/app/assistant/
- Dashboard.tsx (800): summary, Dashboard
- Wave.tsx (101): Wave
- globals.css (792)
- page.tsx (19): Home
### extras/web-dashboard/src/db/
- index.ts (25)
- schema.ts (4)
### feature-history/
- build.gradle.kts (13)
### feature-history/src/main/kotlin/ai/mirsad/feature/history/
- History.kt (128): HistoryScreen, TaskDetailScreen
### feature-home/
- build.gradle.kts (13)
### feature-home/src/main/kotlin/ai/mirsad/feature/home/
- Home.kt (260): Chip, PlanLine, HomeUiState, HomeActions, HomeScreen, statusTone, statusLabel
### feature-memory/
- build.gradle.kts (13)
### feature-memory/src/main/kotlin/ai/mirsad/feature/memory/
- MemoryScreen.kt (230): SkillView, PendingDemo, MemoryUiState, MemoryActions, typeLabel, MemoryScreen, NameDialog
### feature-mission/
- build.gradle.kts (13)
### feature-mission/src/main/kotlin/ai/mirsad/feature/mission/
- MissionScreen.kt (179): AppChoice, MissionActions, MissionScreen
- Templates.kt (172): StageView, StageRunCard, appLabel, TemplateActions, TemplateStudio
### feature-models/
- build.gradle.kts (14)
### feature-models/src/main/kotlin/ai/mirsad/feature/models/
- Models.kt (186): ModelGroup, recommendedFor, DeviceMemory, ModelsScreen
### feature-onboarding/
- build.gradle.kts (13)
### feature-onboarding/src/main/kotlin/ai/mirsad/feature/onboarding/
- Onboarding.kt (190): OnboardingScreen
### feature-providers/
- build.gradle.kts (15)
### feature-providers/src/main/kotlin/ai/mirsad/feature/providers/
- Mcp.kt (88): McpUiState, McpActions, McpScreen
- Providers.kt (164): statusChip, ProvidersScreen, ProviderEditScreen
- QuickConnect.kt (105): QuickState, FreeProvidersCard, QuickConnectScreen
### feature-screen-control/
- build.gradle.kts (15)
### feature-screen-control/src/main/kotlin/ai/mirsad/feature/screencontrol/
- Pip.kt (208): PipState, PipActions, PipOverlay
- Screens.kt (103): ScreenUnderstandingScreen, ArenaResult, TestArenaScreen
### feature-settings/
- build.gradle.kts (13)
### feature-settings/src/main/kotlin/ai/mirsad/feature/settings/
- Settings.kt (295): SettingsPage, PermissionItem, SettingsScreen, SettingsSubPage, memoryLabel, Segmented, PermissionsScreen +2
### feature-voice/
- build.gradle.kts (13)
### feature-voice/src/main/kotlin/ai/mirsad/feature/voice/
- VoiceScreen.kt (195): EngineRow, VoiceUiState, VoiceActions, VoiceScreen
### tools/
- e2e.sh (32)
- fetch-native.sh (12)
- repomap.py (146): files, symbols, build, main
- sign-release.sh (33)
- verify-delivery.py (49): digest, entries
<!-- repomap:auto:end -->
