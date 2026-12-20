# Actions and evidence

Device uses package-limited launcher intents and a fixed Google HTTPS search URI encoded with Uri.Builder. Opening the target is verified by foreground package, not intent acceptance. Web results are always UNVERIFIED. ScopedSearch rechecks the node and gate for ACTION_CLICK and ACTION_SET_TEXT. FIELD_VERIFIED only means the expected field text appeared. If it cannot be checked, the result is uncertain. No coordinate fallback, arbitrary tap, sending, purchasing, deletion, or broad gestures.

0.2.0 launch sequences are foreground user-paced only. Failure or an exception never triggers a second dispatch. Return in the overlay stops first, then requests MainActivity; it does not undo a completed operation.
