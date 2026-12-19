// Links Google's InMobi mediation adapter into the app (CocoaPods only).
//
// Google Mobile Ads creates the adapter by its class name
// (`GADMediationAdapterInMobi`) and the `-cocoapods` ads binary never
// references it, so on its own the static linker could leave the adapter and
// InMobi's SDK out of the app. The adapter's headers don't declare the class,
// so Swift can't name it as EzoicMetaLink.swift does for Meta; this C file
// references its symbol instead, and the plugin calls the function below in
// `load()` (under EZOIC_INCLUDE_INMOBI, which EzoicCapacitorSdk.podspec always
// sets) so this file's object is always linked too.
#include "EzoicInMobiLink.h"

extern char ezoic_capacitor_gad_mediation_adapter_inmobi __asm("_OBJC_CLASS_$_GADMediationAdapterInMobi");

const void *ezoic_capacitor_inmobi_adapter_class(void) {
    return &ezoic_capacitor_gad_mediation_adapter_inmobi;
}
