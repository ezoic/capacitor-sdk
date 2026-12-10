// Links Google's Meta Audience Network mediation adapter into the app
// (CocoaPods only).
//
// Google Mobile Ads creates the adapter by its class name
// (`GADMediationAdapterFacebook`) and the `-cocoapods` ads binary never
// references it, so on its own the static linker could leave the adapter and
// Meta's SDK out of the app. This reference makes it link them; the plugin
// reads it in `load()` so this file's object is always linked too.
//
// EZOIC_INCLUDE_META is set by EzoicCapacitorSdk.podspec, which also adds the
// GoogleMobileAdsMediationFacebook pod, unless the app's package.json has
// `"ezoic": { "includeMeta": false }`; then this file compiles to nothing.
// With Swift Package Manager the condition is never set: the dist package's
// `EzoicAdsSDK` product links the adapter itself.
#if EZOIC_INCLUDE_META
import MetaAdapter

/// Not API: referenced only to link Google's Meta adapter. Public, like the
/// CMP reference, so no optimisation can treat it as unused.
public let _ezoicMetaAdapterClass: AnyClass = GADMediationAdapterFacebook.self
#endif
