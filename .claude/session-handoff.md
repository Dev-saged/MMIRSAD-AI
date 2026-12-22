# Session handoff — MIRSAD AI

## State (2026-12-22, 1.12)
- Published: 1.8.0 (Presence UI + atlas), 1.9.0 shift, 1.9.1 text colour fix, 1.9.2 black box, 1.10.0 survival, 1.11.0 account safety, 1.12.0 wake phonetic + teach name + local speed test.
- Plan source: council deliberation 2026-12-22 → order 1.9.2 black box → 1.10 survive → 1.11 protect account → 1.12 hear → 1.13 one brain only after device measurement.
- Not verified on a real phone: everything since 1.7. Sajed must run a short shift and send the diagnostic report (it now includes shift journal, localBench, wakeHeard).
- Wake evidence: Whisper tiny/base mis-transcribe «مرصاد»; English KWS 2/15; MFCC+DTW no separation; skeleton matcher 14/44 on real transcripts (synthetic Kareem voice).
- CI: test → lintRelease → assembleRelease → sign → E2E API 29/34 → publish. Never push while a release run publishes (cancel-in-progress). `dependencies` job always fails.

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
- Read Sajed's diagnostic report from a real shift. Then 1.13 «عقل واحد»: Gemma 4 with audio/image input as preferred local brain only if `LocalBench` shows ≥ 1.5 words/s and memory fits; keep Whisper + OCR as fallback. Deferred: AI product images, Google Play flavor, Instinct reading sajed-brain sessions.
