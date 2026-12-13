import Foundation
import VimeCore

// EngineHost runs on the app's main thread, which
// is the thread Swift's main actor runs on (jni.c drains the main queue there).
// Each returns the keyboard state as a malloc'd JSON string; the caller frees it.

private func result(_ text: String) -> UnsafeMutablePointer<CChar> { strdup(text)! }
private func string(_ text: UnsafePointer<CChar>?) -> String { text.map { String(cString: $0) } ?? "" }

private func host(_ body: @MainActor (EngineHost) -> String) -> UnsafeMutablePointer<CChar> {
    MainActor.assumeIsolated {
        guard let host = EngineHost.shared else { return result("{}") }
        return result(body(host))
    }
}

/// Starts the engine. `listener` receives states published outside a call.
@_cdecl("vime_engine_start")
public func vime_engine_start(_ data: UnsafePointer<CChar>?, _ resources: UnsafePointer<CChar>?,
                              _ cache: UnsafePointer<CChar>?,
                              _ listener: (@convention(c) (UnsafePointer<CChar>?) -> Void)?) -> Bool {
    MainActor.assumeIsolated {
        if EngineHost.shared == nil {
            EngineHost.configure(data: URL(fileURLWithPath: string(data), isDirectory: true),
                                 resources: URL(fileURLWithPath: string(resources), isDirectory: true),
                                 cache: URL(fileURLWithPath: string(cache), isDirectory: true))
            EngineHost.shared = EngineHost()
        }
        EngineHost.shared?.onUpdate = { state in state.withCString { listener?($0) } }
        return true
    }
}

@_cdecl("vime_engine_set_mode")
public func vime_engine_set_mode(_ language: Int32, _ layout: Int32) -> UnsafeMutablePointer<CChar> {
    host { $0.setMode(language: Int(language), layout: Int(layout)) }
}

@_cdecl("vime_engine_start_input")
public func vime_engine_start_input() -> UnsafeMutablePointer<CChar> { host { $0.startInput() } }

@_cdecl("vime_engine_host_changed")
public func vime_engine_host_changed(_ left: UnsafePointer<CChar>?) -> UnsafeMutablePointer<CChar> {
    let text = string(left)
    return host { $0.setLeftContext(text); return $0.hostChanged() }
}

@_cdecl("vime_engine_set_left_context")
public func vime_engine_set_left_context(_ left: UnsafePointer<CChar>?) {
    let text = string(left)
    MainActor.assumeIsolated { EngineHost.shared?.setLeftContext(text) }
}

@_cdecl("vime_engine_type")
public func vime_engine_type(_ text: UnsafePointer<CChar>?) -> UnsafeMutablePointer<CChar> {
    let value = string(text)
    return host { $0.type(value) }
}

@_cdecl("vime_engine_insert_literal")
public func vime_engine_insert_literal(_ text: UnsafePointer<CChar>?) -> UnsafeMutablePointer<CChar> {
    let value = string(text)
    return host { $0.insertLiteral(value) }
}

@_cdecl("vime_engine_backspace")
public func vime_engine_backspace() -> UnsafeMutablePointer<CChar> { host { $0.backspace() } }

@_cdecl("vime_engine_space")
public func vime_engine_space() -> UnsafeMutablePointer<CChar> { host { $0.space() } }

@_cdecl("vime_engine_enter")
public func vime_engine_enter() -> UnsafeMutablePointer<CChar> { host { $0.enter() } }

@_cdecl("vime_engine_confirm")
public func vime_engine_confirm() -> UnsafeMutablePointer<CChar> { host { $0.confirm() } }

@_cdecl("vime_engine_select")
public func vime_engine_select(_ index: Int32) -> UnsafeMutablePointer<CChar> { host { $0.select(Int(index)) } }

@_cdecl("vime_engine_choose_syllable")
public func vime_engine_choose_syllable(_ text: UnsafePointer<CChar>?) -> UnsafeMutablePointer<CChar> {
    let value = string(text)
    return host { $0.chooseSyllable(value) }
}

@_cdecl("vime_engine_kana")
public func vime_engine_kana(_ key: Int32, _ flick: Int32) -> UnsafeMutablePointer<CChar> {
    host { $0.kana(key: Int(key), flick: Int(flick)) }
}

