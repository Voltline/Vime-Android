# Vime for Android

Android client of [Vime](https://github.com/Voltline/Vime). Work in progress.

- `engine/`: libVimeEngine.so — Vime's Rime (Chinese) and azooKey (Japanese) engines behind a C interface, plus JNI.
- `app/`: the keyboard (InputMethodService + Compose): Chinese and Japanese, 26 keys and nine keys (Japanese: kana flick).
- `spike/EngineProbe`: the first cross-compile check.

## Build

Needs the Vime checkout next to this repo, JDK 21, Android SDK (platform 37.1, NDK r30) and Swift 6.4.3 with the Swift SDK for Android.

```
scripts/sync_vime_rime.sh   # vendor/VimeRime from ../Vime, with Android fixes
scripts/build_engine.sh     # libVimeEngine.so → app/src/main/jniLibs
scripts/sync_assets.sh      # Rime data + azooKey dictionary → app assets
scripts/install.sh          # APK on the running emulator, Vime selected
```

## Spike result (2026-12-11)

librime (Vime's vendored copy) and azooKey cross-compile with Swift 6.4.3 + the Swift SDK for Android (NDK r30) and give the same candidates on an Android 16 (API 36) arm64 emulator as on macOS. Two fixes were needed in Vime's vendored sources, applied to the git-ignored copy in `spike/VimeRime` (rsync of `Vime/Dependencies/VimeRime`):

- Boost: add `boost/config/platform/linux.hpp` (Vime keeps only the headers Apple targets reach).
- LevelDB `port/port_config.h`: `HAVE_FULLFSYNC` only on Apple; `fdatasync` elsewhere.

Build: `swift build -c release --swift-sdk swift-6.4.3-RELEASE_android --triple aarch64-unknown-linux-android28 --static-swift-stdlib` with `ANDROID_NDK_HOME` set.

## License

GPL-3.0-or-later, like Vime. librime, azooKey and their data keep their own licenses; see the Vime repository's notices.
