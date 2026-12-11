import CRime
import Foundation
import KanaKanjiConverterModuleWithDefaultDictionary

// usage: probe <RimeData dir> <writable dir> [pinyin...] -- [romaji...]
let args = Array(CommandLine.arguments.dropFirst())
guard args.count >= 2 else { print("usage: probe <rime shared> <user dir> pinyin... -- romaji..."); exit(2) }
let shared = args[0], user = args[1]
let rest = Array(args.dropFirst(2))
let split = rest.firstIndex(of: "--") ?? rest.endIndex
let pinyin = split == rest.startIndex ? ["nihao", "zhongwenshurufa"] : Array(rest[..<split])
let romaji = split < rest.endIndex ? Array(rest[(split + 1)...]) : ["konnichiha", "nihongonyuuryoku"]

func time<T>(_ label: String, _ body: () -> T) -> T {
    let start = Date(); let value = body()
    print(String(format: "  [%@ %.0f ms]", label, Date().timeIntervalSince(start) * 1000)); return value
}

print("== Rime")
try? FileManager.default.createDirectory(atPath: user, withIntermediateDirectories: true)
guard time("start", { vime_rime_start(shared, user) }) else { print("rime start failed"); exit(1) }
let session = vime_rime_create_session()
guard vime_rime_select_schema(session, "vime_pinyin") else { print("schema failed"); exit(1) }
for input in pinyin {
    vime_rime_clear(session)
    _ = time(input) { vime_rime_set_input(session, input) }
    var snapshot = vime_rime_snapshot(session, 5)
    let texts = (0..<Int(snapshot.candidateCount)).map { String(cString: snapshot.candidates[$0].text) }
    print("\(input) → \(texts.joined(separator: " "))")
    vime_rime_snapshot_free(&snapshot)
}
vime_rime_destroy_all_sessions()
vime_rime_stop()

print("== azooKey")
let converter = time("load") { KanaKanjiConverter.withDefaultDictionary() }
let options = ConvertRequestOptions(
    N_best: 5, requireJapanesePrediction: .disabled, requireEnglishPrediction: .disabled,
    keyboardLanguage: .ja_JP, learningType: .nothing, maxMemoryCount: 0,
    memoryDirectoryURL: URL(fileURLWithPath: user), sharedContainerURL: URL(fileURLWithPath: user),
    textReplacer: .empty, specialCandidateProviders: [], metadata: .init(versionString: "probe"))
for input in romaji {
    var text = ComposingText()
    text.insertAtCursorPosition(input, inputStyle: .roman2kana)
    let result = time(input) { converter.requestCandidates(text, options: options) }
    print("\(input) → \(result.mainResults.prefix(5).map(\.text).joined(separator: " "))")
}
