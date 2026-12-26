<div align="center">

<img src="https://raw.githubusercontent.com/Voltline/Vime/main/site/static/logo.svg" width="128" height="128" alt="Vime">

# Vime for Android

[简体中文](../../README.md) | [繁體中文](README.zh-Hant.md) | **English** | [日本語](README.ja.md) | [한국어](README.ko.md)

![Status](https://img.shields.io/badge/status-In%20Development-orange) ![Platform](https://img.shields.io/badge/platform-Android%209%2B-3DDC84?logo=android&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF) ![Engine](https://img.shields.io/badge/engine-Swift%20%2B%20JNI-orange) ![License](https://img.shields.io/badge/license-GPL--3.0--or--later-green)

</div>

**1.0.6** · Android 9+ · arm64-v8a

Settings shows keyboard status, model availability and vocabulary counts. Quick switches control predictions, sound and clipboard access. Find backups under Learning & Privacy.

Vime for Android is the Android client of [Vime](https://github.com/Voltline/Vime), a Chinese, Japanese, and English keyboard that does its input work on your device. It shares the same core input engine as Vime for iOS: the platform-neutral `VimeEngine` Swift code (ranking, correction, learning, and prediction) is cross-compiled into `libVimeEngine.so` and bridged to Android via JNI, backed by [librime](https://github.com/rime/librime) for Chinese and [azooKey](https://github.com/azooKey/AzooKeyKanaKanjiConverter) for Japanese kana-kanji conversion. The keyboard UI is built with Jetpack Compose and aligned with iOS look and gestures. All conversion, ranking, learning, and prediction run strictly on-device with zero network permissions.

## Highlights

### Input
- **Chinese**: Full Pinyin QWERTY and 9-key layouts with whole-sentence conversion, abbreviated initials, and syllable rail selection (both main plane and expanded candidate panel).
- **Japanese**: Romaji QWERTY and 12-key Kana flick layout with undo (`↶`), dakuten/small-kana toggle (`゛゜小`), and advance (`→`).
- **English & Accidental-Tap Guard**: Tap `中 / A` to toggle English (protected by `LanguageSwitchGuard` during fast typing), with auto-capitalization and double-space period shortcuts; swipe up to switch between Chinese and Japanese.
- **Hit Correction & Touch Calibration**: 26-key Chinese/Japanese neighbor-key correction with Pinyin/Romaji priors and per-key touch offset calibration.
- **Numbers & Gestures**: 9-key or full-row number layout with an editable symbol rail; swipe up on letters for symbols; swipe sideways or hold Space to move the caret.

### Conversion & Candidates
- **On-Device Language Models**: Bundles VimeML Chinese v2 and Japanese v6 (20M parameters each) powered by a lightweight C++17 + ARM64 NEON block-32 INT8 runtime (`VimeMLRuntime`), enabling context-aware candidate reranking (including sent-message first-sentence continuity), Chinese sentence generation & correction, next-word suggestions, and Japanese constrained beam search.
- **Segmentation & Glyph Filtering**: Expand candidates to shorten/extend conversion spans; automatically filters characters and emoji unsupported by the device's system fonts.
- **Live Conversion & Pinyin Lookup in Japanese**: Matches iOS behavior, plus Simplified/Traditional toggle via OpenCC and on-device learning with per-candidate character picking and forgetting.

### Ergonomics & Companion App
- **One-Handed Mode & Height Scaling**: Left/right one-handed mode in portrait with one-tap restore rail, plus continuous keyboard height scaling (85%–160%).
- **Clipboard, Edit Panel & Symbols**: Opt-in 24-hour clipboard history with pinned items, dedicated text editing panel, and categorized symbols/emoji (remembering last chosen skin tones)/kaomoji.
- **Companion App**: Night-sky visual design, 5 app languages (Simplified Chinese, Traditional Chinese, Japanese, English, Korean), 4-step first-launch onboarding, interactive typing practice, custom skin editor with `.vimeskin` import/export, custom `.ttf`/`.otf` fonts, user dictionaries, learned-word viewer/reset, swipe-up & number-rail customization, `.vimebackup` settings backup/restore, and full privacy policy.

## More input options

Choose from six Shuangpin schemes, Wubi, Zhuyin, Cangjie, Quick, Jyutping, and Korean two-set and Cheonjiin keyboards. English and full Pinyin support glide typing. Landscape and tablet layouts, sound packs and haptic presets are available.

[Feature comparison and remaining checks (Chinese)](../FunctionalParity.md)

## Development & Build
Requires Android 9+ (`arm64-v8a`), JDK 21, Android SDK (platform 37.1, NDK r30), Swift 6.4.3, and Swift SDK for Android, with `Vime` checked out beside this repo:

```bash
# VIME_ENGINE_PATH=/path/to/Vime-Engine
# VIME_RESOURCES=/path/to/Resources
python3 scripts/verify_engine.py
export ORG_GRADLE_PROJECT_vimeEngineAar=source
scripts/build_engine.sh
scripts/sync_assets.sh
scripts/install.sh
```

Release signing is read from git-ignored `keystore.properties` or environment variables (`VIME_KEYSTORE_PATH`, `VIME_KEYSTORE_PASSWORD`, `VIME_KEY_ALIAS`, `VIME_KEY_PASSWORD`), falling back to the local debug keystore when unset. Branch protection rules mirror [Voltline/Vime](https://github.com/Voltline/Vime) (`dev` is the default branch).

## Privacy & License
Licensed under [GPL-3.0-or-later](../../LICENSE). The keyboard never goes online. The app checks GitHub Releases for a new version once a day, when it opens and in the background, and notifies you when one is out (turn it off in About Vime) and can download the update in the app; see the full [Privacy Policy](https://github.com/Voltline/Vime/blob/main/Docs/Guides/Privacy.md).
