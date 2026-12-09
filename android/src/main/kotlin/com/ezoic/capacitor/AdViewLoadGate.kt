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
 * A `LoadInProgress` failure (code [LOAD_IN_PROGRESS_CODE]) is not an outcome:
 * the manager drops it before it gets here (see [isLoadOutcomeFailure]).
 *
 * Kept free of Android types so it can be unit-tested on the JVM.
 */
internal class AdViewLoadGate {
  enum class State { IDLE, LOADING, LOADED, FAILED }

  companion object {
    /**
     * `EzoicError.LoadInProgress.code` (native 1.28.0+): `loadAd()` was called
     * while a load was in flight. The native view reports it asynchronously as
     * a load failure, but the load in flight still reports its own result, so
     * it is neither a failure of the view nor a reason to collapse it.
     * Compared by code so the plugin also builds against older native SDKs.
     */
    const val LOAD_IN_PROGRESS_CODE = 3007

    /** Whether a native load failure with this code is the view's load outcome (anything but LoadInProgress). */
    fun isLoadOutcomeFailure(code: Int): Boolean = code != LOAD_IN_PROGRESS_CODE
  }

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
