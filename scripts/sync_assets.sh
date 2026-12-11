#!/bin/bash
# Copies the engines' data into the app's assets: Vime's compiled Rime data
# and azooKey's default dictionary (from the engine package's build).
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
vime=${VIME:-$root/../Vime}
out=$root/app/src/main/assets/engine
dict=$(find "$root/engine/.build/checkouts" -path "*azooKey_dictionary_storage/Dictionary" -type d | head -1)
[ -n "$dict" ] || { echo "build the engine first (scripts/build_engine.sh)"; exit 1; }
rm -rf "$out"; mkdir -p "$out"
rsync -a "$vime/Shared/Resources/RimeData.bundle/" "$out/RimeData/"
rsync -a "$dict/" "$out/AzooKeyDictionary/"
# The app copies assets to internal storage once per data version.
echo "$(git -C "$vime" rev-parse --short HEAD)-$(date +%s)" > "$out/VERSION"
du -sh "$out"
