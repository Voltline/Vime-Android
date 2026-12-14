#!/bin/bash
# Builds the native engine's dictionary, the same pack as iOS
# Scripts/build_native_dictionary.sh, into app/src/main/assets/engine/
# (native.vdict, ~90 MiB, and vime_radical.dict.yaml for radical lookup).
# The host's other tables (KatakanaEnglish.tsv, PinyinFalseFriends.tsv,
# LearningExclusions.bin, the three PredictionBlocklist*.bin, KoreanLexicon.bin)
# are already there from sync_assets.sh, and the host reads them from the
# dictionary's folder. Run after sync_assets.sh, which empties that folder.
#
#   scripts/build_native_dictionary.sh [source cache dir] [--fetch]
#
# Vime-Engine's Native/tools/language_pack.py compiles every layout of
# Chinese, Japanese, Korean and English from sources pinned to a commit and a
# SHA-256 (Native/data/sources.json), plus the words Vime curates for the old
# engines, so both engines know them, and ranks the words Vime's Rime build
# downweights (salted hashes in Vime's Scripts/rime_*downweights.sha256) as
# the old engine does. The first run needs --fetch and a
# signed-in GitHub CLI; later runs work offline from the cache. The same
# sources give the same file. Checkouts: $VIME (default ../Vime) and
# $VIME_ENGINE (default ../Vime-Engine-ios, branch feat/native-engine).
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
vime=${VIME:-$root/../Vime}
native=${VIME_ENGINE:-$root/../Vime-Engine-ios}/Native
cache=/private/tmp/vime-native-sources
if [ $# -gt 0 ] && [[ $1 != --* ]]; then cache=$1; shift; fi
assets=$root/app/src/main/assets/engine
[ -f "$assets/VERSION" ] || { echo "Run scripts/sync_assets.sh first" >&2; exit 1; }
for table in KatakanaEnglish.tsv PinyinFalseFriends.tsv LearningExclusions.bin PredictionBlocklist.bin \
    PredictionBlocklistJapanese.bin PredictionBlocklistKorean.bin KoreanLexicon.bin; do
    [ -f "$assets/$table" ] || { echo "Missing $table in $assets" >&2; exit 1; }
done
work=$(mktemp -d "${TMPDIR:-/tmp}/native-dictionary.XXXXXX")
trap 'rm -rf "$work"' EXIT
mkdir -p "$cache"

echo "Compiling the dictionary compiler" >&2
xcrun clang++ -std=c++20 -O2 -DNDEBUG -w -I"$native/include" -I"$native/src" \
    "$native/tools/dictc.cpp" "$native"/src/{dictionary,chinese,japanese,korean,english,personal,session}.cpp \
    -o "$work/vime-dictc"

echo "Compiling the language pack" >&2
python3 -B "$native/tools/language_pack.py" "$work/all.vdict" --cache "$cache" --compiler "$work/vime-dictc" \
    --layouts zh nineKey shuangpin bopomofo cangjie quick wubi jyutping ja korean english \
    --zh-supplement "$vime/Scripts/rime_words.txt" --zh-glyphs "$vime/Scripts/ios_han_glyphs.txt" \
    --zh-downweight-hashes "$vime/Scripts/rime_downweights.sha256" \
    --zh-soft-downweight-hashes "$vime/Scripts/rime_soft_downweights.sha256" \
    --ja-supplement "$vime/Scripts/japanese_words.txt" --ja-supplement "$vime/Shared/Resources/SupplementalLexicon.json" \
    --ja-orthography "$vime/Shared/Resources/OrthographyPreferences.json" "$@"

echo "Collecting the host resources" >&2
python3 -B "$native/tools/host_resources.py" "$work/all.vdict" "$work/engine" --tables "$assets" --radical-cache "$cache" "$@"

cp "$work/engine/native.vdict" "$assets/native.vdict"
cp "$work/engine/vime_radical.dict.yaml" "$assets/vime_radical.dict.yaml"
# EngineData copies the assets again when VERSION changes.
sum=$(shasum -a 256 "$assets/native.vdict" | cut -c1-12)
base=$(sed 's/+native-.*//' "$assets/VERSION")
echo "$base+native-$sum" > "$assets/VERSION"
shasum -a 256 "$assets/native.vdict" "$assets/vime_radical.dict.yaml"
ls -l "$assets/native.vdict" | awk '{printf "native.vdict: %.1f MiB\n", $5 / 1048576}'
