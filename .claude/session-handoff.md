# Session handoff — MIRSAD AI

## State (2026-12-25, 1.21.0)
- Sajed's three-phase request. Phase 1 (diagnosis) presented, phase 2 built after his «ابدأ», phase 3 table delivered; nothing from the table is approved yet.
- Root cause he hit: Hybrid sent every compound command to the cloud only and swallowed the failure. Now local first: see "Stepped commands" and "Who drives a step" in docs/repo-map.md.
- Device evidence (CI run 51798283138, API 34, Gemma only): 13 of 14 dialect commands finished. The miss: Maps did show the city but wrote it in English; `Results.filled` accepts that now and the release check covers it. Handover from a corrupt local model through a dead provider to a live one: API 29 and 34.
- Not provable here: the YouTube app on the emulator is outdated and Google's servers refuse it (400 / "Update available"). Play, 144p, the 15 s timer and ad skipping are tested on simulated screens only, with labels as known for the current app. No real payment was ever tried. No real cloud key was used, only a fake local provider.
- When a ready path fails, the diagnostics report has a "Routing" section with who was asked, why it moved on, and the names on that screen. One report from his phone is enough to fix a YouTube label.
- Unknown still: why his cloud call failed on 2026-12-25. The report now records it.
- Read the logs, not the job colour: `steps.txt`, `relay.txt`, `dialect.txt`, `fix.txt` in the e2e artifacts.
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
- He installs 1.21.0 and says his YouTube command 10 times with mode «محلي فقط» (target 9/10), then 10 compound commands on other apps (target 8/10). If any stops, ask for Settings → Diagnostics → share.
- Then he chooses from the phase 3 table (notification access, triggers by time/notification, GPU for Gemma, assistant role, safe-step countdown, benchmark set).
- Suggested, not started: shift and long missions still think cloud first; free chat in Hybrid asks the cloud first.