@_cdecl("vime_engine_kana_modifier")
public func vime_engine_kana_modifier() -> UnsafeMutablePointer<CChar> { host { $0.kanaModifier() } }

@_cdecl("vime_engine_kana_punctuation")
public func vime_engine_kana_punctuation(_ flick: Int32) -> UnsafeMutablePointer<CChar> {
    host { $0.kanaPunctuation(flick: Int(flick)) }
}

@_cdecl("vime_engine_free")
public func vime_engine_free(_ text: UnsafeMutablePointer<CChar>?) { free(text) }

/// The keyboard's other controls by name, with an optional number and text,
/// so new controls need no new JNI function.
@_cdecl("vime_engine_call")
public func vime_engine_call(_ name: UnsafePointer<CChar>?, _ value: Int32, _ text: UnsafePointer<CChar>?) -> UnsafeMutablePointer<CChar> {
    let command = string(name), argument = string(text), number = Int(value)
    // The app's pages work on the stores without a keyboard running.
    if command == "settingsArchive" { return result(AndroidSettingsArchive.call(number, argument)) }
    if command == "hanReading" { return result(AndroidHanReading.resolve(argument)) }
    if command == "kanaReading" { return result(AndroidKanaReading.resolve(argument)) }
    if command == "learned" { return result(AndroidLearnedWords.call(argument)) }
    if command == "dictionary" { return MainActor.assumeIsolated { result(EngineHost.dictionary(argument)) } }
    return host { host in
        switch command {
        case "privateInput": { host.setPrivateInput(number != 0); return "{}" }()
        case "selectionReading": host.selectionReading(argument, begin: number == 1)
        case "restoreSelection": host.restoreSelection(argument)
        case "toggleEnglish": host.toggleEnglish()
        case "togglePrimaryVariant": host.togglePrimaryVariant()
        case "dismissSuggestions": host.dismissSuggestions()
        case "reconvertCommit": host.reconvertCommit()
        case "setLiveConversion": host.setLiveConversion(number != 0)
        case "setPreferences": host.setPreferences(argument)
        case "setExpanded": host.setExpanded(number != 0)
        case "expandedCandidates": host.expandedCandidates(limit: number)
        case "selectExpanded": host.selectExpanded(number)
        case "adjustRange": host.adjustRange(number)
        case "keyInfo": host.keyInfo(argument)
        case "catalogs": host.catalogs()
        case "emojiSearch": host.emojiSearch(argument)
        case "state": host.hostChanged()
        case "spaceAlternate": host.spaceAlternate()
        case "clearComposition": host.clearComposition()
        case "deleteStepsBegin": host.deleteStepsBegin()
        case "deleteStep": host.deleteStep(Int(number))
        case "moveCaret": host.moveCaret(Int(number))
        case "kanaAdvance": host.kanaAdvance()
        case "kanaUndo": host.kanaUndo()
        case "resolveLetterTap": host.resolveLetterTap(argument)
        case "candidateActions": host.candidateActions(number, expanded: argument == "expanded")
        case "forgetCandidate": host.forgetCandidate(number, expanded: argument == "expanded")
        case "chooseCharacter":
            // "index:offset", with an "expanded:" prefix for the grid.
            {
                let expanded = argument.hasPrefix("expanded:")
                return host.chooseCharacter(number, offset: Int(argument.split(separator: ":").last ?? "") ?? 0, expanded: expanded)
            }()
        case "letterTapDone": { host.letterTapDone(argument); return "{}" }()
        case "calibrationBackspace": { host.calibrationBackspace(bulk: number != 0); return "{}" }()
        case "flushCalibration": { host.flushCalibration(); host.releaseModelTransientBuffers(); return "{}" }()
        case "observeDocument": { host.observeDocument(argument); return "{}" }()
        case "releaseInactiveResources": { host.releaseInactiveResources(); return "{}" }()
        case "handleMemoryPressure": { host.handleMemoryPressure(); return "{}" }()
        case "cheonjiin": host.cheonjiin(argument)
        case "cheonjiinPunctuation": host.cheonjiinPunctuation()
        case "cheonjiinNext": host.cheonjiinNext()
        case "englishWord": host.englishWord(argument)
        case "contraction": host.contraction(argument)
        case "calculation": host.calculation(argument)
        case "glide": host.glide(argument)
        default: "{}"
        }
    }
}
