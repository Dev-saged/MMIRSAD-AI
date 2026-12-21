# Session handoff — MIRSAD AI

## State (2026-12-21)
- Version 1.0.0 (versionCode 11) on main. Waves 0–8 of the Maestro plan done. `latest-build` auto-published when CI is green and owner-signed.
- CI: test → lintRelease → assembleRelease → sign → E2E (API 29/34, 13 scenarios) → publish. `dependencies` job always fails (dependency graph disabled in repo settings), continue-on-error.
- Signing secrets are set; cert SHA-256 0459747c235c5f14e2b077059c28e09e8a993ac7c82e8c9b7fe73588ce79ec2c (pinned in `UpdatePolicy`).

## Decisions
- Toolchain pinned (see CLAUDE.md). Manual DI. Room v2. Native libs fetched with pinned hashes (`tools/fetch-native.sh`), Tesseract from JitPack group-restricted.
- MCP and model-typed text always HIGH. Skill text treated as user-provided.
- Wake word: FGS microphone, screen-on only, started from foreground (Android rule).

## Open issues
- See ACCEPTANCE.md PARTIAL/BLOCKED rows: live provider/MCP/model inference tests, Whisper/OCR on ARM, vision on API 29 (MediaProjection), TTS/wake not auto-tested.
- APK size grew with sherpa-onnx + Tesseract native libs; consider ABI splits.

## Next step
- v1.0.0 tagged after E2E 13/13 on API 29 and 34 (commit 9f0ab58). Next: ROADMAP.md items (MediaProjection on API 29, low-power keyword spotter, skill parameters, ABI splits).
