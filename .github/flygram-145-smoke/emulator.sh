#!/usr/bin/env bash
set -euo pipefail

work=flygram-smoke-builds
mapfile -t identity < "$work/identity"
# Format already strictly matched by prepare.py; set -u also catches incomplete output.
pkg="${identity[0]}"
baseline="${identity[1]}"
candidate="${identity[2]}"
baseline_code="${identity[3]}"
candidate_code="${identity[4]}"
marker="flygram-smoke-14.4-to-14.5-v1"
marker_path="files/.flygram_ci_upgrade_marker"

summary() {
  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    printf '%s\n' "$*" >> "$GITHUB_STEP_SUMMARY"
  fi
  printf '%s\n' "$*"
}

assert_offline() {
  # The disposable emulator has no accounts; radio isolation is still required before launching.
  adb shell settings get global airplane_mode_on | tr -d '\r' | grep -qx '1' || return 1
  local network
  network="$(adb shell dumpsys connectivity | tr -d '\r')"
  grep -Eq '^[[:space:]]*Active default network: (none|null|<none)[[:space:]]*
}

adb wait-for-device
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
offline=0
for i in {1..25}; do
  if assert_offline; then
    offline=1
    break
  fi
  sleep 1
done
if (( offline != 1 )); then
  echo 'Could not prove the emulator had no default network; not launching either APK.'
  exit 1
fi
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

installed_version() {
  adb shell dumpsys package "$pkg" | tr -d '\r' | awk 'match($0,/versionCode=[0-9]+/)&&!seen++{print substr($0,RSTART+12,RLENGTH-12)}'
}

verify_launch() {
  local name="$1" activity="$2" foreground=0 activities output
  assert_offline
  adb shell am force-stop "$pkg"
  output="$(timeout 60 adb shell am start -W -n "$pkg/$activity" | tr -d '\r')"
  printf '%s\n' "$output"
  grep -qx 'Status: ok' <<< "$output"
  for i in {1..20}; do
    activities="$(adb shell dumpsys activity activities | tr -d '\r')"
    if awk -v pkg="$pkg/" '/mResumedActivity|topResumedActivity/&&index($0,pkg){found=1} END {exit !found}' <<< "$activities"; then
      foreground=1
      break
    fi
    sleep 1
  done
  if (( foreground != 1 )); then
    echo "$name launch never reached the foreground."
    exit 1
  fi
  sleep 3
  adb shell pidof "$pkg" | grep -Eq '[0-9]+'
  activities="$(adb shell dumpsys activity activities | tr -d '\r')"
  awk -v pkg="$pkg/" '/mResumedActivity|topResumedActivity/&&index($0,pkg){found=1} END {exit !found}' <<< "$activities"
  assert_offline
  summary "- $name: launched offline and stayed in foreground."
}

# Order matters: the candidate is first tested truly fresh, then removed only on this
# disposable emulator so the second test can model a real update from 14.4.
adb install "$work/candidate.apk"
[[ "$(installed_version)" == "$candidate_code" ]]
verify_launch '14.5 fresh install' "$candidate"

# Best effort UI indication. This does not sign in or prove any privileged behavior.
if timeout 12 adb shell uiautomator dump /sdcard/flygram-ci-layout.xml > /dev/null 2>&1; then
  adb pull /sdcard/flygram-ci-layout.xml "$work/first-run.xml" > /dev/null
  if grep -qiE '(Start Messaging|Your (Phone )?Number|Phone Number|Начать общение|Ваш номер|Номер телефона)' "$work/first-run.xml"; then
    summary '- Fresh signed-out welcome/phone UI detected. No phone, code or credentials supplied.'
  else
    summary '- Fresh activity verified; UI hierarchy did not conclusively identify the welcome/phone screen.'
  fi
else
  summary '- Fresh activity verified; UI hierarchy capture was unavailable.'
fi

adb uninstall "$pkg"
adb install "$work/baseline.apk"
[[ "$(installed_version)" == "$baseline_code" ]]
verify_launch '14.4 baseline' "$baseline"

