package com.ezoic.capacitor

import android.app.Activity
import android.content.Context
import com.ezoic.ads.sdk.adunits.EzoicInterstitialAd
import com.ezoic.ads.sdk.adunits.EzoicInterstitialAdListener
import com.ezoic.ads.sdk.adunits.EzoicInterstitialAdListenerAdapter
import com.ezoic.ads.sdk.adunits.EzoicReward
import com.ezoic.ads.sdk.adunits.EzoicRewardedAd
import com.ezoic.ads.sdk.adunits.EzoicRewardedAdListener
import com.ezoic.ads.sdk.adunits.EzoicRewardedAdListenerAdapter
import com.ezoic.ads.sdk.core.EzoicError
import com.getcapacitor.JSObject
import com.getcapacitor.PluginCall

/**
 * Rewarded and interstitial ads, keyed by a per-instance id generated in JS
 * (`ezoic-<page>-rewarded-<n>`), not by ad unit: two ads loaded for the same
 * unit are independent, and every event carries the instance `id` (plus the
 * `adUnitIdentifier`) so JS routes it to the right instance. A loaded ad waits
 * in a map until `show`, whose call is settled from the listener (dismiss =
 * resolve, failed-to-show = reject). Every method runs on the main thread
 * (the plugin dispatches there); the native SDK delivers listener callbacks
 * on main as well.
 */
