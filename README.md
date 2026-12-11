# Vime for Android

Android client of [Vime](https://github.com/Voltline/Vime). Work in progress.

- `spike/EngineProbe`: checks that Vime's engines (librime, azooKey) cross-compile with the Swift SDK for Android and run on a device.

## Spike result (2026-12-11)

librime (Vime's vendored copy) and azooKey cross-compile with Swift 6.4.3 + the Swift SDK for Android (NDK r30) and give the same candidates on an Android 16 (API 36) arm64 emulator as on macOS. Two fixes were needed in Vime's vendored sources, applied to the git-ignored copy in `spike/VimeRime` (rsync of `Vime/Dependencies/VimeRime`):

- Boost: add `boost/config/platform/linux.hpp` (Vime keeps only the headers Apple targets reach).
- LevelDB `port/port_config.h`: `HAVE_FULLFSYNC` only on Apple; `fdatasync` elsewhere.

Build: `swift build -c release --swift-sdk swift-6.4.3-RELEASE_android --triple aarch64-unknown-linux-android28 --static-swift-stdlib` with `ANDROID_NDK_HOME` set.
