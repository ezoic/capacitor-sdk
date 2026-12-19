#!/usr/bin/env bash
# Builds example-app with the packed plugin(s), the way publishers install them
# from npm, and checks that the native CMP and Google's Meta Audience Network
# adapter are linked exactly once (or not at all when the app removed them),
# and that Google's InMobi adapter is linked once in every ads build.
#
#   scripts/build-example-app.sh <ads|ads-without-cmp|ads-without-meta|cmp|both> <android|ios-spm|ios-pods> [workdir]
#
# ads              @ezoic/capacitor-sdk alone
# ads-without-cmp  @ezoic/capacitor-sdk alone, the built-in CMP removed with the
#                  documented Gradle exclude in android/app/build.gradle,
#                  also built minified (R8) (Android only: on iOS the plugin
#                  always links the CMP)
# ads-without-meta @ezoic/capacitor-sdk alone, Meta Audience Network left out:
#                  on Android the documented Gradle exclude in
#                  android/app/build.gradle, also built minified (R8); on
#                  iOS `"ezoic": { "includeMeta": false }` in the app's
#                  package.json (CocoaPods only: the SPM product always
#                  includes Meta)
# cmp              @ezoic/capacitor-cmp-sdk alone
# both             both packages (EzoicAds owns the CMP; one copy of each
#                  native library)
#
# Packing runs each package's prepack, which needs the pinned iOS frameworks
# (see scripts/fetch-ios-sdk.js; EZOIC_IOS_SDK_ZIP_DIR for unreleased builds).
#
# EZOIC_EXAMPLE_HOOK=<executable>, if set, runs after `cap add` and before the
# build, with the app directory and the platform as arguments, e.g. to point
# the generated app at unreleased native builds.
set -euo pipefail

usage() {
  echo "usage: $0 <ads|ads-without-cmp|ads-without-meta|cmp|both> <android|ios-spm|ios-pods> [workdir]" >&2
  exit 2
}

[ $# -ge 2 ] || usage
CASE=$1
PLATFORM=$2
case "$CASE" in ads | ads-without-cmp | ads-without-meta | cmp | both) ;; *) usage ;; esac
case "$PLATFORM" in android | ios-spm | ios-pods) ;; *) usage ;; esac
if [ "$CASE" = ads-without-cmp ] && [ "$PLATFORM" != android ]; then
  echo "error: ads-without-cmp is Android only (the iOS plugin always links the CMP; apps set cmpEnabled: false)" >&2
  exit 2
fi
if [ "$CASE" = ads-without-meta ] && [ "$PLATFORM" = ios-spm ]; then
  echo "error: ads-without-meta is Android or ios-pods only (the plugin's Package.swift always uses the dist EzoicAdsSDK product, which includes Meta)" >&2
  exit 2
fi

REPO=$(cd "$(dirname "$0")/.." && pwd)
WORK=${3:-$(mktemp -d)}
mkdir -p "$WORK"
WORK=$(cd "$WORK" && pwd)
APP="$WORK/app"
PACKS="$WORK/packs"
rm -rf "$APP" "$PACKS"
mkdir -p "$PACKS"

# Google's sample app IDs, so the app can launch with the ads SDK.
GAM_APP_ID_IOS='ca-app-pub-3940256099942544~1458002511'
GAM_APP_ID_ANDROID='ca-app-pub-3940256099942544~3347511713'

log() { echo "==> $*"; }

pack() {
  local dir=$1
  (cd "$dir" && npm run build --silent && npm pack --silent --pack-destination "$PACKS" | tail -1)
}

TARBALLS=()
if [ "$CASE" != cmp ]; then
  log "Packing @ezoic/capacitor-sdk"
  TARBALLS+=("$PACKS/$(pack "$REPO")")
fi
if [ "$CASE" = cmp ] || [ "$CASE" = both ]; then
  log "Packing @ezoic/capacitor-cmp-sdk"
  TARBALLS+=("$PACKS/$(pack "$REPO/cmp")")
fi

log "Creating the app in $APP"
mkdir -p "$APP"
cp -R "$REPO/example-app/." "$APP/"
cd "$APP"
npm install --no-audit --no-fund --silent
npm install --no-audit --no-fund --silent "${TARBALLS[@]}"

if [ "$CASE" = ads-without-meta ] && [ "$PLATFORM" = ios-pods ]; then
  log "Leaving Meta out (\"ezoic\": { \"includeMeta\": false } in package.json)"
  # The step the README documents under "Meta Audience Network". The podspec
  # reads it at `pod install` (run by `cap add` below).
  node -e '
    const fs = require("fs");
    const pkg = JSON.parse(fs.readFileSync("package.json", "utf8"));
    pkg.ezoic = { ...(pkg.ezoic || {}), includeMeta: false };
    fs.writeFileSync("package.json", JSON.stringify(pkg, null, 2) + "\n");
  '
fi

