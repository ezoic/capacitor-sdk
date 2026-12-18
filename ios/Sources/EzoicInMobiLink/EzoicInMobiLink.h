// Links Google's InMobi mediation adapter into the app (CocoaPods only; see
// EzoicInMobiLink.c). Swift Package Manager builds never see this directory:
// the dist package's `EzoicAdsSDK` product links the adapter itself.
#ifndef EZOIC_INMOBI_LINK_H
#define EZOIC_INMOBI_LINK_H

/// Not API: called by the plugin only so the linker keeps Google's InMobi
/// adapter. Returns the adapter's class.
const void *ezoic_capacitor_inmobi_adapter_class(void);

#endif
