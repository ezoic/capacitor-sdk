# @ezoic/capacitor-sdk

Ezoic Ads SDK for Capacitor (Prebid + Google Ad Manager banner, native, interstitial, rewarded, outstream and instream video ads).

A thin Capacitor plugin over the native Ezoic Ads SDKs for iOS
(`EzoicAdsSDK`, via Swift Package Manager or CocoaPods) and Android
(`com.ezoic.sdk:ezoic-ads-sdk`, via Maven Central). It exposes an imperative
`EzoicAds` API, the `EzoicBannerAd`, `EzoicNativeAd` and `EzoicOutstreamAd`
overlay views, the `EzoicRewardedAd` and `EzoicInterstitialAd` full-screen ads,
and the `EzoicInstreamAd` controller. On the web every call is a safe no-op.

Apps that don't show Ezoic ads but want Ezoic's consent management (TCF in GDPR
regions, US-state privacy) use
[`@ezoic/capacitor-cmp-sdk`](cmp/README.md) instead (not on npm yet: its
README explains how to build and install it from this repository). Use one
package, not both: this one already includes the CMP. If an app does install both, keep them
at the same version: the iOS pod pins the CMP package exactly, so a mismatch
fails `pod install`.

## Changes in 1.35.0

Both platforms use native SDK 1.35.0, which includes the changes of 1.34.0.

