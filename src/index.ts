import { consentFailure, parseConsentOutcome } from './consent';
import type { EzoicAppContent, EzoicConfig, EzoicConsentOutcome } from './definitions';
import { getEzoicErrorCode, normalizeConfig } from './helpers';
import { EzoicAdsNative } from './plugin';
import './session';

export type {
  EzoicAdError,
  EzoicAdFrame,
  EzoicAdPlacement,
  EzoicAdSize,
  EzoicAdViewListeners,
  EzoicAppContent,
  EzoicAttachOptions,
  EzoicBannerAdOptions,
  EzoicConfig,
  EzoicConsentDecision,
  EzoicConsentOutcome,
  EzoicInstreamImpressionOptions,
  EzoicInstreamLoadOptions,
  EzoicInterstitialAdListeners,
  EzoicNativeAdListeners,
  EzoicNativeAdOptions,
  EzoicNativeAdStyle,
  EzoicOutstreamAdOptions,
  EzoicReward,
  EzoicRewardedAdListeners,
  EzoicRewardedShowOptions,
  // Wire contract, exported for apps that need to type the raw plugin.
  EzoicAdsPlugin,
} from './definitions';
export { EzoicErrorCode } from './definitions';
export { getEzoicErrorCode } from './helpers';
export { EzoicBannerAd, EzoicNativeAd, EzoicOutstreamAd } from './ad-view';
export { EzoicRewardedAd } from './rewarded-ad';
export { EzoicInterstitialAd } from './interstitial-ad';
export { EzoicInstreamAd } from './instream-ad';
export { EzoicAdsNative } from './plugin';

/** Native `EzoicError.AlreadyInitialized`. */
const ALREADY_INITIALIZED = 1002;

let initialization: Promise<void> | null = null;

/**
 * The native SDK outlives the page, so after a reload (or live update) it is
 * already initialized and SDKs before 1.19 reject with `AlreadyInitialized`.
 * That counts as success, including the consent dialog native would have
 * presented after a fresh init.
 */
function initializeNative(config: EzoicConfig): Promise<void> {
  return EzoicAdsNative.initialize(config).catch((error: unknown) => {
    if (getEzoicErrorCode(error) !== ALREADY_INITIALIZED) throw error;
    if (config.autoPresentConsent !== false) {
      EzoicAdsNative.presentConsentIfRequired().catch(() => undefined);
    }
  });
}

function presentConsent(call: () => Promise<unknown>): Promise<EzoicConsentOutcome> {
  return call().then(parseConsentOutcome, (e: unknown) =>
    consentFailure(-1, e instanceof Error ? e.message : String(e)),
  );
}

/**
 * The Ezoic Ads entry point: initialization, privacy signals, pageviews and
 * the built-in consent dialog. Ad units are created with the `Ezoic*Ad`
 * classes exported alongside it.
 */
