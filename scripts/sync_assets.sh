#!/bin/bash
# Copies the keyboard's resources into the app's assets, laid out like the iOS
# keyboard bundle that Vime's code reads (Bundle.keyboardResources): Rime's
# compiled data, azooKey's dictionary bundle and Vime's lexicons. Reads
# Shared/Resources from the main Vime checkout, which also holds the locally
# built, git-ignored lists (LearningExclusions.bin, PredictionBlocklist*.bin).
# Leaves out the Core ML models (milestone M4) and Korean and glide data.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
vime=${VIME:-$root/../Vime}
res=$vime/Shared/Resources
out=$root/app/src/main/assets/engine
azookey=$(find "$root/engine/.build/checkouts" -path "*/Sources/KanaKanjiConverterModuleWithDefaultDictionary" -type d | head -1)
[ -n "$azookey" ] || { echo "build the engine first (scripts/build_engine.sh)"; exit 1; }
rm -rf "$out"; mkdir -p "$out"
rsync -a "$res/RimeData.bundle/" "$out/RimeData.bundle/"
bundle=$out/AzooKeyKanaKanjiConverter_KanaKanjiConverterModuleWithDefaultDictionary.bundle
mkdir -p "$bundle"
rsync -a "$azookey/azooKey_dictionary_storage/Dictionary/" "$bundle/Dictionary/"
rsync -a "$azookey/azooKey_emoji_dictionary_storage/EmojiDictionary/" "$bundle/EmojiDictionary/"
for f in CorrectionReadings.bin PinyinKanjiLookup.bin ChineseEmojiHans.tsv ChineseEmojiHant.tsv \
         ChineseEmojiPinyin.tsv PinyinFalseFriends.tsv SupplementalLexicon.json OrthographyPreferences.json \
         EmojiCatalog.json KatakanaEnglish.tsv LearningExclusions.bin PredictionBlocklist.bin \
         PredictionBlocklistJapanese.bin; do
    if [ -f "$res/$f" ]; then cp "$res/$f" "$out/"; else echo "skipped (not in $res): $f"; fi
done
# The app copies assets to internal storage once per data version.
echo "$(git -C "$vime" rev-parse --short HEAD)-$(date +%s)" > "$out/VERSION"
du -sh "$out"
