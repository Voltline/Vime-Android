#!/bin/bash
# Builds the debug APK, installs it on one emulator and makes Vime the active
# keyboard. Reinstalling an IME leaves it unbound until it is disabled and
# selected again, so this does that every time.
#
# Usage: ANDROID_SERIAL=emulator-5556 scripts/install.sh
# A physical phone holds someone's learned words and dictionaries, so it
# needs an explicit --device; `adb install -r` keeps the app's data.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
ime=com.voltline.vime/.ime.VimeInputMethodService
serial=${ANDROID_SERIAL:-}
[[ -n $serial ]] || { echo "Set ANDROID_SERIAL to the target device (adb devices)" >&2; exit 2; }
adb() { "$ANDROID_HOME/platform-tools/adb" -s "$serial" "$@"; }
if [[ ${1:-} != --device ]]; then
    [[ $serial =~ ^emulator-[0-9]+$ && "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ]] || {
        echo "$serial is not an emulator; pass --device to install on a phone" >&2; exit 2; }
fi
cd "$root" && ./gradlew assembleDebug -q
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell ime disable "$ime" >/dev/null
adb shell ime enable "$ime" >/dev/null
adb shell ime set "$ime"
adb shell am start -n com.voltline.vime/.MainActivity >/dev/null