export const EzoicAds = {
  /**
   * Initializes the native SDK. Resolves once the ad stack is ready; rejects
   * with the native error (see `getEzoicErrorCode`) if the init request fails
   * or the app is blocked.
   *
   * Safe to call on every page load: the native SDK stays initialized across
   * WebView reloads and live updates, and that resolves like a fresh init.
   * Calls within one page share a single native init (the first call's
   * `config` wins); after a rejection the next call retries.
   */
  initialize(config: EzoicConfig): Promise<void> {
    const options = normalizeConfig(config);
    if (!initialization) {
      initialization = initializeNative(options).catch((error: unknown) => {
        initialization = null;
        throw error;
      });
    }
    return initialization;
  },
  /**
   * Sets GDPR applicability and the TCF consent string yourself. Mutually
   * exclusive with the built-in CMP: call it before `initialize` on every
   * launch (or set `cmpEnabled: false`).
   */
  setGDPRConsent(applies: boolean, consentString?: string): Promise<void> {
    return EzoicAdsNative.setGDPRConsent({ applies, consentString });
  },
  /** Sets the GPP string and applicable section ids (a comma-separated string, e.g. `'8'`). */
  setGPPConsent(gppString?: string, sectionIds?: string): Promise<void> {
    return EzoicAdsNative.setGPPConsent({ gppString, sectionIds });
  },
  /** Flags the user as subject to COPPA (or not). Can be changed at runtime. */
  setSubjectToCOPPA(value: boolean): Promise<void> {
    return EzoicAdsNative.setSubjectToCOPPA({ value });
  },
  /**
   * Records a pageview. Pass a `screen` label (e.g. `'Home'`,
   * `'members/profile'`) to name the screen in Ezoic reporting; without one
   * the pageview lands on a single app-wide bucket. Resolves `true` when the
   * pageview was recorded.
   */
  trackPageview(screen?: string): Promise<boolean> {
    return EzoicAdsNative.trackPageview({ screen }).then((r) => r?.tracked === true);
  },
  /**
   * Shows the built-in consent dialog if this user must decide (GDPR applies,
   * no valid stored decision). Runs automatically after `initialize` unless
   * `autoPresentConsent: false`; repeat calls are harmless. Always resolves.
   */
  presentConsentIfRequired(): Promise<EzoicConsentOutcome> {
    return presentConsent(() => EzoicAdsNative.presentConsentIfRequired());
  },
  /**
   * The "Privacy settings" entry point. In a GDPR region it re-opens the TCF
   * dialog with the user's stored choices (TCF requires a persistent entry
   * point that calls this). In a covered US state it opens the US privacy
   * settings: `decided` with `acceptAll` (not opted out) or `rejectAll`
   * (opted out), or `dismissed`. `notRequired` elsewhere. Always resolves.
   */
  presentConsentSettings(): Promise<EzoicConsentOutcome> {
    return presentConsent(() => EzoicAdsNative.presentConsentSettings());
  },
  /**
   * `true` when GDPR applies and the built-in CMP handles consent, `false`
   * otherwise, `null` until the init request completes or when the server
   * sent no consent information.
   */
  isConsentRequired(): Promise<boolean | null> {
    return EzoicAdsNative.isConsentRequired().then((r) => (typeof r?.required === 'boolean' ? r.required : null));
  },
  /**
   * `true` when the app should show a "Privacy choices" entry point that
   * calls `presentConsentSettings`: in a GDPR region or a covered US state
   * while the built-in CMP handles consent. `false` otherwise, `null` until
   * the init request and the US-state configuration have loaded.
   */
  isPrivacyOptionsRequired(): Promise<boolean | null> {
    return EzoicAdsNative.isPrivacyOptionsRequired().then((r) =>
      typeof r?.required === 'boolean' ? r.required : null,
    );
  },
  /**
   * Describes the app's content to bidders (OpenRTB `app.content`) on every
   * later auction, replacing any earlier value. Call with no argument (or
   * both fields unset) to clear it. Safe to call before `initialize`.
   */
  setAppContent(content?: EzoicAppContent): Promise<void> {
    return EzoicAdsNative.setAppContent({ language: content?.language ?? null, genre: content?.genre ?? null });
  },
  /**
   * Sets the content URL sent on Google Ad Manager requests: the web page
   * that matches what the current screen shows, so Google can match ads to
   * the content. It stays until the next call; call it again on each screen
   * that has its own page. `null`, an empty string or no argument goes back
   * to the default, your site's URL. The URL must be an absolute http(s) URL
   * of at most 512 characters; the native SDK logs a warning and sends the
   * default for anything else. Safe to call before `initialize`.
   */
  setContentUrl(url?: string | null): Promise<void> {
    return EzoicAdsNative.setContentUrl({ url: url ?? null });
  },
  /**
   * Deletes the decision stored by the built-in CMP so the dialog shows
   * again. The US-state choice is forgotten too, and the US notice shows
   * again on the next launch.
   */
  resetConsent(): Promise<void> {
    return EzoicAdsNative.resetConsent();
  },
  /**
   * Whether the built-in Ezoic CMP is in the app. `true` by default. `false`
   * on Android when the app excluded `com.ezoic.sdk:ezoic-cmp-sdk` in
   * `android/app/build.gradle` (see "Using your own CMP" in the README); the
   * SDK then behaves as with `cmpEnabled: false`. On iOS the CMP is always
   * included (turn it off with `cmpEnabled: false`). `false` on the web.
   * Tells "removed" apart from "disabled".
   */
  isBuiltInCmpIncluded(): Promise<boolean> {
    return EzoicAdsNative.isBuiltInCmpIncluded().then((r) => r?.included === true);
  },
};
