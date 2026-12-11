// swift-tools-version: 6.0
import PackageDescription

// Spike: does Vime's engine code run on Android? Uses the local Vime checkout
// next to this repository; the real app will pin Vime as a submodule.
let package = Package(
    name: "EngineProbe",
    platforms: [.macOS(.v14)],
    dependencies: [
        .package(path: "../../vendor/VimeRime"),
        .package(url: "https://github.com/azooKey/AzooKeyKanaKanjiConverter",
                 revision: "d59a28e4c7ca049aef04f29a91eae9677a7753f2"),
    ],
    targets: [
        .executableTarget(name: "probe", dependencies: [
            .product(name: "VimeRime", package: "VimeRime"),
            .product(name: "KanaKanjiConverterModuleWithDefaultDictionary", package: "AzooKeyKanaKanjiConverter"),
        ]),
    ]
)
