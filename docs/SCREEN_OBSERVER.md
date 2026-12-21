# مراقب الشاشة

- `NodeMapper.map`: BFS حتى 400 عقدة وعمق 40، يحوّل الشجرة إلى `UiElement` بدور (BUTTON، INPUT، SEARCH، TAB، LIST، TEXT…) وحدود وحالة. حقول كلمات المرور تُدرج بلا نص.
- `ScreenState.signature`: بصمة بنيوية لاكتشاف التغيّر دون صور.
- `AndroidScreen.observe`: لقطة من خدمة الوصول؛ إن قلّت العناصر المسماة عن ثلاثة تُضاف عناصر مقروءة بالصورة (`VisionReader`) بمعرفات تبدأ من 10000.
- `VisionReader`: `takeScreenshot` (Android 11+) ثم Tesseract محلي للعربية والإنجليزية؛ الصورة لا تُحفظ ولا تُرسل.
- شاشة «فهم الشاشة» في الإعدادات تعرض ما يراه الوكيل الآن.
