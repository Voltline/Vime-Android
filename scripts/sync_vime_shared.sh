#!/bin/bash
# Copies the platform-neutral part of Vime's Shared/ (engines, sessions,
# ranking, learning, preferences) into engine/Sources/VimeCore, and
# VimeSentencePiece into vendor/. Use the same checkout as sync_assets.sh.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
vime=${VIME:-$root/../Vime}
for source in Shared/Korean/KoreanEnglishWords.swift Shared/Input/KeyboardCalculation.swift Dependencies/VimeSentencePiece/Package.swift; do
    [ -f "$vime/$source" ] || { echo "Missing $source in $vime. Set VIME to a compatible Vime checkout." >&2; exit 1; }
done
dest=$root/engine/Sources/VimeCore
mkdir -p "$dest"
rsync -a --delete --include '*/' --include '*.swift' --exclude '*' \
    --exclude 'UI/' --exclude 'Resources/' \
    "$vime/Shared/" "$dest/"
rm -rf "$dest/UI" "$dest/Resources"
# UI files with no UIKit that the sessions use.
mkdir -p "$dest/UI"
for f in Keys/KeyHitCorrection.swift Keys/KeyHitCalibration.swift Symbols/Emoji/KeyboardEmojiAvailability.swift Symbols/Emoji/KeyboardEmojiTones.swift Symbols/KeyboardSymbolCatalog.swift Symbols/KeyboardEmojiSearch.swift Keyboard/KeyboardKanaLayout.swift; do cp "$vime/Shared/UI/$f" "$dest/UI/"; done
# The engine host and Android's Foundation additions, compiled into VimeCore
# so they can reach its internal types.
# Android's field privacy policy belongs to the generated copy only.
# Abort on a source mismatch instead of silently building without the guards.
git -C "$root" apply --directory=engine/Sources/VimeCore "$root/engine/Patches/field-learning.patch"
git -C "$root" apply --directory=engine/Sources/VimeCore "$root/engine/Patches/korean-refresh.patch"
git -C "$root" apply --directory=engine/Sources/VimeCore "$root/engine/Patches/japanese-zone.patch"
mkdir -p "$dest/Platform"
cp "$root"/engine/Platform/*.swift "$dest/Platform/"
rsync -a --delete --exclude .build "$vime/Dependencies/VimeSentencePiece/" "$root/vendor/VimeSentencePiece/"
echo "VimeCore synced from $vime ($(git -C "$vime" rev-parse --short HEAD)): $(find "$dest" -name '*.swift' | wc -l | tr -d ' ') files"
