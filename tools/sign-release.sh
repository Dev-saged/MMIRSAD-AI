#!/usr/bin/env bash
# يوقّع APK الإصدار: بمفتاح المالك من الأسرار، أو بمفتاح تقييم مؤقت معلَن عند غيابها
set -euo pipefail
sdk="${ANDROID_HOME:?}/build-tools/36.0.0"
out=${1:-MIRSAD-AI-Release.apk}
apk=${2:-app/build/outputs/apk/release/app-arm64-v8a-release-unsigned.apk}
sigfile=${3:-SIGNATURE.txt}
test -s "$apk"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
if [[ -n ${KEYSTORE_BASE64:-} ]]; then
 : "${SIGNING_STORE_PASSWORD:?}" "${SIGNING_KEY_ALIAS:?}" "${SIGNING_KEY_PASSWORD:?}"
 printf '%s' "$KEYSTORE_BASE64" | base64 -d > "$work/key.jks"
 kind=production
else
 echo '::warning::Signing secrets missing. APK is signed with a one-off EVALUATION key and cannot update an installed production build.'
 export SIGNING_STORE_PASSWORD=$(openssl rand -hex 24) SIGNING_KEY_PASSWORD=
 SIGNING_KEY_PASSWORD="$SIGNING_STORE_PASSWORD"; SIGNING_KEY_ALIAS=evaluation
 keytool -genkeypair -alias "$SIGNING_KEY_ALIAS" -keyalg RSA -keysize 3072 -validity 30 -dname 'CN=MIRSAD Evaluation Only' -keystore "$work/key.jks" -storepass:env SIGNING_STORE_PASSWORD -keypass:env SIGNING_KEY_PASSWORD
 kind=evaluation
fi
"$sdk/zipalign" -P 16 -f 4 "$apk" "$work/aligned.apk"
"$sdk/apksigner" sign --ks "$work/key.jks" --ks-key-alias "$SIGNING_KEY_ALIAS" --ks-pass env:SIGNING_STORE_PASSWORD --key-pass env:SIGNING_KEY_PASSWORD --v4-signing-enabled false --out "$out" "$work/aligned.apk"
"$sdk/apksigner" verify --print-certs "$out" > "$work/certs"
"$sdk/zipalign" -c -P 16 4 "$out"
unzip -tq "$out"
"$sdk/aapt" dump badging "$out" > "$work/badging"
grep -E "^package: name='ai.mirsad'" "$work/badging"
grep -E "^sdkVersion:'29'" "$work/badging"
{ echo "signature: $kind"; head -1 "$work/badging"; grep -E 'SHA-256' "$work/certs"; sha256sum "$out"; } > "$sigfile"
cat "$sigfile"
echo "signed=$kind" >> "${GITHUB_OUTPUT:-/dev/null}"
