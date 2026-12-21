# MIRSAD AI 1.0.0 — تقرير القبول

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
| PARTIAL | TTS بصوت وسرعة ومقاطعة | `Speaker` | غير مختبر آلياً |
| PARTIAL | عبارة التنبيه | `WakeService`، `VoiceTest` | الشاشة مضاءة فقط، لا بدء بعد إعادة التشغيل |
| PARTIAL | الرؤية/OCR | `VisionReader` | Android 11+ فقط؛ MediaProjection على 10 غير منفّذ |
| PARTIAL | MCP | `McpTest` بخادم وهمي | لا اختبار مع خادم حقيقي |
| PARTIAL | تحديث ذاتي آمن | `UpdateTest` | التثبيت الفعلي غير مختبر آلياً |
| PASS | مركز الأذونات، مركز الأمان، التشخيص، فهم الشاشة | شاشات الإعدادات | — |
| PASS | الهوية: شعار متجهي، أيقونة تكيفية، شاشة بداية، روبوت تفاعلي | `brand/`، `Mascot.kt` | — |
| PASS | RTL، تباين، أهداف لمس، احترام الحركة | `Theme.kt`، `Components.kt` | — |
| PASS | 24 ملف توثيق مطابقة للكود | الجذر | — |
| BLOCKED | اختبارات حية مع مزودين ونماذج وجهاز ARM حقيقي | — | تحتاج مفاتيح وجهازاً |

اختبار E2E: محاكي API 29 و34، 13 سيناريو في `TestArenaActivity` — النتيجة: 13/13 على API 29 و13/13 على API 34 (commit 9f0ab58).
