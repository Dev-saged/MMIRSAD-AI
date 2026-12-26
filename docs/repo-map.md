# MIRSAD AI · repo map

## Layout
- `app/` composition root: `MirsadApp.kt` (AppGraph), `Root.kt` (tabs/routes), `Agent.kt` (AgentController, PIP, notification), `Planning.kt` (PlanningService), `HomeRoute.kt`, `AiRoute.kt` (providers, models, MCP), `VoiceRoute.kt`, `MemoryRoute.kt` (TeachSession), `Voice.kt` (VoiceHub, WhisperRecognizer), `WakeService.kt`, `Vision.kt` (VisionReader), `Updates.kt` (Updater, InstallReceiver), `McpStore.kt` (McpRegistry), `LegacyVault.kt` (0.2 migrations), `arena/TestArenaActivity.kt` (E2E).
- JVM: `core-common`, `core-tools`, `core-planner`, `core-agent`, `core-network`, `core-ai`, `core-mcp`.
- Android: `core-database`, `core-security`, `core-memory`, `core-screen`, `core-accessibility`, `core-execution`, `core-models`, `core-voice`, `core-ui`.
- Features: `feature-onboarding|home|history|settings|screen-control|providers|models|voice|memory|mission`.
- `brand/` approved logo C (brackets + cursor). `tools/` sign-release.sh, e2e.sh, fetch-native.sh, repomap.py.
- Workflows: `android-release.yml` (test, lint, release, sign, E2E API 29/34, publish), `unpack-zip.yml`, `repomap.yml`.

