import Foundation

// C entry points for the JNI layer. Every function returning `char *` hands
// over a JSON state ({"composing", "candidates", "commit"}) that the caller
// frees with vime_engine_free.

private func json(_ state: Engine.State) -> UnsafeMutablePointer<CChar>? {
    let data = (try? JSONEncoder().encode(state)) ?? Data("{}".utf8)
    return strdup(String(decoding: data, as: UTF8.self))
}

private var engine: Engine? { Engine.shared }

@_cdecl("vime_engine_start")
public func vime_engine_start(_ dataDirectory: UnsafePointer<CChar>) -> Bool {
    if Engine.shared == nil { Engine.shared = Engine(dataDirectory: String(cString: dataDirectory)) }
    return Engine.shared != nil
}

@_cdecl("vime_engine_set_mode")
public func vime_engine_set_mode(_ language: Int32, _ layout: Int32) {
    engine?.setMode(language: .init(rawValue: language) ?? .chinese, layout: .init(rawValue: layout) ?? .qwerty)
}

@_cdecl("vime_engine_type")
public func vime_engine_type(_ key: UnsafePointer<CChar>) -> UnsafeMutablePointer<CChar>? {
    json(engine?.type(String(cString: key)) ?? .init())
}

@_cdecl("vime_engine_backspace")
public func vime_engine_backspace() -> UnsafeMutablePointer<CChar>? { json(engine?.backspace() ?? .init()) }

@_cdecl("vime_engine_select")
public func vime_engine_select(_ index: Int32) -> UnsafeMutablePointer<CChar>? {
    json(engine?.select(Int(index)) ?? .init())
}

@_cdecl("vime_engine_commit_composition")
public func vime_engine_commit_composition() -> UnsafeMutablePointer<CChar>? {
    json(engine?.commitComposition() ?? .init())
}

@_cdecl("vime_engine_clear")
public func vime_engine_clear() { engine?.clear() }

@_cdecl("vime_engine_free")
public func vime_engine_free(_ text: UnsafeMutablePointer<CChar>?) { free(text) }