internal class EzoicFullScreenAdManager(
  private val context: Context,
  private val emitRewarded: (JSObject) -> Unit,
  private val emitInterstitial: (JSObject) -> Unit,
) {
  private class RewardShow(val call: PluginCall) {
    var settled = false
    var reward: EzoicReward? = null
  }

  private class InterstitialShow(val call: PluginCall) {
    var settled = false
  }

  /** Identity token for one in-flight load; a load whose token was dropped (destroy / reset) discards its ad. */
  private class LoadToken

  private val rewardedAds = HashMap<String, EzoicRewardedAd>()
  private val pendingRewardShows = HashMap<String, RewardShow>()
  private val loadingRewarded = HashMap<String, LoadToken>()

  private val interstitialAds = HashMap<String, EzoicInterstitialAd>()
  private val pendingInterstitialShows = HashMap<String, InterstitialShow>()
  private val loadingInterstitial = HashMap<String, LoadToken>()

  /** Ad unit of each loaded ad, by instance id (the native ad does not expose it); echoed in events. */
  private val adUnits = HashMap<String, String>()

  // --- rewarded ----------------------------------------------------------

  fun loadRewarded(id: String, rawAdUnit: String, call: PluginCall) {
    val adUnit = rawAdUnit.toIntOrNull()
    if (adUnit == null || adUnit <= 0) {
      call.rejectPlugin("Invalid adUnitIdentifier: $rawAdUnit")
      return
    }
    if (rewardedAds.containsKey(id) || loadingRewarded.containsKey(id)) {
      call.rejectPlugin("Rewarded ad $id is already loaded or loading")
      return
    }
    val token = LoadToken()
    loadingRewarded[id] = token
    EzoicRewardedAd.load(context, adUnit) { result ->
      // Destroyed or reset while loading: the token is gone (or replaced), so
      // the ad belongs to no live instance. Release it and fail the call.
      if (loadingRewarded[id] !== token) {
        result.onSuccess { it.destroy() }
        call.rejectPlugin("Rewarded ad $id was destroyed while loading")
        return@load
      }
      loadingRewarded.remove(id)
      result.onSuccess { ad ->
        ad.listener = rewardedListener(id, rawAdUnit)
        rewardedAds[id] = ad
        adUnits[id] = rawAdUnit
        call.resolve()
      }.onFailure { e -> call.rejectEzoic(e, "Rewarded ad failed to load") }
    }
  }

  fun showRewarded(id: String, rewardName: String?, activity: Activity?, call: PluginCall) {
    val ad = rewardedAds[id]
    if (ad == null) {
      call.rejectPlugin("Rewarded ad $id is not loaded")
      return
    }
    if (pendingRewardShows.containsKey(id)) {
      call.rejectPlugin("A show is already in progress for rewarded ad $id")
      return
    }
    if (activity == null) {
      call.rejectPlugin("No current Activity to present the rewarded ad")
      return
    }
    val show = RewardShow(call)
    pendingRewardShows[id] = show
    ad.listener = rewardedListener(
      id,
      adUnits[id].orEmpty(),
      onDismiss = {
        rewardedAds.remove(id)
        adUnits.remove(id)
        val pending = pendingRewardShows.remove(id)
        if (pending != null && !pending.settled) {
          pending.settled = true
          val reward = pending.reward
          pending.call.resolve(
            JSObject()
              .put("earned", reward != null)
              .put("type", reward?.type ?: "")
              .put("amount", reward?.amount ?: 0),
          )
        }
      },
      onFailedToShow = { error ->
        rewardedAds.remove(id)
        adUnits.remove(id)
        val pending = pendingRewardShows.remove(id)
        if (pending != null && !pending.settled) {
          pending.settled = true
          pending.call.rejectEzoic(error, "Rewarded ad failed to show")
        }
      },
    )
    if (rewardName.isNullOrEmpty()) {
      ad.show(activity) { reward -> show.reward = reward }
    } else {
      ad.show(activity, rewardName) { reward -> show.reward = reward }
    }
  }

  /** Releases a loaded-but-unshown rewarded ad, or abandons an in-flight load. */
  fun destroyRewarded(id: String) {
    loadingRewarded.remove(id)
    if (pendingRewardShows.containsKey(id)) return // showing: the listener will clean up
    adUnits.remove(id)
    rewardedAds.remove(id)?.let {
      it.listener = null
      it.destroy()
    }
  }

  private fun rewardedListener(
    id: String,
    adUnit: String,
    onDismiss: (() -> Unit)? = null,
    onFailedToShow: ((EzoicError) -> Unit)? = null,
  ): EzoicRewardedAdListener = object : EzoicRewardedAdListenerAdapter() {
    override fun onRewardedAdShown(rewardedAd: EzoicRewardedAd) = emitRewardedEvent(id, adUnit, "shown")

    override fun onRewardedAdFailedToShow(rewardedAd: EzoicRewardedAd, error: EzoicError) {
      emitRewardedEvent(id, adUnit, "failedToShow", errorPayload(error.message, error.code))
      onFailedToShow?.invoke(error)
    }

    override fun onRewardedAdImpression(rewardedAd: EzoicRewardedAd) = emitRewardedEvent(id, adUnit, "impression")
    override fun onRewardedAdClicked(rewardedAd: EzoicRewardedAd) = emitRewardedEvent(id, adUnit, "clicked")

    override fun onUserEarnedReward(rewardedAd: EzoicRewardedAd, reward: EzoicReward) {
      emitRewardedEvent(id, adUnit, "reward", JSObject().put("rewardType", reward.type).put("rewardAmount", reward.amount))
    }

    override fun onRewardedAdDismissed(rewardedAd: EzoicRewardedAd) {
      emitRewardedEvent(id, adUnit, "dismissed")
      onDismiss?.invoke()
    }
  }

  private fun emitRewardedEvent(id: String, adUnit: String, type: String, extra: JSObject? = null) {
    emitRewarded(eventPayload(id, adUnit, type, extra))
  }

  // --- interstitial ------------------------------------------------------

  fun loadInterstitial(id: String, rawAdUnit: String, call: PluginCall) {
    val adUnit = rawAdUnit.toIntOrNull()
    if (adUnit == null || adUnit <= 0) {
      call.rejectPlugin("Invalid adUnitIdentifier: $rawAdUnit")
      return
    }
    if (interstitialAds.containsKey(id) || loadingInterstitial.containsKey(id)) {
      call.rejectPlugin("Interstitial ad $id is already loaded or loading")
      return
    }
    val token = LoadToken()
    loadingInterstitial[id] = token
    EzoicInterstitialAd.load(context, adUnit) { result ->
      if (loadingInterstitial[id] !== token) {
        result.onSuccess { it.destroy() }
        call.rejectPlugin("Interstitial ad $id was destroyed while loading")
        return@load
      }
      loadingInterstitial.remove(id)
      result.onSuccess { ad ->
        ad.listener = interstitialListener(id, rawAdUnit)
        interstitialAds[id] = ad
        adUnits[id] = rawAdUnit
        call.resolve()
      }.onFailure { e -> call.rejectEzoic(e, "Interstitial ad failed to load") }
    }
  }

  fun showInterstitial(id: String, activity: Activity?, call: PluginCall) {
    val ad = interstitialAds[id]
    if (ad == null) {
      call.rejectPlugin("Interstitial ad $id is not loaded")
      return
    }
    if (pendingInterstitialShows.containsKey(id)) {
      call.rejectPlugin("A show is already in progress for interstitial ad $id")
      return
    }
    if (activity == null) {
      call.rejectPlugin("No current Activity to present the interstitial ad")
      return
    }
    pendingInterstitialShows[id] = InterstitialShow(call)
    ad.listener = interstitialListener(
      id,
      adUnits[id].orEmpty(),
      onDismiss = {
        interstitialAds.remove(id)
        adUnits.remove(id)
        val pending = pendingInterstitialShows.remove(id)
        if (pending != null && !pending.settled) {
          pending.settled = true
          pending.call.resolve()
        }
      },
      onFailedToShow = { error ->
        interstitialAds.remove(id)
        adUnits.remove(id)
        val pending = pendingInterstitialShows.remove(id)
        if (pending != null && !pending.settled) {
          pending.settled = true
          pending.call.rejectEzoic(error, "Interstitial ad failed to show")
        }
      },
    )
    ad.show(activity)
  }

  /** Releases a loaded-but-unshown interstitial, or abandons an in-flight load. */
  fun destroyInterstitial(id: String) {
    loadingInterstitial.remove(id)
    if (pendingInterstitialShows.containsKey(id)) return
    adUnits.remove(id)
    interstitialAds.remove(id)?.let {
      it.listener = null
      it.destroy()
    }
  }

  private fun interstitialListener(
    id: String,
    adUnit: String,
    onDismiss: (() -> Unit)? = null,
    onFailedToShow: ((EzoicError) -> Unit)? = null,
  ): EzoicInterstitialAdListener = object : EzoicInterstitialAdListenerAdapter() {
    override fun onInterstitialAdShown(interstitialAd: EzoicInterstitialAd) = emitInterstitialEvent(id, adUnit, "shown")

    override fun onInterstitialAdFailedToShow(interstitialAd: EzoicInterstitialAd, error: EzoicError) {
      emitInterstitialEvent(id, adUnit, "failedToShow", errorPayload(error.message, error.code))
      onFailedToShow?.invoke(error)
    }

    override fun onInterstitialAdImpression(interstitialAd: EzoicInterstitialAd) = emitInterstitialEvent(id, adUnit, "impression")
    override fun onInterstitialAdClicked(interstitialAd: EzoicInterstitialAd) = emitInterstitialEvent(id, adUnit, "clicked")

    override fun onInterstitialAdDismissed(interstitialAd: EzoicInterstitialAd) {
      emitInterstitialEvent(id, adUnit, "dismissed")
      onDismiss?.invoke()
    }
  }

  private fun emitInterstitialEvent(id: String, adUnit: String, type: String, extra: JSObject? = null) {
    emitInterstitial(eventPayload(id, adUnit, type, extra))
  }

  // --- teardown ----------------------------------------------------------

  fun destroyAll() {
    // In-flight loads see their token gone and release the ad on completion.
    loadingRewarded.clear()
    loadingInterstitial.clear()
    for ((_, pending) in pendingRewardShows) {
      if (!pending.settled) {
        pending.settled = true
        pending.call.rejectPlugin("Plugin was destroyed while showing")
      }
    }
    pendingRewardShows.clear()
    for ((_, ad) in rewardedAds) {
      ad.listener = null
      ad.destroy()
    }
    rewardedAds.clear()
    for ((_, pending) in pendingInterstitialShows) {
      if (!pending.settled) {
        pending.settled = true
        pending.call.rejectPlugin("Plugin was destroyed while showing")
      }
    }
    pendingInterstitialShows.clear()
    for ((_, ad) in interstitialAds) {
      ad.listener = null
      ad.destroy()
    }
    interstitialAds.clear()
    adUnits.clear()
  }

  private fun eventPayload(id: String, adUnit: String, type: String, extra: JSObject?): JSObject {
    val payload = JSObject().put("id", id).put("adUnitIdentifier", adUnit).put("type", type)
    if (extra != null) {
      val keys = extra.keys()
      while (keys.hasNext()) {
        val key = keys.next()
        payload.put(key, extra.get(key))
      }
    }
    return payload
  }
}
