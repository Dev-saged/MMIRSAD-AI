# Build and signing

JDK 17, Android SDK platforms;android-37.0 and build-tools;36.0.0. Set ANDROID_HOME or local.properties outside Git. From the repository root run `./gradlew :core:test :app:testReleaseUnitTest :app:lintRelease` then `./gradlew :app:assembleRelease`. Wrapper pins Gradle 9.3.1 and SHA-256. AGP 9.1.1. Output android/app/build/outputs/apk/release/app-release-unsigned.apk is not directly installable.

.github/workflows/android-release.yml runs manually or on v* tags. It requires KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD from GitHub Secrets. It verifies alignment and signature and publishes MIRSAD-AI-Release.apk; missing secrets fail closed. Dependency graph resolution is not a vulnerability audit. No default signing key. Keep the production key stable for updates. The old build workflow is archived and should not run in parallel.

Local evaluation APK, if supplied, is signed once with an ephemeral test key, not production. That key is discarded. Do not store important data: switching certificate requires uninstalling the evaluation app, losing data. No automatic upgrades, migration guarantee or rollback.
