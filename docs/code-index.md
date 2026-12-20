# code-index (يُولَّد تلقائياً — لا تقرأه كاملاً)

> الاستعمال: `Grep "اسم_الرمز" docs/code-index.md` ثم Read بنطاق أسطر من الملف الناتج.

<!-- repomap:auto:start (tools/repomap.py — لا تعدّل يدوياً) -->
## Code index (auto)
> 71 ملفاً · 3249 سطراً. للتفاصيل: Grep باسم الرمز ثم Read بنطاق أسطر، لا تقرأ الملفات الكبيرة كاملة.
> الأكبر: Dashboard.tsx 796 · globals.css 781 · repomap.py 146 · MainActivity.kt 113 · apply-to-all-repos.yml 106 · build.yml 104 · Wave.tsx 101 · Engine.kt 97

### ./
- ACCEPTANCE.md (27)
- ACCESSIBILITY.md (4)
- ACTION_EXECUTOR.md (4)
- AGENT_ENGINE.md (4)
- API_PROVIDERS.md (4)
- ARCHITECTURE.md (6)
- BUILD.md (8)
- CHANGELOG.md (4)
- CLAUDE.md (44)
- FEATURES.md (4)
- LOCAL_MODELS.md (4)
- MCP_INTEGRATION.md (4)
- MEMORY_SYSTEM.md (4)
- PERFORMANCE.md (4)
- PERMISSIONS.md (4)
- PLANNER_ENGINE.md (4)
- PRIVACY.md (6)
- README.md (10)
- ROADMAP.md (7)
- SCREEN_OBSERVER.md (4)
- SECURITY.md (6)
- SECURITY_GATE.md (4)
- TASK_LEARNING.md (4)
- TESTING.md (6)
- VOICE_ENGINE.md (4)
- WAKE_WORD.md (4)
- build.gradle.kts (6)
- drizzle.config.json (8)
- eslint.config.mjs (9)
- next.config.ts (6)
- package.json (35)
- postcss.config.mjs (8)
- settings.gradle.kts (6)
- tsconfig.json (43)
- version.json (2)
### .github/workflows/
- apply-to-all-repos.yml (106)
- build.yml (104)
- new-project.yml (95)
- repomap.yml (41)
- unpack-zip.yml (79)
### android/app/
- build.gradle.kts (35)
### android/app/src/main/
- AndroidManifest.xml (12)
### android/app/src/main/java/ai/mirsad/
- Device.kt (86): Observer, Device, AgentModel
- MainActivity.kt (113): MainActivity
- ScopedSearch.kt (83): ScopedSearch, Pip
- Voice.kt (33): Voice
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
### core/
- build.gradle.kts (4)
### core/src/main/kotlin/ai/mirsad/
- Engine.kt (97): Target, Action, Planner, ContextCheck, Step, Evidence, Snapshot +4
### core/src/test/kotlin/ai/mirsad/
- EngineTest.kt (29): EngineTest
### docs/
- repo-map.md (17)
- template-readme.md (22)
### docs/evidence/
- TEST-ai.mirsad.BoundaryTest.xml (9)
- TEST-ai.mirsad.EngineTest.xml (24)
### public/
- ACCEPTANCE.md (27)
### src/app/
- Dashboard.tsx (796): summary, Dashboard
- Wave.tsx (101): Wave
- globals.css (781)
- layout.tsx (16): Layout
- page.tsx (19): Home
### src/app/api/health/
- route.ts (14): GET
### src/db/
- index.ts (25)
- schema.ts (4)
### tools/
- repomap.py (146): files, symbols, build, main
<!-- repomap:auto:end -->
