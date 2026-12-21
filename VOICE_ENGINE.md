# PARTIAL — foreground only

Voice.kt requires API 31+ and an available createOnDeviceSpeechRecognizer. No network recognizer fallback. Provides ar-SA, ar-EG, ar-PS, ar-AE, ar-MA, en-US, en-GB and en-IN with a 20-second listening deadline, subject to installed language support. Manual microphone uses RECORD_AUDIO only on request. A new session discards the old recognizer and onStop cancels it. A transcript becomes a preview, not an execution. Stop words are handled only during recognition. No simultaneous voice stop during external actions, dialect verification or second recognition engine.

Speaker in Voice.kt requests an installed Android TTS voice that reports no network requirement, and speaks a fixed status only (never provider keys or raw queries). Stop/onStop shut it down. Availability, engine behavior and Arabic quality require device tests. No Piper, Whisper.cpp, Vosk or sherpa-onnx runtime bundled.
