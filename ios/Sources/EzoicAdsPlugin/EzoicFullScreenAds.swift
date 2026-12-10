import Foundation
import UIKit
import Capacitor
#if canImport(EzoicAdsSDK)
import EzoicAdsSDK
#else
import EzoicAdsSDKBinary
#endif

/// Rewarded and interstitial ads are keyed by a per-instance id generated in
/// JS (`ezoic-<page>-rewarded-<n>`), not by ad unit, so two ads loaded for the
/// same unit are independent; every event carries that `id` (plus the
/// `adUnitIdentifier`) and JS routes it to the matching instance. Instream ads
/// stay keyed by ad unit. A loaded ad waits in a dictionary until `show`,
/// whose call is settled from the delegate (dismiss = resolve,
/// failed-to-present = reject). Every method runs on the main thread (the
/// plugin dispatches there); the native SDK delivers delegate callbacks on
/// main as well.
final class EzoicFullScreenAdManager: NSObject {
  private final class PendingRewardShow {
    let call: CAPPluginCall
    var reward: EzoicReward?
    var settled = false
    init(call: CAPPluginCall) { self.call = call }
  }

  private final class PendingCall {
    let call: CAPPluginCall
    var settled = false
    init(call: CAPPluginCall) { self.call = call }
  }

  private let emitRewarded: ([String: Any]) -> Void
  private let emitInterstitial: ([String: Any]) -> Void

  /// Identity token for one in-flight load; a load whose token was dropped
  /// (destroy / reset) discards its ad on completion.
  private final class LoadToken {}

  private var rewardedAds: [String: EzoicRewardedAd] = [:]
  private var pendingRewardShows: [String: PendingRewardShow] = [:]
  private var loadingRewarded: [String: LoadToken] = [:]

  private var interstitialAds: [String: EzoicInterstitialAd] = [:]
  private var pendingInterstitialShows: [String: PendingCall] = [:]
  private var loadingInterstitial: [String: LoadToken] = [:]

  /// Instream is multi-use and NOT auto-destroying, so each controller is
  /// retained across load cycles until `destroyInstream` or teardown.
  private var instreamAds: [Int: EzoicInstreamAd] = [:]

  /// In-flight instream loads. Doubles as the duplicate-load guard: the
  /// native `load` is a SILENT no-op while already loading, so an overlapping
  /// load must be rejected here or its call hangs forever.
  private var pendingInstreamLoads: [Int: PendingCall] = [:]

  init(emitRewarded: @escaping ([String: Any]) -> Void, emitInterstitial: @escaping ([String: Any]) -> Void) {
    self.emitRewarded = emitRewarded
    self.emitInterstitial = emitInterstitial
  }

  // MARK: - Rewarded

  func loadRewarded(id: String, rawAdUnit: String, call: CAPPluginCall) {
    guard let adUnit = Int(rawAdUnit), adUnit > 0 else {
      call.rejectPlugin("Invalid adUnitIdentifier: \(rawAdUnit)")
      return
    }
    if rewardedAds[id] != nil || loadingRewarded[id] != nil {
      call.rejectPlugin("Rewarded ad \(id) is already loaded or loading")
      return
    }
    let token = LoadToken()
    loadingRewarded[id] = token
    EzoicRewardedAd.load(adUnitIdentifier: adUnit) { [weak self] result in
      guard let self = self else { return }
      // Destroyed or reset while loading: release the ad and fail the call.
      guard self.loadingRewarded[id] === token else {
        if case .success(let ad) = result { ad.destroy() }
        call.rejectPlugin("Rewarded ad \(id) was destroyed while loading")
        return
      }
      self.loadingRewarded.removeValue(forKey: id)
      switch result {
      case .success(let ad):
        ad.delegate = self
        self.rewardedAds[id] = ad
        call.resolve()
      case .failure(let error):
        call.rejectEzoic(error, fallback: "Rewarded ad failed to load")
      }
    }
  }

  func showRewarded(id: String, rewardName: String?, call: CAPPluginCall) {
    guard let ad = rewardedAds[id] else {
      call.rejectPlugin("Rewarded ad \(id) is not loaded")
      return
    }
    if pendingRewardShows[id] != nil {
      call.rejectPlugin("A show is already in progress for rewarded ad \(id)")
      return
    }
    let pending = PendingRewardShow(call: call)
    pendingRewardShows[id] = pending
    // Presenting from nil lets GMA use the application's top view controller.
    ad.show(from: nil, rewardName: rewardName) { reward in
      pending.reward = reward
    }
  }

