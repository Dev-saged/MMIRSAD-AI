#!/usr/bin/env bash
set -euo pipefail
sdk="${ANDROID_HOME:?}/build-tools/36.0.0"
apk=android/app/build/outputs/apk/release/app-release-unsigned.apk
out=${1:-MIRSAD-AI-Release.apk}
test -s "$apk"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [[ -n ${KEYSTORE_BASE64:-}${SIGNING_STORE_PASSWORD:-}${SIGNING_KEY_ALIAS:-}${SIGNING_KEY_PASSWORD:-} ]]; then
 : "${KEYSTORE_BASE64:?}" "${SIGNING_STORE_PASSWORD:?}" "${SIGNING_KEY_ALIAS:?}" "${SIGNING_KEY_PASSWORD:?}"
 printf '%s' "$KEYSTORE_BASE64" | base64 -d > "$work/key.jks"
else
 echo 'Evaluation certificate only. Not production.' >&2
 export SIGNING_STORE_PASSWORD=$(openssl rand -hex 24)
 export SIGNING_KEY_PASSWORD="$SIGNING_STORE_PASSWORD"
 SIGNING_KEY_ALIAS=evaluation
 keytool -genkeypair -alias "$SIGNING_KEY_ALIAS" -keyalg RSA -keysize 3072 -validity 365 -dname 'CN=MIRSAD Evaluation Only' -keystore "$work/key.jks" -storepass:env SIGNING_STORE_PASSWORD -keypass:env SIGNING_KEY_PASSWORD
fi
"$sdk/zipalign" -P 16 -f 4 "$apk" "$work/aligned.apk"
"$sdk/apksigner" sign --ks "$work/key.jks" --ks-key-alias "$SIGNING_KEY_ALIAS" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --v4-signing-enabled false --out "$out" "$work/aligned.apk"
"$sdk/apksigner" verify --verbose --print-certs "$out"
"$sdk/zipalign" -c -P 16 4 "$out"
unzip -tq "$out"
"$sdk/aapt" dump badging "$out" > "$work/badging"
grep -E "^package: name='ai.mirsad'" "$work/badging"
grep -E "^sdkVersion:'29'" "$work/badging"
grep -E "^targetSdkVersion:'37'" "$work/badging"
sha256sum "$out"
