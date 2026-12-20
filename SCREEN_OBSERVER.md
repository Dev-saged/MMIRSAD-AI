# Observation boundary

Observer uses rootInActiveWindow only during an initiated verification. No event text is retained. ScopedSearch requires com.whatsapp and the same window ID. It only looks up menuitem_search and search_input, requiring one match, expected package, visibility, enabled state, and no password flag. A field must be editable and have the EditText class. IDs are unverified hypotheses, not compatibility guarantees. No screenshot, OCR, protected-window bypass, arbitrary reading or result-list parsing.

Observer additionally listens for long clicks and touch-interaction start as cancellation signals without collecting event content. Delivery depends on Android and service configuration; it cannot reliably detect all manual touches. No assertion of complete protection from races.
