// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "EzoicCapacitorSdk",
    platforms: [.iOS(.v15)],
    products: [
        .library(
            name: "EzoicCapacitorSdk",
            targets: ["EzoicAdsPlugin"])
    ],
    dependencies: [
        // Capacitor 7 and 8 share the same plugin API this package uses.
        .package(url: "https://github.com/ionic-team/capacitor-swift-pm.git", "7.0.0" ..< "9.0.0"),
        // Native Ezoic Ads SDK (pre-built XCFramework + Prebid / GMA / APS
        // transitive packages). Its `EzoicAdsSDK` product also links Google's
        // Meta and InMobi mediation adapters. Pinned exactly, in lockstep with the plugin
        // version: the plugin is built and tested against this native release
        // only, and a later 1.x must not be picked up behind its back.
        .package(url: "https://github.com/ezoic/ezoic-swift-sdk-dist.git", exact: "1.33.0"),
        // The native-ad template imports GoogleMobileAds directly
        // (NativeAdView, MediaView, NativeAd). GMA 13.3 or later 13.x to match
        // the SDK (13.3 is the floor of Google's InMobi adapter).
        .package(
            url: "https://github.com/googleads/swift-package-manager-google-mobile-ads.git",
            "13.3.0" ..< "14.0.0"
        )
    ],
    targets: [
        .target(
            name: "EzoicAdsPlugin",
            dependencies: [
                .product(name: "Capacitor", package: "capacitor-swift-pm"),
                .product(name: "Cordova", package: "capacitor-swift-pm"),
                .product(name: "EzoicAdsSDK", package: "ezoic-swift-sdk-dist"),
                .product(name: "GoogleMobileAds", package: "swift-package-manager-google-mobile-ads")
            ],
            path: "ios/Sources/EzoicAdsPlugin")
    ]
)
