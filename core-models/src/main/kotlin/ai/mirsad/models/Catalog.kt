package ai.mirsad.models

/** ملف ضمن حزمة نموذج، بحجم وبصمة SHA-256 معروفين مسبقاً. */
data class ModelFile(val name: String, val url: String, val size: Long, val sha256: String)

enum class ModelKind { LLM, STT, VAD, OCR, TTS }

/** نموذج قابل للتنزيل: لا يُضمَّن أي نموذج داخل APK. */
data class CatalogModel(
 val id: String,
 val kind: ModelKind,
 val name: String,
 val license: String,
 val files: List<ModelFile>,
 val minRamMb: Int,
 val note: String,
) {
 val size get() = files.sumOf { it.size }
}

object ModelCatalog {
 private const val HF = "https://huggingface.co"
 val models = listOf(
  CatalogModel(
   "piper-ar-kareem", ModelKind.TTS, "Piper Arabic · Kareem", "MIT",
   listOf(
    ModelFile("model.onnx", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/ar_JO-kareem-medium.onnx", 63201421, "f942091e1fdb7221b289256cc2238295b5472d326029532f79bb84836380fe53"),
    ModelFile("tokens.txt", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/tokens.txt", 954, "620e1aecf1a68fea3ba5850d137b0138fa2037c9b372dad13b95a2a215d0849a"),
    ModelFile("espeak-ng-data/phontab", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/espeak-ng-data/phontab", 55796, "886f3fa402cb0ba73d483aa8ad000af47a6b7cc06293c75a97913fba68a530f6"),
    ModelFile("espeak-ng-data/phonindex", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/espeak-ng-data/phonindex", 39074, "3ca7b8fa3b42624e4b0f152707e7a39245fce569aa99ea47c055d9e622fcf0c4"),
    ModelFile("espeak-ng-data/phondata", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/espeak-ng-data/phondata", 550424, "4e0288957874029a8c3c9f41a8f517ad4bf18127046decbdd4b9d1d6807ce3a3"),
    ModelFile("espeak-ng-data/intonations", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/espeak-ng-data/intonations", 2040, "3f8af65fd3eda9759a10f021d61361c120871f463515229c925995c7f90918cc"),
    ModelFile("espeak-ng-data/ar_dict", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/espeak-ng-data/ar_dict", 478165, "72316426e797777fe4df9420935a3b6a79b37d7e3f3948537ba71cd7b21b2541"),
    ModelFile("espeak-ng-data/lang/sem/ar", "https://huggingface.co/csukuangfj/vits-piper-ar_JO-kareem-medium/resolve/main/espeak-ng-data/lang/sem/ar", 50, "43f418f8140e5a7bd7096963da20ccba9247f6be1fcdb08cb53dd7967dd72eee"),
   ),
   minRamMb = 0, note = "Offline Arabic male voice.",
  ),
  CatalogModel(
   "gemma-4-e2b", ModelKind.LLM, "Gemma 4 E2B", "Apache-2.0",
   listOf(ModelFile("model.litertlm", "$HF/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm", 2_481_831_936, "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415")),
   minRamMb = 5500, note = "Google's newest on-device model; strong Arabic, function calling.",
  ),
  CatalogModel(
   "gemma-4-e4b", ModelKind.LLM, "Gemma 4 E4B", "Apache-2.0",
   listOf(ModelFile("model.litertlm", "$HF/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm", 3_486_040_064, "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d")),
   minRamMb = 11000, note = "The strongest local brain; needs a 12GB phone.",
  ),
  CatalogModel(
   "qwen2.5-1.5b-q8", ModelKind.LLM, "Qwen2.5 1.5B Instruct · q8", "Apache-2.0",
   listOf(ModelFile("model.litertlm", "$HF/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm", 1_597_922_856, "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e")),
   minRamMb = 5500, note = "Multilingual incl. Arabic; best balance for 6GB+ phones.",
  ),
  CatalogModel(
   "deepseek-r1-qwen-1.5b-q8", ModelKind.LLM, "DeepSeek-R1 Distill Qwen 1.5B · q8", "MIT",
   listOf(ModelFile("model.litertlm", "$HF/litert-community/DeepSeek-R1-Distill-Qwen-1.5B/resolve/main/DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm", 1_833_451_520, "69b35f01759eed765641ab4af589bbe98131fd2825662a086d9037409b8c1295")),
   minRamMb = 6000, note = "Reasoning model; slower, more careful plans.",
  ),
  CatalogModel(
   "whisper-tiny-int8", ModelKind.STT, "Whisper tiny · int8 (sherpa-onnx)", "MIT",
   listOf(
    ModelFile("tiny-encoder.int8.onnx", "$HF/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-encoder.int8.onnx", 12_937_772, "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"),
    ModelFile("tiny-decoder.int8.onnx", "$HF/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-decoder.int8.onnx", 89_855_401, "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"),
    ModelFile("tiny-tokens.txt", "$HF/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/tiny-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
   ),
   minRamMb = 3000, note = "Offline multilingual speech recognition for any Android version.",
  ),
  CatalogModel(
   "whisper-base-int8", ModelKind.STT, "Whisper base · int8 (sherpa-onnx)", "MIT",
   listOf(
    ModelFile("base-encoder.int8.onnx", "$HF/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-encoder.int8.onnx", 29_120_534, "0b8fb1304b6109976038efff5ace81720e00386f3ff6b54ee8c75291ca0a1e11"),
    ModelFile("base-decoder.int8.onnx", "$HF/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-decoder.int8.onnx", 130_672_026, "9759d217388a01b3a4c7c15533201067b48ae819c4daafc8624e64b9409dc02d"),
    ModelFile("base-tokens.txt", "$HF/csukuangfj/sherpa-onnx-whisper-base/resolve/main/base-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
   ),
   minRamMb = 4000, note = "More accurate Arabic recognition than tiny.",
  ),
  CatalogModel(
   "tessdata", ModelKind.OCR, "Tesseract · Arabic + English (fast)", "Apache-2.0",
   listOf(
    ModelFile("ara.traineddata", "https://github.com/tesseract-ocr/tessdata_fast/raw/main/ara.traineddata", 1_432_056, "e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729"),
    ModelFile("eng.traineddata", "https://github.com/tesseract-ocr/tessdata_fast/raw/main/eng.traineddata", 4_113_088, "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"),
   ),
   minRamMb = 2000, note = "Reads text from the screen image when accessibility shows too little.",
  ),
 )
 fun byId(id: String) = models.firstOrNull { it.id == id }
}

/** حدود الذاكرة: لا تحميل إذا لم تكفِ الذاكرة الحرة، وحد أقصى 3GB لأي نموذج محلي. */
object Limits {
 const val MiB = 1_048_576L
 const val MAX_MODEL = 3_600L * MiB
 const val HEADROOM = 384L * MiB
 /**
  * أوزان النموذج تُقرأ من الملف ويحررها النظام متى احتاج؛ المحجوز فعلاً نحو خُمس الحجم (قياس Gemma 4 E2B: 312 إلى 540 م.ب من 2367).
  */
 fun needed(bytes: Long) = bytes / 4 + HEADROOM
 fun fits(bytes: Long, availableRam: Long, lowRamDevice: Boolean): Boolean =
  bytes in 1..MAX_MODEL && availableRam > needed(bytes) && (!lowRamDevice || bytes <= 700L * MiB)
 fun sha256Hex(s: String) = s.matches(Regex("[a-fA-F0-9]{64}"))
}
