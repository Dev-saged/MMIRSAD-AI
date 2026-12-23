#!/usr/bin/env bash
# اختبار طرفي على المحاكي: تشغيل بارد، ثم سيناريوهات ميدان الاختبار عبر خدمة الوصول الحقيقية
set -uo pipefail
api=${1:-34}
out=e2e-api$api
mkdir -p "$out"
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
adb install -r MIRSAD-AI-x86_64.apk | tee "$out/install.txt"
adb logcat -c
adb shell settings put global hide_error_dialogs 1 || true
adb shell am start -W -n ai.mirsad/.MainActivity | tee "$out/start.txt"
sleep 6
pid=$(adb shell pidof ai.mirsad | tr -d '\r')
echo "pid=$pid" | tee -a "$out/start.txt"
adb shell settings put secure enabled_accessibility_services ai.mirsad/ai.mirsad.accessibility.MirsadAccessibilityService
adb shell settings put secure accessibility_enabled 1
sleep 6
adb shell dumpsys accessibility | grep -i mirsad | head -5 | tee "$out/a11y.txt"
adb shell screencap -p /sdcard/screen-start.png && adb pull /sdcard/screen-start.png "$out/screen-start.png" >/dev/null || true
# تسجيل حي لأول ثوانٍ من تنفيذ مرصاد للسيناريوهات، يُعرض في README
(adb shell screenrecord --size 720x1600 --bit-rate 4000000 --time-limit 25 /sdcard/demo.mp4 >/dev/null 2>&1 &)
adb shell am start -n ai.mirsad/.arena.TestArenaActivity --ez autorun true
for i in $(seq 1 90); do
 sleep 5
 if adb logcat -d -s MIRSAD_E2E:I | grep -q MIRSAD_E2E_SUMMARY; then break; fi
done
adb logcat -d -s MIRSAD_E2E:I | tee "$out/e2e.log"
adb logcat -d -b crash > "$out/crash.log" || true
adb shell screencap -p /sdcard/arena.png && adb pull /sdcard/arena.png "$out/arena.png" >/dev/null || true
adb pull /sdcard/demo.mp4 "$out/demo.mp4" >/dev/null 2>&1 || true
# لقطات التوافق: الشاشات الرئيسية على الخط العادي والكبير والأكبر
mkdir -p "$out/shots"
for sc in 100 130 200; do
 for screen in home settings voice models shift; do
  adb shell am start -S -W -n ai.mirsad/.arena.ShotsActivity --es screen $screen --ei scale $sc >/dev/null 2>&1
  sleep 3
  adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/$screen-$sc.png" >/dev/null 2>&1 || true
 done
done
adb shell am force-stop ai.mirsad
adb logcat -d -s MIRSAD_SHOT:I | grep tashkeel | tail -1 | tee "$out/tashkeel.txt"
grep -qE "tashkeel ([5-9]|[1-9][0-9])" "$out/tashkeel.txt" || { echo "::error::Tashkeel did not run in the release build (API $api)"; exit 1; }
ls "$out/shots" | tee "$out/shots.txt"
test -n "$pid" || { echo "::error::App did not stay alive after cold start (API $api)"; exit 1; }
summary=$(grep MIRSAD_E2E_SUMMARY "$out/e2e.log" | tail -1)
echo "summary: $summary"
test -n "$summary" || { echo "::error::E2E did not finish (API $api)"; exit 1; }
echo "$summary" | grep -q "fail=0" || { echo "::error::E2E failures on API $api: $summary"; exit 1; }