case "$PLATFORM" in
  android) npx cap add android ;;
  ios-spm) npx cap add ios --packagemanager SPM ;;
  ios-pods) npx cap add ios --packagemanager CocoaPods ;;
esac

if [ "$CASE" != cmp ]; then
  if [ "$PLATFORM" = android ]; then
    GAM_APP_ID_ANDROID=$GAM_APP_ID_ANDROID perl -0pi -e \
      's#</application>#    <meta-data android:name="com.google.android.gms.ads.APPLICATION_ID" android:value="$ENV{GAM_APP_ID_ANDROID}" />\n    </application>#' \
      android/app/src/main/AndroidManifest.xml
  else
    /usr/libexec/PlistBuddy -c "Add :GADApplicationIdentifier string $GAM_APP_ID_IOS" ios/App/App/Info.plist
  fi
fi

if [ "$CASE" = ads-without-cmp ]; then
  log "Removing the built-in CMP (Gradle exclude in android/app/build.gradle)"
  # The step the README documents under "Using your own CMP".
  cat >>android/app/build.gradle <<'GRADLE'

// Remove the built-in Ezoic CMP (this app uses another CMP; cmpEnabled: false).
configurations.all {
    exclude group: 'com.ezoic.sdk', module: 'ezoic-cmp-sdk'
}
GRADLE
fi

if [ "$CASE" = ads-without-meta ] && [ "$PLATFORM" = android ]; then
  log "Leaving Meta out (Gradle exclude in android/app/build.gradle)"
  # The step the README documents under "Meta Audience Network".
  cat >>android/app/build.gradle <<'GRADLE'

// Leave Meta Audience Network out (Google's Meta adapter and Meta's SDK).
configurations.all {
    exclude group: 'com.google.ads.mediation', module: 'facebook'
}
GRADLE
fi

if [ -n "${EZOIC_EXAMPLE_HOOK:-}" ]; then
  log "Running $EZOIC_EXAMPLE_HOOK"
  "$EZOIC_EXAMPLE_HOOK" "$APP" "$PLATFORM"
fi

