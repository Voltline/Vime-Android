#!/bin/bash
# Package host resources separately from the portable engine source.
# VIME_RESOURCES may point at an exported Shared/Resources directory.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
vime=${VIME:-$root/../Vime}
res=${VIME_RESOURCES:-$vime/Shared/Resources}
[ -d "$res/RimeData.bundle" ] || { echo "Missing RimeData.bundle in $res" >&2; exit 1; }
out=${VIME_AAR_STAGE:-$root/app/src/main}/assets/engine
# azooKey's default dictionaries: in the engine checkout when it vendors
# azooKey's converter (same engine path as build_engine.sh), else in the
# SwiftPM checkout of an engine that still depends on azooKey.
. "$root/scripts/azookey_dictionaries.sh"
prepare_azookey_dictionaries "${VIME_ENGINE_PATH:-$root/../Vime-Engine}"
if [ -n "$azookey_vendored" ]; then
    azookey=$azookey_vendored
else
    azookey=$(find "$root/engine/.build/checkouts" -path "*/Sources/KanaKanjiConverterModuleWithDefaultDictionary" -type d 2>/dev/null | head -1)
fi
[ -n "$azookey" ] || { echo "azooKey's dictionaries not found: run git submodule update --init --recursive in the engine checkout, or build the engine first (scripts/build_engine.sh)" >&2; exit 1; }
if [[ -z ${VIME_AAR_STAGE:-} ]]; then rm -rf "$out"; fi
mkdir -p "$out"
rsync -a "$res/RimeData.bundle/" "$out/RimeData.bundle/"
bundle=$out/AzooKeyKanaKanjiConverter_KanaKanjiConverterModuleWithDefaultDictionary.bundle
mkdir -p "$bundle"
rsync -a "$azookey/azooKey_dictionary_storage/Dictionary/" "$bundle/Dictionary/"
rsync -a "$azookey/azooKey_emoji_dictionary_storage/EmojiDictionary/" "$bundle/EmojiDictionary/"
python3 "$root/scripts/build_kana_index.py" "$bundle/Dictionary" "$out/KanaReading.bin"
for f in CorrectionReadings.bin PinyinKanjiLookup.bin ChineseEmojiHans.tsv ChineseEmojiHant.tsv \
         ChineseEmojiPinyin.tsv PinyinFalseFriends.tsv SupplementalLexicon.json OrthographyPreferences.json \
         EmojiCatalog.json KatakanaEnglish.tsv JapaneseMisreadings.tsv LearningExclusions.bin PredictionBlocklist.bin \
         PredictionBlocklistJapanese.bin KoreanLexicon.bin PredictionBlocklistKorean.bin EnglishGlideLexicon.txt \
         VimeChineseTokenizerV1.model VimeJapaneseTokenizerV6.model VimeJapaneseKanaIndexV6.json \
         VimeLMManifestZhV2KVBatchV4-fp32kv.json VimeLMManifestJaKVBatchV4-fp32kv.json; do
    if [ -f "$res/$f" ]; then
        cp "$res/$f" "$out/"
    elif [[ -n ${VIME_AAR_STAGE:-} ]]; then
        echo "Missing AAR resource: $f" >&2
        exit 1
    else
        echo "skipped (not in $res): $f"
    fi
done

# On-device VimeML language models (Chinese v2 + Japanese v6), converted to `.vimeml`
# block-32 INT8 format and cached under vendor/vimeml-models/.
model_cache=$root/vendor/vimeml-models
vimeml_root=${VIMEML_ROOT:-$root/../VimeML-kvbatch4}
vimeml_py=${VIMEML_PYTHON:-$vimeml_root/.venv/bin/python}
mkdir -p "$model_cache"

sync_vimeml_model() {
    local pkg_name=$1
    local src_dir=$2
    local cached=$model_cache/$pkg_name/model.vimeml
    if [ ! -f "$cached" ]; then
        if [ -f "$src_dir/weights.pt" ] && [ -x "$vimeml_py" ]; then
            echo "converting $pkg_name from $src_dir ..."
            mkdir -p "$model_cache/$pkg_name"
            "$vimeml_py" "$root/scripts/convert_vimeml.py" --input "$src_dir" --output "$cached"
        else
            echo "skipped VimeML model $pkg_name (no cached file and no source weights at $src_dir)"
            return 0
        fi
    fi
    mkdir -p "$out/$pkg_name"
    cp "$cached" "$out/$pkg_name/model.vimeml"
}

sync_vimeml_model "TinyChineseV2KVBatchV4FP32KVINT8.mlmodelc" "$vimeml_root/artifacts/releases/vimeml-zh-v2-20m-rs-p05/inference"
sync_vimeml_model "TinyJapaneseV6KVBatchV4FP32KVINT8.mlmodelc" "$vimeml_root/artifacts/releases/vimeml-ja-v6-20m/inference"

# Key sound schemes (5 schemes x 3 variants) into res/raw with lowercase_underscore names.
raw_out=$root/app/src/main/res/raw
mkdir -p "$raw_out"
if [[ -z ${VIME_AAR_STAGE:-} && -d "$res/KeySounds" ]]; then
    for wav in "$res/KeySounds"/KeySound-*.wav; do
        [ -f "$wav" ] || continue
        base=$(basename "$wav" | tr '[:upper:]-' '[:lower:]_')
        cp "$wav" "$raw_out/$base"
    done
fi
# The app copies assets to internal storage once per data version.
echo "$(cut -c1-12 "$root/engine/VimeEngine.sha256")-$(date +%s)" > "$out/VERSION"
du -sh "$out"
