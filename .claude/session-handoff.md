# Session handoff — MIRSAD AI

## State (2026-12-22, 1.6)
- v1.6.0 published (28.9MB): offline Arabic voice (Piper Kareem via sherpa OfflineTts, `LocalVoice`), Android 10 screen image via `ProjectionHub`/`ProjectionService` (consent card in Screen settings), `DiagnosticReport` share in Diagnostics, `latest-build` retired (workflow only deletes it now). Voice chain: Gemini TTS → LocalVoice (Arabic) → device TTS.
- Sajed has 1.5 installed but has not tested yet. Superpowers skills copied to ~/.claude/skills for this container only; Sajed will install the official Superpowers plugin (Anthropic Directory) later and we will use brainstorming → writing-plans → TDD → verification for next releases.
- Google Play flavor postponed by Sajed.
- Published: v1.3.0, v1.4.0 (28.9MB). 1.5.0 (versionCode 16) pushed and building; it also ships the repo cleanup and new README.
- CI: test → lintRelease → assembleRelease (arm64 + x86_64) → sign → E2E API 29/34 (13 scenarios + mission_loop, which now also checks the `collect` move) → publish `v<version>` with APK, SIGNATURE, version.json, RELEASE-NOTES.md and live media (screen-start.png, screen-arena.png, demo.gif from the API 34 emulator). README pulls those images from `releases/latest/download`.
- `dependencies` job always fails (graph submission), continue-on-error. Concurrency cancels in-progress runs: never push while a release run is publishing.
- Session proxy cannot push tags/delete branches; CI does it.

## Added in 1.3–1.5
- Staged commands: `core-agent/Stages.kt` (`Stage`, `TaskTemplate`, `TemplatePrompt` compile/parse/fill, `looksStaged`, `needsScreen`, summary prompts). `MissionMove.Collect` stores screen text in `MissionState.collected`.
- `app/Templates.kt` `TemplateController` (compile 3000 tokens, run each stage with `MissionEngine`, summarize, explained failures, retry from stage, DataStore "templates"). `TemplateRoute.kt` run card + studio; `feature-mission/Templates.kt` UI. Planning returns `PlanningService.STAGED` → HomeRoute compiles. `cloudComplete()` in Missions.kt shared.
- Providers: `core-ai/FreeProviders.kt` (directory, clipboard key detection, live chat-model filter/best, `Cooldown`); `Router.working` + cooldown sort; kinds NVIDIA/SAMBANOVA/CEREBRAS. `app/QuickConnect.kt` + `feature-providers/QuickConnect.kt`, route "QUICK" in AI stack.
- Voice: `core-ai/CloudVoice.kt` (Gemini TTS, 20 voices, `VoiceTone`, model picked from live list with fallbacks), `app/NeuralVoice.kt` (`NeuralSpeaker`: sentence streaming, prefetch, 40MB cache). VoiceHub tries neural first, device TTS as fallback. Settings `voiceEngine/neuralVoice/voiceTone`.
- Local: Gemma 4 E2B/E4B in catalog (MAX_MODEL 3600 MiB), LiteRT-LM 0.16.1 (newest with Kotlin metadata 2.3; 0.17+ needs Kotlin 2.4).
- Trust: `PermitGate.userAsked/isPay`; approvals auto-pass sensitive steps only when the user's command names them; payment never automatic. `MissionPermit.request`.
- `secureScreen` setting (FLAG_SECURE off by default). Updater: `download()` → `Ready` → `installNow()`, files in filesDir/updates, cleanup on start, `UpdateNotice`, `UpdateCard` on Home, highlights parsed from RELEASE-NOTES.md.
- Cleanup: extras/, CONTINUATION_STATUS.md, docs/evidence, tools/verify-delivery.py removed; 21 docs moved to docs/.

## Open issues
- Not verified on a real phone: staged run, quick connect, Gemini TTS playback, Gemma 4 load, update card flow.
- functiongemma-270m is gated on HF (hashes hidden) → not added. Gemini Nano (ML Kit genai-prompt) not added.
- Piper/Kokoro local neural voices not added. MediaProjection for vision on Android 10 not added.
- Kokoro English local voice, Gemini Nano, Play flavor: not started.

## Next step
- Explain to Sajed how to install the Superpowers plugin, then brainstorm 1.7 with him based on his testing of 1.6 (diagnostic report is the feedback channel).
- Confirm 1.5.0 run green and published; check README images resolve. Then 1.6 (flavors + Play compliance), then local neural voices and MediaProjection.