- A banner waits to load until it is shown and near the screen. **If your app
  loads a hidden banner and calls `show()` from `onLoad`, set
  `lazyLoadEnabled: false`**, or it never loads. See
  [When a banner loads](#when-a-banner-loads).
- Adaptive and single-size banners also accept smaller standard sizes. Set
  `automaticSizesEnabled: false` to turn that off. See
  [Banner sizes](#banner-sizes).
- Outstream video needs at least 300×169 px. See
  [Outstream video](#outstream-video).
- On iOS, the App Tracking Transparency answer and the US opt-out are separate,
  and without tracking permission the SDK limits the data it uses. See
  [US states](#us-states).
- The SDK starts InMobi itself when Google Mobile Ads hasn't. See
  [InMobi](#inmobi).

## Requirements

- Capacitor 7 or 8.
- iOS 15.0+ and Xcode 26.2+ (required by the native `EzoicAdsSDK` 1.18), Android `minSdk` 24+ and Kotlin 2.2+.
- Google Mobile Ads iOS 13.3 or later (Google's InMobi adapter requires it; from 1.33.1 with SPM, 1.33.2 with CocoaPods).

## Installation

```sh
npm install @ezoic/capacitor-sdk
npx cap sync
```

### iOS

Use Swift Package Manager (SPM). It is the default for new Capacitor 8 iOS
projects (`npx cap add ios`, or `npx cap add ios --packagemanager SPM` on
Capacitor 7), and `npx cap sync` adds the plugin's `Package.swift`, which pulls
in the native `EzoicAdsSDK` from
[ezoic-swift-sdk-dist](https://github.com/ezoic/ezoic-swift-sdk-dist).

To move an existing CocoaPods project to SPM, run
`npx cap spm-migration-assistant` in your project root and finish the manual
Xcode steps in Capacitor's
[Swift Package Manager guide](https://capacitorjs.com/docs/ios/spm#using-our-migration-tool).
A project uses either SPM or CocoaPods for all its plugins, so every Capacitor
plugin in it must support SPM before you migrate.

CocoaPods works too, and gets the same native SDK version as SPM. The native
SDK is no longer published to CocoaPods trunk, so the plugin's pod vendors the
native `EzoicAdsSDKBinary`, `EzoicConsentCoreBinary` and `EzoicCmpSDKBinary`
XCFrameworks, which ship in the npm package. It also declares the pods they need: `PrebidMobile`,
`Google-Mobile-Ads-SDK` and `AmazonPublisherServicesSDK`, plus Google's InMobi
adapter, `GoogleMobileAdsMediationInMobi` (see [InMobi](#inmobi)), and Google's
Meta adapter, `GoogleMobileAdsMediationFacebook` (see
[Meta Audience Network](#meta-audience-network)). With CocoaPods the
native module is `EzoicAdsSDKBinary` (SPM: `EzoicAdsSDK`). The pod declares
`static_framework = true`, so the native SDK links statically without changes
to the `use_frameworks!` line Capacitor puts in your `Podfile`.
`npx cap sync` runs `pod install` for you. If your `Podfile` lists the
`EzoicAdsSDK` pod itself (it never had to), remove it.

Add your Google Ad Manager application ID to `ios/App/App/Info.plist`:

```xml
<key>GADApplicationIdentifier</key>
<string>ca-app-pub-xxxxxxxxxxxxxxxx~yyyyyyyyyy</string>
```

Also add every SKAdNetwork ID in Ezoic's combined list,
[docs.ezoic.com/skadnetworkids.xml](https://docs.ezoic.com/skadnetworkids.xml),
to `SKAdNetworkItems` in the same `Info.plist`. Apple reads these only from the
app's `Info.plist`, and buyers whose ID is missing (Amazon, InMobi, Meta,
Magnite, PubMatic and other non-Google buyers) can't use SKAdNetwork
attribution. From 1.29.0 check that Meta's `v9wttpbfk9.skadnetwork` and
`n38lu8286q.skadnetwork` are there, and InMobi's
`wzmmz9fp6w.skadnetwork`. See
[SKAdNetwork](https://docs.ezoic.com/docs/mobileapps/capacitor/#skadnetwork)
for a command that adds them.

### Android

Add your Google Ad Manager application ID to
`android/app/src/main/AndroidManifest.xml` inside `<application>`:

```xml
<meta-data
    android:name="com.google.android.gms.ads.APPLICATION_ID"
    android:value="ca-app-pub-xxxxxxxxxxxxxxxx~yyyyyyyyyy" />
```

The plugin is written in Kotlin and declares its own Kotlin Gradle plugin, so
no changes to your app's Gradle files are needed. If your app sets its own
Kotlin version (`kotlin_version` in the root `build.gradle`, or the Kotlin
Gradle plugin on the root buildscript classpath), use Kotlin 2.2 or later: the
plugin compiles against Google Mobile Ads 25.5.0, which Kotlin 2.1 can't read.

### Meta Audience Network

From 1.29.0 Meta Audience Network bids in Ezoic's Google Ad Manager auctions
(GAM SDK Bidding) through Google's Meta mediation adapter, on banner,
interstitial, rewarded and native inventory. It is on by default and needs no
Meta account, placement IDs or code in the app: Ezoic maps the placements in
Google Ad Manager, and until those mappings exist the adapter does nothing.
Meta's impressions report as Google Ad Manager impressions.

| Platform | Included by | Size |
| --- | --- | --- |
| Android | `com.ezoic.sdk:ezoic-ads-sdk` 1.35.0 depends on `com.google.ads.mediation:facebook:6.21.0.3` (Meta Audience Network SDK 6.21.0) | about 2.4 MB more in a minified release APK |
| iOS, SPM | the dist package's `EzoicAdsSDK` product: `googleads-mobile-ios-mediation-meta` 6.21.100 (adapter 6.21.1.0) and `FBAudienceNetwork` 6.21.1 | linked statically into the app binary; nothing extra is embedded |
| iOS, CocoaPods | the plugin's pod depends on `GoogleMobileAdsMediationFacebook` exactly 6.21.1.0 (`FBAudienceNetwork` 6.21.1, `Google-Mobile-Ads-SDK ~> 13.0`) | as with SPM |

- **SKAdNetwork (iOS):** Meta's IDs `v9wttpbfk9.skadnetwork` and
  `n38lu8286q.skadnetwork` must be in `SKAdNetworkItems` in
  `ios/App/App/Info.plist`. Both are in
  [docs.ezoic.com/skadnetworkids.xml](https://docs.ezoic.com/skadnetworkids.xml).
  With `debugEnabled`, `initialize` warns when either is missing.
- **COPPA:** `subjectToCOPPA` / `setSubjectToCOPPA(true)` also set Meta's
  mixed-audience flag, so Meta serves no ads to users in the United States.
- **Apps for children under 13:** Meta does not allow its SDK in apps whose
  primary audience is children under 13
  ([Meta's COPPA guidance](https://developers.facebook.com/docs/audience-network/optimization/best-practices/coppa)).
  Such apps must leave Meta out, on both platforms, as below.
- **GDPR:** Meta is not on the IAB Global Vendor List; Google's Additional
  Consent provider 89 covers it. The built-in CMP writes `IABTCF_AddtlConsent`
  for the providers configured for your domain, which must include 89 for
  consented EEA traffic to reach Meta. With your own CMP, make sure it writes
  that key and lists provider 89.

#### Leaving Meta out

- **Android:** exclude Google's Meta adapter in `android/app/build.gradle` (the
  app module, not the root `build.gradle`). The app still builds and minifies
  with no extra ProGuard / R8 rules, and no Meta classes remain.

  ```groovy
  configurations.all {
      exclude group: 'com.google.ads.mediation', module: 'facebook'
  }
  ```

- **iOS with CocoaPods:** add `"includeMeta": false` under `"ezoic"` in your
  app's `package.json` (the one next to `capacitor.config.*`), then run
  `npx cap sync ios` (which runs `pod install`). The plugin's pod then adds no
  Meta pod and compiles no reference to the adapter. Without the key, or with
  `true`, Meta is included.

  ```json
  {
    "ezoic": { "includeMeta": false }
  }
  ```

- **iOS with Swift Package Manager:** not possible. The plugin's
  `Package.swift` depends on the dist package's `EzoicAdsSDK` product, which
  includes Meta, and a plugin's `Package.swift` can't pick a different product
  per app. An app that must leave Meta out on iOS (for example one aimed
  primarily at children under 13) uses CocoaPods with
  `"includeMeta": false`.

Without Meta the SDK works as before and stops reporting Meta as available.

### InMobi

InMobi bids in Ezoic's Google Ad Manager auctions (GAM SDK Bidding) through
Google's InMobi mediation adapter, on both platforms (iOS with SPM from 1.33.1,
iOS with CocoaPods from 1.33.2). As with
Meta, it needs no InMobi account, placement IDs or code in the app: Ezoic maps
the placements in Google Ad Manager, and until those mappings exist the
adapter does nothing. InMobi's impressions report as Google Ad Manager
impressions. It is always included; there is no opt-out.

| Platform | Included by |
| --- | --- |
| Android | `com.ezoic.sdk:ezoic-ads-sdk` depends on `com.google.ads.mediation:inmobi:11.5.0.1` |
| iOS, SPM | the dist package's `EzoicAdsSDK` product: `googleads-mobile-ios-mediation-inmobi` 11.5.0 (adapter 11.5.0.0, InMobi SDK 11.5.0) |
| iOS, CocoaPods | the plugin's pod depends on `GoogleMobileAdsMediationInMobi` exactly 11.5.0.0 (`InMobiSDK` 11.5.0, `Google-Mobile-Ads-SDK ~> 13.3`) |

- **Google Mobile Ads 13.3 or later (iOS):** the adapter requires it. If your
  app pins Google Mobile Ads itself, allow 13.3 or later 13.x.
- **Dynamic framework (iOS):** `InMobiSDK.framework` is dynamic, unlike the
  other ad SDKs here. In a standard Capacitor app Xcode (SPM) or CocoaPods
  embeds it in the app for you. If your host app links the plugin only from a
  framework target (not the app target), also embed `InMobiSDK.framework` in
  the app target, or the app fails to launch.
- **SKAdNetwork (iOS):** InMobi's ID `wzmmz9fp6w.skadnetwork` must be in
  `SKAdNetworkItems` in `ios/App/App/Info.plist`. It is in
  [docs.ezoic.com/skadnetworkids.xml](https://docs.ezoic.com/skadnetworkids.xml).
- The plugin links the adapter itself on both iOS paths; no `-ObjC` linker
  flag is needed.
- **Startup (1.35.0+):** the SDK starts InMobi when Google Mobile Ads hasn't,
  after the consent decision when the built-in CMP is used. With another CMP,
  collect consent before `EzoicAds.initialize`.
- **Your own InMobi account:** if your app already runs the InMobi SDK, let it
  finish starting before `EzoicAds.initialize`; the SDK then leaves it alone.
  InMobi accepts one account per app.

## Usage

```ts
import { EzoicAds, EzoicBannerAd } from '@ezoic/capacitor-sdk';

// Initialize once, early in app startup. In GDPR regions the built-in consent
// dialog is presented automatically once this resolves (see "Privacy & consent").
await EzoicAds.initialize({ domain: 'example.com' });

// Optional privacy signals. The GPP section id depends on the user's state
// ('8' is California); pass the string and ids your CMP produced.
await EzoicAds.setGPPConsent('DBABBg~BVoAAACA.QA', '8');
await EzoicAds.setSubjectToCOPPA(false);

// Label the current screen in reporting (see "Pageview labelling").
const tracked = await EzoicAds.trackPageview('Home');

// A banner anchored to the bottom of the screen. It takes no space until a
// creative fills, and collapses again on no-fill (default).
const banner = await EzoicBannerAd.create({
  adUnitIdentifier: '123456',
  size: '320x50,300x250',
  placement: { position: 'bottom' },
});
banner.setListeners({
  onSizeChange: ({ width, height }) => console.log('size', width, height),
  onLoad: () => console.log('loaded'),
  onError: (e) => console.log('error', e.message, e.code),
  onImpression: () => console.log('impression'),
  onClick: () => console.log('click'),
  onOpen: () => console.log('open'),
  onClose: () => console.log('close'),
});
await banner.load();

// Later, when the screen goes away:
await banner.destroy();
```

`load()` starts the first load; the view then refreshes itself, so call it
once per fill. If the load fails (`onError`, including a no-fill that
collapsed the view), call `load()` again on the same view to retry. `load()`
rejects while a load is in flight or once the view has an ad. The native
`LoadInProgress` error (`EzoicErrorCode.loadInProgress`, 3007), which only says
that a load overlapped one already running, is never delivered to `onError`
and never collapses the view; the running load reports its own result.

`adUnitIdentifier` is a string (or number) coerced to a native integer. `size`
is a `"WxH"` string or comma-separated list (e.g. `"300x250"`,
`"300x250,320x50"`). `collapseOnNoFill` (default `true`) collapses the view to
height 0 when a load fails and nothing is displayed. `onSizeChange` receives
`{ width, height }` in CSS px after a fill, or `{ width: 0, height: 0 }` on
collapse.

#### When a banner loads

From 1.35.0 `load()` waits to request the ad until the view is not hidden and
is within 200 px above or below the screen, with the app in the foreground.
`top` and `bottom` banners load right away; a banner attached to an element
further down the page loads as the user scrolls near it. Until then the load
counts as in flight, so another `load()` rejects.

A banner that stays hidden never loads. If you show it only once it has an ad,
set `lazyLoadEnabled: false`:

```ts
const banner = await EzoicBannerAd.create({ adUnitIdentifier: '123456', lazyLoadEnabled: false });
banner.setListeners({ onLoad: () => banner.show() });
await banner.hide();
await banner.load();
```

#### Banner sizes

With no `size`, or a single one, smaller standard sizes can fill too:
`size: '300x250'` can also show a 300×100 or 300×50 ad. `onSizeChange` reports
the size that filled. Set `automaticSizesEnabled: false` to accept only the size
you asked for. A comma-separated list is always used as given.

On iOS, after a smaller size fills, that banner's refreshes only request sizes
of that height or less, until you create it again.

Sizes wider than the view, or taller than a height you fixed (a placement
`height`, an `inline` frame's height, or an element attached with
`autoHeight: false`), are not requested. If none is left, the load fails with
`onError` code 3002, so give a 300x250 banner at least 300 px of width.

The SDK manages banner refresh automatically. A banner must reach the age
Ezoic sets for the placement (30 seconds by default) and have been at least
half visible for one continuous second. Time off screen or in the background
counts toward age. Refresh only happens while the banner is visible, the app
is in the foreground and no load is pending. The `refreshIntervalSeconds` and
`refreshMaxCount` options are deprecated and ignored.

### How ad views are shown

Capacitor renders your app in a WebView, and native ad views cannot live
inside the DOM. The plugin draws them on a transparent layer **over** the
WebView instead; taps outside an ad fall through to your page. Where a view
goes is its *placement*:

| Placement | |
|---|---|
| `{ position: 'bottom', margin?, width?, height? }` | Anchored to the bottom safe-area edge (above the navigation bar and clear of any display cutout), horizontally centred. Default. |
| `{ position: 'top', margin?, width?, height? }` | Same, anchored to the top (below the status bar). |
| `{ position: 'inline', frame: { x, y, width, height } }` | An exact frame in CSS px relative to the viewport. |

On Android, `top` and `bottom` views stay clear of the system bars and the
display cutout even when the WebView is drawn edge-to-edge (the default from
Android 15); when your app already keeps the WebView inside the bars, no extra
space is added. `margin` is added on top of the safe-area inset.

Banners default to the creative's size; outstream and native views default to
full width and a height of 250 / 300 px. `setPlacement()` moves a view at any
time, and `hide()` / `show()` toggle it (e.g. while a modal is open).

For an ad that belongs *inside* your page, place an empty element where the
ad should appear and call `attachTo(element)`. The view follows the element's
bounding box through scrolling, resizing and layout changes, and — with
`autoHeight` (default) — the element's `height` is set from `onSizeChange`, so
your layout reflows around the filled creative and collapses when there is no
fill:

```ts
const slot = document.getElementById('ad-slot')!; // give it a width in CSS
const banner = await EzoicBannerAd.create({ adUnitIdentifier: '123456', size: '300x250' });
banner.attachTo(slot);
await banner.load();
```

Because the ad is drawn above the page, anything you render over that spot
(modals, drawers, sticky headers) will appear *behind* the ad. Call `hide()`
while such UI is open, or `destroy()` the view when its screen goes away.

### Native ads

`EzoicNativeAd` loads a native ad and renders it in an SDK-built template
(headline, icon, media, body and a call-to-action). It has no `size` option —
size it with the placement `height` / `width` (default 300 px tall, full
width) or with the attached element's box.

```ts
import { EzoicNativeAd } from '@ezoic/capacitor-sdk';

const nativeAd = await EzoicNativeAd.create({ adUnitIdentifier: '123456' });
nativeAd.setListeners({
  onLoad: () => console.log('loaded'),
  onError: (e) => console.log('error', e.message, e.code),
  onImpression: () => console.log('impression'),
  onClick: () => console.log('click'),
  onOpen: () => console.log('open'),
  onClose: () => console.log('close'),
});
nativeAd.attachTo(document.getElementById('native-slot')!);
await nativeAd.load();
```

#### Styling native ads

Pass `adStyle` to restyle the template to match your app, or call
`setStyle(adStyle)` later to restyle it in place without reloading the ad.
Every key is optional; leave one out to keep the default (colors left out
follow the system light/dark theme). Colors are CSS hex strings (`#RGB`,
`#RGBA`, `#RRGGBB` or `#RRGGBBAA`). Sizes are in CSS px.

```ts
const nativeAd = await EzoicNativeAd.create({
  adUnitIdentifier: '123456',
  adStyle: {
    backgroundColor: '#1E1E2E',
    cornerRadius: 16,
    headlineTextColor: '#FFFFFF',
    bodyTextColor: '#CDD6F4',
    callToActionBackgroundColor: '#89B4FA',
    callToActionTextColor: '#1E1E2E',
    callToActionCornerRadius: 22,
    adLabelText: 'Sponsored',
  },
});
await nativeAd.setStyle({ backgroundColor: '#E8F5E9', headlineTextColor: '#1B5E20' });
```

| Key | Default | Notes |
| --- | --- | --- |
| `backgroundColor` | transparent | Card background |
| `cornerRadius` | `0` | Card corners; content is clipped to them |
| `padding` | `8` | Inner padding |
| `headlineTextColor` / `headlineTextSize` | theme / `16` | Headline is bold |
| `advertiserTextColor` / `advertiserTextSize` | theme / `12` | |
| `bodyTextColor` / `bodyTextSize` | theme / `14` | |
| `callToActionBackgroundColor` / `callToActionTextColor` | platform button | |
| `callToActionTextSize` / `callToActionCornerRadius` | `14` / `4` | Radius applies when a background color is set |
| `mediaHeight` | `175` | Minimum `120`, as Google requires for native media |
| `adLabelText` | `"Ad"` | The ad attribution badge; cannot be blank |
| `adLabelTextColor` / `adLabelBackgroundColor` | `#202124` / `#FBBC04` | |

`setStyle` replaces the whole style, so pass every key you want to keep.

### Outstream video

`EzoicOutstreamAd` loads and renders a self-contained outstream video ad. Like
the native ad it has no `size` option — the SDK lays the player out inside the
placement (default 250 px tall, full width) or the attached element's box.
Same `collapseOnNoFill` (default `true`) and `onSizeChange` as the banner.

The player is 16:9 and 300 to 640 px wide, sized to fit the view. With less than
300×169 px the load fails with `onError` code 3002. An attached element may have
no height yet, but any height you give it must be at least 169 px. A load
started while the view is hidden waits until it is shown.

```ts
import { EzoicOutstreamAd } from '@ezoic/capacitor-sdk';

const outstream = await EzoicOutstreamAd.create({
  adUnitIdentifier: '123456',
  placement: { position: 'top', margin: 8 },
});
outstream.setListeners({
  onSizeChange: ({ width, height }) => console.log('size', width, height),
  onLoad: () => console.log('loaded'),
  onError: (e) => console.log('error', e.message, e.code),
});
await outstream.load();
```

### Rewarded ads

```ts
import { EzoicRewardedAd } from '@ezoic/capacitor-sdk';

const ad = await EzoicRewardedAd.load('123456'); // rejects on no fill
ad.setListeners({
  onShown: () => console.log('shown'),
  onUserEarnedReward: (reward) => console.log('reward', reward.type, reward.amount),
  onDismissed: () => console.log('dismissed'),
});
const reward = await ad.show({ rewardName: 'coins' }); // resolves on dismiss
if (reward) grantCoins(reward.amount);
```

A rewarded ad is single-use: `show()` resolves with the earned `EzoicReward`
(or `null` if the user dismissed it early) once the ad closes, and rejects if
it could not be presented. Load a new one for the next show. Each loaded ad
is independent, even for the same ad unit: you can load the next one while
the current one is still waiting to be shown, and each instance only receives
its own events.

From 1.25.0 the native SDKs deprecate the rewarded load method with an ad unit
identifier. This Capacitor plugin still requires the identifier in
`EzoicRewardedAd.load('123456')`; its API has not changed. The native SDKs
ignore that number for rewarded ads, so existing calls continue to work.

### Interstitial ads

```ts
import { EzoicInterstitialAd } from '@ezoic/capacitor-sdk';

const ad = await EzoicInterstitialAd.load('123456');
await ad.show(); // resolves on dismiss, rejects if it could not be presented
```

If an interstitial that Google renders is still in front 20 seconds after it
was shown, the SDK closes it and `show()` resolves as usual; time spent on a
store page, in a browser or in the background doesn't count, and rewarded ads
are never closed this way.

### Instream video

`EzoicInstreamAd` is a view-less controller for instream (pre/mid/post-roll)
video. **The host owns the video player and the Google IMA SDK** — the SDK
renders nothing; its sole deliverable is a GAM VAST ad-tag URL string you feed
to your own IMA `AdsRequest`. A controller is multi-use and prefetchable: it is
not auto-destroyed, so you `load()` it repeatedly and `destroy()` it yourself.

```ts
import { EzoicInstreamAd } from '@ezoic/capacitor-sdk';

const instream = new EzoicInstreamAd('123456');

// Resolve the VAST ad-tag URL and hand it to your IMA player.
const adTagUrl = await instream.load({ contentUrl: playingVideoUrl });
adsLoader.requestAds({ adTagUrl });

// On an IMA ad error, walk down the floor waterfall to the next tag.
const next = await instream.getNextAdTagUrl(); // null once exhausted
if (next) adsLoader.requestAds({ adTagUrl: next });

// On the IMA STARTED event, fire the Ezoic impression pixel.
await instream.reportImpression({ revenueUsd: 0.012 });

// Release the native controller when done.
await instream.destroy();
```

`load()` rejects on no fill, an uninitialized SDK, or an overlapping load
already in flight for this id; it is safe to call again after a previous load
resolves. `contentUrl` and `revenueUsd` are optional.

## Configuration

`EzoicAds.initialize(config)` accepts:

| Field | Default | |
|---|---|---|
| `domain` | (required) | Your Ezoic domain. |
| `autoReadConsent` | `true` | Read `IABTCF_*` / `IABGPP_*` consent keys written by a CMP. |
| `subjectToCOPPA` | `false` | Treat the user as subject to COPPA. |
| `requestATTBeforeAds` | `true` | iOS only: request App Tracking Transparency before the first ad. |
| `debugEnabled` | `false` | Verbose native logging. |
| `testMode` | `false` | Ezoic $0.00 test ads on debug builds / simulators. Disable before release. |
| `autoTrackPageviews` | `true` | Record a pageview automatically on native screen changes. See [Pageview labelling](#pageview-labelling). |
| `cmpEnabled` | `true` | Enable the built-in CMP (TCF in GDPR regions, the US-state notice and settings). Set `false` if you run your own CMP. |
| `autoPresentConsent` | `true` | Present the consent dialog (if required) right after `initialize` resolves. |
| `appPaid` | not sent | Whether your app is a paid app. Sent to bidders as OpenRTB `app.paid`. |

### App content

`EzoicAds.setAppContent({ language, genre })` describes your app's content to
bidders (OpenRTB `app.content`) on every later ad request:

```ts
await EzoicAds.setAppContent({ language: 'en', genre: 'News' });
await EzoicAds.setAppContent(); // clears it
```

`language` is an ISO-639-1 two-letter code. Other values are dropped, with a
warning in the native log. `genre` is free text. A missing or `null` field is
not sent, and calling with neither field clears the content. It replaces any
earlier value and can be called before `initialize`.

### Content URL

Google Ad Manager requests carry a content URL: by default your site's URL
(`https://<domain>/`). When a screen shows content that also has a web page,
pass that page so Google can match ads to it:

```ts
await EzoicAds.setContentUrl('https://example.com/recipes/lemon-cake');
await EzoicAds.setContentUrl(null); // back to your site's URL
```

It stays until the next call, so call it again on each screen that has its
own page. `null`, an empty string or no argument goes back to the default. The
URL must be an absolute http(s) URL of at most 512 characters; anything else is
dropped with a warning in the native log and the default is sent. It can be
called before `initialize`.

## Privacy & consent

### Built-in CMP (GDPR / TCF 2.4 and US states)

The native SDK includes an IAB TCF 2.4 consent management platform (CMP ID
299). It is on by default (`cmpEnabled: true`). It does something only for:

- users in GDPR regions, who get the TCF dialog;
- users in the US states with consumer privacy laws, who get a notice and a
  "Do Not Sell" choice (see [US states](#us-states)).

Elsewhere nothing is shown and ads load as before.

> **If your app already runs another CMP (UMP, OneTrust, …) you _must_ set
> `cmpEnabled: false`.** See [Using your own CMP](#using-your-own-cmp).

**The dialog is presented for you.** Once `initialize` resolves, the plugin
calls `presentConsentIfRequired()` once on your behalf (`autoPresentConsent:
true`). Outside GDPR regions, with `cmpEnabled: false`, when another CMP is
present, when you called `setGDPRConsent` before `initialize`, or with
`autoReadConsent: false`, the native SDK returns `notRequired` and nothing is
shown.

**iOS, App Tracking Transparency denied (1.27.0+).** In GDPR regions, if the user denied
tracking (ATT `denied` or `restricted`), the CMP rejects consent automatically
and shows no dialog: `presentConsentIfRequired()` resolves `decided` with
`rejectAll` (or `alreadyDecided` once stored), `presentConsentSettings()`
resolves `decided` with `rejectAll`, and `isPrivacyOptionsRequired()` resolves
`false`. If the user later allows tracking, the CMP asks again. Android has no
ATT and is unchanged.

In GDPR regions, ad loads wait while the consent dialog is loading or on screen
(at most 5 minutes in total per dialog), and up to 10 seconds while no dialog is
in progress, the dialog is covered, or the app is in the background, then fail
with error code `5001` ([`EzoicErrorCode.consentRequired`](#error-code-5001)).
If native can't show the dialog at all (e.g. network error), it returns
`failed` with the native error code and ads proceed without a TC string
(limited ads). A `failed` outcome with `code: -1` is different: the plugin had
no foreground screen to present from, native was never called, and ads stay
gated (they wait up to 10 seconds, then fail with `5001`).

To control the timing or read the outcome, turn auto-presentation off and call
`presentConsentIfRequired()` yourself, e.g. from your first screen:

```ts
import { EzoicAds } from '@ezoic/capacitor-sdk';

await EzoicAds.initialize({ domain: 'example.com', autoPresentConsent: false });

const outcome = await EzoicAds.presentConsentIfRequired();
switch (outcome.type) {
  case 'decided':
    console.log('User chose', outcome.decision); // 'acceptAll' | 'rejectAll' | 'custom'
    break;
  case 'failed':
    console.log('Consent UI failed', outcome.code, outcome.message);
    break;
  default:
    break; // 'notRequired' | 'alreadyDecided' | 'dismissed' | 'alreadyPresenting'
}
```

`presentConsentIfRequired()` can be called at any time, and repeat calls are
harmless: you get `alreadyPresenting` while a dialog is in flight and
`alreadyDecided` once a valid decision is stored. Re-present whenever
`isConsentRequired()` is `true` and no decision has been made (e.g. after
`dismissed` or `failed`). Called before initialization finishes, it waits for
the init response.

The promise always resolves (never rejects) with an `EzoicConsentOutcome`:

| `type` | When |
|---|---|
| `notRequired` | GDPR doesn't apply, the built-in CMP is disabled or removed, another CMP owns consent, or consent is managed by the app (`setGDPRConsent`, or `autoReadConsent: false`) |
| `alreadyDecided` | A still-valid decision is stored; no dialog shown |
| `decided` | The user chose `decision` (`acceptAll`, `rejectAll` or `custom`); the choice is saved |
| `dismissed` | The dialog closed without a choice; ads stay gated for this session |
| `alreadyPresenting` | A consent dialog is already on screen or being prepared |
| `failed` | The dialog couldn't be shown. `code`/`message` come from the native error: `1001` not initialized, `2001` network, `4001` render, `5002` invalid consent. `code: -1` with `message: 'No foreground Activity'` (on both platforms) is plugin-side: there was no foreground Activity / view controller, native was not called and ads stay gated, so call `presentConsentIfRequired()` again once a screen is showing |

- **`isConsentRequired()`** resolves `true` whenever GDPR applies and the
  built-in CMP is in charge (including after the user has decided), `false`
  otherwise, and `null` until the init request completes or when the server
  sent no consent information.
- **`isPrivacyOptionsRequired()`** resolves `true` when your app should show a
  "Privacy choices" entry point (see below): in a GDPR region or a covered US
  state while the built-in CMP handles consent. It resolves `false` otherwise,
  and `null` until the init request and the US-state configuration have
  loaded.
- **`resetConsent()`** deletes the stored decision so the dialog shows again
  (ads re-gate until the user decides). The US-state choice is forgotten too,
  and the US notice shows again on the next launch.

### US states

In the US states with consumer privacy laws the CMP writes the IAB GPP keys
(`IABGPP_*`) for the user's state, which ad SDKs and bidders read. It shows a
non-blocking notice card at the bottom of the screen once per launch until the
user chooses **Consent** or **Do Not Sell My Information**.

- Ads never wait for the notice; US law is opt-out.
- The user is not opted out until they choose otherwise.
- After an opt-out, Google ad requests are sent with restricted data
  processing.
- There is nothing to call: the native SDK shows the notice by itself.
- `presentConsentIfRequired()` keeps its GDPR meaning and resolves
  `notRequired` in US states.
- The CMP stays out of the way when another CMP already wrote `IABGPP_*` keys,
  when you call `setGPPConsent`, or with `autoReadConsent: false`.
- On iOS (1.35.0+) the App Tracking Transparency answer and the US choice are
  separate: denying tracking doesn't opt the user out, and a US choice doesn't
  allow tracking. An opt-out set by an earlier version stays until the user
  changes it or you call `resetConsent()`.

**iOS without tracking permission (1.35.0+).** While App Tracking Transparency
is denied, restricted or not answered yet, the SDK sends no publisher-provided
ID, uses a temporary device ID, requests non-personalized ads, limits Meta's
data use and skips Amazon. This applies with any CMP.

### Privacy settings button (required)

TCF policy requires users to be able to reopen the dialog and change or
withdraw consent at any time, and US users must be able to opt out. Wire a
"Privacy choices" button to `presentConsentSettings()`. You may hide it when
`isPrivacyOptionsRequired()` resolves `false`. Don't hide it on `null`, which
means "not known yet":

```ts
const button = document.getElementById('privacy-settings')!;
button.hidden = (await EzoicAds.isPrivacyOptionsRequired()) === false;
button.addEventListener('click', () => {
  EzoicAds.presentConsentSettings();
});
```

`presentConsentSettings()` depends on the user's region:

- **GDPR region:** reopens the TCF dialog with the user's stored choices.
- **Covered US state:** opens the US privacy settings. It resolves `decided`
  with `acceptAll` (not opted out) or `rejectAll` (opted out), or `dismissed`
  when closed without saving.
- **Elsewhere,** with `cmpEnabled: false`, or when another CMP is present: it
  resolves `notRequired`.

### Using your own CMP

Set `cmpEnabled: false`. The SDK then reads your CMP's `IABTCF_*` (TCF) and
`IABGPP_*` (GPP) keys exactly as before. The built-in CMP also stays out of the
way automatically if it finds `IABTCF_CmpSdkID` set to another CMP's ID.

```ts
await EzoicAds.initialize({ domain: 'example.com', cmpEnabled: false });
```

You can also take the built-in CMP's code out of the app:

- **Android:** exclude the `ezoic-cmp-sdk` artifact in
  `android/app/build.gradle` (the app module, not the root `build.gradle`).
  Keep `cmpEnabled: false` as well.

  ```groovy
  configurations.all {
      exclude group: 'com.ezoic.sdk', module: 'ezoic-cmp-sdk'
  }
  ```

  The SDK then behaves exactly as with `cmpEnabled: false`. If you leave
  `cmpEnabled` on, `initialize` logs a warning (with `debugEnabled: true`) that
  the CMP isn't included. No ProGuard / R8 rules are needed. Don't add the
  exclude to an app that also uses `@ezoic/capacitor-cmp-sdk`, which needs the
  CMP.
- **iOS:** the CMP stays in the app. The plugin's `Package.swift` (and its
  pod) always link it, so set `cmpEnabled: false` and it stays off.

`EzoicAds.isBuiltInCmpIncluded()` resolves `false` when the CMP was removed and
`true` otherwise (whether or not it is enabled), so you can tell "removed" from
"disabled":

```ts
const included = await EzoicAds.isBuiltInCmpIncluded(); // false after the Android exclude
```

### Manual consent

`setGDPRConsent` and the built-in CMP are mutually exclusive. The override
lasts for the current process only, so **call `setGDPRConsent` before
`initialize` on every launch** (or set `cmpEnabled: false`). Otherwise each cold
start begins with the built-in CMP in charge until your call lands: it can gate
ad loads, show its dialog and write `IABTCF_*` keys.

`setGDPRConsent` writes `IABTCF_gdprApplies` and `IABTCF_TCString`, and
`setGPPConsent` writes `IABGPP_HDR_GppString` and `IABGPP_GppSID`, so other
SDKs that read those keys see your values. The other IAB keys, such as the
per-purpose consents, are left to your CMP.

```ts
await EzoicAds.setGDPRConsent(true, '<IAB TCF consent string>');
await EzoicAds.initialize({ domain: 'example.com', cmpEnabled: false });
```

### Error code 5001

When GDPR applies and the user hasn't decided, ad loads fail after the wait
described above with code `5001`, exported as `EzoicErrorCode.consentRequired`.
Consent is checked when an ad loads, so the code arrives as:

- `code` on the ad views' `onError` (banner, native, outstream);
- `getEzoicErrorCode(error)` on rejected rewarded, interstitial and instream
  `load()` promises (the rejection's `message` is the native one, "User consent
  is required to load ads.").

```ts
import { EzoicAds, EzoicBannerAd, EzoicErrorCode, EzoicRewardedAd, getEzoicErrorCode } from '@ezoic/capacitor-sdk';

const banner = await EzoicBannerAd.create({ adUnitIdentifier: '123456' });
banner.setListeners({
  onError: (e) => {
    if (e.code === EzoicErrorCode.consentRequired) {
      // The user hasn't decided yet; e.g. offer EzoicAds.presentConsentIfRequired().
    }
  },
});

try {
  const ad = await EzoicRewardedAd.load('123456');
  await ad.show();
} catch (e) {
  if (getEzoicErrorCode(e) === EzoicErrorCode.consentRequired) {
    await EzoicAds.presentConsentIfRequired();
  }
}
```

## Pageview labelling

Ezoic reports app traffic per *screen*, the way it reports a site per URL. Apps
have no URLs, so the SDK builds one from a label:
`https://<your domain>/<bundle id>/<screen label>`.

The native SDK tracks pageviews automatically, but it only sees native screens:
in a Capacitor app that is the single host Activity / view controller, so every
route lands in one bucket. Call `trackPageview(screen)` when the user reaches a
screen to give it a name. With a client-side router, do it on every route
change — for example with Vue Router:

```ts
import { EzoicAds } from '@ezoic/capacitor-sdk';

router.afterEach((to) => {
  EzoicAds.trackPageview(String(to.name ?? to.path));
});
```

or with Angular:

```ts
router.events.pipe(filter((e) => e instanceof NavigationEnd)).subscribe((e) => {
  EzoicAds.trackPageview((e as NavigationEnd).urlAfterRedirects);
});
```

Labels are free text: use `/` for hierarchy (`members/profile`), spaces become
`-`, punctuation is dropped, case is kept. The label is also attached to every
ad request on that screen until the next pageview. A labelled pageview takes
precedence over the automatic one for the same navigation, so there is no
double counting. If you label every screen, set `autoTrackPageviews: false` so
pageviews come only from your calls. `trackPageview()` without a label records
an unlabelled pageview.

## API

- `EzoicAds.initialize(config)` → `Promise<void>` (see [Configuration](#configuration))
- `EzoicAds.setGDPRConsent(applies, consentString?)` → `Promise<void>` (call before `initialize`)
- `EzoicAds.setGPPConsent(gppString?, sectionIds?)` → `Promise<void>`
- `EzoicAds.setSubjectToCOPPA(value)` → `Promise<void>`
- `EzoicAds.trackPageview(screen?)` → `Promise<boolean>`
- `EzoicAds.presentConsentIfRequired()` → `Promise<EzoicConsentOutcome>`
- `EzoicAds.presentConsentSettings()` → `Promise<EzoicConsentOutcome>`
- `EzoicAds.isConsentRequired()` → `Promise<boolean | null>`
- `EzoicAds.isPrivacyOptionsRequired()` → `Promise<boolean | null>`
- `EzoicAds.resetConsent()` → `Promise<void>`
- `EzoicAds.isBuiltInCmpIncluded()` → `Promise<boolean>` (see [Using your own CMP](#using-your-own-cmp))
- `EzoicAds.setAppContent({ language?, genre? }?)` → `Promise<void>`
- `EzoicAds.setContentUrl(url?)` → `Promise<void>` (`url`: `string | null`)
- `EzoicErrorCode.consentRequired` = `5001`; `getEzoicErrorCode(error)` → `number | undefined`
- `EzoicBannerAd.create({ adUnitIdentifier, size?, collapseOnNoFill?, lazyLoadEnabled?, automaticSizesEnabled?, placement? })`,
  `EzoicOutstreamAd.create({ adUnitIdentifier, collapseOnNoFill?, placement? })`,
  `EzoicNativeAd.create({ adUnitIdentifier, adStyle?, placement? })` → `Promise<view>`, each with
  - `.setListeners({ onLoad, onError, onImpression, onClick, onOpen, onClose, onSizeChange* })` (*banner / outstream only)
  - `.load()`, `.show()`, `.hide()`, `.setPlacement(placement)`, `.destroy()` → `Promise<void>`
  - `.attachTo(element, { autoHeight? })` → `() => void`, `.detach()`, `.getPlacement()`
  - `.setStyle(adStyle)` → `Promise<void>` (native only)
- `EzoicRewardedAd.load(adUnitIdentifier)` → `Promise<EzoicRewardedAd>`
  - `.setListeners({ onShown, onFailedToShow, onImpression, onClicked, onUserEarnedReward, onDismissed })`
  - `.show({ rewardName? })` → `Promise<EzoicReward | null>`, `.destroy()` → `Promise<void>`
- `EzoicInterstitialAd.load(adUnitIdentifier)` → `Promise<EzoicInterstitialAd>`
  - `.setListeners({ onShown, onFailedToShow, onImpression, onClicked, onDismissed })`
  - `.show()` → `Promise<void>`, `.destroy()` → `Promise<void>`
- `new EzoicInstreamAd(adUnitIdentifier)`
  - `.load({ contentUrl? })` → `Promise<string>` (GAM VAST ad-tag URL)
  - `.getNextAdTagUrl()` → `Promise<string | null>`
  - `.reportImpression({ revenueUsd? })` → `Promise<void>`
  - `.destroy()` → `Promise<void>`

## License

SEE LICENSE IN LICENSE — Copyright (c) 2026 Ezoic Inc. All rights reserved.
