# مرصاد 0.2.0 — PARTIAL | تقرير قبول النسخة المحلية

هذا تسليم للمصدر الكامل للنسخة الحالية، لا إقرار باكتمال المواصفات. المصدر الأصلي: Dev-saged/MMIRSAD-AI، main، e80e83d30ac126a104220d41c709877baef6c0f0. لا عمليات كتابة في GitHub. أدلة 0.2.0 فقط في docs/evidence/0.2.0، وما خارج المجلد من أدلة البناء السابقة يخص 0.1.0. مسارات Kotlin المختصرة ضمن core/src أو android/app/src.

|الميزة|الحالة|التنفيذ والملفات|الاختبار والحدود والمتبقي|
|---|---|---|---|
|استعادة البناء|PASS|gradle/wrapper، gradlew، build.gradle.kts|تطابقت بصمة JAR الرسمية، اشتغل Gradle 9.3.1 وJDK 17 وبُني خط الأساس ثم الإصدار المحدّث|
|Release والتوقيع التجريبي|PASS|android/app، tools/sign-release.sh|assembleRelease وapksigner v3 وzipalign -P 16 وunzip وaapt: ai.mirsad، versionCode 2، API 29–37. مفتاح تقييم مؤقت محذوف، ليس توقيع إنتاج|
|Lint والاعتماديات|PARTIAL|build.gradle.kts، releaseRuntimeClasspath.txt|صفر أخطاء و9 تنبيهات تحديث؛ لا FAILED في شجرة Release. ليست مراجعة ثغرات أو تراخيص شاملة|
|اختبارات JVM|PASS|EngineTest 17، PlanningTest 17، BoundaryTest 2، ProviderTest 7|43 ناجحة، صفر أخطاء أو فشل أو تخطٍّ. XML مرفق. لا تشمل أجهزة|
|التثبيت وبدء النشاط على API 29|PASS|AndroidManifest.xml وMainActivity.kt|محاكي x86_64 برمجي دون KVM. انتهت مهلة adb install الأولى، ثم أكّد pm path وجود الحزمة وأظهر dumpsys حالة MainActivity RESUMED. لا يثبت اكتمال رسم الواجهة|
|Compose والهوية والإعداد الأول والأذونات|PARTIAL|MainActivity.kt وAssistantPanels.kt وres وpublic/brand|بناء وبدء نشاط فقط؛ لم يُستخرج UI dump ناجح. يلزم تحقق تفاعلي من اللغتين والسمات ورفض الأذونات وTalkBack. لا شاشة Splash مخصصة مستقلة|
|المخطط والتسلسلات|PASS|Engine.kt وPlanning.kt|اختبارات قواعد عربية وإنجليزية ومدخلات مختلطة وتسلسل حتى خمسة تطبيقات مختلفة ومتابعة بعد COMPLETE فقط. النجاح للقواعد لا لفهم عام|
|الجلسة والقرار والاسترداد|PARTIAL|Device.kt وEngine.kt|اختبارات رفض الرد القديم والإلغاء والتكرار وتبدّل النافذة والمهلة. UUID وسجل خطوات. الاسترداد إعادة رصد فقط، والمتابعة يدوية ولا إعادة تخطيط عامة|
|Security Gate وسجل الأدوات|PARTIAL|SecurityGate وRegistry وSequences|اختبارات قفل وسياق وموافقة وإخراج غير موثوق. ثلاث أدوات فقط، لا إرسال أو دفع أو حذف ولو بموافقة. يلزم اختبار حوادث تدخل فعلية|
|فتح وبحث وخدمة الوصول|PARTIAL|Device.kt وScopedSearch.kt وobserver.xml|اختبارات قرارات بلقطات اصطناعية. البحث الخارجي غير مؤكد؛ تطابق حقل واتساب لا يثبت العثور على المحادثة. لا اختبار تطبيق خارجي|
|PIP والتدخل|PARTIAL|ScopedSearch.kt وDevice.kt|بُنيت أزرار الإيقاف والعودة والسحب والتصغير ومراحل البحث. إشارات التدخل ليست مضمونة؛ لا اختبار تفاعل|
|AI والتوجيه والمفاتيح|PARTIAL|Providers.kt وAssistantPanels.kt وPlanning.kt|اختبارات نقل معزولة، انقطاع، موافقة، قصر المحلي ورفض مخرجات. تسعة خيارات باتفاقية Chat Completions وKeystore. لا اتصال حي أو اختبار خزنة على جهاز أو اكتشاف قدرات أو بث سحابي أو صور|
|النموذج المحلي والذاكرة المنخفضة|PARTIAL|LocalModel.kt وModelLimits|اختبار حدود الذاكرة وشكل البصمة فقط. استيراد LiteRT-LM وتشغيل CPU وحذف ومعاينة فتح. لا نموذج مُرفق أو تجربة استدلال فعلية أو مدير تنزيل تلقائي|
|الصوت والنطق|PARTIAL|Voice.kt وMainActivity.kt|تجميع فقط؛ إملاء محلي API 31+ وTTS لحالة المهمة بصوت محلي متاح، لا تحقق من اللهجات|
|السجل والذاكرة والمهارات|PARTIAL|Device.kt وAssistantPanels.kt|DataStore وسجل اختياري حتى 20 و20 اختصار فتح مع تعديل وحذف. اختبارات مفاتيح ومنطق تسلسل لا استمرارية جهاز. لا سجل مشفّر شامل أو Room أو مراقبة تعلم|
|التشخيص والأداء|PARTIAL|AssistantPanels.kt وLocalModel.kt|قراءة ActivityManager عند الطلب، بوابة موارد، لا قياسات بطارية أو أداء على فئات الأجهزة المستهدفة|
|لوحة الويب|PARTIAL|src/app|مرافقة منفصلة، ملفات محلية مع بصمات، لا تحكم بهاتف أو مزامنة. لا اختبارات تفاعل متصفح شاملة|
|CI|PARTIAL|.github/workflows/android-release.yml|تشغيل مهام البناء والتحقق المحلية، لم يشغّل GitHub Actions. تأكد من إزالة المسارات المؤرشفة عند الرفع اليدوي|
|توقيع الإنتاج|BLOCKED|BUILD.md|لا مفاتيح إنتاج. لا يمكن التحديث فوق نسخة موقعة بمفتاح مختلف|
|اختبارات الجهاز وE2E|BLOCKED|TESTING.md|لا هاتف فعلي ولا API حديث ولا 4/6 GB. لا نجاح مثبت للتفاعل بعد بدء النشاط أو ملء النماذج أو الإيماءات|
|التحكم العام وقراءة الصفحات والملفات وOCR وMediaProjection|NOT IMPLEMENTED|ROADMAP.md|لا تصوير أو إيماءات عامة أو تجاوز حماية أو ملء نماذج؛ تتطلب تصميم موافقات واختبارات مستقلة|
|Wake Word والاستماع المستمر|NOT IMPLEMENTED|WAKE_WORD.md|العبارة تفضيل فقط، لا خدمة ميكروفون دائمة|
|تعلم بالملاحظة وMCP وتحديث تلقائي|NOT IMPLEMENTED|TASK_LEARNING.md وMCP_INTEGRATION.md|حفظ الخطط اليدوي ليس تدريباً أو مراقبة. لا تنفيذ أدوات خارجية|

بصمة SHA-256 لملف MIRSAD-AI-Release.apk: `7f8ee1bc055c635a80dab5e8d0b20b091a713c19578ac859e8cb475ff16a0ba2`. استخدم حسابات اختبار فقط. لا تضع أسراراً أو نصوصاً حساسة في الأوامر. راجع BUILD.md قبل الرفع.
