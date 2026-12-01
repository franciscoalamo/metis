#!/usr/bin/env bash
set -euo pipefail

apk="$1"
package=email.trymetis.suite
out=android-launch
mkdir -p "$out"

adb install -r "$apk"
adb logcat -c
adb logcat -b crash -c
adb shell monkey -p "$package" -c android.intent.category.LAUNCHER 1 > /dev/null

started=""
for _ in $(seq 1 60); do
  if adb logcat -d -s ReactNativeJS:I | grep -q "app started"; then
    started=yes
    break
  fi
  sleep 2
done

sleep 15
adb logcat -d > "$out/logcat.txt"
adb logcat -d -b crash > "$out/crash.txt"
adb exec-out screencap -p > "$out/screen.png" || true

if [[ -s "$out/crash.txt" ]]; then
  echo "::error::the app crashed after launch"
  cat "$out/crash.txt"
  exit 1
fi
if [[ -z "$(adb shell pidof "$package" | tr -d '\r')" ]]; then
  echo "::error::the app is not running 15 seconds after it started"
  exit 1
fi
if [[ -z "$started" ]]; then
  echo "::error::the app's JavaScript never logged \"app started\""
  exit 1
fi
echo "[android-launch] the app started and is still running"
