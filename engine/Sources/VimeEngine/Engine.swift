import CRime
import Foundation
import KanaKanjiConverterModule

/// One input engine for the whole process: Chinese through Rime, Japanese
/// through azooKey. The IME drives it from its main thread; a lock keeps
/// calls from other threads safe anyway.
final class Engine: @unchecked Sendable {
    enum Language: Int32 { case chinese = 0, japanese = 1 }
    enum Layout: Int32 { case qwerty = 0, nineKey = 1 }

    struct State: Encodable {
        var composing = ""
        var candidates: [String] = []
        var commit = ""
    }

    nonisolated(unsafe) static var shared: Engine?

    private let lock = NSLock()
    private let rime: VimeRimeSession
    private let converter: KanaKanjiConverter
    private let options: ConvertRequestOptions
    private var language = Language.chinese
    private var layout = Layout.qwerty
    private var kana = ComposingText()
    private var kanaResults: [Candidate] = []

    /// `dataDirectory` holds `RimeData` (Vime's compiled Rime data),
    /// `AzooKeyDictionary` (azooKey's default dictionary) and room for `user`.
    init?(dataDirectory: String) {
        let data = URL(fileURLWithPath: dataDirectory)
        let user = data.appendingPathComponent("user")
        try? FileManager.default.createDirectory(at: user.appendingPathComponent("rime"), withIntermediateDirectories: true)
        try? FileManager.default.createDirectory(at: user.appendingPathComponent("azooKey"), withIntermediateDirectories: true)
        guard vime_rime_start(data.appendingPathComponent("RimeData").path, user.appendingPathComponent("rime").path)
        else { return nil }
        rime = vime_rime_create_session()
        converter = KanaKanjiConverter(dicdataStore: DicdataStore(
            dictionaryURL: data.appendingPathComponent("AzooKeyDictionary", isDirectory: true)))
        options = ConvertRequestOptions(
            N_best: 10, requireJapanesePrediction: .disabled, requireEnglishPrediction: .disabled,
            keyboardLanguage: .ja_JP, learningType: .nothing, maxMemoryCount: 0,
            memoryDirectoryURL: user.appendingPathComponent("azooKey"),
            sharedContainerURL: user.appendingPathComponent("azooKey"),
            textReplacer: .empty, specialCandidateProviders: [], metadata: .init(versionString: "Vime Android"))
        setMode(language: .chinese, layout: .qwerty)
    }

    deinit {
        vime_rime_destroy_all_sessions()
        vime_rime_stop()
    }

    func setMode(language: Language, layout: Layout) {
        lock.withLock {
            self.language = language; self.layout = layout
            clearLocked()
            if language == .chinese {
                _ = vime_rime_select_schema(rime, layout == .nineKey ? "vime_t9" : "vime_pinyin")
            }
        }
    }

    /// A letter (26 keys), a digit 2–9 (Chinese nine keys) or kana (Japanese
    /// twelve keys).
    func type(_ key: String) -> State {
        lock.withLock {
            switch language {
            case .chinese:
                for scalar in key.unicodeScalars { _ = vime_rime_process_key(rime, Int32(scalar.value), 0) }
                return rimeState()
            case .japanese:
                kana.insertAtCursorPosition(key, inputStyle: layout == .qwerty ? .roman2kana : .direct)
                return kanaState()
            }
        }
    }

    func backspace() -> State {
        lock.withLock {
            switch language {
            case .chinese:
                _ = vime_rime_process_key(rime, 0xFF08, 0)
                return rimeState()
            case .japanese:
                kana.deleteBackwardFromCursorPosition(count: 1)
                return kanaState()
            }
        }
    }

    func select(_ index: Int) -> State {
        lock.withLock {
            switch language {
            case .chinese:
                _ = vime_rime_select_candidate(rime, index)
                return rimeState()
            case .japanese:
                guard kanaResults.indices.contains(index) else { return kanaState() }
                let candidate = kanaResults[index]
                converter.setCompletedData(candidate)
                kana.prefixComplete(composingCount: candidate.composingCount)
                var state = kanaState()
                state.commit = candidate.text
                return state
            }
        }
    }

    /// Return: commits what is composed as typed (letters, or kana).
    func commitComposition() -> State {
        lock.withLock {
            var state = State()
            switch language {
            case .chinese:
                var snapshot = vime_rime_snapshot(rime, 0)
                if let input = snapshot.input { state.commit = String(cString: input) }
                vime_rime_snapshot_free(&snapshot)
            case .japanese:
                state.commit = kana.convertTarget
            }
            clearLocked()
            return state
        }
    }

    func clear() { lock.withLock { clearLocked() } }

    private func clearLocked() {
        vime_rime_clear(rime)
        kana = ComposingText(); kanaResults = []
        converter.stopComposition()
    }

    private func rimeState() -> State {
        var snapshot = vime_rime_snapshot(rime, 30)
        defer { vime_rime_snapshot_free(&snapshot) }
        var state = State()
        if let commit = snapshot.commit { state.commit = String(cString: commit) }
        if let preedit = snapshot.preedit { state.composing = String(cString: preedit) }
        state.candidates = (0..<Int(snapshot.candidateCount)).map { String(cString: snapshot.candidates[$0].text) }
        return state
    }

    private func kanaState() -> State {
        var state = State(composing: kana.convertTarget)
        guard !kana.isEmpty else { kanaResults = []; return state }
        kanaResults = Array(converter.requestCandidates(kana, options: options).mainResults.prefix(30))
        state.candidates = kanaResults.map(\.text)
        return state
    }
}
