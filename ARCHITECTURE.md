# Architecture

:core is a Kotlin/JVM module with no Android APIs. Engine owns generation, deadlines and decisions. Dispatch is a synchronous callback confined to the UI thread. A clock is injected for deterministic tests. SecurityGate checks typed actions. No free-form code, model output or remote command channel exists.

:app maps MainActivity → AgentModel (ViewModel + StateFlow) → Device/Observer/ScopedSearch. Voice only fills a preview. DataStore handles small preferences and a bounded optional event list. Android resource and manifest files are under android/app/src/main. Separate Gradle modules for each unimplemented feature were intentionally not generated. Room, WorkManager, large model dependencies and service DI are deferred. Next.js is a separate companion, not a wrapped Android UI.
