#!/usr/bin/env bash
# يجلب مكتبة sherpa-onnx الأصلية بإصدار وبصمة مثبتين؛ لا تُحفظ الملفات الثنائية في المستودع
set -euo pipefail
dir=app/libs
mkdir -p "$dir"
aar="$dir/sherpa-onnx-2.0.4.aar"
sum=1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc
if [[ ! -f $aar ]] || ! echo "$sum  $aar" | sha256sum -c --status -; then
 curl -fsSL https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar -o "$aar"
fi
echo "$sum  $aar" | sha256sum -c -