## Feature → file → symbol
- Command → `AgentController.preview` → `PlanningService.plan` (skill → `RulePlanner` → `ModelPlanner` local → `Router` cloud).
- Execution → `AgentRuntime.start` → `SecurityGate.evaluate` → `AndroidActions.perform/call` → `DecisionEngine.verify/recover`.
- Screen → `AndroidScreen.observe` → `NodeMapper.map` (+ `VisionReader.read` when < 3 labelled elements).
- Staged command → `PlanningService.plan` returns `STAGED` → `TemplateController.compile/start` → `MissionEngine` per stage (`MissionMove.Collect`) → summary via `cloudComplete`.
- Free provider → `QuickConnectRoute` → `quickConnect` (`FreeProviders.detect/best`, `ProviderTester`); failover `Router.firstSuccess` + `Cooldown`.
- Update → `Updater.check/download/installNow` → `UpdateCard`; highlights `UpdatePolicy.highlights`.
- Voice → `VoiceHub.listen/say` (see Voice 1.15); wake → `WakeService.run` → `WakeMatcher.match`.
- Skills → `SkillRepository`; teach → `Recorder` → `Demonstration.build` → `TeachSession`.
- MCP → `McpRegistry` → `McpClient`; verb `AgentAction.McpCall`.
- Update → `Updater.check/downloadAndInstall` → `UpdatePolicy.signerOk`.
- Downloads (1.13) → `core-models/Resume.kt` `ResumePlan` (Range/416/retry decisions, tested), `ModelDownloadWorker` (foreground dataSync, progress notification, unlimited network retry), `DownloadLeftovers`, `ModelStore.verify/repair`; app update via `UpdateDownloadWorker` (WorkManager, Range, version-pinned URL `UpdatePolicy.apkUrl`) observed by `Updater.observe`; settings «التطبيق» card; `ModelsScreen` maintenance hero.
- Voice (1.14): device TTS removed (`Speaker` deleted); chain neural → Kareem (`LocalVoice`), else text + `VoiceHub.voicePending`; Kareem auto-download `ensureArabicVoice` after onboarding. Smoothness: Presence animations read in draw/graphicsLayer; `CappedFont`; `PrimaryButton`. Compatibility shots: `arena/ShotsActivity` (non-exported) captured by `tools/e2e.sh` at 100/130/200% → release assets `shot-<screen>-<scale>.png`.
- UI gate (1.14): motion kit in `core-ui/.../ui/motion/` (kit files pristine; package `ai.mirsad.ui.motion`, in core-ui because screens live in feature modules). Own additions in `MirsadMotion.kt`: `StaggerClock`/`ProvideStagger` (per NavHost destination and per tab), `Modifier.entrance()` used by `SectionCard`/`QuestionCard`/history rows, `smoothSize()`. `MirsadTheme` folds system animator scale into `reduceMotion`. ui_audit before→after: flat screens 6→1 (arena kept plain for E2E timing), hard-coded colors 16→0, emoji 5→0, fixed heights 8 (all decorative, no text), spinners 11 (all action/progress indicators; skeletons added where content loads: history, models).
- UI identity «حضور» (1.7) → `core-ui/Presence.kt` (`AuroraBackground`, `glass`, `PresenceOrb`, `GlassDock`, `LivePill`, `SegmentedTabs`); palette in `BrandConfig`, font Alexandria in `Theme.kt`. Wake status → `WakeStatus.state`.
- App atlas (1.8) → `core-agent/Atlas.kt` `AppAtlas` (screen signature, edges, routes, style samples) → fast path in `MissionEngine`; background learning → `app/Learning.kt` `AtlasHub` via `AccessibilityHub.onUserEvent`; saved to `filesDir/atlas.json`. Cloud then local brain → `brainComplete`.
- Shift (1.9) → `core-agent/Shift.kt` (`ShiftPlan`, `Ledger`, `ApprovalBox`, `ShiftTalk`, `ShiftLibrary`) → `app/Shifts.kt` `ShiftController` (loop, dim wake lock, payment via `ApprovalCenter.ask` 5 min, `summary`) → `TemplateController.start(shift = ShiftLimits)` → `MissionEngine(payApproval)`. UI `feature-mission/ShiftScreen.kt`, route `ShiftRoute`, voice hook in `WakeService.handle`. Black box (1.9.2) → `ShiftJournal`/`JournalEntry` in `Shift.kt`, persisted `filesDir/shift-journal.json`, shots `filesDir/shift-shots` (last 30) via `VisionReader.screenshot`, `ShiftController.alert/report`, section in `DiagnosticReport`. Survival (1.10) → `ShiftService` (specialUse foreground service, ongoing notification), resume index in DataStore `index`, `ShiftGuard` battery/heat with hysteresis, `ShiftReadiness` card (battery exemption, notifications, accessibility, OEM autostart). Account safety (1.11) → `AccountSafety.restricted` (Mission.kt), `MissionEngine(stopOnBlock)` → `TemplateRun.blocked/reason`; `DailyBudget`/`AppDay` per app per day in DataStore `apps`; human rest between tasks; `ShiftController.rehearse` (2 min, no send).
- Voice (1.15): `VoiceHub.say/preview` → `begin` (one talk at a time, `speaking`, `quiet()`) → `NeuralSpeaker.speech(text, s, online, patience)` → else `LocalVoice.speech` → both return `core-voice/SpeechPlayer.kt` `Speech`, played by the one `SpeechPlayer`. `PcmPolish` (high-pass, peak, 8 ms fades). `Tashkeel` (libtashkeel network in pure Kotlin, weights `core-voice/src/main/assets/tashkeel.bin` half floats in graph order, MIT in docs/licenses). Offline: `VoiceHub.online()` first, cached cloud samples via `NeuralSpeaker.kept`. `neuralVoice = "piper-ar-kareem"` means always Kareem.
- Home (1.16): orb, one line, composer. `HomeUiState.rows/updateLine` feed the single status pill and its sheet; `work` slot = template run card, `update` slot = `UpdateCard` in the sheet. Recent tasks live in the Tasks tab only.
- Text budget (1.16): `ScreenHeader` subtitle is a help sheet (`HelpButton`), `ToggleRow(help=)`, `MoreSection` (one line, expands), `TileGrid`. Settings main shows values only; learning + forget moved to AI_PRIVACY page.
- Light dot (1.16): `AccessibilityHub.beforeTap` awaited in `AndroidPorts.tap`; `PipOverlay` sets it and draws `LightDot`.
- Motion helpers (1.16): `Swap`, `Reveal`, `LazyItemScope.placed()`, `Modifier.hero(key)` (shared bounds through `NavHost`), all honour `LocalMirsad.reduceMotion` (app switch or system).
- UI audit: before 1.15 fixed heights 8, spinners 11, reduced motion 19; after 1.16.1 fixed heights 4, spinners 11, reduced motion 13 (the 13 use `LocalMirsad.reduceMotion`, which the audit regex does not know, or only fade colours).

