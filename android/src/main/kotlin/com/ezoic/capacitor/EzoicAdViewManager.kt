package com.ezoic.capacitor

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import com.ezoic.ads.sdk.adunits.EzoicBannerView
import com.ezoic.ads.sdk.adunits.EzoicBannerViewListener
import com.ezoic.ads.sdk.adunits.EzoicNativeAd
import com.ezoic.ads.sdk.adunits.EzoicNativeAdListener
import com.ezoic.ads.sdk.adunits.EzoicNativeAdLoadListener
import com.ezoic.ads.sdk.adunits.EzoicNativeAdStyle
import com.ezoic.ads.sdk.adunits.EzoicNativeAdTemplateView
import com.ezoic.ads.sdk.adunits.EzoicOutstreamAdView
import com.ezoic.ads.sdk.adunits.EzoicOutstreamAdViewListener
import com.ezoic.ads.sdk.core.EzoicError
import com.getcapacitor.JSObject
import kotlin.math.roundToInt

/**
 * Where an ad view is overlaid. Units are CSS px, which in the Capacitor
 * WebView equal dp. `inline` frames are relative to the WebView's viewport.
 */
internal sealed class Placement {
  data class Edge(val top: Boolean, val marginDp: Int, val widthDp: Int?, val heightDp: Int?) : Placement()
  data class Inline(val xDp: Int, val yDp: Int, val widthDp: Int, val heightDp: Int) : Placement()

  companion object {
    fun parse(json: JSObject?): Placement {
      if (json == null) return Edge(top = false, marginDp = 0, widthDp = null, heightDp = null)
      return when (val position = json.optString("position", "bottom")) {
        "inline" -> {
          val frame = json.optJSONObject("frame")
            ?: throw IllegalArgumentException("An 'inline' placement requires a `frame`.")
          Inline(
            xDp = frame.optDouble("x", 0.0).roundToInt(),
            yDp = frame.optDouble("y", 0.0).roundToInt(),
            widthDp = frame.optDouble("width", 0.0).roundToInt().coerceAtLeast(0),
            heightDp = frame.optDouble("height", 0.0).roundToInt().coerceAtLeast(0),
          )
        }
        "top", "bottom" -> Edge(
          top = position == "top",
          marginDp = json.optIntOrNull("margin")?.coerceAtLeast(0) ?: 0,
          widthDp = json.optIntOrNull("width")?.coerceAtLeast(0),
          heightDp = json.optIntOrNull("height")?.coerceAtLeast(0),
        )
        else -> throw IllegalArgumentException("Unknown placement position: $position")
      }
    }
  }
}

internal enum class AdViewKind(val wire: String, val defaultHeightDp: Int?) {
  BANNER("banner", null),
  NATIVE("native", 300),
  OUTSTREAM("outstream", 250);

  companion object {
    fun parse(value: String?): AdViewKind =
      entries.firstOrNull { it.wire == value }
        ?: throw IllegalArgumentException("Unknown ad view kind: $value")
  }
}

/**
 * Owns the overlay layer above the Capacitor WebView and every native ad view
 * on it. All methods must be called on the main thread.
 *
 * Layout: one full-size, touch-transparent [FrameLayout] (the *overlay*) is
 * added to the WebView's parent and padded to the WebView's own bounds, so
 * its coordinate space is the WebView's viewport. Each ad gets a *host*
 * `FrameLayout` child positioned by its [Placement]; the native ad view lives
 * inside the host. An edge host spans the overlay's width and wraps its
 * height (so an unfilled banner takes no space and intercepts no taps), and
 * the native banner view collapses itself to `GONE` on a terminal no-fill. For `inline` placements
 * the JS side keeps the frame in sync with a DOM element and shrinks it to
 * zero height when the banner collapses.
 *
 * Edge hosts also clear the system bars and display cutout: when the WebView
 * is drawn edge-to-edge (the default from Android 15) a top banner would
 * otherwise sit under the status bar and a bottom one under the navigation
 * bar. Only the part of each inset the WebView does not already avoid is
 * applied, so an app that keeps its WebView inside the bars gets no extra
 * space.
 */
