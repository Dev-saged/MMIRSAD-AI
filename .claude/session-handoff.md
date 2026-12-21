# Handoff (2026-12-21)

## State
- Waves 0-1 green and published (latest-build, production-signed, cert 0459747c…). Wave 2 core modules + wave 3 screen control pushed (0.5.0); CI includes emulator E2E (API 29/34) via `tools/e2e.sh` + in-app Test Arena (`app/.../arena/TestArenaActivity.kt`, logcat tag MIRSAD_E2E).
- CI loop: push with `/home/claude/push.sh` style (fetch+rebase on bot "refresh code index" commits), read failures with `gh run view <id> --log-failed -R Dev-saged/MMIRSAD-AI`.
- Toolchain proven: AGP 9.1.1 built-in Kotlin 2.2.10, KSP 2.3.16 + Room 2.8.0 OK, Compose BOM 2025.10.01. Watch: cross-module smart casts fail (use locals / !!).

## Module map
core-common (text safety, redaction, Outcome), core-tools (closed AgentAction set, Selector, ScreenState, ToolRegistry), core-planner (RulePlanner AR/EN, Apps aliases, ActionParser strict JSON, PromptBuilder), core-agent (Resolver, SecurityGate, DecisionEngine, AgentRuntime, DryRun, Describe), core-ui (BrandConfig, theme, Icons, Mascot, components), core-database (Room v1), core-security (SecretBox Keystore), core-memory (SettingsStore, History/Memory/Security repos), core-screen (NodeMapper, ChangeGate), core-accessibility (MirsadAccessibilityService + AccessibilityHub), core-execution (AndroidScreen/AndroidActions/AppResolver/ApprovalCenter), feature-* (onboarding, home, history, settings, screen-control: PIP, Screen understanding, Test arena).
Legacy still present (to migrate in wave 4): `core` (Engine/Planning: Sequences, ProviderRouter, ModelLimits), app Providers.kt (Vault v1 + Suggestions), LocalModel.kt, AssistantPanels.kt (ProvidersPanel, Skills on legacy DataStore "local").

## Next
- Wave 4 (0.6.0): core-network, core-ai (provider kinds, multi-key Room+SecretBox, tester: reachability/key/model/stream/vision/tools/latency, capability detection, router with safe fallback), core-models (catalog + WorkManager resumable download + sha256 + load/unload LiteRT-LM), feature-providers, feature-models, model planner + replanner wired into AgentController.plan (rules → local → cloud per mode). Migrate legacy Vault profiles and skills.
- Wave 5 (0.7.0): voice — STT abstraction (Android on-device, Android online with consent, sherpa-onnx Whisper downloadable), VAD, TTS voices/rate/barge-in, wake word FGS (microphone) + QS tile, feature-voice.
- Wave 6 (0.8.0): feature-memory (view/search/edit/delete/disable/why), skills in Room, task learning by demonstration (record accessibility events → generalized steps → review → save).
- Wave 7 (0.9.0): vision fallback (takeScreenshot API30+/MediaProjection 29) + Tesseract Arabic OCR, MCP client behind gate, safe update checker (latest-build release, cert pin, PackageInstaller), diagnostics.
- Wave 8 (1.0.0): docs aligned to code, ACCEPTANCE.md table, tag v1.0.0.
