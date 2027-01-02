# MIRSAD AI 1.14.0 — تقرير القبول

القاعدة: PASS فقط مع CI أخضر واختبار يغطي البند. PARTIAL حين يوجد التنفيذ مع حدود أو دون اختبار حي. NOT IMPLEMENTED حين لا يوجد. BLOCKED حين يتوقف على شيء خارج المستودع.

| الحالة | البند | الدليل | الحدود |
|---|---|---|---|
| PASS | Kotlin/Compose أصلي، وحدات منفصلة، MVVM | 25 وحدة، `ARCHITECTURE.md` | DI يدوي بدل Hilt (مسموح) |
| PASS | CI للإصدار فقط، `MIRSAD-AI-Release.apk`، توقيع بالأسرار، Release على الوسوم | `android-release.yml`، `tools/sign-release.sh` | — |
| PASS | توقيع الإنتاج بمفتاح المالك، لا مفاتيح في المستودع | SIGNATURE.txt بصمة `0459747c…` | — |
| PASS | مجموعة أفعال مغلقة ومحلل JSON صارم | `ModelTest`، `PlannerTest` | — |
| PASS | دورة الوكيل مع رموز الجلسة والجيل | `RuntimeTest` | — |
| PASS | بوابة الأمان المركزية LOW/MEDIUM/HIGH وموافقة صريحة | `RuntimeTest`، E2E (رفض/قبول حساس، كلمة مرور) | — |
| PASS | عدم قراءة كلمات المرور | `NodeMapper`، E2E password_denied | — |
| PASS | التجربة الجافة | `DryRun`، الشاشة الرئيسية | — |
| PASS | إيقاف موثوق (واجهة، PIP، إشعار، صوت) | E2E cancel_midway، `StopWordsTest` | الإيقاف الصوتي غير مختبر آلياً |
| PASS | قواعد عربية/إنجليزية مع توحيد الحروف | `PlannerTest` | — |
| PASS | المحددات بالاسم والدور والمعرّف لا بالإحداثيات | `Resolver`، `DecisionTest`، `LabelFieldsTest` | — |
| PASS | التنفيذ عبر الوصول مع إيماءات احتياطية | E2E (نقر، تمرير، متعدد، هدف يختفي) | انظر بند الكتابة |
| PASS | الكتابة وملء النماذج | E2E type_field، fill_form | — |
| PASS | PIP عائم للمتابعة والموافقة والإيقاف | `Pip.kt` | — |
| PASS | سجل مهام بحالات ومشفّر | `HistoryRepository` | — |
| PASS | الذاكرة: أنواع، بحث، تعديل، حذف، تعطيل، «لماذا» | `MemoryRepository`، `SkillMatchTest` | — |
| PASS | المهارات وتعلّم المهام بالعرض | `DemonstrationTest`، `SkillRepository` | التعليم بالعرض غير مختبر في E2E |
| PASS | مزودون متعددون، مفاتيح متعددة، اختبار، كشف قدرات، موجّه بتراجع آمن | `AiTest` بخادم وهمي | — |
| PARTIAL | محلي فقط / هجين / سحابي | `PlanningService` | لا اختبار تكامل للتوجيه داخل التطبيق |
| PARTIAL | نماذج محلية LiteRT-LM | `CatalogTest`، `LocalEngine` | استدلال حي غير مختبر في CI |
| PARTIAL | STT (Whisper، Android، سحابي) والعربية الفلسطينية | `VoiceTest` | Whisper على ARM فقط، دقة اللهجة بحسب النموذج |
| PARTIAL | TTS بصوت وسرعة ومقاطعة | `SpeechPlayer`، `SpeechTest` | السماع على هاتف حقيقي معلّق |
| PARTIAL | عبارة التنبيه | `WakeService`، `VoiceTest` | الشاشة مضاءة فقط، لا بدء بعد إعادة التشغيل |
| PARTIAL | الرؤية/OCR | `VisionReader` | Android 11+ فقط؛ MediaProjection على 10 غير منفّذ |
| PARTIAL | MCP | `McpTest` بخادم وهمي | لا اختبار مع خادم حقيقي |
| PARTIAL | تحديث ذاتي آمن | `UpdateTest` | التثبيت الفعلي غير مختبر آلياً |
| PASS | مركز الأذونات، مركز الأمان، التشخيص، فهم الشاشة | شاشات الإعدادات | — |
| PASS | الهوية: شعار متجهي، أيقونة تكيفية، شاشة بداية، روبوت تفاعلي | `brand/`، `Mascot.kt` | — |
| PASS | RTL، تباين، أهداف لمس، احترام الحركة | `Theme.kt`، `Components.kt` | — |
| PASS | 24 ملف توثيق مطابقة للكود | الجذر | — |
| PASS | التنقل بمكدّس لكل تبويب مع حفظ الموضع والتمرير | `Navigation.kt`، `Root.kt` | — |
| PASS | حزمة arm64 بحجم 27.7MB وإصدار تلقائي بعد E2E | `android-release.yml`، إصدار v1.1.0 | x86_64 للمحاكي فقط |
| PASS | محرك المهمات الطويلة، تصريح المهمة، قاطع الدائرة، الحجز للمراجعة | `MissionTest`، E2E mission_loop | — |
| PASS | محرك الإيقاع المتكيّف وإعادة تحديد الهدف قبل النقر | `MissionTest.pacerAdaptsToSlowDevices`، E2E | — |
| PARTIAL | عقل المهمة السحابي وقالب إنستغرام | `MissionPrompt`، `MissionController` | لا اختبار حي على حساب إنستغرام حقيقي |
| PARTIAL | الثقة الكاملة للأوامر العادية | `AgentController.approvals` | غير مختبرة في E2E |
| BLOCKED | اختبارات حية مع مزودين ونماذج وجهاز ARM حقيقي | — | تحتاج مفاتيح وجهازاً |

