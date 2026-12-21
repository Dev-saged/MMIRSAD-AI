# MIRSAD AI 0.2.1 · source map

- Root settings.gradle.kts, build.gradle.kts, gradle.properties and Gradle 9.3.1 wrapper. Two modules; no hidden Android root. CI: .github/workflows/build.yml. Local tools: sign-release.sh and repomap.py.
- core/src/main/kotlin/ai/mirsad: Engine (actions, bilingual grammar, deadlines, gate and evidence), Planning (bounded queue, profiles routing, model limits). Matching JVM suites in src/test.
- android/app/src/main/java/ai/mirsad: MainActivity (Compose and permission callbacks); Device (ViewModel, history, Android intents and Observer); ScopedSearch (limited selectors and stop overlay); Voice (on-device recognizer and speech output); AssistantPanels (profiles and shortcuts); Providers (Keystore, routing and HTTP); LocalModel (single trusted CPU model). AndroidManifest.xml and res/xml declare binding and backup exclusions. App unit tests: BoundaryTest and ProviderTest.
- src/app: independent Next.js download page and local planning dashboard under assistant/. PostgreSQL health route through Drizzle, not phone storage. public/brand: prior artwork. docs/evidence/0.2.1: new evidence only. Other evidence and templates are historical.
- No standalone Java implementation, Room database, general background command executor or remote control server. See ACCEPTANCE.md for limits.
