#!/bin/bash
# Builds libVimeEngine.so for arm64 Android and copies it, with libc++_shared.so,
# into the app's jniLibs.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
engine=${VIME_ENGINE_PATH:-$root/../Vime-Engine}
VIME_ENGINE_PATH=$(cd "$engine" && pwd -P)
export VIME_ENGINE_PATH
. "$root/scripts/azookey_dictionaries.sh"
prepare_azookey_dictionaries "$VIME_ENGINE_PATH"
python3 "$root/scripts/verify_engine.py"
. ~/.swiftly/env.sh
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
export ANDROID_NDK_HOME=${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/30.0.16248370}
export ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export ANDROID_NDK="$ANDROID_NDK_HOME"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
cd "$root/engine"
sdk=swift-6.4.3-RELEASE_android
triple=aarch64-unknown-linux-android28
# SwiftPM links libdispatch with the static runtime but does not expose
# its C headers to CRime. Keep NDK headers ahead of Swift's headers.
resources=$(swift sdk configure --show-configuration "$sdk" "$triple" |
    sed -n 's/^swiftStaticResourcesPath: //p')
[[ -f "$resources/dispatch/dispatch.h" ]] || {
    echo "Missing libdispatch headers for $sdk ($triple)" >&2
    exit 1
}
swift build -j "${VIME_BUILD_JOBS:-6}" --disable-automatic-resolution -c release --product VimeEngine --swift-sdk "$sdk" \
    --triple "$triple" --static-swift-stdlib \
    -Xcxx -idirafter -Xcxx "$resources" -Xcxx -DVIME_RIME_USE_DISPATCH=1
out=${VIME_AAR_STAGE:-$root/app/src/main}/jniLibs/arm64-v8a
mkdir -p "$out"
lib=.build/release/libVimeEngine.so
"$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$out/libVimeEngine.so" "$lib"
# The NDK ships libc++_shared.so with debug info (about 8 MB of it), and the
# app names no NDK version, so Gradle's strip step leaves it as it is.
"$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$out/libc++_shared.so" \
    "$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/sysroot/usr/lib/aarch64-linux-android/libc++_shared.so
ls -lh "$out"
