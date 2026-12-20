# Resource limits

160-character command bound, no images, no bundled model, no continuous microphone, 20-record Android log. One verification job per model, ten missing-state attempts and a five-second deadline. Accessibility calls currently run synchronously; measure main-thread stalls and binder latency. No RAM, CPU, power or device measurements have been collected. LocalModel.kt adds a low-memory admission mode; see LOCAL_MODELS.md. Diagnostics samples ActivityManager available and total RAM on demand, not model RSS.