  /// Releases a loaded-but-unshown rewarded ad, or abandons an in-flight load.
  func destroyRewarded(id: String) {
    loadingRewarded.removeValue(forKey: id)
    guard pendingRewardShows[id] == nil else { return }
    if let ad = rewardedAds.removeValue(forKey: id) {
      ad.delegate = nil
      ad.destroy()
    }
  }

  private func instanceId(of ad: EzoicRewardedAd) -> String? {
    rewardedAds.first(where: { $0.value === ad })?.key
  }

  private func emitRewardedEvent(_ id: String, _ ad: EzoicRewardedAd, _ type: String, _ extra: [String: Any] = [:]) {
    var body: [String: Any] = ["id": id, "adUnitIdentifier": String(ad.adUnitIdentifier), "type": type]
    for (key, value) in extra { body[key] = value }
    emitRewarded(body)
  }

  // MARK: - Interstitial

  func loadInterstitial(id: String, rawAdUnit: String, call: CAPPluginCall) {
    guard let adUnit = Int(rawAdUnit), adUnit > 0 else {
      call.rejectPlugin("Invalid adUnitIdentifier: \(rawAdUnit)")
      return
    }
    if interstitialAds[id] != nil || loadingInterstitial[id] != nil {
      call.rejectPlugin("Interstitial ad \(id) is already loaded or loading")
      return
    }
    let token = LoadToken()
    loadingInterstitial[id] = token
    EzoicInterstitialAd.load(adUnitIdentifier: adUnit) { [weak self] result in
      guard let self = self else { return }
      guard self.loadingInterstitial[id] === token else {
        if case .success(let ad) = result { ad.destroy() }
        call.rejectPlugin("Interstitial ad \(id) was destroyed while loading")
        return
      }
      self.loadingInterstitial.removeValue(forKey: id)
      switch result {
      case .success(let ad):
        ad.delegate = self
        self.interstitialAds[id] = ad
        call.resolve()
      case .failure(let error):
        call.rejectEzoic(error, fallback: "Interstitial ad failed to load")
      }
    }
  }

  func showInterstitial(id: String, call: CAPPluginCall) {
    guard let ad = interstitialAds[id] else {
      call.rejectPlugin("Interstitial ad \(id) is not loaded")
      return
    }
    if pendingInterstitialShows[id] != nil {
      call.rejectPlugin("A show is already in progress for interstitial ad \(id)")
      return
    }
    pendingInterstitialShows[id] = PendingCall(call: call)
    ad.show(from: nil)
  }

  /// Releases a loaded-but-unshown interstitial, or abandons an in-flight load.
  func destroyInterstitial(id: String) {
    loadingInterstitial.removeValue(forKey: id)
    guard pendingInterstitialShows[id] == nil else { return }
    if let ad = interstitialAds.removeValue(forKey: id) {
      ad.delegate = nil
      ad.destroy()
    }
  }

  private func instanceId(of ad: EzoicInterstitialAd) -> String? {
    interstitialAds.first(where: { $0.value === ad })?.key
  }

  private func emitInterstitialEvent(_ id: String, _ ad: EzoicInterstitialAd, _ type: String, _ extra: [String: Any] = [:]) {
    var body: [String: Any] = ["id": id, "adUnitIdentifier": String(ad.adUnitIdentifier), "type": type]
    for (key, value) in extra { body[key] = value }
    emitInterstitial(body)
  }

  // MARK: - Instream

  func loadInstream(_ id: Int, contentUrl: String?, call: CAPPluginCall) {
    if pendingInstreamLoads[id] != nil {
      call.rejectPlugin("An instream ad is already loading for ad unit \(id)")
      return
    }
    // Create-or-reuse: a repeat load on the same id reuses the existing native
    // controller (preserving its tag state).
    let ad: EzoicInstreamAd
    if let existing = instreamAds[id] {
      ad = existing
    } else {
      ad = EzoicInstreamAd(adUnitId: id)
      instreamAds[id] = ad
    }
    // Register the pending holder BEFORE calling load: early validation
    // failures deliver the delegate callback synchronously.
    pendingInstreamLoads[id] = PendingCall(call: call)
    ad.load(contentUrl: contentUrl, delegate: self)
  }

