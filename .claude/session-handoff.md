# Session handoff — MIRSAD AI

## State (2026-12-27, 1.23.0)
- His complaint: hearing bad («يا بوب» → «يا بيب», «كيف حالك» → «كي حر»), weak execution, wants a full off switch, quick replies while busy, and a real Excel test (sum A+B into C).
- Hearing root cause measured on 29 real Egyptian clips (`/home/claude/stt/bench.py`, not in the repo): Whisper base 30.6% CER and cuts sentence endings; Omnilingual 300M CTC int8 5.8%, RTF 0.09. Now `omnilingual-300m-int8` is preferred (download card «سماع أدق للهجتك», 349 MB, RAM ≥ 4 GB), Whisper keeps 1 s tail padding. E2E proved it loads and hears on Android 29/34.
- Wake: `WakeMatcher.phonetic` had no path for 2-letter skeletons; short names now match when called.
- Excel: direct file edit, not screen taps (`Sheets.kt`, `FilesHub`, `Desk.sheet`). E2E: real file in Downloads, C1=11, asks before overwrite.
- Off switch `asleep`, `QuickTalk`, busy question, `SpeechCache`: see 1.23 lines in docs/repo-map.md.
- Not tested on a real phone: his voice/mic with Omnilingual, its download on his phone, opening the result in a real Excel app, the quick tile, the busy question by voice.
- Commit author: merge `17f3f91` (1.22) on main shows "Claude"; rewriting main needs his permission. Repo git config now uses Dev-saged.

## State (2026-12-26, 1.22.0)
- Sajed approved every row of the phase 3 table plus "local first everywhere, the cloud only checks". All eight are built; see the 1.22 lines under Decisions in docs/repo-map.md for files and symbols.
- Behaviour he chose: local model decides, a linked provider checks it when online, and with no provider or a slow one Mirsad goes on by itself.
- Privacy change that follows from his request: in Hybrid the visible screen text goes to his provider for checking (never password, code or payment screens). Switch: Settings → طريقة التفكير → «مزودك يراجع النموذج المحلي».
- A message he orders is now sent after a 3 s cancel window instead of the «تنفيذ» button (direct mode only). Publish, delete, book and pay keep their review.
- Evidence: E2E `auto.txt` (API 29 and 34) and `review.txt` (API 34) in the run artifacts; screens in `shots/auto*, assist*, hold*, thinking*`.
- Not provable on the emulator: GPU speed (no OpenCL, only the fallback was exercised), WhatsApp and Instagram, Tasker itself, power-button assistant on his phone, Doze delays, early start with a real microphone, a real cloud key.
- Local Gemma for long jobs was tried on 11 written screens on the desktop; comment hunting without a cloud reviewer is weak (it taps the public Reply button instead of opening the profile).
- Read the logs, not the job colour. Build locally: `ANDROID_HOME=/home/claude/sdk JAVA_HOME=…21 ./gradlew test :app:lintRelease :app:compileReleaseKotlin`. Full emulator check incl. Gemma from a branch: dispatch `android-release.yml` with input `brain=true`.
- Still open from 1.21: his YouTube command ×10 in «محلي فقط» and 10 other commands; the reason his cloud call failed (now in the diagnostics report, section Routing).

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

## State (2027-01-02, 1.24.1 — Silero VAD)
- On-device VAD upgraded to neural Silero v5 via sherpa-onnx. core-voice now has a `Vad` interface + `VadEvent`; `EnergyVad` implements it. `app/SileroVad.kt` wraps sherpa `Vad`, model bundled at `app/src/main/assets/silero_vad.onnx` (MIT, 2.2MB, windowSize 512). Energy-based `quiet` keeps the early-partial transcription; full fallback to EnergyVad if the native call ever throws.
- `WhisperRecognizer.makeVad()` (Silero else EnergyVad) is used by recognize(), WakeService command capture, and VoiceRoute wake teaching.
- Proven on device: e2e `vad` check loads the model and, with real TTS speech, detects start+end and ignores silence on API 29 + 34.
- Live cloud voice (1.24.0) unchanged; this only improves the local fallback path.

## State (2027-01-02, 1.24.0 — الصوت الحي)
- Shipped the cloud-realtime pivot: Live.kt (WebSocket sessions to OpenAI Realtime / Gemini Live, key+provider rotation via RealtimeRouter, tools phone/stop_task/hang_up → Desk.handle), LiveAudio (call-path mic + AEC/NS, streaming playback, barge-in), LiveProtocol (tested), LiveKey screen (light, own system bands, clipboard detect, probe), first-run gate (liveIntroSeen), settings: live voice on top, on-device models at the bottom. Up to 10 keys per provider. New gradient adaptive icon.
- Default Gemini model gemini-live-1 (GA, free tier, Dec 2026). OpenAI gpt-realtime.
- Not tested: the live voice loop with a real key and mic (only on Sajed's phone); OpenAI path; devices without hardware AEC (mic is muted while speaking unless loud).
- Not done from the request: Silero VAD for on-device mode (live path uses server VAD), a trained «يا بوب» wake model (needs a training pipeline and GPU hours).
- E2E arena setups set liveIntroSeen=true, or the gate hides Home.

## State (2026-12-28, feature/realtime)
## State (2026-12-28, feature/realtime — نهضة سحابية لحظية)
- قرار ساجد: مرصاد يتحوّل سحابي لحظي أولاً (نمط PhoneDive)، المحلي خيار أخير في الإعدادات. إقلاع يطلب مفتاحاً ويشرح الحصول عليه، أكثر من مفتاح تعمل معاً، ألوان فاتحة قوية، أيقونة فاخرة خاصة.
- تفكيك PhoneDive APK: WebRTC → OpenAI Realtime + Gemini Live بمفتاح المستخدم؛ openWakeWord + Silero VAD؛ VoiceInteractionService؛ Accessibility. لا نسخ كود (الريبو بلا ترخيص).
- م1 منجزة: `core-ai/Realtime.kt` (سجلّ + RealtimeRouter.plan + classify) فوق ProviderStore/Cooldown القائمين. اختبار RealtimeTest 8/8. الخطة الكاملة والمراحل: docs/REALTIME.md.
- التالي: م2 جلسة OpenAI Realtime عبر WebRTC (تحتاج اختيار اعتمادية webrtc-android وفحص عقدها)، ثم م3 جسر function-calling ↔ بوابة الأمان، م4 الإقلاع والإعدادات والألوان، م5 VAD/نداء/انطلاقة، م6 الأيقونة.
- لا يُختبر إلا على هاتف ساجد بمفتاحه: الحلقة الصوتية الحية.


## Next step
- He installs 1.23.0, downloads «سماع أدق للهجتك» from الصوت → سماعه, and tries «يا بوب», «كيف حالك», the Excel sentence on his own file, and the power button. Ask for Diagnostics if hearing is still wrong.
- He installs 1.22.0. Ask what Settings → الأداء والتنزيل says under «معالج الرسوميات», and try: «شو وصلني؟», «رد على … وقله …», «لما توصل رسالة من …», and choosing Mirsad as the assistant in مركز الأذونات.
- If a step stops: Settings → Diagnostics → share.
- Suggested, not started: battery-level and Wi-Fi/location triggers; ready paths for Instagram comments; a benchmark set of his own commands.
