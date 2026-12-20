# Verification matrix

Run the tasks in BUILD.md. EngineTest uses a deterministic fake clock and synthetic snapshots. BoundaryTest runs on the JVM, not on a phone. Expected: single launch, no stale dispatch, rejection of locked/unapproved requests, no double mutation, explicit mismatch or timeout and separate field evidence.

Pending device checks, not passed: Android 10 and 17; 4 GB and 6 GB. Use an isolated synthetic profile. Compare foreground package after launch with and without service. Deny mic, check typing remains. Disconnect network, test grammar and an installed speech pack. Confirm only an empty WhatsApp search field changes and no message is sent; repeat with different window, nonempty input, manual intervention and missing selector. Stop via PIP before entry; require no later write. Inspect retained data after clearing. Measure frame timing, battery and peak RSS. No physical or emulator results are available.
