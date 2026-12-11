// swift-tools-version: 6.0
import PackageDescription

// libVimeEngine.so: Vime's input sessions (Sources/VimeCore, copied from
// Vime's Shared/ by scripts/sync_vime_shared.sh) on Rime and azooKey, behind a
// small C interface, plus the JNI functions the app calls.
// Stand-ins for the Apple frameworks VimeCore imports; see Sources/AndroidShims.
let androidShims = ["os", "CoreGraphics", "Darwin", "CryptoKit", "Accelerate", "CoreML"]
let plainShims = androidShims.filter { $0 != "CoreML" && $0 != "os" }

let package = Package(
    name: "VimeEngine",
    platforms: [.macOS(.v15)],
    products: [
        .library(name: "VimeEngine", type: .dynamic, targets: ["VimeEngine", "VimeEngineJNI"]),
    ],
    dependencies: [
        .package(path: "../vendor/VimeRime"),
        .package(path: "../vendor/VimeSentencePiece"),
        .package(url: "https://github.com/azooKey/AzooKeyKanaKanjiConverter",
                 revision: "d59a28e4c7ca049aef04f29a91eae9677a7753f2"),
    ],
    targets: [
        .target(
            name: "VimeMLRuntime",
            path: "Sources/VimeMLRuntime",
            publicHeadersPath: "include",
            cxxSettings: [.unsafeFlags(["-O3"])]
        ),
        .target(
            name: "os",
            path: "Sources/AndroidShims/os",
            linkerSettings: [.linkedLibrary("log", .when(platforms: [.android]))]
        ),
        .target(
            name: "CoreML",
            dependencies: ["VimeMLRuntime"],
            path: "Sources/AndroidShims/CoreML"
        ),
        .target(
            name: "VimeCore",
            dependencies: [
                .product(name: "VimeRime", package: "VimeRime"),
                .product(name: "VimeSentencePiece", package: "VimeSentencePiece"),
                .product(name: "KanaKanjiConverterModule", package: "AzooKeyKanaKanjiConverter"),
            ] + androidShims.map { .target(name: $0, condition: .when(platforms: [.android])) },
            // UIKit-only parts of Shared/.
            exclude: [
                "Input/KeyboardClipboard.swift",
                "Preferences/ClipboardHistoryStore.swift",
                "Preferences/KeyboardSkin.swift",
                "Preferences/KeyboardCustomFont.swift",
                "Diagnostics/KeyboardTouchDiagnostics.swift",
                "Host/KeyboardTextNavigation.swift",
            ],
            swiftSettings: [.swiftLanguageMode(.v5), .enableUpcomingFeature("MemberImportVisibility")]),
    ] + plainShims.map { .target(name: $0, path: "Sources/AndroidShims/\($0)") } + [
        .target(name: "VimeEngine", dependencies: ["VimeCore"],
                swiftSettings: [.swiftLanguageMode(.v5)]),
        .target(name: "VimeEngineJNI", dependencies: ["VimeEngine"],
                linkerSettings: [.linkedLibrary("android", .when(platforms: [.android]))]),
    ],
    cxxLanguageStandard: .cxx17
)
