# Changelog

All notable changes to `@ezoic/capacitor-sdk` are documented here. The plugin
version tracks the native Ezoic Ads SDKs it wraps (Swift and Kotlin) in
lockstep.

## 1.35.0

Uses native SDK 1.35.0 on Android and iOS. The last release of this package was
1.33.3, so it brings the native changes of 1.34.0 as well. Apps that load a
banner while it is hidden need a change; see the first item.

- **Banners load when they are about to be seen.** A banner's first request
  waits until the view is not hidden and is within 200 px above or below the
  screen, with the app in the foreground. `top` and `bottom` banners load right
  away. If your app loads a banner after `hide()` and calls `show()` only from
  `onLoad`, the ad never loads: create it with the new
  `lazyLoadEnabled: false`, or show it first.
- **Smaller banner sizes can fill.** An adaptive banner, or one with a single
  `size`, also accepts smaller standard sizes. A size that doesn't fit the
  view's measured width, or a height you fixed, is never requested, and a load
  where no size fits fails with an invalid ad unit error (3002). Set the new
  `automaticSizesEnabled: false` to accept only the size you asked for. A list
  of sizes is always used as given.
- The height the plugin sets from the ad (`top` / `bottom` without a `height`,
  and `attachTo` with `autoHeight`) doesn't limit which sizes a banner may
  request. An element with a small `min-height` can hold a taller banner.
- Known limit on iOS: after a smaller size fills, that banner's refreshes only
  request sizes of that height or less, until you create it again. If the slot
  should always show one size, set `automaticSizesEnabled: false`.
- **Outstream needs room for the player.** The SDK now measures the view: the
  player is 16:9, 300 to 640 px wide. Less than 300×169 fails with an invalid
  ad unit error (3002). The default outstream placement is large enough. A load
  started while the view is hidden waits until it is shown.
- **iOS App Tracking Transparency and US states are separate choices.** Denied
  or restricted tracking no longer sets or clears a US opt-out, and the US
  notice and settings stay available. An opt-out set by an earlier version
  stays until the user changes it or consent is reset. In GDPR regions the
  built-in CMP still rejects consent without a dialog when tracking is denied.
- **Without tracking permission on iOS** (including before the user has
  answered), the SDK sends no publisher-provided ID, uses a temporary device
  ID, requests non-personalized ads, limits Meta's data use and skips Amazon.
  This applies with another CMP too.
- **InMobi can bid in every app where Ezoic has mapped its placements.** The
  SDK starts InMobi itself when Google Mobile Ads hasn't, after the consent
  decision when the built-in CMP is used. With another CMP, collect consent
  before `EzoicAds.initialize`. Child-directed users are marked as
  age-restricted for InMobi. An app where InMobi isn't active in Google Ad
  Manager gets InMobi bids through Ezoic's own auction again.
- If your app already runs the InMobi SDK with your own InMobi account, let it
  finish starting before `EzoicAds.initialize`. InMobi accepts one account per
  app.
- Android uses `com.ezoic.sdk:ezoic-ads-sdk:1.35.0`. Swift Package Manager pins
  `ezoic-swift-sdk-dist` to 1.35.0. CocoaPods bundles the 1.35.0 XCFrameworks.

## 1.33.3

Uses native SDK 1.33.3 on Android and iOS. No plugin API change.

- The SDK retries the startup request after 1, 2 and 4 seconds on network
  failures or server errors (5xx). It never retries a block or refusal.
  No retry starts more than 35 seconds after the first request. A server
  that never responds can still delay startup by about 55 seconds.
- Startup waits up to 5 seconds for Prebid and uses it when ready. On iOS,
  Google ads can load even if Prebid fails to start.
- If Google Mobile Ads hasn't started after 35 seconds, `EzoicAds.initialize`
  rejects with a timeout error. The app can call it again.
- This update also includes the native 1.33.2 banner refresh change. Time off
  screen counts toward the ad's age. Refresh still requires one continuous
  second of visibility and a visible banner in the foreground.
- Android uses `com.ezoic.sdk:ezoic-ads-sdk:1.33.3`. Swift Package Manager pins
  `ezoic-swift-sdk-dist` to 1.33.3. CocoaPods bundles the 1.33.3 XCFrameworks.

