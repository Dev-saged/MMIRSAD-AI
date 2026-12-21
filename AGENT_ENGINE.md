# محرك الوكيل

`core-agent/Runtime.kt` — `AgentRuntime`.

- المراحل: IDLE، PLANNING، WAITING_PERMISSION، OBSERVING، VALIDATING، EXECUTING، VERIFYING، RECOVERING، COMPLETED، UNVERIFIED، FAILED، CANCELLED.
- المنافذ: `ScreenPort` (ملاحظة الشاشة والقفل)، `ActionPort` (تنفيذ وMCP)، `ApprovalPort`، `ReplanPort`.
- رمز الجيل: كل `start/cancel/reset` يرفع الجيل؛ أي نتيجة من جيل قديم تُهمل فلا تتسرب خطوات بعد الإيقاف.
- المهلة الكلية وعدد المحاولات والإعادات في `RuntimeConfig`.
- لا تُعاد خطوة HIGH أبداً تلقائياً.
- التعافي (`DecisionEngine.recover`): إعادة، بحث بالتمرير، إعادة تخطيط (≤2)، تخطي الاختياري، أو إيقاف «غير مؤكد».
- تدخّل المستخدم (نقر أو كتابة في تطبيق آخر أثناء التنفيذ) يوقف المهمة مع إمكانية الاستئناف من الخطوة نفسها.
- الاختبارات: `RuntimeTest`، `DecisionTest` بمنافذ وهمية.
