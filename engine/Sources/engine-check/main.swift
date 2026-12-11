import Foundation
import VimeEngine

// engine-check <data dir>: types a few inputs in each mode and prints states.
let directory = CommandLine.arguments.dropFirst().first ?? "data"
guard vime_engine_start(directory) else { print("start failed"); exit(1) }
func run(_ language: Int32, _ layout: Int32, _ keys: [String], select: Int32? = nil) {
    vime_engine_set_mode(language, layout)
    var last = ""
    for key in keys { let s = vime_engine_type(key)!; last = String(cString: s); vime_engine_free(s) }
    print(keys.joined(), "→", last.prefix(160))
    if let select { let s = vime_engine_select(select)!; print("  select", select, "→", String(cString: s).prefix(160)); vime_engine_free(s) }
}
run(0, 0, "nihao".map(String.init), select: 0)
run(0, 1, "64426".map(String.init), select: 0)
run(1, 0, "konnnichiha".map(String.init), select: 0)
run(1, 1, ["こ", "ん", "に", "ち", "は"], select: 0)
