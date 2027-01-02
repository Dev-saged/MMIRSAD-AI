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
 for screen in home talk live settings voice models shift memory connect livekey auto auto-new assist hold thinking; do
  adb shell am start -S -W -n ai.mirsad/.arena.ShotsActivity --es screen $screen --ei scale $sc >/dev/null 2>&1
  sleep 3
  adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/$screen-$sc.png" >/dev/null 2>&1 || true
 done
done
# حدود النظام: آخر القائمة فوق الحزام السفلي، والساعة على حزام منفصل، في الوضعين والأفقي
bars_shot() { adb shell am start -S -W -n ai.mirsad/.arena.ShotsActivity --es screen settings --es theme "${3:-dark}" --ei scale 100 >/dev/null 2>&1; sleep 3
 for n in 1 2 3 4 5 6; do adb shell input swipe ${2:-540 1700 540 500} 150; sleep 0.4; done; sleep 1.5
 adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/bars-$1.png" >/dev/null 2>&1 || true; }
bars_shot end-dark; bars_shot end-light "540 1700 540 500" light
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; adb shell cmd window user-rotation lock 1 >/dev/null 2>&1 || adb shell wm user-rotation lock 1 >/dev/null 2>&1; sleep 3; bars_shot end-landscape "1200 850 1200 250"
adb shell settings put system user_rotation 0; adb shell cmd window user-rotation lock 0 >/dev/null 2>&1 || adb shell wm user-rotation lock 0 >/dev/null 2>&1; sleep 2
adb shell dumpsys window | grep -iE "navigation_mode|NavigationBarMode|mNavigationMode" | head -2 > "$out/shots/bars-navmode.txt" || true
adb shell settings get secure navigation_mode >> "$out/shots/bars-navmode.txt" 2>/dev/null || true
adb shell am force-stop ai.mirsad
adb logcat -d -s MIRSAD_SHOT:I | grep tashkeel | tail -1 | tee "$out/tashkeel.txt"
grep -qE "tashkeel ([5-9]|[1-9][0-9])" "$out/tashkeel.txt" || { echo "::error::Tashkeel did not run in the release build (API $api)"; exit 1; }
# كريم ينطق فعلاً على جهاز أندرويد، وWhisper يفهم ما نطقه
wait_check() { for i in $(seq 1 "$2"); do sleep 3; adb logcat -d -s MIRSAD_CHECK:I | grep -q "$1 finished" && return 0; done; return 1; }
if bash tools/push-model.sh piper-ar-kareem > "$out/push.txt" 2>&1 && bash tools/push-model.sh supertonic-3 >> "$out/push.txt" 2>&1 && bash tools/push-model.sh whisper-base-int8 >> "$out/push.txt" 2>&1; then
 # السماع الدقيق: إن تعذر تنزيله يبقى فحص Whisper
 bash tools/push-model.sh omnilingual-300m-int8 >> "$out/push.txt" 2>&1 || echo "::warning::omnilingual could not be fetched"
 adb shell am start -S -W -n ai.mirsad/.arena.DeviceCheckActivity --es check voice >/dev/null 2>&1
 wait_check voice 80
 adb logcat -d -s MIRSAD_CHECK:I | tee "$out/voice.txt"
 adb logcat -d | grep -iE "sherpa|onnx|espeak|AudioTrack|mirsad" | tail -80 > "$out/voice-log.txt"
 adb logcat -d -b crash | tail -40 | tee -a "$out/voice-log.txt"
 for v in kareem salim layan; do
  grep "$v picked" "$out/voice.txt" | grep -q "result=PLAYED" || { echo "::error::$v did not speak (API $api)"; exit 1; }
  grep "$v heard" "$out/voice.txt" | grep -qE "عداد|عدد|افتح|فتح" || { echo "::error::Whisper did not understand $v (API $api)"; exit 1; }
 done
else echo "::warning::voice models could not be fetched"; tail -5 "$out/push.txt"; fi
# أمر مركّب كامل بلا أي نموذج: المسارات الجاهزة وحدها على يوتيوب وكروم؛ ثم سحابي يكمل عن محلي تالف
bind() { adb shell am start -S -W -n ai.mirsad/.MainActivity >/dev/null 2>&1; adb shell settings put secure enabled_accessibility_services '""'; sleep 2; adb shell settings put secure enabled_accessibility_services ai.mirsad/ai.mirsad.accessibility.MirsadAccessibilityService; adb shell settings put secure accessibility_enabled 1; sleep 5; adb logcat -c; }
adb logcat -G 16M >/dev/null 2>&1 || true
bind
(for n in $(seq 1 24); do sleep 10; adb exec-out screencap -p > "$out/shots/steps-$n.png" 2>/dev/null; done &)
adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check steps >/dev/null 2>&1
wait_check steps 220
adb logcat -d -s MIRSAD_CHECK:I | tee "$out/steps.txt" | grep -v " screen[0-9]"
bind
adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check relay >/dev/null 2>&1
wait_check relay 90
adb logcat -d -s MIRSAD_CHECK:I | tee "$out/relay.txt"
grep "relay RESULT DONE" "$out/relay.txt" >/dev/null && grep -q "gave up.*next: مزود بديل" "$out/relay.txt" || { echo "::error::The cloud did not continue from the same step (API $api)"; exit 1; }
adb shell am force-stop ai.mirsad
# الأوامر الفورية تغيّر حالة الهاتف فعلاً
adb shell pm grant ai.mirsad android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am start -S -W -n ai.mirsad/.MainActivity >/dev/null 2>&1
adb shell settings put secure enabled_accessibility_services '""'; sleep 2
adb shell settings put secure enabled_accessibility_services ai.mirsad/ai.mirsad.accessibility.MirsadAccessibilityService
adb shell settings put secure accessibility_enabled 1; sleep 4; adb logcat -c
# السطوع بطريقيه: بالإذن على 29، وبشريط النظام بلا إذن على 34
[ "$api" -lt 34 ] && adb shell appops set ai.mirsad WRITE_SETTINGS allow
adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check quick >/dev/null 2>&1
wait_check quick 90
adb logcat -d -s MIRSAD_CHECK:I | tee "$out/quick.txt"
adb logcat -d -b crash > "$out/quick-crash.txt"
adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/quick.png" >/dev/null 2>&1 || true
grep -q "الناتج 36" "$out/quick.txt" || { echo "::error::Quick commands did not run (API $api)"; exit 1; }
grep "طفي الواي فاي" "$out/quick.txt" | grep -q "wifi=false" || { echo "::error::Wi-Fi was not turned off (API $api)"; exit 1; }
grep "شغل الواي فاي" "$out/quick.txt" | grep -q "wifi=true" || { echo "::error::Wi-Fi was not turned on (API $api)"; exit 1; }
if [ "$api" -ge 34 ]; then grep "طفي البلوتوث" "$out/quick.txt" | grep -q "bt=false" || { echo "::error::Bluetooth was not turned off (API $api)"; exit 1; }; fi
grep "شغل وضع الطيران" "$out/quick.txt" | grep -q "air=1" || { echo "::error::Airplane mode was not turned on (API $api)"; exit 1; }
grep "طفي وضع الطيران" "$out/quick.txt" | grep -q "air=0" || { echo "::error::Airplane mode was not turned off (API $api)"; exit 1; }
grep "السطوع على 60" "$out/quick.txt" | grep -qE "light=(5[2-9]|6[0-8]) " || { echo "::error::Brightness was not set to 60 (API $api)"; exit 1; }
grep "وطي السطوع" "$out/quick.txt" | grep -qE "light=(3[0-9]|4[0-9]) " || { echo "::error::Brightness did not go down (API $api)"; exit 1; }
[ "$(grep "شو بتعرف عني" "$out/quick.txt" | grep -c "تحب الشاي")" = 1 ] || { echo "::error::Memory was not kept and forgotten (API $api)"; exit 1; }
grep "لا، قصدي 60" "$out/quick.txt" | grep -q "على 60%" || { echo "::error::A spoken correction was not understood (API $api)"; exit 1; }
adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1 || true
adb shell svc wifi enable; adb shell am force-stop ai.mirsad; sleep 3
# المساعد: إشعار ورد حقيقي، موعد، شاحن، أمر خارجي، سؤال، وبدء مبكر
adb shell cmd notification allow_listener ai.mirsad/ai.mirsad.NoticeListener; adb logcat -c
adb shell dumpsys battery unplug
bind
(for i in $(seq 1 150); do sleep 1; if adb logcat -d -s MIRSAD_CHECK:I | grep -q "power-now"; then adb shell dumpsys battery set ac 1; break; fi; done &)
(for n in $(seq 1 14); do sleep 1.2; adb exec-out screencap -p > "$out/shots/auto-run-$n.png" 2>/dev/null; done &)
adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check auto >/dev/null 2>&1
wait_check auto 160
adb logcat -d -s MIRSAD_CHECK:I | tee "$out/auto.txt"
adb logcat -d -b crash > "$out/auto-crash.txt"
adb shell dumpsys battery reset
for step in read reply cancel answer power time outside ask answered early; do grep -q "auto $step OK" "$out/auto.txt" || { echo "::error::Assistant check failed: $step (API $api)"; exit 1; }; done
# يقبله النظام مساعداً للهاتف، ويظهر فوق التطبيق المفتوح
adb shell pm grant ai.mirsad android.permission.RECORD_AUDIO 2>/dev/null || true
adb shell cmd role add-role-holder android.app.role.ASSISTANT ai.mirsad 2>&1 | tee "$out/assist.txt"
adb shell cmd role get-role-holders android.app.role.ASSISTANT 2>/dev/null | tee -a "$out/assist.txt"; adb shell settings get secure assistant | tee -a "$out/assist.txt"
grep -q "ai.mirsad" "$out/assist.txt" || { echo "::error::Android refused MIRSAD as the assistant (API $api)"; exit 1; }
adb shell am start -W -a android.settings.SETTINGS >/dev/null 2>&1; sleep 2; adb shell input keyevent 219; sleep 3
adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/assist-live.png" >/dev/null 2>&1 || true
adb shell dumpsys activity activities | grep -m1 -i "topResumedActivity" | tee -a "$out/assist.txt"
adb shell am force-stop ai.mirsad
# لوحة المفاتيح لا تغطي مكان الكتابة
adb shell settings put secure show_ime_with_hard_keyboard 1
adb shell am start -S -W -n ai.mirsad/.arena.DeviceCheckActivity --es check shell >/dev/null 2>&1; sleep 4
adb shell am start -S -W -n ai.mirsad/.MainActivity >/dev/null 2>&1; sleep 6
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui0.xml" >/dev/null 2>&1
center() { python3 - "$1" <<'PY'
import re,sys
x=open(sys.argv[1],encoding='utf-8').read()
m=re.search(r'class="android.widget.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
print(*( [(int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2,m[4]] if m else [0,0,0]))
PY
}
read -r x y _ < <(center "$out/ui0.xml")
adb shell input tap "$x" "$y"; sleep 3
adb shell input text "open%ssettings%sand%sthen%sread%sthe%sscreen%splease"; sleep 2
adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/typing-100.png" >/dev/null 2>&1 || true
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$out/ui1.xml" >/dev/null 2>&1
read -r _ _ bottom < <(center "$out/ui1.xml")
ime=$(adb shell dumpsys window InputMethod | grep -oE "(touchable region=SkRegion\(\(|mGivenContentInsets=\[0,)[0-9,]+" | head -2 | tr '\n' ' ')
top=$(adb shell dumpsys window InputMethod | grep -oE "touchable region=SkRegion\(\([0-9]+,[0-9]+" | head -1 | sed 's/.*,//')
echo "field=$x,$y bottom=$bottom keyboardTop=$top raw=$ime" | tee "$out/ime.txt"
if [ -n "$top" ] && [ "$bottom" -gt 0 ] && [ "$bottom" -gt "$top" ]; then echo "::error::The keyboard covers the command field (API $api)"; exit 1; fi
adb shell am force-stop ai.mirsad
# التطبيق يفتح ويبقى حياً والإنترنت مقطوع
adb shell svc wifi disable; adb shell svc data disable; sleep 4; adb logcat -b crash -c
adb shell am start -S -W -n ai.mirsad/.MainActivity >/dev/null 2>&1; sleep 10
adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/offline-100.png" >/dev/null 2>&1 || true
adb logcat -d -b crash > "$out/offline-crash.txt"
if grep -q "Process: ai.mirsad" "$out/offline-crash.txt" || [ -z "$(adb shell pidof ai.mirsad | tr -d '\r')" ]; then head -20 "$out/offline-crash.txt"; echo "::error::The app crashed when opened offline (API $api)"; exit 1; fi
adb shell svc wifi enable; adb shell svc data enable; sleep 6
adb shell am force-stop ai.mirsad
# فتح التطبيق كما يفتحه صاحبه: اسم قصير، النداء مفعّل، أوامر تلقائية وتعلم في الخلفية
adb shell pm grant ai.mirsad android.permission.RECORD_AUDIO 2>/dev/null || true
[ "$api" -ge 33 ] && adb shell pm grant ai.mirsad android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c; adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check owner >/dev/null 2>&1; wait_check owner 60
adb shell am force-stop ai.mirsad; adb logcat -c; adb logcat -b crash -c
adb shell am start -W -n ai.mirsad/.MainActivity >/dev/null 2>&1; sleep 25
adb shell input keyevent KEYCODE_HOME; sleep 3; adb shell am start -W -n ai.mirsad/.MainActivity >/dev/null 2>&1; sleep 15
adb logcat -d -b crash > "$out/owner-crash.txt"; adb logcat -d -s AndroidRuntime:E DEBUG:F libc:F > "$out/owner-fatal.txt"
adb shell pidof ai.mirsad > "$out/owner-pid.txt" || true
adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/shots/bars-app.png" >/dev/null 2>&1 || true
if grep -q "ai.mirsad" "$out/owner-crash.txt" "$out/owner-fatal.txt" || [ ! -s "$out/owner-pid.txt" ]; then cat "$out/owner-crash.txt" "$out/owner-fatal.txt" | head -80; echo "::error::App closed when opened with an owner's settings (API $api)"; exit 1; fi
# ملف إكسل حقيقي في التنزيلات بعمودين، يجمعهما مرصاد في الثالث داخل الملف نفسه
if [ "$api" -ge 30 ]; then adb shell appops set ai.mirsad MANAGE_EXTERNAL_STORAGE allow; else adb shell pm grant ai.mirsad android.permission.WRITE_EXTERNAL_STORAGE; adb shell pm grant ai.mirsad android.permission.READ_EXTERNAL_STORAGE; fi
adb push core-agent/src/test/resources/sheets/plain.xlsx "/sdcard/Download/حسابات.xlsx" >/dev/null
adb logcat -c; adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check sheets >/dev/null 2>&1; wait_check sheets 120
adb logcat -d -s MIRSAD_CHECK:I | tee "$out/sheets.txt"; adb logcat -d -b crash > "$out/sheets-crash.txt"
adb pull "/sdcard/Download/حسابات.xlsx" "$out/sheets-result.xlsx" >/dev/null 2>&1 || true
for step in sum ask quick sleep; do grep -q "sheets $step OK" "$out/sheets.txt" || { echo "::error::Sheets check failed: $step (API $api)"; exit 1; }; done
# Silero VAD يحمّل من الأصول ويعمل على الجهاز (يفيد الوضع المحلي)
adb logcat -c; adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check vad >/dev/null 2>&1; wait_check vad 60
adb logcat -d -s MIRSAD_CHECK:I | tee "$out/vad.txt"
grep -q "vad OK" "$out/vad.txt" || { echo "::error::Silero VAD check failed (API $api)"; exit 1; }
if [ "${BRAIN:-0}" = 1 ]; then
 bash tools/push-model.sh gemma-4-e2b > "$out/push-brain.txt" 2>&1; tail -3 "$out/push-brain.txt"
 # بلا إنترنت كما في هاتف ساجد، وخدمة الوصول تُربط من جديد بعد إيقاف التطبيق
 adb shell svc wifi disable; adb shell svc data disable
 adb shell am start -S -W -n ai.mirsad/.MainActivity >/dev/null 2>&1
 adb shell settings put secure enabled_accessibility_services '""'; sleep 2
 adb shell settings put secure enabled_accessibility_services ai.mirsad/ai.mirsad.accessibility.MirsadAccessibilityService
 adb shell settings put secure accessibility_enabled 1; sleep 5
 adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check brain >/dev/null 2>&1
 wait_check brain 260
 adb logcat -d -s MIRSAD_CHECK:I | tee "$out/brain.txt"
 adb shell dumpsys activity activities | grep -m1 -i "topResumedActivity" | tee -a "$out/brain.txt"
 adb shell screencap -p /sdcard/shot.png && adb pull /sdcard/shot.png "$out/brain.png" >/dev/null 2>&1 || true
 adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check fix >/dev/null 2>&1
 wait_check fix 200
 adb logcat -d -s MIRSAD_CHECK:I | grep -E "fix |form " | tee "$out/fix.txt"
 adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check talk >/dev/null 2>&1
 wait_check talk 120
 adb logcat -d -s MIRSAD_CHECK:I | grep -E "talk|aloud|kept |after clear" | tee "$out/talk.txt"
 grep -q "جاي؟» .*Order" "$out/talk.txt" && grep "مين صنعك" "$out/talk.txt" | grep -vE "أنا ساجد|انا ساجد|جوجل" | grep -q "ساجد" && grep "المشروب" "$out/talk.txt" | sed "s/.*=>//" | grep -q "قهو" && grep "kept " "$out/talk.txt" | grep "القهوة" | grep "غزة" | grep -q "مبرمج" && grep "after clear" "$out/talk.txt" | sed "s/.*=>//" | grep -q "غز" && grep "aloud" "$out/talk.txt" | grep -q "Talked" || { echo "::error::The offline conversation failed (API $api)"; exit 1; }
 # أوامر عامية مركّبة على تطبيقات مختلفة، بالنموذج المحلي وحده والإنترنت متاح للبحث
 adb shell svc wifi enable; adb shell svc data enable; sleep 8; bind
 adb logcat -c; adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check review >/dev/null 2>&1; wait_check review 200
 adb logcat -d -s MIRSAD_CHECK:I | tee "$out/review.txt"; adb logcat -d -b crash > "$out/review-crash.txt"
 for step in keep fix slow alone; do grep -q "review $step OK" "$out/review.txt" || { echo "::error::Reviewer check failed: $step (API $api)"; exit 1; }; done
 bind
 adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check steps >/dev/null 2>&1; wait_check steps 260
 adb logcat -d -s MIRSAD_CHECK:I > "$out/steps-brain.txt"; grep -v " screen[0-9]" "$out/steps-brain.txt"
 bind; adb shell am start -W -n ai.mirsad/.arena.DeviceCheckActivity --es check dialect >/dev/null 2>&1; wait_check dialect 900
 adb logcat -d -s MIRSAD_CHECK:I > "$out/dialect.txt"; grep -v " screen[0-9]" "$out/dialect.txt"
 adb shell cat /proc/meminfo | head -3; adb logcat -d -b crash | tail -30
 adb logcat -d -b events | grep -E "am_(crash|kill|proc_died|anr|low_memory)|wm_(set_resumed|resume|restart|finish|pause)_?[a-z]*activity" | tail -40 > "$out/brain-events.txt"
 adb logcat -d -b crash > "$out/brain-crash.txt"
 adb shell svc wifi enable; adb shell svc data enable
 grep "form FINISHED" "$out/fix.txt" | grep "سامي" | grep -q "غزة" || { echo "::error::The form was not filled (API $api)"; exit 1; }
 [ "$(grep "fix «" "$out/fix.txt" | grep -c "outcome=تم")" = 2 ] || { echo "::error::A mission did not leave a nested page (API $api)"; exit 1; }
 grep "fix «لا، قصدي Display»" "$out/fix.txt" | grep -q "outcome=تم" || { echo "::error::The mission correction failed (API $api)"; exit 1; }
 grep -q "run=DONE" "$out/brain.txt" && grep -q "online=false" "$out/brain.txt" && grep -q "SubSettings" "$out/brain.txt" || { echo "::error::The offline mission did not finish (API $api)"; exit 1; }
fi
ls "$out/shots" | tee "$out/shots.txt"
test -n "$pid" || { echo "::error::App did not stay alive after cold start (API $api)"; exit 1; }
summary=$(grep MIRSAD_E2E_SUMMARY "$out/e2e.log" | tail -1)
echo "summary: $summary"
test -n "$summary" || { echo "::error::E2E did not finish (API $api)"; exit 1; }
echo "$summary" | grep -q "fail=0" || { echo "::error::E2E failures on API $api: $summary"; exit 1; }
