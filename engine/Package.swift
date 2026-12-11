// swift-tools-version: 6.0
import PackageDescription

// libVimeEngine.so: Vime's Rime (Chinese) and azooKey (Japanese) engines
// behind a small C interface, plus the JNI functions the app calls.
let package = Package(
    name: "VimeEngine",
    platforms: [.macOS(.v14)],
    products: [
        .library(name: "VimeEngine", type: .dynamic, targets: ["VimeEngine", "VimeEngineJNI"]),
        .executable(name: "engine-check", targets: ["engine-check"]),
    ],
    dependencies: [
        .package(path: "../vendor/VimeRime"),
        .package(url: "https://github.com/azooKey/AzooKeyKanaKanjiConverter",
                 revision: "d59a28e4c7ca049aef04f29a91eae9677a7753f2"),
    ],
    targets: [
        .target(name: "VimeEngine", dependencies: [
            .product(name: "VimeRime", package: "VimeRime"),
            .product(name: "KanaKanjiConverterModule", package: "AzooKeyKanaKanjiConverter"),
        ]),
        .target(name: "VimeEngineJNI", dependencies: ["VimeEngine"]),
        .executableTarget(name: "engine-check", dependencies: ["VimeEngine"]),
    ]
)
