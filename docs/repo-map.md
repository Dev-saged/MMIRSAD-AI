# MIRSAD AI · repo map

## Layout
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, Gradle 9.3.1 wrapper.
- `app/` Android application (Compose UI, Accessibility service, providers, local model, voice).
- `core/` pure-JVM agent core: Engine (cycle, gate, evidence), Planning (router, registry, sequences, model limits).
- `brand/` approved vector identity (corner brackets + cursor).
- `tools/` sign-release.sh, repomap.py. `extras/web-dashboard/` optional Next.js page, not built.
- `.github/workflows/` android-release.yml (CI/release), unpack-zip.yml (phone ZIP uploads), repomap.yml (code index).

## Decisions
- Proven toolchain kept from 0.2.1: AGP 9.1.1 built-in Kotlin 2.2.10, Gradle 9.3.1, SDK 37, minSdk 29.
- Waves: 0 repair → 1 foundation → 2 agent core → 3 screen control → 4 AI → 5 voice → 6 memory → 7 advanced → 8 quality.
- Release signing via repository secrets; evaluation-signed builds are never published.

## Solved bugs
- Missing gradle-wrapper.jar broke every CI build (0.2.2).
- Calendar package mismatch in `<queries>` blocked "open calendar" on Android 11+ (0.2.2).
- `Observer.onInterrupt` cleared the connected service reference (0.2.2).
