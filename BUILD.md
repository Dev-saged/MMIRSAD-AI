# MIRSAD AI 0.2.1 · build and verification

Use an empty directory. Preserve `.github`, `gradle/wrapper` and the executable bits. Run at the project root, NOT in `android/`. Requirements: JDK 17, Android command line tools, ANDROID_HOME pointing to the SDK, accepted Android licenses, network on first run. No Node, database, API key or model is needed for Android.

```sh
sdkmanager 'platforms;android-37.0' 'build-tools;36.0.0' platform-tools
chmod +x gradlew tools/sign-release.sh
echo 'b3a875ddc1f044746e1b1a55f645584505f4a10438c1afea9f15e92a7c42ec13  gradle/wrapper/gradle-wrapper.jar' | sha256sum -c -
./gradlew --version
./gradlew --max-workers=1 clean :core:test :app:assembleRelease :app:test :app:lint :app:lintRelease
bash tools/sign-release.sh
adb install MIRSAD-AI-Release.apk
adb shell am start -W -n ai.mirsad/.MainActivity
```

Wrapper source: https://raw.githubusercontent.com/gradle/gradle/v9.3.1/gradle/wrapper/gradle-wrapper.jar . Compare with https://services.gradle.org/distributions/gradle-9.3.1-wrapper.jar.sha256 . The distribution SHA-256 is pinned in gradle-wrapper.properties. AGP 9.1.1, Kotlin/Compose plugin 2.2.10. :app maps to android/app. Raw release: `android/app/build/outputs/apk/release/app-release-unsigned.apk`. Do not install that unsigned intermediate. Signing runs zipalign, apksigner, ZIP and package checks. A missing signing configuration produces a one-off evaluation key which is destroyed. A differently signed build cannot update an existing install. Uninstalling deletes data. For stable updates supply all of KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS and SIGNING_KEY_PASSWORD via trusted secret storage, never files within the source. Unsigned APK comparison avoids differences from signing keys.

## CI · manual only

`.github/workflows/build.yml` is the only active workflow. Manual dispatch, read-only checkout without stored credentials, builds, signs, uploads artifacts and reports. No release creation, cleanup dependency, repository mutation or cross-repository tooling. Not executed remotely. `docs/legacy-workflows/*.disabled` is historical only; never enable it. To replace the retired ZIP importer, extract verified sources locally to an empty directory. Copy templates manually in local folders only; review each project separately. To regenerate the index locally run `python3 tools/repomap.py` before packaging. Historical templates, release notes and prior evidence do not define the current build. When importing manually ensure that no previous workflows remain active alongside this one.

After assembling from the extracted ZIP, run `python3 tools/verify-delivery.py /path/to/MIRSAD-AI-Release.apk` on Linux to verify signature, package and alignment, then compare every decompressed payload entry (only additions META-INF/EVALUATI.RSA, META-INF/EVALUATI.SF and META-INF/MANIFEST.MF are considered signing metadata) including DEX, resources, manifest and native libraries. This comparison is for this evaluation APK; it does not authenticate the origin of the archive. Compare published file hashes independently.