# Counts the classes / Swift types defined in the build output for
# `ConsentOutcome` (consent core, used by both plugins, so never
# dead-stripped), `EzoicAds` and the built-in CMP (Android: the `EzoicCmp`
# class; iOS: the provider class the ads SDK looks up by name,
# `EZBuiltInCmpProvider`). Two copies of a native SDK would define its types
# twice; a CMP missing from a default build fails silently at runtime
# (`isBuiltInCmpIncluded` false), so it is checked here. So is Google's Meta
# adapter (Android `FacebookMediationAdapter`, iOS
# `GADMediationAdapterFacebook`), which Google Mobile Ads also creates by
# class name only: a default ads build must link it, `ads-without-meta` must
# not. Google's InMobi adapter (Android `InMobiMediationAdapter`, iOS
# `GADMediationAdapterInMobi`) has no opt-out: every ads build must link it,
# and on iOS embed InMobi's SDK, a dynamic framework.
if [ "$PLATFORM" = android ]; then
  log "Building (assembleDebug)"
  (cd android && ./gradlew --no-daemon assembleDebug)
  apk=android/app/build/outputs/apk/debug/app-debug.apk
  build_tools=$(ls -d "${ANDROID_HOME:?ANDROID_HOME must be set}"/build-tools/* | sort -V | tail -1)
  dex_dir="$WORK/dex"
  rm -rf "$dex_dir" && mkdir -p "$dex_dir"
  unzip -q -o "$apk" 'classes*.dex' -d "$dex_dir"
  "$build_tools/dexdump" "$dex_dir"/classes*.dex 2>/dev/null | grep "Class descriptor  : " >"$WORK/classes.txt" || true
  count_class() { grep -c "Class descriptor  : 'L$1;'" "$WORK/classes.txt" || true; }
  copies=$(count_class com/ezoic/ads/sdk/privacy/cmp/ConsentOutcome)
  ads=$(count_class com/ezoic/ads/sdk/core/EzoicAds)
  cmp_linked=$(count_class com/ezoic/ads/sdk/privacy/cmp/EzoicCmp)
  meta_linked=$(count_class com/google/ads/mediation/facebook/FacebookMediationAdapter)
  inmobi_linked=$(count_class com/google/ads/mediation/inmobi/InMobiMediationAdapter)
else
  derived="$WORK/DerivedData"
  if [ "$PLATFORM" = ios-pods ]; then
    container=(-workspace ios/App/App.xcworkspace)
  else
    container=(-project ios/App/App.xcodeproj)
  fi
  log "Building (iOS Simulator)"
  xcodebuild build "${container[@]}" -scheme App -configuration Debug \
    -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
    -derivedDataPath "$derived" -skipPackagePluginValidation \
    COMPILER_INDEX_STORE_ENABLE=NO CODE_SIGNING_ALLOWED=NO -quiet
  app_bundle="$derived/Build/Products/Debug-iphonesimulator/App.app"
  binaries=("$app_bundle/App")
  [ -f "$app_bundle/App.debug.dylib" ] && binaries+=("$app_bundle/App.debug.dylib")
  count_type() {
    for binary in "${binaries[@]}"; do nm -U "$binary"; done | awk '{print $3}' |
      xcrun swift-demangle | grep -c "^nominal type descriptor for $1\$" || true
  }
  copies=$(count_type 'EzoicConsentCoreBinary.ConsentOutcome')
  ads=$(count_type 'EzoicAdsSDKBinary.EzoicAds')
  cmp_linked=$(for binary in "${binaries[@]}"; do nm -U "$binary"; done |
    grep -c ' _OBJC_CLASS_\$_EZBuiltInCmpProvider$' || true)
  meta_linked=$(for binary in "${binaries[@]}"; do nm -U "$binary"; done |
    grep -c ' _OBJC_CLASS_\$_GADMediationAdapterFacebook$' || true)
  inmobi_linked=$(for binary in "${binaries[@]}"; do nm -U "$binary"; done |
    grep -c ' _OBJC_CLASS_\$_GADMediationAdapterInMobi$' || true)
  if [ "$CASE" != cmp ] && [ ! -f "$app_bundle/Frameworks/InMobiSDK.framework/InMobiSDK" ]; then
    echo "error: InMobiSDK.framework (dynamic) is not embedded in the app bundle" >&2
    exit 1
  fi
  # The Ezoic frameworks are static and linked into the app binary. (Xcode
  # embeds an inert stub for an SPM static binary target; nothing loads it.)
  if otool -L "${binaries[@]}" | grep -q 'Ezoic.*SDKBinary'; then
    echo "error: the app loads an Ezoic framework dynamically" >&2
    exit 1
  fi
  # Each Ezoic framework's privacy manifest (native 1.28.0+) must reach the app
  # bundle, or Xcode's privacy report leaves it out. SPM embeds the static
  # binary framework (manifest at its root); the pods ship it in an
  # Ezoic*Resources.bundle.
  manifests=(ConsentCore CmpSDK)
  [ "$CASE" != cmp ] && manifests+=(AdsSDK)
  for name in "${manifests[@]}"; do
    found=$(find "$app_bundle" -path "*/Ezoic${name}*/PrivacyInfo.xcprivacy" | wc -l | tr -d ' ')
    echo "Ezoic${name} privacy manifests in the app: $found"
    if [ "$found" -lt 1 ]; then
      echo "error: the Ezoic${name} privacy manifest is not in the app bundle" >&2
      exit 1
    fi
  done
fi

expected_ads=1
[ "$CASE" = cmp ] && expected_ads=0
expected_cmp=1
[ "$CASE" = ads-without-cmp ] && expected_cmp=0
expected_meta=1
[ "$CASE" = cmp ] || [ "$CASE" = ads-without-meta ] && expected_meta=0
expected_inmobi=$expected_ads
echo "ConsentOutcome definitions: $copies (expected 1); EzoicAds definitions: $ads (expected $expected_ads);" \
  "built-in CMP definitions: $cmp_linked (expected $expected_cmp);" \
  "Meta adapter definitions: $meta_linked (expected $expected_meta);" \
  "InMobi adapter definitions: $inmobi_linked (expected $expected_inmobi)"
if [ "$copies" != 1 ] || [ "$ads" != "$expected_ads" ]; then
  echo "error: unexpected number of native SDK copies" >&2
  exit 1
fi
if [ "$cmp_linked" != "$expected_cmp" ]; then
  if [ "$expected_cmp" = 0 ]; then
    echo "error: the built-in CMP is still in the app after the Gradle exclude" >&2
  else
    echo "error: the built-in CMP is not linked (EzoicAds.isBuiltInCmpIncluded would be false)" >&2
  fi
  exit 1
fi
if [ "$meta_linked" != "$expected_meta" ]; then
  if [ "$expected_meta" = 0 ]; then
    echo "error: Google's Meta adapter is in the app although Meta was left out" >&2
  else
    echo "error: Google's Meta adapter is not linked (Meta could never bid)" >&2
  fi
  exit 1
fi
if [ "$inmobi_linked" != "$expected_inmobi" ]; then
  echo "error: Google's InMobi adapter definitions: $inmobi_linked, expected $expected_inmobi" >&2
  exit 1
fi
if [ "$CASE" = ads-without-cmp ] || { [ "$CASE" = ads-without-meta ] && [ "$PLATFORM" = android ]; }; then
  # R8 must shrink the app without the CMP (or Meta) and without extra keep /
  # dontwarn rules: nothing in the ads SDK or this plugin may reference a
  # CMP-only (or Meta-only) class (R8 fails on missing classes).
  log "Building (assembleRelease, minified)"
  printf '\nandroid { buildTypes { release { minifyEnabled true } } }\n' >>android/app/build.gradle
  (cd android && ./gradlew --no-daemon assembleRelease)
fi
log "OK: $CASE on $PLATFORM ($WORK)"
