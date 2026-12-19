#!/usr/bin/env bash
set -Eeuo pipefail
trap 'printf "Signed APK smoke test failed at line %s\n" "$LINENO" >&2' ERR

apk=$1
script_root="$(cd "$(dirname "$0")" && pwd)"
package=net.nabdhserv.nabdhgram
camera=android.permission.CAMERA
baseline=upgrade-baseline/verified.apk
out=card-android-evidence/signed
mkdir -p "$out"

snapshot() {
  adb shell dumpsys package "$package" | tr -d '\r' > "$out/$1-package.txt"
}

require_camera() {
  local snapshot_file=$1 expected=$2 actual=false
  if ! grep -Eq '^[[:space:]]+android[.]permission[.]CAMERA[[:space:]]*$' "$snapshot_file"; then
    printf 'Camera permission is missing from declared permissions in %s\n' "$snapshot_file" >&2
    return 1
  fi
  # A clean installation can omit ungranted permissions from the runtime list.
  if grep -Eq '^[[:space:]]+android[.]permission[.]CAMERA: granted=true([,[:space:]]|$)' "$snapshot_file"; then
    actual=true
  fi
  if [[ "$actual" != "$expected" ]]; then
    printf 'Camera permission in %s was %s, expected %s\n' "$snapshot_file" "$actual" "$expected" >&2
    return 1
  fi
}

version() {
  sed -nE 's/^[[:space:]]+versionCode=([0-9]+).*/\1/p' "$out/$1-package.txt" | head -n 1
}

launch() {
  adb shell am start -W -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER -n "$component" | tr -d '\r' > "$out/$1-launch.txt"
  grep -Fq 'Status: ok' "$out/$1-launch.txt"
  test -n "$(adb shell pidof "$package" | tr -d '\r')"
}

measure() {
  adb shell dumpsys meminfo "$package" > "$out/$1-memory.txt"
  adb shell dumpsys cpuinfo > "$out/$1-cpu.txt"
}

resolve_launcher() {
  component=$(adb shell cmd package resolve-activity --brief \
    -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$package" | tr -d '\r' | tail -n 1)
  [[ "$component" == "$package/"* ]]
}

exercise() {
  local label=$1
  resolve_launcher
  local startup
  for startup in 1 2 3; do
    adb shell am force-stop "$package"
    launch "$label-cold-$startup"
    sleep 2
  done
  sleep 8
  measure "$label-idle"
  for i in $(seq 1 12); do
    adb shell input keyevent KEYCODE_HOME
    if (( i % 3 == 0 )); then
      adb shell settings put system user_rotation "$((i % 2))"
    fi
    launch "$label-cycle-$i"
  done
  measure "$label-after-cycles"
  adb shell svc wifi disable
  adb shell svc data disable
  adb shell am force-stop "$package"
  launch "$label-offline"
  adb shell svc wifi enable
  adb shell svc data enable
  launch "$label-restored"
  adb shell dumpsys batterystats --charged "$package" > "$out/$label-emulator-batterystats.txt"
}

original_rotation=$(adb shell settings get system user_rotation | tr -d '\r')
original_automatic=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
collect_crash_evidence() {
  adb logcat -d -b crash > "$out/crash.txt" || true
  adb logcat -d -b system -s ActivityManager > "$out/activity-manager.txt" || true
  local api
  api=$(tr -d '\r\n' < "$out/android-api.txt")
  if [[ "$api" =~ ^[0-9]+$ ]] && (( api >= 30 )); then
    adb shell dumpsys activity exit-info "$package" > "$out/exit-info.txt" || true
  fi
}
cleanup() {
  local status=$?
  if (( status != 0 )) && [[ -s "$out/android-api.txt" ]]; then
    collect_crash_evidence
  fi
  adb shell settings put system user_rotation "$original_rotation" || true
  adb shell settings put system accelerometer_rotation "$original_automatic" || true
  adb shell svc wifi enable || true
  adb shell svc data enable || true
}
trap cleanup EXIT

adb shell getprop ro.build.version.sdk > "$out/android-api.txt"
adb shell getprop ro.product.cpu.abi > "$out/android-abi.txt"
adb logcat -c
adb shell settings put system accelerometer_rotation 0

if [[ -f "$baseline" ]]; then
  adb install "$baseline" | tee "$out/baseline-install.txt"
  adb shell pm grant "$package" "$camera"
  snapshot baseline
  require_camera "$out/baseline-package.txt" true
  exercise baseline
  adb shell am force-stop "$package"
  adb install -r "$apk" | tee "$out/upgrade-install.txt"
  snapshot upgraded
  [[ $(version upgraded) -gt $(version baseline) ]]
  for field in 'firstInstallTime=' '(userId|appId)='; do
    before=$(grep -m1 -E "^ +$field" "$out/baseline-package.txt")
    after=$(grep -m1 -E "^ +$field" "$out/upgraded-package.txt")
    [[ "$before" == "$after" ]]
  done
  require_camera "$out/upgraded-package.txt" true
  resolve_launcher
  launch upgraded
  sleep 5
  test -n "$(adb shell pidof "$package" | tr -d '\r')"
  # Let the upgraded application start, then stop it before removing the package.
  # PACKAGE_REPLACED can otherwise launch a receiver while uninstall is in flight.
  adb shell am force-stop "$package"
  adb uninstall "$package" | tee "$out/emulator-reset.txt"
fi

adb install "$apk" | tee "$out/final-clean-install.txt"
snapshot final
grep -Eq '^ *versionCode=[0-9]+ minSdk=24([[:space:]]|$)' "$out/final-package.txt"
require_camera "$out/final-package.txt" false
exercise final
adb shell pm grant "$package" "$camera"
snapshot granted
require_camera "$out/granted-package.txt" true
adb shell pm revoke "$package" "$camera"
snapshot revoked
require_camera "$out/revoked-package.txt" false
launch after-revoke
collect_crash_evidence
process_pattern='net[.]nabdhserv[.]nabdhgram(:[^[:space:],<>]+)?([[:space:],]|$)'
if grep -Eq "(Process|Cmdline): ${process_pattern}|>>>[[:space:]]*${process_pattern}" "$out/crash.txt" \
    || grep -Eq "ANR in ${process_pattern}" "$out/activity-manager.txt"; then
  echo 'Signed APK smoke detected a crash or ANR' >&2
  exit 1
fi
if [[ -f "$baseline" ]]; then
  python3 "$script_root/check-signed-android-performance.py" "$out"
fi
echo "SIGNED_SMOKE_PASS: APK installation, launcher, lifecycle, offline/reconnect and permission state" | tee "$out/result.txt"