internal class EzoicAdViewManager(
  private val context: Context,
  private val webViewProvider: () -> View?,
  private val emit: (JSObject) -> Unit,
) {
  private class Entry(
    val id: String,
    val kind: AdViewKind,
    val adUnitId: Int,
    val rawAdUnitId: String,
    val sizes: List<String>,
    var collapseOnNoFill: Boolean,
    val lazyLoadEnabled: Boolean,
    val automaticSizesEnabled: Boolean,
    var placement: Placement,
    val host: FrameLayout,
  ) {
    val loadGate = AdViewLoadGate()
    /** The inline frame's height follows the ad (JS `attachTo` with `autoHeight`). */
    var autoHeight = false
    var destroyed = false
    var userHidden = false
    var banner: EzoicBannerView? = null
    var outstream: EzoicOutstreamAdView? = null
    var nativeAd: EzoicNativeAd? = null
    var nativeStyle: EzoicNativeAdStyle = EzoicNativeAdStyle()
    var nativeTemplate: EzoicNativeAdTemplateView? = null
  }

  private val entries = LinkedHashMap<String, Entry>()
  private var overlay: FrameLayout? = null
  private var trackedWebView: View? = null

  /** System-bar + cutout insets (px) the WebView does not already avoid, per edge. */
  private var edgeInsets = Rect()
  private val density: Float get() = context.resources.displayMetrics.density

  private fun dp(value: Int): Int = (value * density).roundToInt()

  // --- overlay -----------------------------------------------------------

  private val webViewLayoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> alignOverlay() }

  /** Creates the overlay above the WebView on first use; returns null if there is no WebView yet. */
  private fun ensureOverlay(): FrameLayout? {
    overlay?.let { return it }
    val webView = webViewProvider() ?: return null
    val parent = webView.parent as? ViewGroup ?: return null
    val layer = object : FrameLayout(context) {
      // Not clickable and no background: touches outside a child fall through
      // to the WebView beneath (ViewGroup.onTouchEvent returns false).
    }
    layer.clipChildren = true
    layer.clipToPadding = true
    parent.addView(layer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    overlay = layer
    trackedWebView = webView
    webView.addOnLayoutChangeListener(webViewLayoutListener)
    // Observe only: the insets are returned untouched so the WebView and its
    // siblings still receive them.
    layer.setOnApplyWindowInsetsListener { _, insets ->
      updateEdgeInsets(insets)
      insets
    }
    alignOverlay()
    layer.requestApplyInsets()
    return layer
  }

  /**
   * Pads the overlay to the WebView's bounds within their shared parent, so
   * edge placements hug the WebView (which Capacitor already keeps out of the
   * system bars) and inline frames map 1:1 onto CSS viewport coordinates.
   */
  private fun alignOverlay() {
    val layer = overlay ?: return
    val webView = trackedWebView ?: return
    val parent = layer.parent as? ViewGroup ?: return
    val right = parent.width - webView.right
    val bottom = parent.height - webView.bottom
    layer.setPadding(webView.left.coerceAtLeast(0), webView.top.coerceAtLeast(0), right.coerceAtLeast(0), bottom.coerceAtLeast(0))
    updateEdgeInsets(webView.rootWindowInsets)
  }

  /**
   * Recomputes [edgeInsets] and re-lays out the edge hosts when they change.
   * The window's system-bar and cutout insets are reduced by how far the
   * WebView already sits from each window edge, so they are never applied
   * twice (e.g. when the app pads its content view for the bars).
   */
  private fun updateEdgeInsets(insets: WindowInsets?) {
    val webView = trackedWebView ?: return
    val window = windowInsetsOf(insets)
    val root = webView.rootView
    val location = IntArray(2)
    webView.getLocationInWindow(location)
    val fromLeft = location[0]
    val fromTop = location[1]
    val fromRight = root.width - (location[0] + webView.width)
    val fromBottom = root.height - (location[1] + webView.height)
    val next = Rect(
      (window.left - fromLeft).coerceAtLeast(0),
      (window.top - fromTop).coerceAtLeast(0),
      (window.right - fromRight).coerceAtLeast(0),
      (window.bottom - fromBottom).coerceAtLeast(0),
    )
    if (next == edgeInsets) return
    edgeInsets = next
    for (entry in entries.values) {
      if (entry.placement is Placement.Edge) entry.host.layoutParams = layoutParamsFor(entry)
    }
  }

  /** System bars + display cutout, in px. Zero when the window has no insets yet. */
  @Suppress("DEPRECATION")
  private fun windowInsetsOf(insets: WindowInsets?): Rect {
    if (insets == null) return Rect()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
      return Rect(bars.left, bars.top, bars.right, bars.bottom)
    }
    val rect = Rect(
      insets.systemWindowInsetLeft,
      insets.systemWindowInsetTop,
      insets.systemWindowInsetRight,
      insets.systemWindowInsetBottom,
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      insets.displayCutout?.let { cutout ->
        rect.left = maxOf(rect.left, cutout.safeInsetLeft)
        rect.top = maxOf(rect.top, cutout.safeInsetTop)
        rect.right = maxOf(rect.right, cutout.safeInsetRight)
        rect.bottom = maxOf(rect.bottom, cutout.safeInsetBottom)
      }
    }
    return rect
  }

  private fun removeOverlayIfEmpty() {
    if (entries.isNotEmpty()) return
    val layer = overlay ?: return
    (layer.parent as? ViewGroup)?.removeView(layer)
    layer.setOnApplyWindowInsetsListener(null)
    trackedWebView?.removeOnLayoutChangeListener(webViewLayoutListener)
    trackedWebView = null
    overlay = null
    edgeInsets = Rect()
  }

  // --- public API --------------------------------------------------------

  fun create(
    id: String,
    kind: AdViewKind,
    rawAdUnitId: String,
    sizes: List<String>,
    collapseOnNoFill: Boolean,
    lazyLoadEnabled: Boolean,
    automaticSizesEnabled: Boolean,
    placement: Placement,
    nativeStyle: EzoicNativeAdStyle = EzoicNativeAdStyle(),
  ) {
    require(!entries.containsKey(id)) { "An ad view with id $id already exists" }
    val layer = ensureOverlay() ?: throw IllegalStateException("No WebView to overlay ads on")
    val host = FrameLayout(context)
    val entry = Entry(
      id, kind, rawAdUnitId.toIntOrNull() ?: 0, rawAdUnitId, sizes, collapseOnNoFill, lazyLoadEnabled, automaticSizesEnabled,
      placement, host,
    )
    entry.nativeStyle = nativeStyle
    entries[id] = entry
    layer.addView(host, layoutParamsFor(entry))
    applyVisibility(entry)
  }

  /**
   * Starts (or, after a failure, collapse or no-fill, retries) the load.
   * Throws — so the JS call rejects — while a load is in flight or once the
   * view has an ad. A retry reuses the existing banner / outstream view.
   */
  fun load(id: String) {
    val entry = entry(id)
    entry.loadGate.begin(id)
    if (entry.adUnitId <= 0) {
      emitEvent(entry, "failed", errorPayload("Invalid ad unit identifier: ${entry.rawAdUnitId}", 0))
      return
    }
    when (entry.kind) {
      AdViewKind.BANNER -> {
        val banner = entry.banner
        if (banner != null) reloadBanner(entry, banner) else loadBanner(entry)
      }
      AdViewKind.OUTSTREAM -> {
        val outstream = entry.outstream
        if (outstream != null) outstream.loadAd() else loadOutstream(entry)
      }
      AdViewKind.NATIVE -> loadNative(entry)
    }
  }

  fun show(id: String) {
    val entry = entry(id)
    entry.userHidden = false
    applyVisibility(entry)
  }

  fun hide(id: String) {
    val entry = entry(id)
    entry.userHidden = true
    applyVisibility(entry)
  }

  fun setPlacement(id: String, placement: Placement, autoHeight: Boolean) {
    val entry = entry(id)
    entry.placement = placement
    entry.autoHeight = autoHeight
    entry.host.layoutParams = layoutParamsFor(entry)
  }

  /** Styles a native ad view; re-renders an ad already showing. No effect on other kinds. */
  fun setNativeStyle(id: String, style: EzoicNativeAdStyle) {
    val entry = entry(id)
    entry.nativeStyle = style
    entry.nativeTemplate?.style = style
  }

  fun destroy(id: String) {
    val entry = entries.remove(id) ?: return
    entry.destroyed = true
    entry.banner?.let { it.listener = null; it.stopLoading(); it.destroy() }
    entry.outstream?.let { it.listener = null; it.stopLoading(); it.destroy() }
    entry.nativeAd?.let { it.listener = null; it.destroy() }
    entry.banner = null
    entry.outstream = null
    entry.nativeAd = null
    entry.nativeTemplate = null
    entry.host.removeAllViews()
    (entry.host.parent as? ViewGroup)?.removeView(entry.host)
    removeOverlayIfEmpty()
  }

  fun destroyAll() {
    for (id in entries.keys.toList()) destroy(id)
  }

  // --- layout ------------------------------------------------------------

  private fun layoutParamsFor(entry: Entry): FrameLayout.LayoutParams {
    return when (val p = entry.placement) {
      is Placement.Inline -> {
        // The SDK only requests sizes that fit a fixed-height host, on every
        // refresh too. A frame that follows the ad must not be such a limit, or
        // one 50 dp fill would keep the slot at 50 dp: it is a minimum instead.
        val followsAd = entry.autoHeight && entry.kind == AdViewKind.BANNER
        entry.host.minimumHeight = if (followsAd) dp(p.heightDp) else 0
        val height = if (followsAd) ViewGroup.LayoutParams.WRAP_CONTENT else dp(p.heightDp)
        FrameLayout.LayoutParams(dp(p.widthDp), height, Gravity.TOP or Gravity.START).apply {
          leftMargin = dp(p.xDp)
          topMargin = dp(p.yDp)
          // Cancels topMargin when measuring: a wrap-content host scrolled
          // towards the bottom edge would otherwise be squeezed.
          if (followsAd) bottomMargin = -topMargin
        }
      }
      is Placement.Edge -> {
        // Always span the overlay unless an explicit width was given: the SDK
        // fits oversized Prebid creatives to the banner view's own width, so a
        // WRAP_CONTENT host would make it shrink every creative to nothing.
        // A full-width host is not clickable and takes no height until a
        // creative fills, so it never steals taps from the WebView.
        val width = p.widthDp?.let { dp(it) } ?: ViewGroup.LayoutParams.MATCH_PARENT
        val height = (p.heightDp ?: entry.kind.defaultHeightDp)?.let { dp(it) } ?: ViewGroup.LayoutParams.WRAP_CONTENT
        val gravity = (if (p.top) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
        // Clear the system bars / cutout the WebView does not already avoid.
        FrameLayout.LayoutParams(width, height, gravity).apply {
          if (p.top) topMargin = dp(p.marginDp) + edgeInsets.top else bottomMargin = dp(p.marginDp) + edgeInsets.bottom
          leftMargin = edgeInsets.left
          rightMargin = edgeInsets.right
        }
      }
    }
  }

  private fun applyVisibility(entry: Entry) {
    entry.host.visibility = if (entry.userHidden) View.GONE else View.VISIBLE
  }

  private fun entry(id: String): Entry =
    entries[id] ?: throw IllegalArgumentException("Unknown ad view id: $id")

  // --- banner ------------------------------------------------------------

  private fun loadBanner(entry: Entry) {
    val banner = EzoicBannerView(context, entry.adUnitId)
    banner.collapseOnNoFill = entry.collapseOnNoFill
    banner.lazyLoadEnabled = entry.lazyLoadEnabled
    banner.automaticSizesEnabled = entry.automaticSizesEnabled
    banner.listener = object : EzoicBannerViewListener {
      override fun onBannerLoaded(bannerView: EzoicBannerView) = emitEvent(entry, "loaded")
      override fun onBannerLoadFailed(bannerView: EzoicBannerView, error: EzoicError) = emitLoadFailure(entry, error)
      override fun onBannerImpression(bannerView: EzoicBannerView) = emitEvent(entry, "impression")
      override fun onBannerClicked(bannerView: EzoicBannerView) = emitEvent(entry, "clicked")
      override fun onBannerOpened(bannerView: EzoicBannerView) = emitEvent(entry, "opened")
      override fun onBannerClosed(bannerView: EzoicBannerView) = emitEvent(entry, "closed")
      override fun onBannerSizeChanged(bannerView: EzoicBannerView, widthDp: Int, heightDp: Int) {
        emitEvent(entry, "sizeChanged", JSObject().put("width", widthDp).put("height", heightDp))
        entry.host.requestLayout()
      }
    }
    entry.banner = banner
    // The banner view spans the host's width (the SDK uses that width as the
    // "available width" when fitting Prebid creatives and centres the GAM
    // view inside itself); its height follows the creative, so a fixed-height
    // inline host keeps it vertically centred.
    entry.host.addView(
      banner,
      FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER),
    )
    reloadBanner(entry, banner)
  }

  /** A list is an exact allowlist to the SDK; automatic sizes only apply to the other two calls. */
  private fun reloadBanner(entry: Entry, banner: EzoicBannerView) {
    when (entry.sizes.size) {
      0 -> banner.loadAd()
      1 -> banner.loadAd(entry.sizes.first())
      else -> banner.loadAd(entry.sizes)
    }
  }

  // --- outstream ---------------------------------------------------------

  private fun loadOutstream(entry: Entry) {
    val view = EzoicOutstreamAdView(context, entry.adUnitId)
    view.collapseOnNoFill = entry.collapseOnNoFill
    view.listener = object : EzoicOutstreamAdViewListener {
      override fun onOutstreamLoaded(adView: EzoicOutstreamAdView) = emitEvent(entry, "loaded")
      override fun onOutstreamLoadFailed(adView: EzoicOutstreamAdView, error: EzoicError) = emitLoadFailure(entry, error)
      override fun onOutstreamSizeChanged(adView: EzoicOutstreamAdView, widthDp: Int, heightDp: Int) {
        emitEvent(entry, "sizeChanged", JSObject().put("width", widthDp).put("height", heightDp))
        entry.host.requestLayout()
      }
      override fun onOutstreamImpression(adView: EzoicOutstreamAdView) = emitEvent(entry, "impression")
      override fun onOutstreamClicked(adView: EzoicOutstreamAdView) = emitEvent(entry, "clicked")
      override fun onOutstreamOpened(adView: EzoicOutstreamAdView) = emitEvent(entry, "opened")
      override fun onOutstreamClosed(adView: EzoicOutstreamAdView) = emitEvent(entry, "closed")
    }
    entry.outstream = view
    entry.host.addView(
      view,
      FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
    )
    view.loadAd()
  }

  // --- native ------------------------------------------------------------

  private fun loadNative(entry: Entry) {
    EzoicNativeAd.load(context, entry.adUnitId, object : EzoicNativeAdLoadListener {
      override fun onNativeAdLoaded(nativeAd: EzoicNativeAd) {
        // destroy() and this callback both arrive on the main thread; a late
        // ad for a destroyed view is released, not rendered.
        if (entry.destroyed) {
          nativeAd.destroy()
          return
        }
        if (nativeAd.nativeAd == null) {
          nativeAd.destroy()
          emitEvent(entry, "failed", errorPayload("Native ad loaded without content", 0))
          return
        }
        entry.nativeAd = nativeAd
        // Attach the lifecycle listener before the rendered NativeAdView
        // registers — the impression fires as soon as the view is displayed.
        nativeAd.listener = object : EzoicNativeAdListener {
          override fun onNativeAdImpression(nativeAd: EzoicNativeAd) = emitEvent(entry, "impression")
          override fun onNativeAdClicked(nativeAd: EzoicNativeAd) = emitEvent(entry, "clicked")
          override fun onNativeAdOpened(nativeAd: EzoicNativeAd) = emitEvent(entry, "opened")
          override fun onNativeAdClosed(nativeAd: EzoicNativeAd) = emitEvent(entry, "closed")
        }
        // The SDK template renders the ad and registers it for viewability.
        val template = EzoicNativeAdTemplateView(context)
        template.style = entry.nativeStyle
        template.nativeAd = nativeAd
        entry.host.removeAllViews()
        entry.host.addView(
          template,
          FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        entry.nativeTemplate = template
        emitEvent(entry, "loaded")
      }

      override fun onNativeAdFailedToLoad(error: EzoicError) {
        if (entry.destroyed) return
        emitLoadFailure(entry, error)
      }
    })
  }

  // --- events ------------------------------------------------------------

  /**
   * Forwards a native load failure as a `failed` event, except LoadInProgress
   * (3007): that only says another `loadAd()` overlapped the load in flight,
   * which reports its own result. It must not fail the view in JS, move the
   * load gate to FAILED (allowing a duplicate load) or collapse anything.
   */
  private fun emitLoadFailure(entry: Entry, error: EzoicError) {
    if (!AdViewLoadGate.isLoadOutcomeFailure(error.code)) return
    emitEvent(entry, "failed", errorPayload(error.message, error.code))
  }

  private fun emitEvent(entry: Entry, type: String, extra: JSObject? = null) {
    if (entry.destroyed) return
    entry.loadGate.onEvent(type)
    val payload = JSObject().put("id", entry.id).put("type", type)
    if (extra != null) {
      val keys = extra.keys()
      while (keys.hasNext()) {
        val key = keys.next()
        payload.put(key, extra.get(key))
      }
    }
    emit(payload)
  }
}
