#!/bin/bash
# Builds the C++ engine from Vime-Engine (Native/, branch feat/native-engine)
# as libVimeNative.so for arm64 Android and copies it into the app's jniLibs,
# beside the older engine's libVimeEngine.so. Both export the same JNI
# functions (com.voltline.vime.engine.NativeEngine); a process loads one of
# them (NativeEngine.kt). libc++_shared.so comes from build_engine.sh.
#
#   scripts/build_native_engine.sh [Vime-Engine checkout]
#
# The checkout defaults to $VIME_ENGINE, then ../Vime-Engine-ios. Built
# without VIME_MODEL: the native scorer reads VML1 weights the app does not
# ship yet, so ranking is the dictionary's own.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
engine=${1:-${VIME_ENGINE:-$root/../Vime-Engine-ios}}
[ -f "$engine/Native/host/android.cpp" ] || { echo "No Vime-Engine checkout at $engine (Native/host/android.cpp)" >&2; exit 1; }
export ANDROID_HOME=${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}
export ANDROID_NDK_HOME=${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/30.0.16248370}
cmake=${CMAKE:-$(command -v cmake || ls -d "$ANDROID_HOME"/cmake/*/bin/cmake 2>/dev/null | sort -V | tail -1)}
[ -x "$cmake" ] || { echo "cmake not found: install it or set CMAKE" >&2; exit 1; }
build=${VIME_NATIVE_BUILD:-${TMPDIR:-/tmp}/vime-native-android}
"$cmake" -S "$engine/Native" -B "$build" -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared \
    -DVIME_JNI=ON -DVIME_HOST_TOOLS=OFF -DVIME_MODEL=OFF
"$cmake" --build "$build" --target VimeEngine -j
out=$root/app/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
"$ANDROID_NDK_HOME"/toolchains/llvm/prebuilt/*/bin/llvm-strip -o "$out/libVimeNative.so" "$build/host/libVimeEngine.so"
echo "libVimeNative.so from Vime-Engine $(git -C "$engine" rev-parse --short HEAD 2>/dev/null || echo '?')"
ls -lh "$out"