## Decisions
- Proven toolchain: AGP 9.1.1 built-in Kotlin 2.2.10, Gradle 9.3.1, SDK 37, minSdk 29, JDK 17. CI is the compiler.
- Manual DI (AppGraph), no Hilt. Room v2 with append-only migrations.
- Native libs fetched with pinned SHA (sherpa-onnx) or pinned JitPack group (Tesseract); never committed.
- MCP calls and model-typed text are always HIGH; skill-typed text treated like rules (user-provided).
- Release signing only from repository secrets; evaluation-signed builds are never published.
- Payments (1.21, Sajed's rule of 2026-12-25): one approval of payee + amount completes the operation; a change in either asks again; a bank code or biometric waits for him; an unknown result is never retried. `core-agent/Payments.kt` (`PayScreen` reads payee/amount/result, `PayGuard`, `PayLedger`) → `MissionEngine.paid`; `app/Payments.kt` (`PayStore` keeps status 7 days by hash, `PayAnswerReceiver`), `ShiftController.askPay` (notification with Approve/Decline).
- The shift summary reads only from the ledger, so it never states a number that wasn't observed.
- LiteRT-LM 0.21.0 with Kotlin 2.4.21 (KGP on the root `buildscript` classpath, over AGP's built-in 2.2.10). 0.16.1 and 0.17.1 cannot open the current Gemma 4 E2B file; 0.19.1 and 0.21.0 can. onnxruntime-android 1.28.2 is not on Maven, so the diacritizer is pure Kotlin.
- One entry for everything said or typed, from any screen or the wake word: `Desk.handle` → `Quick.parse` (instant, no model) → rules/skills → `TalkHub.ask` → `act` (plan or mission). A question never becomes a command (`Talk.isQuestion`); the model answers `DO` alone when talk is really a request to act.
- Conversation: `Talk` (prompt, sentence cutter), `TalkHub` (Gemma first, checked by the cloud in Hybrid; last 80 lines encrypted in `no_backup/talk.bin` while history is on), `LocalEngine.chat` keeps one live `Conversation` so follow-ups skip re-reading; rebuilt after 5,500 chars. UI: `feature-home/Talk.kt`, `TalkRoute`, hands-free loop.
- Faster missions (1.20, ideas from Stardive, Apache-2.0, rewritten in Kotlin): `MissionMove.Act.then` holds follow-up steps; `MissionEngine.follow` runs them only while `Anchor.sameScreen` holds and re-finds each target by identity (`Anchor.find`); sends and sensitive taps always need a fresh decision. `act` re-looks before touching when the look is older than 700 ms and returns null when the target moved. `missed` counts taps with no effect per screen + element: 2 and it is hidden from the model (`MissionContext.dead`), a send after 1. `LocalDriver.arrived` finishes without a model call. `TemplateController.pace` = time/decisions of the last stage (diagnostics "last mission:").
- Atlas routes (1.20): saved by visible name or unique resourceId only, never by element id; Back/Scroll are search moves and never saved; replayed only if the target resolves now, 3 times at most, and after `MissionBrain.reached`. Reason: `AppAtlas.signature` is identical for sibling Settings pages, so a saved Back looped Storage 30 times (found in the log of a green CI run).
- `LocalDriver.search`: Gemma asks to scroll down forever on a page without the goal; code turns that into down, up, back (3 backs at most).
- Words (1.20): `Words.of/has` whole-word matching (camelCase, ids, ال/و/ل prefixes) used by `PermitGate` and `SecurityGate`. Never go back to `contains`: «رد» is inside «البريد الوارد», «pin» inside «Shipping».
- Spoken correction (1.20): `core-agent/Correction.kt` (rules, else model rewrite accepted only if every word was said by the owner) → `Desk.corrected` (45 s window or while running) → `TemplateController.take(done=)` carries finished steps.
- Lasting memory (1.19): `core-agent/Facts.kt` (`of` reads what he says about himself verbatim by rules, no model guess; `order` = remember/forget/recall; `merge`, `forget`, `recall`) → `app/Keeper.kt` (saves to `MemoryRepository` as PREFERENCE/FACT, source "talk", `undo`) → `TalkHub.ask` calls `learn` after a reply, `Desk` answers explicit memory orders first. Gate: `learnInBackground` + the allowed memory types. Questions, "today/tomorrow" and hearsay are never kept.
- Brightness (1.19): percent = slider position. `core-planner/Brightness.kt` maps it to 1..255 (AOSP HLG curve, linear on Samsung, that part is an assumption). With WRITE_SETTINGS it is set directly; without it `AndroidActions.slide` moves the system slider in quick settings. Airplane mode uses the same `radio()` path as Wi-Fi.
- Motion helpers (1.19): `RevealOf`, `softColor`, `LazyItemScope.row()` in `MirsadMotion.kt`; `ui_audit.py` now knows the project helpers.
- Quick commands: `QuickActions`. Android blocks apps from toggling Wi-Fi/Bluetooth, so it opens the system panel and taps the switch (`SwitchFinder`), then pages through the quick-settings tiles (they open on the last visited page; Android 14 has no switch on the Bluetooth settings page), re-taps only while the switch still shows the old state, and reports the state it read back. `QuickActions.seen` (diagnostics screen, "panel:") records what the panel showed on failure. "Who made you?" has a fixed answer (`Talk.maker`).
- Offline voices: `LocalVoice.voices`; Kareem (Piper, MIT) and four speakers of Supertonic 3 (OpenRAIL-M, commercial use allowed with use-based restrictions, notice in release notes). Measured on 23 sentences (sherpa 2.0.4, Whisper small, UTMOS): Kareem 4.1/6.4% CER, 3.35; Salim 4.3/5.9%, 3.48; Faris 5.1/4.9%, 3.42; Layan 2.0/4.4%, 3.50; Hala 6.1/6.4%, 3.72. Rejected: Nabra-82M/7M (11–13% CER, 2.5–2.8, merges emphatic letters).
- Offline brain: `LocalDriver` decides one flat JSON move per screen (`MissionEngine(needsNetwork=false)`); a whole plan from the phone model is unreliable. Hybrid order since 1.21: local first, cloud only as a fallback (see Stepped commands). Switches are tapped only when the command asks to toggle.
- Voice path: `SpokenText` (numbers, time, Latin names → Arabic words) → `Tashkeel` → `ArabicPhonemes` → sherpa `GenerationConfig.phonemeCodepoints`. Measured on sherpa 2.0.4 with Whisper-small: 4.1% CER vs 5.0% for the original espeak phonemes (15 sentences, 4 runs each).
- Kareem noise 0.45/0.6. Pausal endings (no final vowel, ة → ه) measured equal to full endings (4.7% vs 4.6% CER) and kept because spoken Arabic does it.

- Stepped commands (1.21): `core-planner/Errands.kt` splits any dialect into `Errand(act, app, value)` by verb after a joiner, no model; `core-agent/Splitter.kt` asks local Gemma only when a clause was not understood and rejects a reply that drops a known act or adds words he never said. `Stage.of` turns errands into stages with a success condition. `TemplateController.take/runStage` runs them.
- Who drives a step: `core-agent/Relay.kt` = ready path (`Paths.kt`: `Path`, `Reach`, `Player`, `Results`) → local `LocalDriver` → each cloud provider in order. Moves on after two failures in a row, a timeout or `BrainDown(reason)`, and continues from the same screen and log. `app/Brains.kt` builds the rungs, heals a retired model id from the live list, and keeps `RunTrace` (report section "Routing").
- `ClearScreen` wraps the screen for owner commands: skips ads, refuses welcome/notification dialogs by exact name, and presses Back on a window Android hides from accessibility (Android 14 permission dialogs give a null root). `ScreenPort.look()` is the raw view; payment pages use it so nothing is pressed for him.
- Search opens results by link where the app supports it (`SearchLinks`), else `Path.search` types in the app's own field.
- Local first with a reviewer (1.22, Sajed 2026-12-26): `core-agent/Review.kt` `Reviewer` (7 s limit, rests 3 min after two misses) + `Reviewed` brain; `Brains.reviewed/reviews`. In Hybrid the local answer is shown to the cloud with "PROPOSED:", which replies OK or a better one; no answer means the local one runs. Used by local steps, `Brains.text` (summaries, reads, corrections, replies), chat (written at once, spoken after the check) and long jobs. Password, code and payment screens are never shown (`Review.mayShow`). Ready paths are not reviewed: code verifies them.
- Long missions and shift: `Brains.long` = `LongDriver` (local; code decides unread → open, sent → back, nothing new → finish; Gemma picks the rest and writes replies from OWNER facts) → reviewer → clouds when the local model is down or failed twice. The cloud prompt was tried on Gemma and gave invalid JSON on 5 of 5 screens; the flat prompt plus code rules works.
- GPU (1.22): `core-models/Gpu.kt`. `GpuProbeService` runs in process `:probe`, asks one question with a known answer on GPU then CPU; `GpuRule` accepts only a right and faster GPU. Verdict per model + Android build in `GpuStore`. A GPU error mid-run falls back to the CPU and repeats the question. `MirsadApp.onCreate` returns early in `:probe`.
- Notifications (1.22): `app/Notices.kt` (`NoticeListener`, `NotesHub`), logic in `core-agent/Notes.kt` (`NoteOrder`, `NoteGuard`, `NoteBook` in memory only, `ReplyPrompt`). Replies go through the notification's own RemoteInput, never by opening the app.
- Automatic commands (1.22): `core-agent/Auto.kt` (`Auto.parse`, `Rule`, `Trigger`) → `app/Autos.kt` `AutoHub` (sealed DataStore, AlarmManager, charger receiver, notification match, waits for unlock up to an hour, one at a time) → `Desk.handle(from = "auto")`. AI-written replies wait for approval unless he said «لحالك»; no group replies; `ReplyBrake` stops loops. UI `feature-mission/AutoScreen.kt`.
- Sends he ordered (1.22): 3 s cancel window `app/Holding.kt` `SendHold` + `feature-screen-control/Hold.kt`, passed as `MissionEngine.hold`. `Sending.only` decides which commands may start without «تنفيذ»; publish, delete, book and pay still wait. Shift and long missions keep their own permit.
- Missing details (1.22): `core-agent/Clarify.kt` `Clarify.gap` → `Desk.question` → `QuestionCard`; the next sentence is the answer for 90 s.
- Early start (1.22): `Early.app` needs a complete app name followed by a joiner; only opens the app. `WhisperRecognizer.live` transcribes at the first short pause and reuses it if that was the end. While still talking it opens the app only when `WakeService` runs, because leaving the app cuts the microphone.
- Assistant (1.22): `AssistActivity` (ASSIST, VOICE_COMMAND) sheet, never over the lock screen. Tasker: `OutsideReceiver` (`ai.mirsad.action.RUN`, extras command/token/reply_to/id), off by default.
- Providers checked in official docs on 2026-12-25: Gemini `gemini-3.5-flash-lite` first (free tier, sees images; `gemini-2.5-flash` was retired and rerouted on Dec 1), Groq `openai/gpt-oss-120b` second (30 RPM, 1K RPD, 8K TPM, 200K TPD; no images; `llama-3.3-70b-versatile` shut down Aug 16), OpenRouter `:free` third (50/day). Cerebras free is now a 30-day $5 trial that needs a payment method. Thinking models get `reasoning_effort=low` and 1500 extra tokens or the reply comes back empty; Gemini gets no `temperature`.

## Solved bugs
- Assistant sheet text was black on dark (1.22, seen only in the live emulator shot): any surface outside `AuroraBackground` must provide `LocalContentColor`. The staged shot hid it because it was drawn inside `AuroraBackground`.
- Compound command stopped with "needs a cloud provider" in Hybrid (1.20): `PlanningService.plan` returned STAGED before looking at the local model, and `cloudComplete` swallowed the reason with `getOrNull()`. Fixed by local-first routing and `Relay`.
- One provider refusing (400/404) stopped the whole chain: `Router.shouldFallback`. Removed; any failure moves on.
- Everything after one step failed with "opened but not shown": the notification shade stayed open and covered the app. `closeShade()` first.
- Page read before it loaded: the query is in the address bar immediately. Wait for real text (`Results.of`, long lines) before reading.
- «تدخل على Battery» looped after arriving: `LocalDriver.arrived` knew imperatives only. Uses `Errands.opens`.
- Missing gradle-wrapper.jar broke every CI build (0.2.2).
- Calendar package mismatch in `<queries>` (0.2.2). `Observer.onInterrupt` cleared the service reference (0.2.2).
- Cross-module smart cast on `resourceId` (0.4.0): use locals.
- Stale node on typing (0.6.0): lookup by bounds + focus fallback.
- Missing `EndpointPolicy` import in Tester (0.6.0). `Protocol` name clash in AiTest (0.7.0): use `okhttp3.Protocol`.
- Model downloads did not follow HTTPS redirects (0.9.0).
- FieldEquals failed when the selector text was the field's own label replaced by the value (0.9.0): match by prior bounds.

- Local `ai` nav stack shadowed `ai.mirsad.*` qualified names in `Root.kt` (1.7): import names instead.
- Arena reply field went off-screen with the larger font; recovery scrolled one way only (1.8): recovery tries down, up, up; arena check scrolls to find the counter.

- Text rendered black on the night background (1.7–1.9.0): removing the root Surface dropped `LocalContentColor`; `AuroraBackground` now provides `onBackground`. Status bar icons forced light in dark theme (1.9.1).

- Wake word silent (until 1.12): Whisper tiny/base transcribe «مرصاد» as «مصر/نسر/مرسة»; exact-ish matcher caught 3/44 real transcripts. English KWS (gigaspeech) caught 2/15; MFCC+DTW did not separate. Consonant skeleton matcher: 14/44, no hits on common words.

- Model downloads failing (until 1.13): non-foreground worker stopped at 10 min; 416 after full part treated as permanent; 20-attempt cap.
- Kareem sounded distorted: he was trained on diacritized text and got none. Whisper-small CER 23.8% plain, 4.7% with tashkeel. Shadda must come before the vowel (espeak misreads the reverse; 6.9%). «اً» must become «ًا» or tanween doubles.
- Trying a voice offline was silent: preview only called the cloud, and `pickModel` hit the network before the cache.
- `LocalEngine.unloadNow` from the UI could close the native engine mid-generation; only `unload()` (under the lock) is public now. `TRIM_MEMORY_UI_HIDDEN` was treated as memory pressure, so the model was dropped every time a mission opened another app (until 1.18.0).
- «توقف» stopped only the plan runner, not templates or replies (until 1.18.0): `AppGraph.stopAll`.
- Crash on opening offline (until 1.17.0): `Call.await` threw `NetworkException`, which was not an `IOException`, so `Updater.check` missed it and the LaunchedEffect killed the app. It is an `IOException` now; E2E opens the app with the network off.
- Kareem was silent on every phone from 1.6 to 1.16.1: sherpa-onnx 2.x dropped the espeak text frontend and returned zero samples; it looked fine on the desktop because the desktop package was 1.12. Rule: test audio with the same library version as the app, and E2E asserts `PLAYED`.
- Gemma 4 «IllegalArgumentException» (until 1.16.1): memory rule wanted free RAM > file size; engine too old for the file; strict parser; missions paused offline. Four causes, all fixed in 1.17.0.
- «افتح X وادخل على Y» became one app name (until 1.17.0): `RulePlanner.goesOn` hands joined commands to the model.
- Keyboard covered the command field (until 1.17.0): `imePadding` on the Shell and a composer pinned outside the scroll.
- Whisper crashes natively on empty audio: `transcribe` returns early under 0.2 s.
- Clipped last word / clicks: track started before data, no fades, drain loop compared the head with itself. Now `stop()` then wait for the remaining frames.
- Wake recorded Mirsad's own «نعم؟»: `WakeService` waits for `VoiceHub.quiet()`. Trade-off: no spoken «توقف» while he is talking.

## Open issues
- Gemma 4 audio/image input not yet used; Whisper and OCR still handle hearing and screen images. Dedicated wake keyword spotter not yet added.
- AI-generated product images and publishing are not implemented.
- Vision on Android 10 needs MediaProjection. Whisper/OCR untested on real ARM devices in CI.
- Live provider and MCP tests need real keys/servers.