# The CI debug APK uses run-as under the app UID; use app-private files, not shared storage.
adb shell "run-as $pkg sh -c 'umask 077; mkdir -p files; printf %s $marker > $marker_path'"
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
adb shell am force-stop "$pkg"

# No uninstall, pm clear, or -d between the baseline write and this in-place upgrade.
adb install -r "$work/candidate.apk"
[[ "$(installed_version)" == "$candidate_code" ]]
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
verify_launch '14.5 in-place upgrade' "$candidate"
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
summary '- The app-private marker written in 14.4 survived installation and launch of 14.5.'
summary '- No production network, account login, media, wallet or admin authorization was tested.'
 <<< "$network" || return 1
}

adb wait-for-device
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
offline=0
for i in {1..25}; do
  if assert_offline; then
    offline=1
    break
  fi
  sleep 1
done
if (( offline != 1 )); then
  echo 'Could not prove the emulator had no default network; not launching either APK.'
  exit 1
fi
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

installed_version() {
  adb shell dumpsys package "$pkg" | tr -d '\r' | awk 'match($0,/versionCode=[0-9]+/)&&!seen++{print substr($0,RSTART+12,RLENGTH-12)}'
}

verify_launch() {
  local name="$1" activity="$2" foreground=0 activities output
  assert_offline
  adb shell am force-stop "$pkg"
  output="$(timeout 60 adb shell am start -W -n "$pkg/$activity" | tr -d '\r')"
  printf '%s\n' "$output"
  grep -qx 'Status: ok' <<< "$output"
  for i in {1..20}; do
    activities="$(adb shell dumpsys activity activities | tr -d '\r')"
    if awk -v pkg="$pkg/" '/mResumedActivity|topResumedActivity/&&index($0,pkg){found=1} END {exit !found}' <<< "$activities"; then
      foreground=1
      break
    fi
    sleep 1
  done
  if (( foreground != 1 )); then
    echo "$name launch never reached the foreground."
    exit 1
  fi
  sleep 3
  adb shell pidof "$pkg" | grep -Eq '[0-9]+'
  assert_offline
  summary "- $name: launched offline and stayed in foreground."
}

# Order matters: the candidate is first tested truly fresh, then removed only on this
# disposable emulator so the second test can model a real update from 14.4.
adb install "$work/candidate.apk"
[[ "$(installed_version)" == "$candidate_code" ]]
verify_launch '14.5 fresh install' "$candidate"

# Best effort UI indication. This does not sign in or prove any privileged behavior.
if timeout 12 adb shell uiautomator dump /sdcard/flygram-ci-layout.xml > /dev/null 2>&1; then
  adb pull /sdcard/flygram-ci-layout.xml "$work/first-run.xml" > /dev/null
  if grep -qiE '(Start Messaging|Your (Phone )?Number|Phone Number|Начать общение|Ваш номер|Номер телефона)' "$work/first-run.xml"; then
    summary '- Fresh signed-out welcome/phone UI detected. No phone, code or credentials supplied.'
  else
    summary '- Fresh activity verified; UI hierarchy did not conclusively identify the welcome/phone screen.'
  fi
else
  summary '- Fresh activity verified; UI hierarchy capture was unavailable.'
fi

adb uninstall "$pkg"
adb install "$work/baseline.apk"
[[ "$(installed_version)" == "$baseline_code" ]]
verify_launch '14.4 baseline' "$baseline"

# The CI debug APK uses run-as under the app UID; use app-private files, not shared storage.
adb shell "run-as $pkg sh -c 'umask 077; mkdir -p files; printf %s $marker > $marker_path'"
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
adb shell am force-stop "$pkg"

# No uninstall, pm clear, or -d between the baseline write and this in-place upgrade.
adb install -r "$work/candidate.apk"
[[ "$(installed_version)" == "$candidate_code" ]]
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
verify_launch '14.5 in-place upgrade' "$candidate"
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
summary '- The app-private marker written in 14.4 survived installation and launch of 14.5.'
summary '- No production network, account login, media, wallet or admin authorization was tested.'
