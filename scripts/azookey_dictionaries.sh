# Sourced by build_engine.sh and sync_assets.sh. An engine that vendors
# azooKey's converter keeps its default dictionaries as git submodules under
# Dependencies/AzooKey; this fetches them when the engine is a git checkout,
# and stops with a clear message when it is a plain copy without them.
# Sets azookey_vendored to the dictionary folder, or empty for an engine
# that still takes azooKey through SwiftPM.
prepare_azookey_dictionaries() {
    local engine=$1
    azookey_vendored=$engine/Dependencies/AzooKey/Sources/KanaKanjiConverterModuleWithDefaultDictionary
    if [ ! -d "$azookey_vendored" ]; then azookey_vendored=; return 0; fi
    if [ -z "$(ls -A "$azookey_vendored/azooKey_dictionary_storage/Dictionary" 2>/dev/null)" ] &&
        git -C "$engine" rev-parse --is-inside-work-tree >/dev/null 2>&1 &&
        grep -qs azooKey_dictionary_storage "$engine/.gitmodules"; then
        git -C "$engine" submodule update --init --recursive
    fi
    if [ -z "$(ls -A "$azookey_vendored/azooKey_dictionary_storage/Dictionary" 2>/dev/null)" ]; then
        echo "azooKey's dictionaries are missing from $azookey_vendored/azooKey_dictionary_storage/Dictionary." >&2
        echo "Use a git checkout of Vime-Engine and run: git -C \"$engine\" submodule update --init --recursive" >&2
        return 1
    fi
}