## 1.33.2

Uses native SDK 1.33.1 on Android and iOS, as 1.33.1 did. Brings InMobi to iOS
CocoaPods builds and adds `EzoicAds.setContentUrl`.

- **InMobi on iOS CocoaPods.** 1.33.1 said CocoaPods builds don't get InMobi;
  from 1.33.2 they do. The pod depends on Google's InMobi adapter,
  `GoogleMobileAdsMediationInMobi` exactly 11.5.0.0 (`InMobiSDK` 11.5.0), and
  links it itself, so no `-ObjC` linker flag is needed. Nothing to configure:
  InMobi bids through Google Ad Manager SDK Bidding and stays dormant until
  Ezoic's Google Ad Manager has InMobi mappings for your app. There is no
  opt-out. Swift Package Manager and Android builds already had it. See
  [InMobi](README.md#inmobi).
- **Google Mobile Ads iOS 13.3 or later** (was 13.0), which Google's InMobi
  adapter requires: the pod now asks for `Google-Mobile-Ads-SDK ~> 13.3` and
  `Package.swift` for 13.3.0 up to 14.0.0. An app that pins 13.0 to 13.2 must
  move up.
- `InMobiSDK.framework` is a **dynamic** framework. Xcode (SPM) or CocoaPods
  embeds it when the app target links the plugin, as in a standard Capacitor
  app. A host that links the plugin only from a framework target must also
  embed `InMobiSDK.framework` in the app target.
- Add InMobi's SKAdNetwork ID, `wzmmz9fp6w.skadnetwork`, to
  `SKAdNetworkItems` in `Info.plist` (it is in
  docs.ezoic.com/skadnetworkids.xml).
- **New `EzoicAds.setContentUrl(url)`** sets the content URL sent on Google
  Ad Manager requests: the web page that matches the current screen. It stays
  until the next call; `null`, an empty string or no argument goes back to
  your site's URL. It takes an absolute http(s) URL of at most 512
  characters; anything else is dropped with a warning in the native log. Safe
  to call before `initialize`. See [Content URL](README.md#content-url).
- Native pins unchanged: Android `com.ezoic.sdk:ezoic-ads-sdk:1.33.1`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.33.1; CocoaPods vendors the 1.33.1
  XCFrameworks.
- The example-app check (`scripts/build-example-app.sh`, CI) also checks that
  Google's InMobi adapter is linked in every ads build and, on iOS, that
  `InMobiSDK.framework` is embedded.

## 1.33.1

Uses native SDK 1.33.1 on Android and iOS. No plugin API change. This is the
first release of this package since 1.29.0, so it brings the native changes of
1.30.0 to 1.33.0 as well.

- **Empty banners retry.** A banner whose request gets no ad asks again
  instead of staying empty: up to 3 more times, after 1×, 2× and 4× the
  refresh interval, and only while the banner is on screen.
- **Publisher-provided ID and content URL.** Google Ad Manager requests carry
  a publisher-provided ID (PPID) and a content URL (your site,
  `https://<domain>/`). The PPID is a hash of the SDK's per-install id and the
  domain id; the advertising id is never used. It is withheld under COPPA, for
  a known child, after a US opt-out, for non-personalized ads, and whenever
  the region or the consent data can't be read.
- Price-floor steps always end with the zero-floor step, so a request is no
  longer dropped before its last try.
- **InMobi on iOS.** InMobi bids through Google Ad Manager SDK Bidding, as on
  Android. Nothing to configure, and it stays dormant until Ezoic's Google Ad
  Manager has InMobi mappings for your app.
  - iOS SPM: the dist package's `EzoicAdsSDK` product includes Google's
    InMobi adapter 11.5.0.0 (InMobi SDK 11.5.0, a dynamic framework that Xcode
    embeds in the app) and needs Google Mobile Ads 13.3 or later.
  - iOS CocoaPods: the pod does not include the InMobi adapter, so CocoaPods
    builds don't get InMobi through SDK Bidding.
- Native pins: Android `com.ezoic.sdk:ezoic-ads-sdk:1.33.1`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.33.1; CocoaPods vendors the 1.33.1
  `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
  XCFrameworks.

## 1.29.0

Uses native SDK 1.29.0 on Android and iOS. No plugin API change.

- **Meta Audience Network** bids in Ezoic's Google Ad Manager auctions (GAM
  SDK Bidding) through Google's Meta mediation adapter. On by default; nothing
  to configure or initialize in the app, and it stays dormant until Ezoic's
  Google Ad Manager has Meta ad-unit mappings. See
  [Meta Audience Network](README.md#meta-audience-network).
  - Android: comes with `com.ezoic.sdk:ezoic-ads-sdk` 1.29.0
    (`com.google.ads.mediation:facebook:6.21.0.3`), about 2.4 MB more in a
    minified release APK. To leave it out, exclude
    `com.google.ads.mediation:facebook` in `android/app/build.gradle`.
  - iOS SPM: the dist package's `EzoicAdsSDK` product includes Meta and links
    the adapter. The plugin's `Package.swift` can't switch to the `…NoMeta`
    products per app, so apps that must leave Meta out on iOS use CocoaPods.
  - iOS CocoaPods: the pod depends on `GoogleMobileAdsMediationFacebook`
    exactly 6.21.1.0 (`FBAudienceNetwork` 6.21.1) and links the adapter. New
    `"ezoic": { "includeMeta": false }` in the app's `package.json` leaves
    Meta out (no pod, no reference to the adapter).
  - Apps whose primary audience is children under 13 must leave Meta out
    (Meta's COPPA policy).
  - Add Meta's SKAdNetwork IDs, `v9wttpbfk9.skadnetwork` and
    `n38lu8286q.skadnetwork`, to `SKAdNetworkItems` (both are in
    docs.ezoic.com/skadnetworkids.xml).
- Native pins: Android `com.ezoic.sdk:ezoic-ads-sdk:1.29.0`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.29.0; CocoaPods vendors the 1.29.0
  `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
  XCFrameworks.
- The example-app check (`scripts/build-example-app.sh`, CI) also checks that
  Google's Meta adapter is linked in default builds and absent with the new
  `ads-without-meta` case (Android Gradle exclude; iOS CocoaPods
  `includeMeta: false`).

## 1.28.1

Uses native SDK 1.28.1 on Android and iOS. No plugin API change.

- **Native SDK User-Agent:** the native SDKs identify themselves with their
  own User-Agent, `EzoicAppSDK/<version> (Android|iOS <os>)`, on the requests
  they send to Ezoic (before: `okhttp/4.12.0` on Android, the CFNetwork
  default on iOS). The plugin makes no HTTP calls of its own.
- Native pins: Android `com.ezoic.sdk:ezoic-ads-sdk:1.28.1`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.28.1; CocoaPods vendors the 1.28.1
  `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
  XCFrameworks.

## 1.28.0

Bug fixes in the plugin. Uses native SDK 1.28.0 on Android and iOS. The only
API change is that a rewarded or interstitial ad is now addressed by its own
instance, not by its ad unit; the public `load` / `show` / `destroy` calls are
unchanged.

- **Android, edge-to-edge:** `top` and `bottom` ad views now stay clear of the
  status bar, navigation bar and display cutout. Before, a WebView drawn
  edge-to-edge (the default from Android 15) put a top banner under the status
  bar and a bottom banner under the navigation bar. Only the part of each
  inset the WebView does not already avoid is applied, so apps that keep the
  WebView inside the bars see no change.
- **Ad views, `load()` retry:** `load()` can be called again after a failure,
  a no-fill or a collapse and retries on the same view. Before, every
  `load()` after the first was silently ignored on both platforms, so a view
  that failed once could never fill. `load()` now rejects (instead of doing
  nothing) while a load is in flight or once the view has an ad.
- **Rewarded and interstitial ads are independent per instance.** Each
  `EzoicRewardedAd` / `EzoicInterstitialAd` gets its own id and native keys the
  ad and its events by it. Before, ads were keyed by ad unit: a second
  `load()` for a unit that had an ad waiting was rejected, and events for one
  instance were delivered to every live instance of the same unit. The ad
  unit identifier is still required. Destroying an ad (or a page reset) while
  it loads now releases the late ad and rejects the load.
- **Native 1.28.0 `LoadInProgress` (code 3007) is ignored by ad views.** Native
  1.28.0 answers a `loadAd()` made while a load is in flight with a load
  failure carrying code 3007, while the load in flight still reports its own
  result. Banner, outstream and native ad views drop it on both platforms (and
  in JS, for older natives): no `onError`, no collapse, and the view's load
  state is not moved to failed. `EzoicErrorCode.loadInProgress` (3007) is
  exported. Instream loads are unchanged: the plugin already rejects an
  overlapping instream load itself, and a 3007 on an instream load's own
  callback rejects that call with code 3007.
- **iOS, CocoaPods: privacy manifests reach the app.** From native 1.28.0 each
  vendored framework (`EzoicAdsSDKBinary`, `EzoicCmpSDKBinary`,
  `EzoicConsentCoreBinary`) carries `PrivacyInfo.xcprivacy` at its root, but
  CocoaPods copies nothing out of a vendored static framework, so a built app
  contained none of them. The pods now ship each manifest in its own resource
  bundle (`EzoicAdsSDKResources.bundle`, `EzoicCmpSDKResources.bundle`,
  `EzoicConsentCoreResources.bundle`), as the Google Mobile Ads pod does.
  Swift Package Manager needs no change: Xcode embeds the binary frameworks,
  manifest included. The example-app CI check now fails if a manifest is
  missing from the app.
- **iOS, Swift Package Manager:** `Package.swift` (and the CMP package's)
  pins `ezoic-swift-sdk-dist` **exactly** to 1.28.0 instead of "from 1.27.0",
  so an app can no longer resolve a newer native SDK than the plugin was built
  and tested with.
- **Peer dependency:** `@capacitor/core` is now `>=7.0.0 <9.0.0`, matching the
  `capacitor-swift-pm` range in `Package.swift` (Capacitor 7 and 8). npm no
  longer allows an untested Capacitor 9.
- Native pins: Android `com.ezoic.sdk:ezoic-ads-sdk:1.28.0`; iOS SPM
  `ezoic-swift-sdk-dist` exactly 1.28.0; CocoaPods vendors the 1.28.0
  `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
  XCFrameworks.

## 1.27.0

iOS: if the user denied App Tracking Transparency, the Ezoic CMP now rejects
consent automatically and shows no dialog; it asks again if the user later
allows tracking. Uses native SDK 1.26.0 on Android and 1.27.0 on iOS. No
plugin API change.

- **iOS, ATT denied or restricted:** `presentConsentIfRequired()` resolves
  `decided` with `rejectAll` (or `alreadyDecided` once the rejection is
  stored) and `presentConsentSettings()` resolves `decided` with `rejectAll`,
  without showing anything. `isPrivacyOptionsRequired()` resolves `false`, and
  `isConsentRequired()` resolves `false` once the rejection is stored. If the
  user later allows tracking, the CMP asks again as for a new user. Android
  has no ATT and is unchanged.
- Native pins: Android stays on `com.ezoic.sdk:ezoic-ads-sdk:1.26.0`; iOS SPM
  `ezoic-swift-sdk-dist` from 1.27.0; CocoaPods vendors the 1.27.0
  `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
  XCFrameworks.

## 1.26.0

Wraps Ezoic Ads SDK 1.26.0 on Android and iOS. Swift Package Manager builds
resolve iOS 1.26.0 or a later 1.x. There was no `@ezoic/capacitor-sdk` 1.25.0,
so this release also carries the native 1.25.0 change, listed first.

- **From native 1.25.0: no Capacitor API change for rewarded ads.** The
  native SDKs deprecate the rewarded load method with an ad unit identifier.
  This Capacitor plugin still requires the number in
  `EzoicRewardedAd.load('123456')`; its API has not changed. The native SDKs
  ignore that number for rewarded ads, so existing calls continue to work.
- **From native 1.26.0: banner and outstream bid requests carry the on-screen
  position.** Banner and outstream bid requests now tell bidders where the ad
  sits on screen (OpenRTB `banner.pos`). The SDK measures the view when it asks
  for bids: in view is above the fold, off screen (further down a scroll view,
  another page) is below the fold, and an anchor reports header or footer. A
  view not yet in a window sends no position. Nothing to change in your app;
  ads placed in view get the stronger signal.
- Native pins: Android `com.ezoic.sdk:ezoic-ads-sdk:1.26.0` (with
  `ezoic-consent-core` and `ezoic-cmp-sdk` 1.26.0 transitively); iOS SPM
  `ezoic-swift-sdk-dist` from 1.26.0; CocoaPods vendors the 1.26.0
  `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
  XCFrameworks.

## 1.24.0

Wraps Ezoic Ads SDK 1.24.0 on Android and iOS: all Ezoic SDKs now share one
version. Swift Package Manager builds resolve iOS 1.24.0 or a later 1.x.

- **Removable built-in CMP (Android).** Apps that use another CMP can take the
  Ezoic CMP's code out of the Android app with a Gradle exclude in
  `android/app/build.gradle`, next to `cmpEnabled: false`:

  ```groovy
  configurations.all {
      exclude group: 'com.ezoic.sdk', module: 'ezoic-cmp-sdk'
  }
  ```

  Without the CMP the SDK behaves exactly as with `cmpEnabled: false`. On iOS
  the CMP stays in the app; set `cmpEnabled: false` and it stays off. See
  [Using your own CMP](README.md#using-your-own-cmp).
- **New `EzoicAds.isBuiltInCmpIncluded()`** → `Promise<boolean>`: `false` when
  the app removed the CMP, `true` otherwise (whether or not it is enabled).
- The native consent types moved into a new consent-core library
  (`com.ezoic.sdk:ezoic-consent-core` on Android, transitive;
  `EzoicConsentCoreBinary` on iOS). With CocoaPods the pod now vendors that
  XCFramework too, and its Swift references the CMP so the static linker keeps
  it. Consent outcomes and their `failed` codes (1001, 2001, 4001, 5002) are
  unchanged.

## 1.22.3

Wraps Ezoic Ads SDK 1.22.3 on Android and 1.23.2 on iOS. Swift Package Manager
builds resolve iOS 1.23.2 or a later 1.x.

- **Interstitials.** An interstitial that Google renders is closed by the SDK
  once it has been in front for 20 seconds without being dismissed. `onDismissed`
  fires and `show()` resolves as usual. Only the time the ad is in front
  counts: a store page, a browser or the app being in the background pauses
  it. Rewarded ads are never closed this way. There is nothing to change in
  your app.

## 1.22.2

The first release since 1.21.0; Capacitor had no 1.22.0 or 1.22.1. Wraps Ezoic
Ads SDK 1.22.2 on Android and 1.23.1 on iOS (the native SDKs are now versioned
separately). Swift Package Manager builds resolve iOS 1.23.1 or a later 1.x.

- **Banner sizes.** A banner loaded without a size gets the largest standard
  size that fits the banner's width, not the screen's. Before, a banner
  narrower than a tablet or landscape screen could get a 728x90 it could not
  show in full. On Android, a banner won by a header bidding partner keeps its
  size instead of shrinking to about 1x1.

- **US-state privacy.** In the US states with consumer privacy laws, the
  built-in CMP now writes the IAB GPP keys for the user's state. It shows a
  non-blocking notice once per launch until the user chooses, and offers a "Do
  Not Sell My Information" choice. Ads never wait for it. There is nothing to
  call, and `cmpEnabled: false` turns it off along with the TCF dialog.
- **`presentConsentSettings()` is region-aware.** In GDPR regions it opens the
  TCF dialog as before. In covered US states it opens the US privacy settings:
  `decided` with `acceptAll` (not opted out) or `rejectAll` (opted out), or
  `dismissed`. Existing "Privacy settings" buttons work for US users without
  changes. The outcome types are unchanged.
- **New `EzoicAds.isPrivacyOptionsRequired()`.** It is `true` when your app
  should show a "Privacy choices" entry point, `null` while unknown.
- **New `EzoicAds.setAppContent({ language, genre })` and the `appPaid` init
  option.** They describe your app to bidders (OpenRTB `app.content`,
  `app.paid`).
- A `failed` consent outcome keeps its `{ type: 'failed', code, message }`
  shape and native codes (1001, 2001, 4001, 5002), although the native
  error type changed in 1.22.0.
- **CocoaPods.** The native SDK is no longer published to CocoaPods trunk. The
  pod now vendors the native `EzoicAdsSDKBinary` and `EzoicCmpSDKBinary`
  XCFrameworks, which ship in the npm package, so CocoaPods installs get native
  the same native SDK as SPM installs. If your `Podfile` lists the `EzoicAdsSDK` pod
  itself, remove it.
- **New package `@ezoic/capacitor-cmp-sdk`.** The same CMP, for Ezoic
  publishers whose app doesn't use Ezoic ads. Use one package, not both. It
  follows separately; it is not on npm yet. Apps using `@ezoic/capacitor-sdk`
  don't need it.

## 1.21.0

Wraps Ezoic Ads SDK 1.21.0 on iOS and Android.

Banners refresh automatically every 30 seconds, or at the interval Ezoic sets
for the placement. The `EzoicBannerAd.create` options `refreshIntervalSeconds`
and `refreshMaxCount` are deprecated and ignored; remove them from your app.

On Android, InMobi now joins Google Ad Manager auctions through GAM SDK
Bidding; the native SDK bundles Google's InMobi adapter, so there is nothing to
configure. Google Mobile Ads is updated to 25.5.0 and the plugin builds with
Kotlin 2.2.21 by default. Apps that set their own Kotlin version need Kotlin 2.2
or later: with Kotlin 2.1 the plugin fails to compile against Google Mobile Ads
25.5.0.

On iOS, with `debugEnabled`, `initialize` logs a warning when `Info.plist` has
no `SKAdNetworkItems`, is missing Google's (`cstr6suwn9.skadnetwork`) or
InMobi's (`wzmmz9fp6w.skadnetwork`) ID, or lists an ID with uppercase letters
(Apple ignores those). Swift Package Manager installs get native iOS SDK 1.21.0;
CocoaPods installs keep resolving `EzoicAdsSDK` from CocoaPods trunk (1.19.1
today).

## 1.20.0

Wraps Ezoic Ads SDK 1.20.0 on iOS, which only updates dependencies (Prebid
3.4.1, Amazon APS 5.6.6 from Amazon's Swift package, Google Mobile Ads 13). No
plugin API changes. Android still wraps Ezoic Ads SDK 1.19.1.

Swift Package Manager is now the recommended way to install the plugin on iOS;
see "Installation" in the README for migrating a CocoaPods project. CocoaPods
trunk becomes read-only on December 2, 2026, so CocoaPods installs stop
receiving native iOS SDK updates after the last release published before then.
The pod now accepts `EzoicAdsSDK` 1.19.1 or any later 1.x release.

## 1.19.1

Wraps Ezoic Ads SDK 1.19.1. Android release builds made with Android Gradle
Plugin 9 no longer crash at startup with "Failed to create an instance of
androidx.work.impl.WorkDatabase". On iOS, consent set with `setGDPRConsent` /
`setGPPConsent` now reaches Google Mobile Ads, IMA and Amazon.

## 1.19.0

Wraps Ezoic Ads SDK 1.19.0, which sends COPPA to Google Mobile Ads, IMA and
Amazon, keeps the device id only while consent allows storage, sends a launch
pageview for apps that initialize after their first screen, and no longer holds
ad requests for 2 s waiting on a pageview id.

- Fixed: after a WebView reload, Capacitor live update, hard navigation, or iOS
  reloading the page after its web process was killed, the previous page's ads
  stayed on screen and kept refreshing, and new ads failed with duplicate ids.
  Each page load now tears down the previous page's ads (Android also does this
  on page start and when the WebView renderer crashes). Ads don't survive a
  reload; recreate them after the page loads.
- Fixed: `EzoicAds.initialize` after a reload rejected with code 1002. It now
  resolves, and calls within one page share a single native initialization (the
  first config wins).
- Fixed (iOS): destroying a banner now destroys the native banner explicitly.

## 1.18.0

Wraps Ezoic Ads SDK 1.18.0. Native ads are now drawn by the native SDKs' shared
template (`EzoicNativeAdTemplateView`), so they look the same here as in Swift,
Kotlin, React Native and Flutter apps and gain an "Ad" attribution badge. New
`adStyle` option on `EzoicNativeAd.create` and a `setStyle(adStyle)` method
restyle the template: background, corner radius, padding, text colors and
sizes, call-to-action colors and radius, media height and the ad badge text
and colors. See "Styling native ads" in the README. The native SDKs also report
an outcome for every rewarded ad load.

## 1.17.0

Wraps Ezoic Ads SDK 1.17.0. Native ads (`EzoicNativeAd`) now register their
rendered view with the native SDK, so they are reported as viewed (at least half
on screen for one continuous second); no app changes needed. Ad reporting is
more complete: viewability for every format (interstitial and rewarded at
display), an outcome for every demand attempt including no-fills, Amazon fills,
and the floor that filled. Full-screen ads and returning from the background no
longer count as new pageviews. Known limitation: a `trackPageview` label for the
launch screen that arrives more than ~1 s after `initialize` completes (outside
a consent prompt) records a second launch pageview; label the launch screen
before `initialize` or as soon as it completes. No plugin API changes.

## 1.16.0

Wraps Ezoic Ads SDK 1.16.0. `EzoicBannerAd.create` adds optional
`refreshIntervalSeconds` (0 = off, minimum 30) and `refreshMaxCount` (0 = no
limit, maximum 100); leave them out to follow the Ezoic server setting. Banner
refresh is off unless the server or the app turns it on. Ad loading timeouts,
retry limits and full-screen ad expiry can now be tuned from Ezoic's servers,
within safe limits; without server settings the behavior matches 1.15.0.
Invalid-request and missing-app-id errors now stop a load instead of retrying.

Fix: the banner `size` option was ignored on Android and iOS (the native side
expected an array while the plugin sends a string), so every banner loaded the
adaptive size. `size` is now honored.

## 1.15.0

Wraps Ezoic Ads SDK 1.15.0. Google Mobile Ads moves to 25.2.0 on Android and
13.x on iOS (Google Mobile Ads 22.x for Android is past Google's sunset date).
iOS builds need Xcode 26.2 or later. The plugin's default Kotlin version moves
to 2.1.21, the minimum for Google Mobile Ads 25.2.0; apps that set
`kotlin_version` in their root `build.gradle` must use 2.1 or later.
Header-bidding targeting is attached only when the bid clears the floor of each
waterfall step. No plugin API changes.

## 1.13.2

Wraps Ezoic Ads SDK 1.13.2. Header-bidding requests now identify Google Mobile
Ads and its runtime version as the display manager (OpenRTB
`imp.displaymanager` / `imp.displaymanagerver`). No plugin API changes.

## 1.13.1

Initial release, wrapping Ezoic Ads SDK 1.13.1 for iOS and Android. (1.13.0
was never published; the first npm release is 1.13.1 so the plugin and the
native SDKs share a version.)

- `EzoicAds` facade: `initialize`, `trackPageview`, `setSubjectToCOPPA`,
  `setGDPRConsent`, `setGPPConsent`, `presentConsentIfRequired`,
  `presentConsentSettings`, `isConsentRequired`, `resetConsent`.
- Built-in CMP: `autoPresentConsent` (default `true`) shows the consent
  dialog once after a successful `initialize`.
- `EzoicBannerAd`, `EzoicOutstreamAd` and `EzoicNativeAd`: native views
  overlaid on the WebView with `top` / `bottom` / `inline` placements, or
  pinned to a DOM element with `attachTo(element)`.
- `EzoicRewardedAd` and `EzoicInterstitialAd`: single-use full-screen ads
  with a `show()` promise that settles on dismiss.
- `EzoicInstreamAd`: VAST ad tag URLs for in-app video players, with
  waterfall fallback via `getNextAdTagUrl()` and `reportImpression()`.
- `EzoicErrorCode.consentRequired` (`5001`) and `getEzoicErrorCode(error)`.
- Web: every method is a safe no-op (ads are iOS/Android only).
