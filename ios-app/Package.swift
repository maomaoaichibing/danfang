// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Danfang",
    defaultLocalization: "zh-Hans",
    platforms: [
        .iOS(.v17),
        .macOS(.v13),
    ],
    products: [
        .library(name: "DanfangCore", targets: ["DanfangCore"]),
    ],
    targets: [
        .target(
            name: "DanfangCore",
            path: "Sources/DanfangCore",
            resources: [
                .copy("Resources/initial-pack.v3.json"),
            ]
        ),
        .testTarget(
            name: "DanfangCoreTests",
            dependencies: ["DanfangCore"],
            path: "Tests/DanfangCoreTests"
        ),
    ]
)
