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
         PredictionBlocklistJapanese.bin KoreanLexicon.bin PredictionBlocklistKorean.bin EnglishGlideLexicon.txt PinyinGlideLexicon.txt \
         VimeSemanticZh.bin VimeChineseTokenizerV1.model VimeJapaneseTokenizerV6.model VimeJapaneseKanaIndexV6.json \
         VimeLMManifestZhV3KVBatchV5-fp32kv.json VimeLMManifestJaV7KVBatchV5-fp32kv.json; do
    if [ -f "$res/$f" ]; then
        cp "$res/$f" "$out/"
    elif [[ -n ${VIME_AAR_STAGE:-} ]]; then
        echo "Missing AAR resource: $f" >&2
        exit 1
    else
        echo "skipped (not in $res): $f"
    fi
done

# On-device VimeML language models (Chinese v3 + Japanese v7), converted to `.vimeml`
# block-32 INT8 VML2 format. Each app manifest names its model by the SHA-256 of the
# release's inference/manifest.json, so weights are found, checked and cached by
# that hash (vendor/vimeml-models/<package>/<hash>/): a new manifest never ships
# with an older model's weights.
model_cache=$root/vendor/vimeml-models
vimeml_root=${VIMEML_ROOT:-$root/../VimeML-kvbatch4}
vimeml_py=${VIMEML_PYTHON:-$vimeml_root/.venv/bin/python}

sha256() { shasum -a 256 "$1" | cut -d' ' -f1; }
json_value() { python3 -c 'import json,sys
v = json.load(open(sys.argv[1]))
for k in sys.argv[2:]: v = v[k]
print(v)' "$@"; }

sync_vimeml_model() {
    local pkg_name=$1 manifest=$out/$2 want cached src_dir= m
    if [ ! -f "$manifest" ]; then
        echo "skipped VimeML model $pkg_name (no $2)"
        return 0
    fi
    want=$(json_value "$manifest" bundle_manifest_sha256)
    cached=$model_cache/$pkg_name/$want/model.vimeml
    if [ ! -f "$cached" ]; then
        for m in "$vimeml_root"/artifacts/releases/*/inference/manifest.json; do
            if [ -f "$m" ] && [ "$(sha256 "$m")" = "$want" ]; then src_dir=$(dirname "$m"); break; fi
        done
        if [ -z "$src_dir" ] || [ ! -f "$src_dir/weights.pt" ] || [ ! -x "$vimeml_py" ]; then
            if [[ -n ${VIME_AAR_STAGE:-} ]]; then
                echo "Missing VimeML weights for $pkg_name ($want) under $vimeml_root" >&2
                exit 1
            fi
            echo "skipped VimeML model $pkg_name (no cached file and no source weights for $want)"
            return 0
        fi
        if [ "$(sha256 "$src_dir/weights.pt")" != "$(json_value "$src_dir/manifest.json" files weights.pt sha256)" ]; then
            echo "Weights in $src_dir do not match their manifest" >&2
            exit 1
        fi
        echo "converting $pkg_name from $src_dir ..."
        mkdir -p "$(dirname "$cached")"
        "$vimeml_py" "$root/scripts/convert_vimeml.py" --input "$src_dir" --output "$cached.part"
        mv "$cached.part" "$cached"
    fi
    mkdir -p "$out/$pkg_name"
    cp "$cached" "$out/$pkg_name/model.vimeml"
}

sync_vimeml_model "TinyChineseV3KVBatchV5FP32KVINT8.mlmodelc" VimeLMManifestZhV3KVBatchV5-fp32kv.json
sync_vimeml_model "TinyJapaneseV7M8D384S1KVBatchV5FP32KVINT8.mlmodelc" VimeLMManifestJaV7KVBatchV5-fp32kv.json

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
