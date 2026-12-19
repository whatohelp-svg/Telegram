#!/usr/bin/env bash
set -euo pipefail
adb wait-for-device
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
offline=0
for i in {1..25}; do
  if adb shell settings get global airplane_mode_on | tr -d '\r' | grep -qx 1 &&
    adb shell dumpsys connectivity | tr -d '\r' | grep -Eq '^[[:space:]]*Active default network: (none|null|<none)[[:space:]]*$'; then
    offline=1
    break
  fi
  sleep 1
done
if (( offline == 0 )); then
  echo 'Emulator network isolation unconfirmed; not starting the app.'
  exit 1
fi
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
adb install winter-candidate.apk
adb install winter-probe.apk
timeout 120 adb shell am instrument -w tests.flywinter/tests.flywinter.WinterSmoke | tee winter-probe.log
grep -Fq 'winter_emulator_ok=true' winter-probe.log
adb shell dumpsys connectivity | tr -d '\r' | grep -Eq '^[[:space:]]*Active default network: (none|null|<none)[[:space:]]*$'
