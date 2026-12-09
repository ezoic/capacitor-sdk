package com.ezoic.capacitor

/**
 * Load state of one ad view, driven by the plugin's own `load` calls and by
 * the `loaded` / `failed` events the native view reports.
 *
 * - [IDLE] / [FAILED]: `load` is allowed (first load, or a retry after a
 *   failure, a collapse or a no-fill).
 * - [LOADING]: a load is in flight, so `load` is rejected instead of being
 *   silently dropped.
 * - [LOADED]: the view already has an ad (and refreshes itself), so `load`
 *   is rejected.
 *
 * Kept free of Android types so it can be unit-tested on the JVM.
 */
internal class AdViewLoadGate {
  enum class State { IDLE, LOADING, LOADED, FAILED }

  var state: State = State.IDLE
    private set

  /**
   * Claims a load. Throws [IllegalStateException] with a message for JS when
   * a load is in flight or an ad is already loaded.
   */
  fun begin(id: String) {
    when (state) {
      State.LOADING -> throw IllegalStateException("Ad view $id is already loading")
      State.LOADED -> throw IllegalStateException("Ad view $id already has an ad")
      State.IDLE, State.FAILED -> state = State.LOADING
    }
  }

  /** Records the outcome a native `loaded` / `failed` event reports. */
  fun onEvent(type: String) {
    when (type) {
      "loaded" -> state = State.LOADED
      "failed" -> state = State.FAILED
    }
  }
}
