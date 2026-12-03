#!/usr/bin/env bash
set -euo pipefail

apk=$1
package=net.nabdhserv.nabdhgram
camera=android.permission.CAMERA
baseline=upgrade-baseline/verified.apk
out=card-android-evidence/signed
mkdir -p "$out"

snapshot() {
  adb shell dumpsys package "$package" | tr -d '\r' > "$out/$1-package.txt"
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

exercise() {
  local label=$1
  component=$(adb shell cmd package resolve-activity --brief \
    -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p "$package" | tr -d '\r' | tail -n 1)
  [[ "$component" == "$package/"* ]]
  adb shell am force-stop "$package"
  launch "$label-cold"
  sleep 10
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
cleanup() {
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
  grep -Fq "$camera: granted=true" "$out/baseline-package.txt"
  exercise baseline
  adb install -r "$apk" | tee "$out/upgrade-install.txt"
  snapshot upgraded
  [[ $(version upgraded) -gt $(version baseline) ]]
  for field in 'firstInstallTime=' '(userId|appId)='; do
    before=$(grep -m1 -E "^ +$field" "$out/baseline-package.txt")
    after=$(grep -m1 -E "^ +$field" "$out/upgraded-package.txt")
    [[ "$before" == "$after" ]]
  done
  grep -Fq "$camera: granted=true" "$out/upgraded-package.txt"
  adb uninstall "$package" | tee "$out/emulator-reset.txt"
fi

adb install "$apk" | tee "$out/final-clean-install.txt"
snapshot final
grep -Eq '^ *versionCode=[0-9]+ minSdk=24([[:space:]]|$)' "$out/final-package.txt"
grep -Fq "$camera: granted=false" "$out/final-package.txt"
exercise final
adb shell pm grant "$package" "$camera"
snapshot granted
grep -Fq "$camera: granted=true" "$out/granted-package.txt"
adb shell pm revoke "$package" "$camera"
snapshot revoked
grep -Fq "$camera: granted=false" "$out/revoked-package.txt"
launch after-revoke
adb logcat -d -b crash > "$out/crash.txt"
adb logcat -d -b system -s ActivityManager > "$out/activity-manager.txt"
! grep -Fq "Process: $package" "$out/crash.txt"
! grep -Fq "ANR in $package" "$out/activity-manager.txt"
echo "SIGNED_SMOKE_PASS: APK installation, launcher, lifecycle, offline/reconnect and permission state" | tee "$out/result.txt"
