# code-index (يُولَّد تلقائياً — لا تقرأه كاملاً)

> الاستعمال: `Grep "اسم_الرمز" docs/code-index.md` ثم Read بنطاق أسطر من الملف الناتج.

<!-- repomap:auto:start (tools/repomap.py — لا تعدّل يدوياً) -->
## Code index (auto)
> 307 ملفاً · 29627 سطراً. للتفاصيل: Grep باسم الرمز ثم Read بنطاق أسطر، لا تقرأ الملفات الكبيرة كاملة.
> الأكبر: MASTER_PROMPT.md 922 · 2.json 555 · Mission.kt 540 · Templates.kt 412 · Settings.kt 396 · Shifts.kt 385 · Live.kt 351 · Runtime.kt 333

### ./
- ACCEPTANCE.md (120)
- CHANGELOG.md (39)
- CLAUDE.md (61)
- README.md (152)
- SECURITY.md (16)
- build.gradle.kts (30)
- settings.gradle.kts (16)
- version.json (2)
### .github/workflows/
- android-release.yml (200)
- housekeeping.yml (25)
- repomap.yml (41)
- screens.yml (110)
- unpack-zip.yml (79)
### app/
- build.gradle.kts (91)
### app/src/main/
- AndroidManifest.xml (66)
### app/src/main/java/ai/mirsad/
- Agent.kt (264): AgentPhase.status, AgentState.mood, AgentController, StopReceiver
- AiRoute.kt (259): AiRoute, LocalBench
- AssistActivity.kt (160): AssistActivity, AssistSheet
- AutoRoute.kt (44): AutoRoute
- Autos.kt (269): AutoHub, AutoAlarmReceiver, AutoBootReceiver, DraftReceiver, OutsideReceiver
- Brains.kt (151): RunTrace, Brains
- Desk.kt (305): Desk
- Files.kt (62): FilesHub
- Holding.kt (73): SendHold, HoldCancelReceiver
- HomeRoute.kt (276): HomeRoute, StopWords
- Keeper.kt (81): Keeper
- Learning.kt (85): AtlasHub
- LegacyStore.kt (16)
- LegacyVault.kt (71): LegacyMigration
- Live.kt (351): Live
- LiveKeyRoute.kt (109): liveKeyCounts, LiveKeyRoute
- LocalVoice.kt (134): OfflineVoice, LocalVoice
- MainActivity.kt (37): MainActivity
- McpStore.kt (82): McpRegistry
- MemoryRoute.kt (119): TeachSession, MemoryRoute
- MirsadApp.kt (107): AppGraph, MirsadApp
- MissionRoute.kt (39): MissionRoute
- Missions.kt (240): localComplete, cloudComplete, MissionDraft, MissionTemplates, MissionController, MissionStopReceiver
- NeuralVoice.kt (100): NeuralSpeaker, sample
- Notices.kt (105): NoticeListener, NotesHub
- Payments.kt (38): PayStore, PayAnswerReceiver
- Planning.kt (127): PlanOutcome, PlanningService
- Projection.kt (106): ProjectionHub, ProjectionService
- QuickActions.kt (255): QuickActions
- QuickConnect.kt (88): quickConnect, QuickConnectRoute
- Root.kt (284): Tab, MirsadRoot
- Routes.kt (184): PermissionsRoute, Permissions, Diagnostics, DiagnosticReport
- ShiftRoute.kt (89): ShiftRoute, ShiftReadiness
- ShiftService.kt (65): ShiftService
- Shifts.kt (385): ShiftUi, ShiftController
- SileroVad.kt (79): SileroVad
- SleepTile.kt (34): SleepTile
- SpeechCache.kt (53): SpeechCache
- TalkHub.kt (143): TalkState, TalkHub
- TalkRoute.kt (92): TalkRoute
- TemplateRoute.kt (56): TemplateRunCard, TemplateStudioRoute
- Templates.kt (412): StageStatus, RunPhase, TemplateRun, ShiftLimits, TemplateController
- UpdateCard.kt (104): UpdateCard
- UpdateWorker.kt (115): UpdateDownloadWorker
- Updates.kt (214): UpdateState, Updater, InstallReceiver, UpdateNotice
- Vision.kt (97): VisionReader
- Voice.kt (278): WhisperRecognizer, VoiceHub
- VoiceRoute.kt (117): VoiceRoute
- WakeService.kt (220): WakeService, WakeStatus
### app/src/main/java/ai/mirsad/arena/
- AssistantChecks.kt (150): AssistantChecks
- DeviceCheckActivity.kt (233): DeviceCheckActivity
- ShotsActivity.kt (132): ShotsActivity
- TestArenaActivity.kt (148): TestArenaActivity
### app/src/main/res/drawable/
- ic_launcher_background.xml (20)
- ic_launcher_foreground.xml (17)
- ic_launcher_monochrome.xml (6)
- ic_notification.xml (7)
- ic_splash.xml (7)
### app/src/main/res/mipmap-anydpi/
- ic_launcher.xml (6)
- ic_launcher_round.xml (6)
### app/src/main/res/values/
- colors.xml (6)
- strings.xml (8)
- themes.xml (21)
### app/src/main/res/values-ar/
- strings.xml (5)
### app/src/main/res/values-night/
- themes.xml (8)
### app/src/main/res/xml/
- extraction.xml (2)
- files.xml (4)
### app/src/test/java/ai/mirsad/
- StopWordsTest.kt (20): StopWordsTest
### core-accessibility/
- build.gradle.kts (8)
### core-accessibility/src/main/
- AndroidManifest.xml (9)
### core-accessibility/src/main/kotlin/ai/mirsad/accessibility/
- Recorder.kt (68): Recorder
- Service.kt (122): AccessibilityHub, MirsadAccessibilityService
### core-accessibility/src/main/res/values/
- strings.xml (6)
### core-accessibility/src/main/res/values-ar/
- strings.xml (6)
### core-accessibility/src/main/res/xml/
- mirsad_accessibility.xml (11)
### core-agent/
- build.gradle.kts (11)
### core-agent/src/main/kotlin/ai/mirsad/agent/
- Anchor.kt (43): Anchor
- Atlas.kt (125): AtlasElement, AtlasScreen, AtlasEdge, AtlasRoute, AtlasData, AppAtlas
- Auto.kt (171): Trigger, ReplyPlan, Rule, Auto, ReplyBrake
- Clarify.kt (96): Question, Clarify, Early
- Correction.kt (71): Correction
- Decision.kt (81): Verdict, Recovery, DecisionEngine, ScreenReader
- Describe.kt (70): Describe, DryRunReport, DryRun
- Facts.kt (166): Fact, FactChange, Facts
- Gate.kt (75): GateContext, GateDecision, SecurityGate
- LocalDriver.kt (240): LocalDriver
- LongDriver.kt (73): LongDriver
- Mission.kt (540): MissionPermit, MissionPhase, MissionCounters, MissionState, MissionMove, MissionContext, interface +3
- MissionPrompt.kt (80): MissionPrompt
- Notes.kt (145): Note, NoteOrder, Said, NoteGuard, NoteBook, People, ReplyPrompt
- Pacer.kt (35): Pacer
- Paths.kt (276): Obstacles, Path, Results, Reach, Player, Listening, ClearScreen +1
- Payments.kt (115): PayOrder, PayScreen, PayStatus, PayLedger, MemoryPayLedger, PayGuard
- QuickTalk.kt (43): QuickTalk
- Relay.kt (79): BrainDown, Rung, Relay
- Resolver.kt (94): Resolver
- Review.kt (79): Reviewer, Review, Reviewed
- Runtime.kt (333): AgentPhase, StepReport, AgentState, Settle, ScreenPort, ActionPort, ApprovalPort +3
- Sending.kt (32): HeldSend, Sending
- Sheets.kt (305): SheetOp, Col, SheetOrder, SheetOutcome, Sheets, WordsDistance
- Shift.kt (230): TaskCategory, TaskPermissions, ShiftTask, ShiftPlan, Achievement, Ledger, PendingApproval +8
- Splitter.kt (87): Splitter
- Stages.kt (123): Stage, TaskTemplate, TemplatePrompt
- SwitchFinder.kt (32): SwitchFinder
- Talk.kt (91): TalkLine, Talk
- Words.kt (35): Words
### core-agent/src/test/kotlin/ai/mirsad/agent/
- AtlasTest.kt (69): AtlasTest
- AutoTest.kt (87): AutoTest
- BatchTest.kt (193): BatchTest
- ClarifyTest.kt (40): ClarifyTest
- CorrectionTest.kt (39): CorrectionTest
- DecisionTest.kt (29): DecisionTest
- FactsTest.kt (65): FactsTest
- LocalDriverTest.kt (83): LocalDriverTest
- LongDriverTest.kt (59): LongDriverTest
- MissionTest.kt (107): MissionTest
- QuickTalkTest.kt (16): QuickTalkTest
- RelayTest.kt (258): RelayTest
- ReviewTest.kt (53): ReviewTest
- RuntimeTest.kt (162): RuntimeTest
- SendingTest.kt (41): SendingTest
- SheetsTest.kt (90): SheetsTest
- ShiftTest.kt (132): ShiftTest, ShiftJournalTest, ShiftGuardTest, AccountSafetyTest
- StagesTest.kt (69): StagesTest
- SwitchFinderTest.kt (33): SwitchFinderTest
- TalkTest.kt (53): TalkTest
### core-ai/
- build.gradle.kts (12)
### core-ai/src/main/kotlin/ai/mirsad/ai/
- ChatClient.kt (141): Completion, ChatClient
- CloudVoice.kt (96): NeuralVoice, VoiceTone, CloudVoice
- FreeProviders.kt (77): FreeProvider, FreeProviders, Cooldown
- LiveProtocol.kt (253): LiveTool, LiveSetup, LiveEvent, LiveProtocol, OpenAiLive, GeminiLive
- ModelPlanner.kt (24): interface, ModelPlanner, ParseResult.planOrNull
- Providers.kt (45): Protocol, Usage, ConnectionStatus, ProviderKind, ProviderConfig, Capabilities
- Realtime.kt (150): RtTransport, RtKind, Realtime, RtProviderState, RtAttempt, RtRetry, RealtimeRouter +1
- Tester.kt (88): CheckStatus, Check, TestReport, ProviderTester, Router
### core-ai/src/test/kotlin/ai/mirsad/ai/
- AiTest.kt (104): AiTest
- FreeProvidersTest.kt (33): FreeProvidersTest
- LiveProtocolTest.kt (85): LiveProtocolTest
- RealtimeTest.kt (79): RealtimeTest
### core-common/
- build.gradle.kts (3)
### core-common/src/main/kotlin/ai/mirsad/common/
- Text.kt (70): TextSafety, Redact, ErrorCode, Outcome, outcome, ErrorText
### core-common/src/test/kotlin/ai/mirsad/common/
- TextTest.kt (25): TextTest
### core-database/
- build.gradle.kts (19)
### core-database/schemas/ai.mirsad.database.MirsadDatabase/
- 2.json (555)
### core-database/src/main/kotlin/ai/mirsad/database/
- Daos.kt (75): TaskDao, MemoryDao, SkillDao, ProviderDao, ModelDao, SecurityDao
- Entities.kt (109): TaskEntity, TaskStepEntity, MemoryEntity, SkillEntity, ProviderEntity, LocalModelEntity, SecurityEventEntity
- MirsadDatabase.kt (38): MirsadDatabase
### core-execution/
- build.gradle.kts (8)
### core-execution/src/main/kotlin/ai/mirsad/execution/
- AndroidPorts.kt (325): AndroidScreen, AppResolver, AndroidActions, ApprovalRequest, ApprovalCenter
### core-mcp/
- build.gradle.kts (9)
### core-mcp/src/main/kotlin/ai/mirsad/mcp/
- Mcp.kt (131): McpServer, McpTool, McpClient
### core-mcp/src/test/kotlin/ai/mirsad/mcp/
- McpTest.kt (47): McpTest
### core-memory/
- build.gradle.kts (16)
### core-memory/src/main/kotlin/ai/mirsad/memory/
- ProviderStore.kt (100): KeyView, ProviderStore
- Repositories.kt (137): TaskStatus, TaskView, HistoryRepository, MemoryType, MemoryItem, RememberResult, MemoryRepository +2
- Settings.kt (199): AiMode, ThemeMode, LowMemory, AppSettings, SettingsStore, SettingsRules
- Skills.kt (79): Skill, SkillSave, SkillMatch, SkillRepository
### core-memory/src/test/kotlin/
- SensitiveFilterTest.kt (22): SensitiveFilterTest
### core-memory/src/test/kotlin/ai/mirsad/memory/
- SkillMatchTest.kt (15): SkillMatchTest
### core-models/
- build.gradle.kts (10)
### core-models/src/main/
- AndroidManifest.xml (9)
### core-models/src/main/kotlin/ai/mirsad/models/
- Catalog.kt (116): ModelFile, ModelKind, CatalogModel, ModelCatalog, Limits
- Downloads.kt (241): ModelFiles, ModelDownloadWorker, DownloadLeftovers, ModelState, ModelStatus, ModelStore
- Gpu.kt (163): GpuVerdict, GpuReport, GpuRule, GpuStore, GpuProbeService, GpuProbe
- LocalEngine.kt (196): EngineProblem, EngineException, EngineStatus, LocalEngine
- Resume.kt (38): ResumePlan
### core-models/src/test/kotlin/ai/mirsad/models/
- CatalogTest.kt (22): CatalogTest
- GpuRuleTest.kt (28): GpuRuleTest
- ResumeTest.kt (32): ResumeTest
### core-network/
- build.gradle.kts (9)
### core-network/src/main/kotlin/ai/mirsad/network/
- Network.kt (71): Connection, NetworkException, EndpointPolicy, Http, Call.await
- Update.kt (46): UpdatePolicy
### core-network/src/test/kotlin/ai/mirsad/network/
- PolicyTest.kt (29): PolicyTest
- UpdateTest.kt (27): UpdateTest
### core-planner/
- build.gradle.kts (9)
### core-planner/src/main/kotlin/ai/mirsad/planner/
- Apps.kt (41): AppAlias, Apps
- Brightness.kt (29): Brightness
- Demonstration.kt (79): Demonstration
- Errands.kt (314): Act, Errand, Itinerary, Errands
- ModelPlans.kt (144): ModelPlan, ParseResult, ActionParser, PromptBuilder
- Quick.kt (174): Quick
- RulePlanner.kt (218): Goal, Understanding, RulePlanner
- SearchLinks.kt (15): SearchLinks
### core-planner/src/test/kotlin/ai/mirsad/planner/
- DemonstrationTest.kt (42): DemonstrationTest
- ErrandsTest.kt (63): ErrandsTest
- PlannerTest.kt (92): PlannerTest
- QuickTest.kt (81): QuickTest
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
- SecretBox.kt (77): SecretBox, Keys, TextSealer, SecretBox.asSealer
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
- BrandConfig.kt (61): BrandConfig
- Components.kt (207): ltr, Tone, toneColors, StatusChip, SectionCard, IconBadge, NavRow +7
- Icons.kt (67): MirsadIcons
- Mascot.kt (206): MascotMood, Mascot
- Navigation.kt (87): NavStack, rememberNavStack, NavHost
- Presence.kt (241): AuroraBackground, Modifier.glass, Modifier.pressable, OrbState, PresenceOrb, DockItem, GlassDock +4
- SystemBars.kt (57): SystemBarsFrame
- Theme.kt (105): MirsadEnv, t, MirsadTheme
### core-ui/src/main/kotlin/ai/mirsad/ui/motion/
- Haptics.kt (27): Haptics, rememberHaptics
- MirsadMotion.kt (108): StaggerClock, ProvideStagger, Modifier.entrance, Modifier.smoothSize, Swap, Reveal, softColor +4
- MotionSpecs.kt (23): MotionSpecs
- PressScale.kt (29): Modifier.pressScale
- ReducedMotion.kt (20): rememberMotionEnabled
- Skeleton.kt (43): Modifier.shimmer
- Staggered.kt (27): Modifier.staggeredEntrance
### core-voice/
- build.gradle.kts (8)
### core-voice/src/main/kotlin/ai/mirsad/voice/
- ArabicPhonemes.kt (139): ArabicPhonemes
- Audio.kt (105): VadEvent, Vad, EnergyVad, AudioCapture
- LiveAudio.kt (138): LiveAudio
- PcmPolish.kt (39): PcmPolish
- Speech.kt (141): EngineId, Recognizer, AndroidRecognizer, VoiceRouter, WakeMatcher
- SpeechPlayer.kt (85): Speech, SpeechPlayer
- SpokenText.kt (74): SpokenText
- Tashkeel.kt (215): Tashkeel
### core-voice/src/test/kotlin/ai/mirsad/voice/
- ArabicPhonemesTest.kt (56): ArabicPhonemesTest
- ShortNameTest.kt (17): ShortNameTest
- SpeechTest.kt (48): SpeechTest
- VoiceTest.kt (34): VoiceTest
### docs/
- ACCESSIBILITY.md (7)
- ACTION_EXECUTOR.md (12)
- AGENT_ENGINE.md (13)
- API_PROVIDERS.md (10)
- ARCHITECTURE.md (33)
- BUILD.md (9)
- FEATURES.md (14)
- LOCAL_MODELS.md (14)
- MASTER_PROMPT.md (922)
- MCP_INTEGRATION.md (9)
- MEMORY_SYSTEM.md (7)
- PERFORMANCE.md (9)
- PERMISSIONS.md (17)
- PLANNER_ENGINE.md (9)
- PRIVACY.md (15)
- REALTIME.md (61)
- ROADMAP.md (12)
- SCREEN_OBSERVER.md (8)
- SECURITY_GATE.md (18)
- TASK_LEARNING.md (15)
- TESTING.md (8)
- VOICE_ENGINE.md (12)
- WAKE_WORD.md (15)
- repo-map.md (130)
### docs/feedback/
- 2026-12-22-ui-wake.md (15)
### docs/superpowers/specs/
- 2026-12-22-mirsad-presence-design.md (42)
### feature-history/
- build.gradle.kts (13)
### feature-history/src/main/kotlin/ai/mirsad/feature/history/
- History.kt (148): HistoryScreen, TaskDetailScreen
### feature-home/
- build.gradle.kts (13)
### feature-home/src/main/kotlin/ai/mirsad/feature/home/
- Home.kt (228): StatusRow, PlanLine, HomeUiState, HomeActions, HomeScreen, GlassChip
- Question.kt (41): QuestionCard
- Talk.kt (197): TalkBubble, TalkUi, TalkActions, TalkScreen, Composer
### feature-memory/
- build.gradle.kts (13)
### feature-memory/src/main/kotlin/ai/mirsad/feature/memory/
- MemoryScreen.kt (236): SkillView, PendingDemo, MemoryUiState, MemoryActions, typeLabel, MemoryScreen, NameDialog
### feature-mission/
- build.gradle.kts (13)
### feature-mission/src/main/kotlin/ai/mirsad/feature/mission/
- AutoScreen.kt (190): AutoView, AutoActions, AutoScreen
- MissionScreen.kt (180): AppChoice, MissionActions, MissionScreen
- ShiftScreen.kt (249): ShiftView, ReadyItem, ShiftActions, ShiftScreen
- Templates.kt (172): StageView, StageRunCard, appLabel, TemplateActions, TemplateStudio
### feature-models/
- build.gradle.kts (14)
### feature-models/src/main/kotlin/ai/mirsad/feature/models/
- Models.kt (229): recommendedFor, DeviceMemory, ModelsScreen, engineProblem
### feature-onboarding/
- build.gradle.kts (13)
### feature-onboarding/src/main/kotlin/ai/mirsad/feature/onboarding/
- Onboarding.kt (192): OnboardingScreen
### feature-providers/
- build.gradle.kts (15)
### feature-providers/src/main/kotlin/ai/mirsad/feature/providers/
- LiveKey.kt (194): LiveKeyState, LiveKeyScreen
- Mcp.kt (92): McpUiState, McpActions, McpScreen
- Providers.kt (169): statusChip, ProvidersScreen, ProviderEditScreen
- QuickConnect.kt (108): QuickState, FreeProvidersCard, QuickConnectScreen
### feature-screen-control/
- build.gradle.kts (15)
### feature-screen-control/src/main/kotlin/ai/mirsad/feature/screencontrol/
- Bars.kt (27): Bars
- Hold.kt (81): HoldCard, HoldView, HoldOverlay
- Pip.kt (260): PipState, PipActions, OverlayOwner, PipOverlay, TapPoint
- Screens.kt (108): ScreenUnderstandingScreen, ArenaResult, TestArenaScreen
### feature-settings/
- build.gradle.kts (13)
### feature-settings/src/main/kotlin/ai/mirsad/feature/settings/
- Settings.kt (396): SettingsPage, PermissionItem, SettingsScreen, SettingsSubPage, memoryLabel, Segmented, PermissionsScreen +2
### feature-voice/
- build.gradle.kts (13)
### feature-voice/src/main/kotlin/ai/mirsad/feature/voice/
- VoiceScreen.kt (263): EngineRow, OfflineRow, VoiceUiState, VoiceActions, VoiceScreen
### tools/
- e2e.sh (225)
- fetch-native.sh (12)
- push-model.sh (18)
- repomap.py (151): files, symbols, build, main
- screens.py (208): run, shell, nodes, bounds, tabs, emulator, slug +2
- sign-release.sh (33)
- ui_audit.py (292): waived, code_files, chunks, call_rx, movers, indeterminate, missing_desc +6
<!-- repomap:auto:end -->
