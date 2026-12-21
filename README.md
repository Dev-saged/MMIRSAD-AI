<div align="center">

<img src="brand/app-icon.png" width="128" alt="MIRSAD AI icon">

# MIRSAD AI | مرصاد

**وكيلك على Android: تقول له ما تريد، فيرى الشاشة وينفّذ داخل تطبيقاتك ثم يتحقق من النتيجة.**

[![Latest release](https://img.shields.io/github/v/release/Dev-saged/MMIRSAD-AI?label=%D8%A2%D8%AE%D8%B1%20%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1&color=0f7b6c)](https://github.com/Dev-saged/MMIRSAD-AI/releases/latest)
[![Build](https://github.com/Dev-saged/MMIRSAD-AI/actions/workflows/android-release.yml/badge.svg)](https://github.com/Dev-saged/MMIRSAD-AI/actions/workflows/android-release.yml)
![Android 10+](https://img.shields.io/badge/Android-10%2B-3ddc84)
![Kotlin · Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7f52ff)

<a href="https://github.com/Dev-saged/MMIRSAD-AI/releases/latest/download/MIRSAD-AI-Release.apk"><b>تنزيل APK</b></a> · <a href="docs/ARCHITECTURE.md">البنية</a> · <a href="ACCEPTANCE.md">حالة كل ميزة</a>

</div>

<p align="center">
<img src="https://github.com/Dev-saged/MMIRSAD-AI/releases/latest/download/demo.gif" width="300" alt="مرصاد ينفّذ سيناريوهات الاختبار على المحاكي">
&nbsp;
<img src="https://github.com/Dev-saged/MMIRSAD-AI/releases/latest/download/screen-start.png" width="260" alt="شاشة البداية">
</p>

<p align="center"><sub>الصور والتسجيل تُلتقط آلياً من المحاكي في كل إصدار، فهي دائماً من آخر نسخة.</sub></p>

## ماذا يفعل

| | |
|---|---|
| **أوامر متعددة المراحل** | «افتح يوتيوب وشغّل فيديو بجودة 144، ثم افتح المتصفح ولخّص لي عنه» تتحول إلى مراحل تُنفَّذ على الشاشة الحية ثم تلخيص. |
| **استوديو القوالب** | الصق ما تريد، فيرتبه مرصاد مراحل بمعاملات مثل `{name}` تعدّلها وتحفظها وتشغّلها متى شئت. |
| **مهمات لساعات** | يرد ويبحث ويتواصل حتى تضغط إيقاف، بسرعة تتكيف مع جهازك وشبكتك. |
| **مزودون مجانيون بنقرة** | Gemini وGroq وOpenRouter وغيرها: انسخ المفتاح، ويختبره ويختار أفضل نموذج حي، وينتقل لغيره عند الحد. |
| **صوت بشري** | 20 صوتاً رجالياً ونسائياً بالعربية والإنجليزية بنبرة تختارها، بدل صوت الجهاز الآلي. |
| **محلي أولاً** | Whisper للسماع، وGemma 4 للتخطيط، وOCR لقراءة الشاشة، كلها على الهاتف. |
| **ثقة كاملة بقرارك** | ما تطلبه بكلماتك يُنفَّذ دون سؤال. ما تقترحه الشاشة أو رسالة غريبة يُرفض. الدفع وكلمات المرور ممنوعة دائماً. |
| **تحديث فاخر** | يصلك الإصدار الجديد ببطاقة وأبرز إضافاته، وينزل في الخلفية مع فحص التوقيع، وتثبّته متى شئت. |

## التشغيل
1. نزّل `MIRSAD-AI-Release.apk` من [آخر إصدار](https://github.com/Dev-saged/MMIRSAD-AI/releases/latest) (نحو 28MB، لهواتف arm64).
2. فعّل «خدمة الوصول» لمرصاد عند الطلب، ثم اربط مزوداً مجانياً من تبويب «الذكاء».
3. التحديثات القادمة تصلك داخل التطبيق.

## للمطورين
- Kotlin + Jetpack Compose، وحدات `core-*` نقية للوكيل واختباراتها سريعة، ووحدات `feature-*` للشاشات. التفاصيل في [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) و[docs/BUILD.md](docs/BUILD.md).
- CI هو المترجم: كل push إلى `main` يبني ويختبر ويشغّل E2E على Android 10 و14، وينشر `vX.Y.Z` تلقائياً عند تغيّر رقم الإصدار، بتوقيع المالك فقط.
- ملاحظات كل إصدار في [docs/releases](docs/releases).

<div align="center"><sub>صُنع في غزة · ساجد العبادلة</sub></div>