اختبار E2E: محاكي API 29 و34، 13 سيناريو في `TestArenaActivity` — النتيجة: 13/13 على API 29 و13/13 على API 34 (commit 9f0ab58).

| Staged commands (compile → stages → live engine → summarize) | PARTIAL | `TemplatePrompt`, `TemplateController`; unit tests `StagesTest`; needs a cloud provider on device |
| Template studio (paste, edit, params, save, run) | PARTIAL | `TemplateStudio` UI; on-device check pending |
| Collect move | PASS | `StagesTest.collectMoveStoresScreenText` + arena `mission_loop` |
| Free provider quick connect (key page, clipboard detect, live models, auto test) | PARTIAL | `FreeProviders`, `QuickConnect.kt`; unit tests `FreeProvidersTest`; on-device check pending |
| Provider failover with cooldown | PASS | `Router` + `Cooldown`; `FreeProvidersTest.cooldownMovesProviderLast` |
| Human voice (Gemini TTS, 20 voices, tones, streaming, cache) | PARTIAL | `CloudVoice`, `NeuralSpeaker`; needs a Gemini key on device |
| Local neural voice (Piper Arabic Kareem) | PASS | `ArabicPhonemesTest`; E2E on API 29 and 34: `PLAYED`, and Whisper understands what he said. Sound on a real phone pending |
| Gemma 4 E2B local model, offline mission | PASS | `LocalDriverTest`; E2E API 34 with network off: opens Settings, enters Battery, finishes. Real phone and E4B pending |
| Source rule for full trust (user-requested sensitive actions pass; payment never automated) | PASS | `PermitGate.userAsked/isPay`; `MissionTest.sourceRuleAllowsOnlyWhatTheUserAsked` |
| Screenshots allowed by default, optional protection | PARTIAL | `secureScreen` setting, `MainActivity`; on-device check pending |
| Update card, background download, install later, delete after install | PARTIAL | `Updater.download/installNow`, `UpdateCard`, `UpdatePolicy.highlights` test |
| MediaProjection vision on Android 10 | PARTIAL | `ProjectionHub`, `ProjectionService`, consent card in Screen settings; on-device check pending |
| Diagnostic report share | PARTIAL | `DiagnosticReport`; on-device check pending |
| «حضور» UI (theme, aurora, glass, orb, dock, settings questions, voice tabs) | PARTIAL | `core-ui/Presence.kt`, Home/Settings/Voice rebuilt; on-device look pending |
| Wake status with reasons + spoken acknowledgements, listens with screen off | PARTIAL | `WakeStatus`, `WakeService`; on-device check pending |
| Model cleanup (delete models the phone doesn't need) | PARTIAL | Models screen «نظّف المساحة» |
| App atlas + fast routes (screen signatures, edges, replay known steps) | PASS | `AppAtlas`, MissionEngine fast path; `AtlasTest` incl. replay without brain |
| Background learning from normal use (screens, transitions, reply style) | PARTIAL | `AtlasHub`, `AccessibilityHub.onUserEvent`; on-device check pending |
| Cloud-then-local brain for long work | PARTIAL | `brainComplete`; needs an active local model |
| Gemma 4 audio/image input as the one local brain | NOT IMPLEMENTED | Whisper and OCR still used for hearing and screen image |
| Shift window, rotation, overnight, remaining-time cap | PASS | `ShiftPlan`; `ShiftTest` |
| Payment: one approval of payee and amount, bank code left to the owner, never twice | PARTIAL | `RelayTest` (approval, changed amount, unknown result, bank code); never tried with a real payment |
| Companion talk during a shift (thanks, progress, pause, resume) | PARTIAL | `ShiftTalk`, `ShiftController.talk`; voice path untested on device |
| Achievements ledger and spoken summary from real records only | PARTIAL | `Ledger`, `ShiftController.summary`; `ShiftTest` |
| Shift template library (stories 1.5s, DMs, comments, shop, projects) | PARTIAL | `ShiftLibrary`; real-app runs pending |
| Dim and keep screen on for the whole shift | PARTIAL | screen dim wake lock; on-device check pending |
| AI-generated product images and publishing | NOT IMPLEMENTED | needs a design provider |
| Shift black box (journal, stop reasons, screenshots, alerts, export) | PARTIAL | `ShiftJournal` + `ShiftJournalTest`; on-device check pending |
| Shift survival (foreground service, resume from index, battery/heat guard, readiness) | PARTIAL | `ShiftGuard` + `ShiftGuardTest`; real-phone kill/heat check pending |
| Account safety (stop on restriction for the day, daily cap per app, human rest, rehearsal) | PARTIAL | `AccountSafetyTest`, `MissionTest.shiftStopsOnPlatformLimitWithoutRetrying`; real platform screens pending |
| Wake phonetic matching + teach my name + last heard | PARTIAL | `VoiceTest.phoneticCatchesWhisperMisspellings`, `learnedSkeletonFromOwnersVoice`; measured on synthetic voice only |
| Local brain speed measurement on device | PARTIAL | `LocalBench`; needs a real device run |
| Resumable model and update downloads across network loss and restarts, with progress notification | PARTIAL | `ResumeTest`; real flaky-network check pending |
| Settings update check, models maintenance (verify, repair, resume, clean leftovers) | PARTIAL | on-device check pending |
| Arabic-only voice (no device TTS), Kareem auto-download | PARTIAL | on-device check pending |
| Compatibility shots at 100/130/200% font for five main screens | PARTIAL | E2E `shots/`; visual review per release |
| On-device tashkeel before Kareem speaks | PASS | `SpeechTest` (matches the original network), E2E `tashkeel` check in the release build |
| Instant offline voice, cached cloud samples, mid-reply takeover | PARTIAL | `VoiceHub.speak/preview`; network cut on a real phone pending |
| Text budget: one status pill, value-only settings, help sheets | PARTIAL | compatibility shots 100/130/200 reviewed; Sajed's opinion pending |
| Light dot before each tap | PARTIAL | `LightDot`, `AccessibilityHub.beforeTap`; seen on a real phone pending |
| Command field stays above the keyboard | PASS | E2E compares the field with the keyboard top on API 29 and 34 |
| Opens and stays alive with no network | PASS | `PolicyTest.lostNetworkIsAnIOException`; E2E opens it offline on API 29 and 34 |
| Free offline conversation | PASS | `TalkTest`; E2E API 34 with network off: answers, knows its maker, tells an order from talk, speaks its reply. Hands-free loop with a real microphone pending |
| Instant phone commands | PASS | `QuickTest`, `SwitchFinderTest`; E2E API 29 and 34: volume and Wi-Fi really change. Torch pending (no flash on the emulator) |
| Natural offline voices (Supertonic 3) | PASS | E2E API 29 and 34: Salim and Layan play and Whisper understands them. Sound on a real phone pending |
| Lasting memory from conversation | PARTIAL | `FactsTest`; E2E kept, recalled and forgotten on API 29 and 34, and answered after the conversation was erased on API 34. His own dialect on a real phone pending |
| Brightness and airplane mode commands | PARTIAL | `QuickTest`; E2E: brightness with permission (API 29) and through the system slider (API 34), airplane mode both ways. Samsung slider pending |
| Several steps from one decision, re-check before touch, no blind repeats | PARTIAL | `BatchTest`; E2E API 34 offline: a two-field form filled by Gemma. Real apps on a phone pending |
| Whole-word safety gate | PASS | `BatchTest.wholeWordsOnly`, `shippingIsNotAPin`; payments and deletions still refused |
| Spoken correction of the last command | PARTIAL | `CorrectionTest`; E2E: volume on API 29 and 34, a mission redirected on API 34. His dialect on a real phone pending |
| Dialect compound commands split locally into steps | PASS | `ErrandsTest` (24 commands), `RelayTest.modelMayNotDropAStep`; E2E API 34 `dialect.txt` |
| Local first, cloud continues from the same step, then another provider | PASS | `RelayTest`; E2E API 29 and 34 `relay.txt`: a corrupt local model and a dead provider, the second provider finishes |
| Chrome path: search, read, answer | PASS | E2E API 29 and 34 on live Google; the answer by Gemma on API 34 |
| YouTube path: search, play, quality, timer, exit | PARTIAL | `RelayTest` on simulated screens; the emulator's YouTube is too old and refused by Google's servers, so a real phone is needed |
| Local model decides first everywhere, cloud reviews within 7 s | PASS | `ReviewTest`, `LongDriverTest`; E2E API 34 `review.txt`: kept, corrected, slow and absent reviewer. A real cloud key pending |
| Long missions and shift on the local model | PARTIAL | `LongDriverTest` on a simulated inbox; Gemma tried on 11 written screens. Real Instagram/WhatsApp pending |
| Gemma on the GPU with a safe fallback | PARTIAL | `GpuRuleTest`; E2E proves the fallback only (no OpenCL on the emulator). Speed on a real phone pending |
| Read notifications and reply from them | PASS | `AutoTest`; E2E API 29 and 34 `auto.txt` with real system notifications. WhatsApp itself pending |
| Commands by time, charger or message | PASS | `AutoTest`; E2E API 29 and 34: alarm, power broadcast and message each ran its command. Doze on a real phone pending |
| Opens the app before the sentence ends | PARTIAL | `ClarifyTest.startsEarlyOnlyWhenTheNameIsComplete`; E2E opens Settings from a partial sentence. Real microphone pending |
| Asks one question when a detail is missing | PASS | `ClarifyTest`; E2E asked and used the answer |
| 3-second cancel before sending | PASS | `SendingTest`; E2E: sent after 3 s, and nothing sent after cancel |
| Default phone assistant | PARTIAL | E2E: Android accepts the role and opens the sheet. Power button on his phone pending |
| Commands from Tasker with a secret code | PASS | E2E: wrong code ignored, right code ran. Tasker itself pending |
| Sums spreadsheet columns inside the real xlsx/csv file | PASS | `SheetsTest` (his exact sentence, headers, Excel-made file, text numbers, csv); E2E: «حسابات.xlsx» in Downloads got C1=A1+B1=11 and asked before overwriting. A real Excel app opening the result is pending |
| Full off switch (Home, quick tile, notification) | PASS | E2E: asleep stops the wake service; `WakeService`/`AutoHub`/outside/assist sheet check it. Quick tile on his phone pending |
| Instant small-talk replies and status while busy | PARTIAL | `QuickTalkTest`; E2E «كيف حالك» answered in 9 ms. Busy question tested only by code path, not on a device |
| Accurate Arabic hearing (Omnilingual) | PARTIAL | Benchmark on 29 real Egyptian clips: 5.8% CER vs Whisper base 30.6%; E2E: loads on Android and hears three voices. His own voice and microphone pending |
| Short wake name (بوب heard as بيب/ببب) | PASS | `ShortNameTest` incl. «افتح الباب يا ولد» rejected |
| Cloud live voice (Gemini Live / OpenAI Realtime) | PARTIAL | `LiveProtocolTest` (setup/events/tools both providers) + `RealtimeTest` (key/provider rotation); compiles and key screen renders on E2E. The live voice loop needs a real key and microphone: pending on Sajed's phone |
| Live voice runs phone actions through the desk | PARTIAL | Tool bridge `phone` → `Desk.handle`; not exercised end to end without a key |
| Live key onboarding (guide, clipboard detect, probe, several keys) | PARTIAL | E2E screenshot `livekey-100`; probe needs a real key |
| Silero VAD for on-device listening | PASS | `VoiceTest` (interface) + device check `vad` (loads bundled model on API 29/34, detects tone as speech, silence not speech); falls back to energy if native fails |
