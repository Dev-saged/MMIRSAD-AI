# Session handoff — MIRSAD AI

## State (2026-12-22, 1.9)
- Approved design: `docs/superpowers/specs/2026-12-22-mirsad-presence-design.md` (direction C «حضور»; releases 1.7 UI + wake + model cleanup, 1.8 atlas + learning, 1.9 shift).
- 1.7.0 code shipped inside 1.8.0 (its own E2E failed on the arena reply field; fixed in 1.8). 1.8.0 = atlas, background learning, style samples, cloud→local brain. 1.9.0 = shift.
- Sajed's own default is full control; payments always wait for him (5 minutes, then cancel and continue).
- Not verified on a real phone: Presence UI, wake with screen off, atlas replay on real apps, background learning, shift loop, dim wake lock, voice companion, payment flow.
- CI: test → lintRelease → assembleRelease → sign → E2E API 29/34 (13 scenarios + mission_loop) → publish `v<version>`. `dependencies` job always fails (continue-on-error). Concurrency cancels in-progress runs: never push while a release run is publishing.
- Session proxy cannot push tags/delete branches; CI does it. Google Play flavor postponed.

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
- Sajed tests 1.9 on his phone and sends the diagnostic report. Then: Gemma 4 as the one local brain with audio/image input (replace Whisper + OCR when it loads), a dedicated wake keyword spotter, AI-generated product images for the content task, Instinct reading sajed-brain sessions at conversation start.
