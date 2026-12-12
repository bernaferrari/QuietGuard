#!/usr/bin/env bash
# Linux CI runner with KVM. Build the APKs first for x86_64.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_AVD_HOME
ANDROID_AVD_HOME="$(mktemp -d)"
serial=emulator-5576
image="system-images;android-36;google_apis;x86_64"
if adb devices | grep -q "^$serial[[:space:]]"; then
    echo "$serial already in use" >&2
    exit 1
fi
sdkmanager --install "emulator" "$image"
echo no | avdmanager create avd -n QuietGuardCheck -k "$image" -d pixel_6
"$ANDROID_HOME/emulator/emulator" -avd QuietGuardCheck -port 5576 -no-window \
    -no-audio -no-snapshot -no-boot-anim -gpu swiftshader_indirect -accel on &
emulator_pid=$!
trap 'kill "$emulator_pid" 2>/dev/null || true' EXIT
for attempt in {1..120}; do
    kill -0 "$emulator_pid"
    if [[ "$(adb -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
        ./scripts/verify-vpn.py "$serial"
        exit 0
    fi
    sleep 3
done
echo "Android did not finish booting" >&2
exit 1
