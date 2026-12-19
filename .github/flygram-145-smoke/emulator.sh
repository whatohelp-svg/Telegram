#!/usr/bin/env bash
set -euo pipefail

work=flygram-smoke-builds
mapfile -t identity < "$work/identity"
# Format already strictly matched by prepare.py; set -u also catches incomplete output.
pkg="${identity[0]}"
baseline_code="${identity[1]}"
candidate_code="${identity[2]}"
marker="flygram-ci-14.5-to-paired-v1"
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
  grep -Eq '^[[:space:]]*Active default network: (none|null|<none)[[:space:]]*$' <<< "$network" || return 1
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
  local name="$1" foreground=0 activities output component
  assert_offline
  adb shell am force-stop "$pkg"
  component="$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$pkg" | tr -d '\r' | tail -n 1 || true)"
  if [[ "$component" != "$pkg/"* || ! "$component" =~ ^[A-Za-z0-9_./]+$ ]]; then
    # Launcher aliases do not declare CATEGORY_DEFAULT. Use the manifest's
    # exported LaunchActivity if implicit resolution on this SDK is empty.
    component="$pkg/org.telegram.ui.LaunchActivity"
  fi
  output="$(timeout 60 adb shell am start -W -n "$component" | tr -d '\r')"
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

adb install "$work/baseline.apk"
[[ "$(installed_version)" == "$baseline_code" ]]
verify_launch '14.5 baseline'

# The CI debug APK uses run-as under the app UID; use app-private files, not shared storage.
adb shell "run-as $pkg sh -c 'umask 077; mkdir -p files; printf %s $marker > $marker_path'"
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
adb shell am force-stop "$pkg"

# No uninstall, pm clear, or -d between the baseline write and this in-place upgrade.
adb install -r "$work/candidate.apk"
[[ "$(installed_version)" == "$candidate_code" ]]
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
verify_launch '14.5 paired in-place upgrade'
[[ "$(adb shell "run-as $pkg cat $marker_path" | tr -d '\r')" == "$marker" ]]
summary '- The app-private marker written in the previous 14.5 survived installation and launch of the paired 14.5.'
summary '- No production network, account login, media, wallet or admin authorization was tested.'
