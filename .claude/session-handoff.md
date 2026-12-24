# Session handoff — MIRSAD AI

## State (2026-12-24, 1.20.0)
- After reviewing Stardive (github.com/DanielOu1208/stardive) Sajed approved five points: whole-word gate, several steps per decision, re-check before touch, no blind repeats, spoken correction. All done.
- Proven on the emulator (CI run 51652388125): the offline Battery mission takes about 11-13 s (14-22 s before), a two-field form takes 2 decisions, a mission leaves a nested page, "لا، قصدي Display" redirects it.
- Found by reading the log of a green run: remembered routes looped between look-alike Settings pages; fixed (names only, no Back/Scroll). Always read brain.txt and fix.txt, not only the job color.
- Known gap, left as is and reported to Sajed: in the shift, a payment he approves is still refused by `PermitGate.check` ("forbidden in missions") because `isHard` includes payment. Nothing is paid automatically either way. Needs his decision.
- Not verified on a real phone: everything since 1.17.0, hands-free talk, torch, Bluetooth and brightness on Samsung.
- Build locally: `ANDROID_HOME=/home/claude/sdk JAVA_HOME=…21 ./gradlew test :app:compileReleaseKotlin`. Full emulator check incl. Gemma from a branch: dispatch `android-release.yml` with input `brain=true`.

## Added in 1.13–1.14
- `core-models/Resume.kt` `ResumePlan` (+ `ResumeTest`), `ModelDownloadWorker` rewrite, `DownloadLeftovers`, `ModelStore.verify/repair`, models module manifest (dataSync).
- `app/UpdateWorker.kt` `UpdateDownloadWorker`, `Updater.observe/pause/download`, `UpdatePolicy.apkUrl`.
- `Voice.kt` chain without device TTS (`Speaker` removed), `VoiceHub.ensureArabicVoice/voicePending`.
- `Presence.kt` draw-phase reads, `CappedFont`, `PrimaryButton`; `MirsadMotion.kt` (`ProvideStagger`, `entrance`, `smoothSize`); `ShotsActivity` + `tools/e2e.sh` shots.
- README: `docs/media/banner.svg` (Alexandria text as paths), `docs/media/icons/*.svg` from Icons.kt.

## Added in 1.9.2–1.12
- Black box: `ShiftJournal` (`Shift.kt`), `ShiftController.log/shot/alert/report`, journal card + export in `ShiftScreen`.
- Survival: `ShiftService` (specialUse FGS), DataStore `index`, `ShiftGuard`, `ShiftReadiness`.
- Account safety: `AccountSafety`, `MissionEngine(stopOnBlock)`, `TemplateRun.blocked/reason`, `DailyBudget`/`AppDay`, rest 45–150 s, `rehearse`.
- Wake: `WakeMatcher.skeleton/phonetic`, `AppSettings.wakeLearned`, teach flow in `VoiceRoute`, `VoiceHub.exclusive`, `WakeStatus.heard`. `LocalBench`.

## Added in 1.7–1.9
- UI: `core-ui/Presence.kt`, palette C in `BrandConfig`, Alexandria font, Home orb hero + glass composer, Settings three question cards, Voice tabs (صوته/سماعه/اسمه), Models «نظّف المساحة».
- Wake: `WakeStatus` (OFF/LISTENING/HEARD/NO_MIC/NO_MODEL/FAILED), listens with screen off, spoken acks.
- Atlas: `core-agent/Atlas.kt`, `app/Learning.kt` `AtlasHub`, setting `learnInBackground`, forget button.
- Shift: `core-agent/Shift.kt`, `app/Shifts.kt`, `app/ShiftRoute.kt`, `feature-mission/ShiftScreen.kt`; `MissionEngine.payApproval`, `ApprovalCenter.ask(timeout)`, `TemplateController.start(shift = ShiftLimits)`; companion in `WakeService.handle`.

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
- Sajed installs 1.20.0 and tries: a command that ends in a page, a correction while it runs, search inside YouTube, and tapping the inbox. If anything fails, ask for the diagnostics report ("last mission:" line).
- Suggested, not started: skeletons instead of the remaining spinners (`ui_audit.py` lists them), a Home Screen widget for the talk button.
