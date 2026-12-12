#!/bin/bash
# Builds libVimeEngine.so for arm64 Android and copies it, with libc++_shared.so,
# into the app's jniLibs.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
. ~/.swiftly/env.sh
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
export ANDROID_NDK_HOME=${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/30.0.16248370}
# Build the Android-only phrase query in the generated CRime target.
cr_default="$root/vendor/VimeRime/Sources/CRime"
for pair in "VimeReading.cc" "include/VimeReading.h"; do
    src="$root/engine/Reading/$(basename "$pair")"
    cmp -s "$src" "$cr_default/$pair" || cp "$src" "$cr_default/$pair"
done
# Also invalidate a previously cached Clang umbrella module.
if ! grep -q 'include "VimeReading.h"' "$cr_default/include/VimeRime.h"; then
    echo '#include "VimeReading.h"' >> "$cr_default/include/VimeRime.h"
fi
cd "$root/engine"
swift build -c release --product VimeEngine --swift-sdk swift-6.4.3-RELEASE_android \
    --triple aarch64-unknown-linux-android28 --static-swift-stdlib
out=$root/app/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
lib=$(find .build -path "*android-aarch64*" -name libVimeEngine.so | head -1)
"$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$out/libVimeEngine.so" "$lib"
# The NDK ships libc++_shared.so with debug info (about 8 MB of it), and the
# app names no NDK version, so Gradle's strip step leaves it as it is.
"$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$out/libc++_shared.so" \
    "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so
ls -lh "$out"
