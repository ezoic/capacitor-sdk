# Example app

A minimal Capacitor app for `@ezoic/capacitor-sdk` and
`@ezoic/capacitor-cmp-sdk`. The page (`www/index.html`) calls the raw
`EzoicAds` / `EzoicCmp` plugins, so it needs no bundler and works with either
package installed, or both.

Native projects aren't checked in. `scripts/build-example-app.sh` generates
them. It packs the package(s) the way npm would, installs them into a copy of
this app, adds the platform and builds it:

```sh
scripts/build-example-app.sh ads android    # @ezoic/capacitor-sdk alone
scripts/build-example-app.sh cmp ios-spm    # @ezoic/capacitor-cmp-sdk alone
scripts/build-example-app.sh both ios-pods  # both together
scripts/build-example-app.sh ads-without-cmp android  # CMP removed (Gradle exclude)
scripts/build-example-app.sh ads-without-meta ios-pods  # Meta left out (includeMeta: false)
```

The build output must define the native consent types and the built-in CMP
exactly once (and the ads SDK once unless the case is `cmp`); the script fails
otherwise. `ads-without-cmp` (Android only) adds the README's Gradle exclude
and must contain no CMP class; it also builds a minified (R8) release. Every
ads build must also link Google's Meta adapter once (iOS:
`_OBJC_CLASS_$_GADMediationAdapterFacebook` in `nm`). `ads-without-meta`
(Android and `ios-pods`) leaves Meta out the way the README documents (the
Gradle exclude, or `"ezoic": { "includeMeta": false }` in the app's
`package.json`) and must contain no adapter; on Android it also builds a
minified release. Every ads build must also link Google's InMobi adapter once
(iOS: `_OBJC_CLASS_$_GADMediationAdapterInMobi` in `nm`, and the dynamic
`InMobiSDK.framework` embedded in the app); there is no case without it. CI
runs every case on every platform it supports. The page
logs `isBuiltInCmpIncluded` (`[EzoicExample] isBuiltInCmpIncluded=…` in the
native console).

To run an app after a build, open the generated project from the work
directory the script prints: `app/android` in Android Studio, or
`app/ios/App` in Xcode. On Android, `npx cap run android` from `app/` also
works. The app uses Google's sample Ad Manager app ID.
