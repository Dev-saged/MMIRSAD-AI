# Release gates

1. Test on API 29 and 37 with 4/6 GB; measure memory, screen transitions, launch visibility and interruption. Replace experimental selectors only after app-version tests. Add screen consent tests and accessibility disclosure review before distribution.
2. Add Room migration tests, scoped skill replay and rollback. Validate richer cancellation and gesture policies before expanding beyond search.
3. Benchmark licensed on-device models. Design Keystore-backed provider storage and capability checks before introducing network permission. Test speech packs and Arabic dialects. OCR/MediaProjection and MCP require independent permission design.
4. Require repeatable signed builds and device results before a production tag. No silent updater.
