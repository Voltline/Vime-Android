// swift-tools-version: 6.0
import Foundation
import PackageDescription

let enginePath = ProcessInfo.processInfo.environment["VIME_ENGINE_PATH"] ?? "../../Vime-Engine"

let package = Package(
    name: "VimeAndroid",
    platforms: [.macOS(.v15)],
    products: [
        .library(name: "VimeEngine", type: .dynamic, targets: ["VimeEngineJNI"]),
    ],
    dependencies: [.package(name: "VimeEngine", path: enginePath)],
    targets: [
        .target(name: "VimeEngineJNI", dependencies: [.product(name: "VimeABI", package: "VimeEngine")],
                linkerSettings: [.linkedLibrary("android", .when(platforms: [.android]))]),
    ]
)
