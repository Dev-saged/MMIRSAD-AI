# Session handoff — MIRSAD AI

## State (2026-12-21, evening)
- Version 1.2.0 (versionCode 13) on main. v1.1.0 published automatically (27.7MB arm64 APK). `latest-build` is a transitional channel for 1.0.0 installs only.
- CI: test → lintRelease → assembleRelease (ABI splits arm64 + x86_64) → sign both → E2E (API 29/34, x86_64 APK, 13 scenarios + mission_loop) → publish `v<version>` from version.json when missing. `dependencies` job always fails (dependency graph disabled), continue-on-error.
- Housekeeping workflow deletes `probe/*` and `dependabot/*` branches weekly and when edited. The session proxy cannot push tags, delete branches, or create refs: let CI do it.
- Signing cert SHA-256 0459747c235c5f14e2b077059c28e09e8a993ac7c82e8c9b7fe73588ce79ec2c (pinned in `UpdatePolicy`). Updater reads `releases/latest/download`.

## What 1.1 / 1.2 added
- `core-ui/Navigation.kt`: `NavStack` + `NavHost` with SaveableStateHolder per destination; Root has a stack per tab (tasks, ai, settings). Back pops; tapping the active tab pops to root.
- Settings hub (`SettingsScreen`) with 4 groups + search; `SettingsSubPage` for ASSISTANT, AI_PRIVACY, PRIVACY, SYSTEM. Voice controls live only in VOICE.
- Models screen: "recommended for your phone" (`recommendedFor(totalMb)`), groups LISTEN/SCREEN/PLAN, Arabic titles/notes.
- `core-agent/Mission.kt`: `MissionEngine`, `MissionPermit`, `PermitGate` (hard denies, send cap, review hold), circuit breaker on platform-limit text, offline/thermal pauses. `MissionPrompt` (one step per turn, untrusted screen). `Pacer` (event-quiet settle, per-kind EMA, human gaps).
- `ScreenPort.settle/online`; `AndroidScreen.settle` uses `AccessibilityHub.lastChangeAt`; ProgressBar nodes kept for loading detection.
- Runtime re-resolves the target from a fresh snapshot after approval waits.
- `app/Missions.kt` (`MissionController`, cloud brain, PIP keepAwake, notification, draft store), `MissionRoute`, `feature-mission` screen. Instagram sales template.
- `AppSettings.trustAll`: auto-approve everything except `PermitGate.isHard` and MCP.

## Open issues
- Mission brain not tested live (needs provider + real Instagram). Wake word / Whisper / OCR still untested on ARM.
- Remaining plan: 1.3 richer Instagram simulation + eval harness (tasks.json, false-success), 1.4 Gemini Nano (ML Kit genai-prompt), visual polish pass with design skills, "keep listening after task", QS tile.

## Next step
- Check the CI run for the latest main commit; if green, v1.2.0 publishes automatically. Then continue with 1.3 (eval harness + Instagram sim) and 1.4.