  /// The next waterfall tag, or nil when exhausted / before a load / after destroy.
  func instreamNextAdTagUrl(_ id: Int) -> String? {
    return instreamAds[id]?.getNextAdTagUrl()
  }

  func reportInstreamImpression(_ id: Int, revenueUsd: Double?) {
    instreamAds[id]?.reportImpression(revenueUsd: revenueUsd)
  }

  func destroyInstream(_ id: Int) {
    // Native suppresses load callbacks once destroyed, so settle any pending
    // load's call here first or it hangs forever.
    if let pending = pendingInstreamLoads.removeValue(forKey: id), !pending.settled {
      pending.settled = true
      pending.call.rejectPlugin("Instream ad was destroyed while loading")
    }
    instreamAds.removeValue(forKey: id)?.destroy()
  }

  // MARK: - Teardown

  func destroyAll() {
    // In-flight loads find their token gone and release the ad on completion.
    loadingRewarded.removeAll()
    loadingInterstitial.removeAll()

    for (_, pending) in pendingRewardShows where !pending.settled {
      pending.settled = true
      pending.call.rejectPlugin("Plugin was destroyed while showing")
    }
    pendingRewardShows.removeAll()
    for (_, ad) in rewardedAds {
      ad.delegate = nil
      ad.destroy()
    }
    rewardedAds.removeAll()

    for (_, pending) in pendingInterstitialShows where !pending.settled {
      pending.settled = true
      pending.call.rejectPlugin("Plugin was destroyed while showing")
    }
    pendingInterstitialShows.removeAll()
    for (_, ad) in interstitialAds {
      ad.delegate = nil
      ad.destroy()
    }
    interstitialAds.removeAll()

    for (_, pending) in pendingInstreamLoads where !pending.settled {
      pending.settled = true
      pending.call.rejectPlugin("Plugin was destroyed while loading")
    }
    pendingInstreamLoads.removeAll()
    for (_, ad) in instreamAds { ad.destroy() }
    instreamAds.removeAll()
  }
}

// MARK: - EzoicRewardedAdDelegate

// Each callback maps the native ad back to its instance id. An ad no longer
// in the dictionary (destroyed) emits nothing.
extension EzoicFullScreenAdManager: EzoicRewardedAdDelegate {
  func rewardedAdDidPresent(_ rewardedAd: EzoicRewardedAd) {
    guard let id = instanceId(of: rewardedAd) else { return }
    emitRewardedEvent(id, rewardedAd, "shown")
  }

  func rewardedAd(_ rewardedAd: EzoicRewardedAd, didFailToPresentWithError error: EzoicError) {
    guard let id = instanceId(of: rewardedAd) else { return }
    emitRewardedEvent(id, rewardedAd, "failedToShow", ["message": error.localizedDescription, "code": error.code])
    rewardedAds.removeValue(forKey: id)
    if let pending = pendingRewardShows.removeValue(forKey: id), !pending.settled {
      pending.settled = true
      pending.call.rejectEzoic(error, fallback: "Rewarded ad failed to show")
    }
  }

  func rewardedAdDidRecordImpression(_ rewardedAd: EzoicRewardedAd) {
    guard let id = instanceId(of: rewardedAd) else { return }
    emitRewardedEvent(id, rewardedAd, "impression")
  }

  func rewardedAdDidRecordClick(_ rewardedAd: EzoicRewardedAd) {
    guard let id = instanceId(of: rewardedAd) else { return }
    emitRewardedEvent(id, rewardedAd, "clicked")
  }

  func rewardedAd(_ rewardedAd: EzoicRewardedAd, userDidEarn reward: EzoicReward) {
    guard let id = instanceId(of: rewardedAd) else { return }
    emitRewardedEvent(id, rewardedAd, "reward", ["rewardType": reward.type, "rewardAmount": reward.amount])
    pendingRewardShows[id]?.reward = reward
  }

  func rewardedAdDidDismiss(_ rewardedAd: EzoicRewardedAd) {
    guard let id = instanceId(of: rewardedAd) else { return }
    emitRewardedEvent(id, rewardedAd, "dismissed")
    rewardedAds.removeValue(forKey: id)
    if let pending = pendingRewardShows.removeValue(forKey: id), !pending.settled {
      pending.settled = true
      let reward = pending.reward
      pending.call.resolve([
        "earned": reward != nil,
        "type": reward?.type ?? "",
        "amount": reward?.amount ?? 0,
      ])
    }
  }
}

