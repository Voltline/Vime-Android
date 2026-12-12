#!/bin/bash
# Run on a disposable emulator. Only the separate .parity packages are installed.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ ${ANDROID_SERIAL:-} =~ ^emulator-[0-9]+$ ]] || { echo 'Set ANDROID_SERIAL to a test emulator' >&2; exit 2; }
device() { adb -s "$ANDROID_SERIAL" "$@"; }
[[ "$(device shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ]]
./gradlew -PparityDevice=true :app:assembleDebug :app:assembleDebugAndroidTest "$@"
device install -r app/build/outputs/apk/debug/app-debug.apk
device install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
result=$(device shell am instrument -w com.voltline.vime.parity.test/com.voltline.vime.ParityInstrumentation)
echo "$result"
grep -q 'PARITY PASSED' <<<"$result"
python3 scripts/compare_candidate_order.py /dev/stdin <<<"$result"
