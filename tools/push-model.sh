#!/usr/bin/env bash
# يضع ملفات نموذج من الكتالوج داخل التطبيق على المحاكي، من الروابط نفسها التي يستخدمها الهاتف
set -euo pipefail
id=$1
src=core-models/src/main/kotlin/ai/mirsad/models/Catalog.kt
dest=/data/user/0/ai.mirsad/no_backup/models/$id
rm -rf "/tmp/model"; mkdir -p "/tmp/model"
awk -v id="\"$id\"" '$0 ~ id {on=1} on {print} on && /minRamMb/ {exit}' "$src" | grep -o 'ModelFile("[^"]*", "[^"]*"' | sed 's/ModelFile("//; s/", "/ /; s/"$//' | while read -r name url; do
 mkdir -p "/tmp/model/$(dirname "$name")"
 curl -fsSL --retry 3 "${url/\$HF/https://huggingface.co}" -o "/tmp/model/$name"
done
adb shell "mkdir -p $dest" < /dev/null
(cd /tmp/model && find . -type f | while read -r f; do adb shell "mkdir -p $dest/$(dirname "$f")" < /dev/null; adb push "$f" "$dest/$f" < /dev/null > /dev/null; done)
owner=$(adb shell stat -c %u /data/user/0/ai.mirsad | tr -d '\r')
adb shell "chown -R $owner:$owner /data/user/0/ai.mirsad/no_backup; restorecon -R /data/user/0/ai.mirsad/no_backup"
rm -rf /tmp/model
adb shell "ls -lR $dest | tail -20"
