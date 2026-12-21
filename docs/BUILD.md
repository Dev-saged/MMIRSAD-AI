# البناء

- Gradle 9.3.1 (بصمة الغلاف `b3a875dd…`)، AGP 9.1.1 مع Kotlin 2.2.10 المدمج، JDK 17، compileSdk/targetSdk 37، minSdk 29.
- `tools/fetch-native.sh` يجلب sherpa-onnx 2.0.4 ببصمة مثبتة (لا ثنائيات في المستودع). Tesseract4Android 4.8.0 من JitPack مقيّد بالمجموعة.
- `.github/workflows/android-release.yml`: test ← lintRelease ← assembleRelease ← `tools/sign-release.sh` ← رفع `MIRSAD-AI-Release.apk` ← E2E ← نشر.
- التوقيع: أسرار `KEYSTORE_BASE64`، `SIGNING_STORE_PASSWORD`، `SIGNING_KEY_ALIAS`، `SIGNING_KEY_PASSWORD`. بصمة شهادة المالك: `0459747c235c5f14e2b077059c28e09e8a993ac7c82e8c9b7fe73588ce79ec2c`.
- النشر: `latest-build` على main عند توقيع الإنتاج؛ Release على وسوم `v*` بملاحظات `docs/releases/vX.Y.Z.md`.
- قراءة الفشل: `gh run view <id> --log-failed -R Dev-saged/MMIRSAD-AI`.
