# Vime for Android

Android client of [Vime](https://github.com/Voltline/Vime). Work in progress.

- `engine/`: libVimeEngine.so. Vime's own input sessions (the iOS keyboard's
  `Shared/` code: ranking, corrections, learning, next-word suggestions) on
  Rime and azooKey, behind a C interface and JNI.
  - `Sources/VimeCore` is copied from Vime's `Shared/` (git-ignored, see below).
  - `Platform/EngineHost.swift` drives the sessions for Android;
    `Platform/AndroidFoundation.swift` fills Foundation gaps on Android.
  - `Sources/AndroidShims` stand in for the Apple frameworks VimeCore imports.
  - `jni.c` also hooks Swift's main queue into Android's main Looper, since
    the sessions run on the main actor as on iOS.
- `app/`: the keyboard (InputMethodService + Compose): Chinese and Japanese,
  26 keys and nine keys (Japanese: kana flick). Keys go to the session; the
  app applies the edits it returns.
- `spike/EngineProbe`: the first cross-compile check.

Not yet: the on-device language models (iOS uses Core ML; on Android the
sessions fall back to dictionary ranking), settings, symbols and English.

## Build

Needs the Vime checkout next to this repo, JDK 21, Android SDK (platform 37.1, NDK r30) and Swift 6.4.3 with the Swift SDK for Android.

```
scripts/sync_vime_rime.sh   # vendor/VimeRime from ../Vime, with Android fixes
scripts/sync_vime_shared.sh # engine/Sources/VimeCore from Vime's Shared/
scripts/build_engine.sh     # libVimeEngine.so → app/src/main/jniLibs
scripts/sync_assets.sh      # Rime data, azooKey dictionary, lexicons → app assets
scripts/install.sh          # APK on the running emulator, Vime selected
```

`sync_vime_shared.sh` reads `../Vime-port` when it exists (a Vime worktree
with changes Android needs that Vime has not merged yet), else `../Vime`.

## Spike result (2026-12-11)

librime (Vime's vendored copy) and azooKey cross-compile with Swift 6.4.3 + the Swift SDK for Android (NDK r30) and give the same candidates on an Android 16 (API 36) arm64 emulator as on macOS. Two fixes were needed in Vime's vendored sources, applied to the git-ignored copy in `spike/VimeRime` (rsync of `Vime/Dependencies/VimeRime`):

- Boost: add `boost/config/platform/linux.hpp` (Vime keeps only the headers Apple targets reach).
- LevelDB `port/port_config.h`: `HAVE_FULLFSYNC` only on Apple; `fdatasync` elsewhere.

Build: `swift build -c release --swift-sdk swift-6.4.3-RELEASE_android --triple aarch64-unknown-linux-android28 --static-swift-stdlib` with `ANDROID_NDK_HOME` set.

## License

GPL-3.0-or-later, like Vime. librime, azooKey and their data keep their own licenses; see the Vime repository's notices.
