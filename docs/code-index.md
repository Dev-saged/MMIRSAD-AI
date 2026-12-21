# code-index (يُولَّد تلقائياً — لا تقرأه كاملاً)

> الاستعمال: `Grep "اسم_الرمز" docs/code-index.md` ثم Read بنطاق أسطر من الملف الناتج.

<!-- repomap:auto:start (tools/repomap.py — لا تعدّل يدوياً) -->
## Code index (auto)
> 88 ملفاً · 12263 سطراً. للتفاصيل: Grep باسم الرمز ثم Read بنطاق أسطر، لا تقرأ الملفات الكبيرة كاملة.
> الأكبر: package-lock.json 8494 · Dashboard.tsx 800 · globals.css 792 · MainActivity.kt 150 · repomap.py 146 · Device.kt 119 · AssistantPanels.kt 116 · Providers.kt 105

### ./
- ACCEPTANCE.md (22)
- ACCESSIBILITY.md (4)
- ACTION_EXECUTOR.md (6)
- AGENT_ENGINE.md (6)
- API_PROVIDERS.md (6)
- ARCHITECTURE.md (8)
- BUILD.md (23)
- CHANGELOG.md (12)
- CLAUDE.md (44)
- CONTINUATION_STATUS.md (4)
- FEATURES.md (4)
- LOCAL_MODELS.md (6)
- MCP_INTEGRATION.md (6)
- MEMORY_SYSTEM.md (4)
- PERFORMANCE.md (4)
- PERMISSIONS.md (4)
- PLANNER_ENGINE.md (6)
- PRIVACY.md (8)
- README.md (18)
- ROADMAP.md (6)
- SCREEN_OBSERVER.md (6)
- SECURITY.md (8)
- SECURITY_GATE.md (6)
- TASK_LEARNING.md (4)
- TESTING.md (8)
- VOICE_ENGINE.md (6)
- WAKE_WORD.md (6)
- build.gradle.kts (6)
- drizzle.config.json (8)
- eslint.config.mjs (9)
- next.config.ts (6)
- package-lock.json (8494)
- package.json (35)
- postcss.config.mjs (8)
- settings.gradle.kts (6)
- tsconfig.json (43)
- version.json (2)
### .github/workflows/
- build.yml (44)
### android/app/
- build.gradle.kts (39)
### android/app/src/main/
- AndroidManifest.xml (14)
### android/app/src/main/java/ai/mirsad/
- AssistantPanels.kt (116): ProvidersPanel, Skills
- Device.kt (119): Observer, Device, AgentModel
- LocalModel.kt (90): LocalModel, ModelManager
- MainActivity.kt (150): MainActivity
- Providers.kt (105): Provider, Profile, Vault, CompletionApi, Suggestions
- ScopedSearch.kt (86): ScopedSearch, Pip
- Voice.kt (56): Voice, Speaker
### android/app/src/main/res/drawable/
- logo.xml (1)
- notification.xml (1)
### android/app/src/main/res/mipmap-anydpi/
- ic_launcher.xml (2)
### android/app/src/main/res/values/
- strings.xml (2)
### android/app/src/main/res/values-ar/
- strings.xml (2)
### android/app/src/main/res/xml/
- extraction.xml (2)
- observer.xml (2)
### android/app/src/test/java/ai/mirsad/
- BoundaryTest.kt (8): BoundaryTest
- ProviderTest.kt (50): ProviderTest
### core/
- build.gradle.kts (4)
### core/src/main/kotlin/ai/mirsad/
- Engine.kt (98): Target, Action, Planner, ContextCheck, Step, Evidence, Snapshot +4
- Planning.kt (63): Mode, Route, ProviderRouter, Risk, Tool, Registry, Sequences +2
### core/src/test/kotlin/ai/mirsad/
- EngineTest.kt (29): EngineTest
- PlanningTest.kt (31): PlanningTest
### docs/
- repo-map.md (8)
- template-readme.md (22)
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
### public/
- MIRSAD-AI-ACCEPTANCE-REPORT.md (22)
### src/app/
- Release.tsx (38): Android, Release
- globals.css (5)
- layout.tsx (16): Layout
- page.tsx (18): Home
### src/app/api/health/
- route.ts (14): GET
### src/app/assistant/
- Dashboard.tsx (800): summary, Dashboard
- Wave.tsx (101): Wave
- globals.css (792)
- page.tsx (19): Home
### src/db/
- index.ts (25)
- schema.ts (4)
### tools/
- repomap.py (146): files, symbols, build, main
- sign-release.sh (29)
- verify-delivery.py (49): digest, entries
<!-- repomap:auto:end -->
