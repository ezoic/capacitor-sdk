# Changelog

All notable changes to `@ezoic/capacitor-cmp-sdk` are documented here. The
plugin version tracks the native Ezoic CMP SDKs it wraps (Swift and Kotlin),
and `@ezoic/capacitor-sdk`, in lockstep.

## 1.35.0

Released in lockstep with `@ezoic/capacitor-sdk` 1.35.0. No plugin API change.
The last release was 1.33.3, so it brings the native changes of 1.34.0 as well.

- **iOS App Tracking Transparency and US states are separate choices.** Denied
  or restricted tracking no longer sets or clears a US opt-out, and the US
  notice and settings stay available. An opt-out set by an earlier version
  stays until the user changes it or consent is reset. In GDPR regions the CMP
  still rejects consent without a dialog when tracking is denied.
- The banner, outstream and InMobi changes apply only to the ads plugin.
- Android uses `com.ezoic.sdk:ezoic-cmp-sdk:1.35.0`. Swift Package Manager pins
  `ezoic-swift-sdk-dist` to 1.35.1. CocoaPods bundles the 1.35.1
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.33.3

Released in lockstep with `@ezoic/capacitor-sdk` 1.33.3. No plugin API change.
The Prebid and Google Mobile Ads startup limits apply only to the ads plugin.

- Android uses `com.ezoic.sdk:ezoic-cmp-sdk:1.33.3`. Swift Package Manager pins
  `ezoic-swift-sdk-dist` to 1.33.3. CocoaPods bundles the 1.33.3
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.33.2

Released in lockstep with `@ezoic/capacitor-sdk` 1.33.2. Uses native SDK
1.33.1 on Android and iOS, as 1.33.1 did. No plugin API change, and no
InMobi: that is part of the ads SDK only.

- Native pins unchanged: Android `com.ezoic.sdk:ezoic-cmp-sdk:1.33.1`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.33.1; CocoaPods vendors the 1.33.1
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.33.1

Released in lockstep with `@ezoic/capacitor-sdk` 1.33.1. Uses native SDK
1.33.1 on Android and iOS. No plugin API change.

- Native pins: Android `com.ezoic.sdk:ezoic-cmp-sdk:1.33.1`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.33.1; CocoaPods vendors the 1.33.1
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.29.0

Released in lockstep with `@ezoic/capacitor-sdk` 1.29.0. Uses native SDK
1.29.0 on Android and iOS. No plugin API change, and no Meta Audience Network:
that is part of the ads SDK only, so this package doesn't include it.

- Native pins: Android `com.ezoic.sdk:ezoic-cmp-sdk:1.29.0`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.29.0; CocoaPods vendors the 1.29.0
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.28.1

Released in lockstep with `@ezoic/capacitor-sdk` 1.28.1. Uses native SDK
1.28.1 on Android and iOS. No plugin API change.

- **Native CMP User-Agent:** the native CMP identifies itself with its own
  User-Agent, `EzoicAppSDK/<version> (Android|iOS <os>)`, on the requests it
  sends to Ezoic. The plugin makes no HTTP calls of its own.
- Native pins: Android `com.ezoic.sdk:ezoic-cmp-sdk:1.28.1`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.28.1; CocoaPods vendors the 1.28.1
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.28.0

Released in lockstep with `@ezoic/capacitor-sdk` 1.28.0. Uses native SDK
1.28.0 on Android and iOS. No plugin API change.

- **iOS, Swift Package Manager:** `Package.swift` pins `ezoic-swift-sdk-dist`
  **exactly** to 1.28.0 instead of "from 1.27.0", so an app can no longer
  resolve a newer native SDK than the plugin was built and tested with.
- **iOS, CocoaPods: privacy manifests reach the app.** From native 1.28.0
  `EzoicCmpSDKBinary` and `EzoicConsentCoreBinary` carry
  `PrivacyInfo.xcprivacy` at their root, but CocoaPods copies nothing out of a
  vendored static framework. The pod now ships each manifest in its own
  resource bundle (`EzoicCmpSDKResources.bundle`,
  `EzoicConsentCoreResources.bundle`), as the Google Mobile Ads pod does.
  Swift Package Manager needs no change.
- **Peer dependency:** `@capacitor/core` is now `>=7.0.0 <9.0.0`, matching the
  `capacitor-swift-pm` range in `Package.swift` (Capacitor 7 and 8).
- **Installation:** the README now says the package is not on npm yet and
  how to build and install it from a release tag.
- Native pins: Android `com.ezoic.sdk:ezoic-cmp-sdk:1.28.0`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.28.0; CocoaPods vendors the 1.28.0
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.27.0

iOS: if the user denied App Tracking Transparency, the Ezoic CMP now rejects
consent automatically and shows no dialog; it asks again if the user later
allows tracking. Uses native SDK 1.26.0 on Android and 1.27.0 on iOS. No
plugin API change.

- **iOS, ATT denied or restricted:** `presentConsentIfRequired()` resolves
  `decided` with `rejectAll` (or `alreadyDecided` once the rejection is
  stored) and `presentConsentSettings()` resolves `decided` with `rejectAll`,
  without showing anything. `isPrivacyOptionsRequired()` resolves `false`, and
  `isConsentRequired()` resolves `false` once the rejection is stored.
- Native pins: Android stays on `com.ezoic.sdk:ezoic-cmp-sdk:1.26.0`; iOS SPM
  `ezoic-swift-sdk-dist` from 1.27.0; CocoaPods vendors the 1.27.0
  `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary` XCFrameworks.

## 1.26.0

Wraps the standalone Ezoic CMP 1.26.0 on Android and iOS. No changes to the
CMP's API or behaviour; the version follows `@ezoic/capacitor-sdk`, which
skipped 1.25.0 (native 1.25.0 and 1.26.0 changed only ads code).

## 1.24.0

Wraps the standalone Ezoic CMP 1.24.0 on Android and iOS (one version for
every Ezoic SDK from now on). No changes to the CMP's API or behaviour; the
version follows `@ezoic/capacitor-sdk`.

- The consent types (`ConsentOutcome` and friends) moved into a new native
  consent-core library that the CMP depends on: Android
  `com.ezoic.sdk:ezoic-consent-core` comes in transitively; the iOS pod now
  vendors `EzoicConsentCoreBinary` next to `EzoicCmpSDKBinary`. Nothing to
  change in your app.

## 1.22.3

Wraps the standalone Ezoic CMP, Android 1.22.3 and iOS 1.23.2. No changes to
the CMP; the version follows `@ezoic/capacitor-sdk`.

## 1.22.2

First release. Wraps the standalone Ezoic CMP (`EzoicCmp`), Android 1.22.2 and
iOS 1.23.1: Android `com.ezoic.sdk:ezoic-cmp-sdk`, iOS `EzoicCmpSDK` (Swift Package Manager) or the
vendored `EzoicCmpSDKBinary` XCFramework (CocoaPods).

- `EzoicCmp.initialize`, `presentConsentIfRequired`, `presentConsentSettings`,
  `isConsentRequired`, `isPrivacyOptionsRequired` and `resetConsent`, with the
  same outcomes as the consent methods of `@ezoic/capacitor-sdk`.
- The TCF 2.4 dialog in GDPR regions, and the US-state notice and "Do Not
  Sell" settings in covered US states.
- For Ezoic publishers only: a domain that isn't an Ezoic publisher's leaves
  the CMP off (`failed` with code 1001).
