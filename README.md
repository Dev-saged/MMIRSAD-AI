# MIRSAD AI | مرصاد 0.2.1 — PARTIAL

استكمال محلي للمصدر Dev-saged/MMIRSAD-AI، فرع main عند 8a52a75e1e71a7ae6dea18dfacbda600c4e7d6dc. لم يتغير المستودع البعيد. هذه نسخة تقييم وليست إصدار إنتاج. ابدأ بـ ACCEPTANCE.md وCONTINUATION_STATUS.md وBUILD.md.

تطبيق Android أصلي (Kotlin وCompose، API 29–37) دون WebView. شغّل على ملف اختبار مستقل. اختر اسم المساعد ولغته؛ عبارة التنبيه تفضيل فقط. جرّب «افتح الخرائط ثم افتح التقويم» ثم معاينة. التنفيذ مستقل لكل خطوة، ويحتاج التحقق من الحزمة لخدمة إمكانية الوصول. بعد التحقق عد لمرصاد لمراجعة الخطوة التالية. لا يُرسل رسائل ولا يدّعي العثور على محادثة. لا تستخدم بيانات حساسة.

- «دور على الطقس»: تسليم البحث إلى Google في Chrome بموافقة منفصلة. «افتح واتساب وابحث عن مثال»: تجربة محدودة لحقل البحث فقط.
- «مزودو الذكاء»: الوضع المحلي افتراضي. يمكن استيراد نموذج LiteRT-LM موثوق ببصمة أو اختيار مزود خارجي ومراجعة النص قبل إرساله. النماذج تقترح فتح تطبيقات فقط. يلزم اختبار حي مستقل.
- فعّل مهارات فتح التطبيقات لحفظ تسلسل مُراجع. السجل اختياري ولا ينسخ النص الخام. توجد تلاوة للحالة فقط عند توافر محرك صوت محلي.

`core` للنواة، `android/app` للهاتف، `public/brand` للهوية، `src/app/assistant` للوحة Next.js الاختيارية. لوحة المتصفح لا تتحكم بالهاتف أو تتزامن معه. لا يلزم Node أو قاعدة بيانات لبناء Android. لتشغيل اللوحة: Node 22 وPostgreSQL، عرّف DATABASE_URL خارج المشروع، ثم npm ci وnpm run build وnpm run start. تظهر التنزيلات عند وجود الملفات النهائية في public خارج أرشيف المصدر. الأدلة القديمة في docs/evidence تخص 0.1.0 و0.2.0؛ أدلة هذه النسخة في docs/evidence/0.2.1.

## 0.2.1 • Android evaluation

أضيفت ثلاث خانات مستقلة للمفتاح والنموذج لكل مزود، وطلبات Messages لمزود Anthropic، وفحص أولي لترويسة LiteRT-LM، ومهلة استماع واختيار لغة الصوت ومؤشرات الصلاحيات. هذه نسخة مقيدة بمخطط إجراءات مُراجعة، وليست وكيلاً مستقلاً عاماً. توقيع التقييم مؤقت لا يصلح لتحديثات الإنتاج. أدلة البناء الجديدة تحت `docs/evidence/0.2.1`.

Optional web companion: `/` serves a bilingual file index and `/assistant` remains the local browser workspace. The index reads the actual files MIRSAD-AI-Release.apk, MIRSAD-AI-FULL-SOURCE.zip and MIRSAD-AI-ACCEPTANCE-REPORT.md from public/. The APK and ZIP are external outputs, not nested in the archive. Browser planning does not control the phone. Do not deploy a public file index for private builds.