// MARK: - EzoicInterstitialAdDelegate

extension EzoicFullScreenAdManager: EzoicInterstitialAdDelegate {
  func interstitialAdDidPresent(_ interstitialAd: EzoicInterstitialAd) {
    guard let id = instanceId(of: interstitialAd) else { return }
    emitInterstitialEvent(id, interstitialAd, "shown")
  }

  func interstitialAd(_ interstitialAd: EzoicInterstitialAd, didFailToPresentWithError error: EzoicError) {
    guard let id = instanceId(of: interstitialAd) else { return }
    emitInterstitialEvent(id, interstitialAd, "failedToShow", ["message": error.localizedDescription, "code": error.code])
    interstitialAds.removeValue(forKey: id)
    if let pending = pendingInterstitialShows.removeValue(forKey: id), !pending.settled {
      pending.settled = true
      pending.call.rejectEzoic(error, fallback: "Interstitial ad failed to show")
    }
  }

  func interstitialAdDidRecordImpression(_ interstitialAd: EzoicInterstitialAd) {
    guard let id = instanceId(of: interstitialAd) else { return }
    emitInterstitialEvent(id, interstitialAd, "impression")
  }

  func interstitialAdDidRecordClick(_ interstitialAd: EzoicInterstitialAd) {
    guard let id = instanceId(of: interstitialAd) else { return }
    emitInterstitialEvent(id, interstitialAd, "clicked")
  }

  func interstitialAdDidDismiss(_ interstitialAd: EzoicInterstitialAd) {
    guard let id = instanceId(of: interstitialAd) else { return }
    emitInterstitialEvent(id, interstitialAd, "dismissed")
    interstitialAds.removeValue(forKey: id)
    if let pending = pendingInterstitialShows.removeValue(forKey: id), !pending.settled {
      pending.settled = true
      pending.call.resolve()
    }
  }
}

// MARK: - EzoicInstreamAdDelegate

extension EzoicFullScreenAdManager: EzoicInstreamAdDelegate {
  // Removal happens only inside the not-yet-settled branch, and only for the
  // controller currently registered for the id, so a stale callback after
  // destroy→reload cannot settle the newer load's call.
  func instreamAd(_ instreamAd: EzoicInstreamAd, didReceiveAdTag adTagUrl: String) {
    let id = instreamAd.adUnitId
    guard instreamAds[id] === instreamAd else { return }
    guard let pending = pendingInstreamLoads[id], !pending.settled else { return }
    pending.settled = true
    pendingInstreamLoads.removeValue(forKey: id)
    pending.call.resolve(["adTagUrl": adTagUrl])
  }

  func instreamAd(_ instreamAd: EzoicInstreamAd, didFailToLoadWithError error: EzoicError) {
    let id = instreamAd.adUnitId
    guard instreamAds[id] === instreamAd else { return }
    guard let pending = pendingInstreamLoads[id], !pending.settled else { return }
    pending.settled = true
    pendingInstreamLoads.removeValue(forKey: id)
    pending.call.rejectEzoic(error, fallback: "Instream ad failed to load")
  }
}

// MARK: - Call helpers

let ezoicPluginErrorCode = "EzoicAds"

extension CAPPluginCall {
  /// Rejects with the plugin's generic code.
  func rejectPlugin(_ message: String) {
    reject(message, ezoicPluginErrorCode)
  }

  /// Rejects with the native error. For an `EzoicError` the numeric SDK code
  /// is exposed both as the string `code` and as `data.code`, which the JS
  /// `getEzoicErrorCode` helper reads (e.g. `5001` = consent required).
  func rejectEzoic(_ error: Error, fallback: String) {
    if let ezoicError = error as? EzoicError {
      let message = ezoicError.localizedDescription.isEmpty ? fallback : ezoicError.localizedDescription
      reject(message, String(ezoicError.code), ezoicError, ["code": ezoicError.code])
      return
    }
    let message = error.localizedDescription.isEmpty ? fallback : error.localizedDescription
    reject(message, ezoicPluginErrorCode, error)
  }
}
