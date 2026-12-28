// swift-tools-version: 6.0

import Foundation
import PackageDescription

let package = Package(
  name: "Quickview",
  platforms: [.iOS("15.1")],
  products: [
    .library(name: "Quickview", targets: ["Quickview"]),
  ],
  dependencies: [
    .package(name: "ReactNative", path: "../../../../xcframeworks"),
    .package(name: "React-GeneratedCode", path: "../../../ios"),
  ],
  targets: [
    // SwiftPM can't mix Swift and Objective-C++ in one target.
    .target(
      name: "QuickviewInterface",
      path: "ios/interface"
    ),
    .target(
      name: "QuickviewSwift",
      dependencies: ["QuickviewInterface"],
      path: "ios/swift",
      resources: [.process("PrivacyInfo.xcprivacy")]
    ),
    .target(
      name: "Quickview",
      dependencies: [
        "QuickviewInterface",
        "QuickviewSwift",
        .product(name: "ReactHeaders", package: "ReactNative"),
        .product(name: "ReactNativeHeaders", package: "ReactNative"),
        .product(name: "ReactNativeDependenciesHeaders", package: "ReactNative"),
        .product(name: "ReactAppHeaders", package: "React-GeneratedCode"),
      ],
      path: ".",
      exclude: ["example", "node_modules", "ios/interface", "ios/swift"].filter {
        FileManager.default.fileExists(atPath: "\(Context.packageDirectory)/\($0)")
      },
      sources: ["ios"],
      publicHeadersPath: "ios/include",
      cxxSettings: [
        .define("DEBUG", .when(configuration: .debug)),
        .define("NDEBUG", .when(configuration: .release)),
      ]
    ),
  ],
  swiftLanguageModes: [.v5],
  cxxLanguageStandard: .cxx20
)
