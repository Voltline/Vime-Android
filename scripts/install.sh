#!/bin/bash
# Builds the debug APK, installs it on the running emulator/device and makes
# Vime the active keyboard. Reinstalling an IME leaves it unbound until it is
# disabled and selected again, so this does that every time.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
adb=$ANDROID_HOME/platform-tools/adb
ime=com.voltline.vime/.ime.VimeInputMethodService
cd "$root" && ./gradlew assembleDebug -q
"$adb" install -r app/build/outputs/apk/debug/app-debug.apk
"$adb" shell am force-stop com.voltline.vime
"$adb" shell ime disable "$ime" >/dev/null
"$adb" shell ime enable "$ime" >/dev/null
"$adb" shell ime set "$ime"
"$adb" shell am start -n com.voltline.vime/.MainActivity >/dev/null
