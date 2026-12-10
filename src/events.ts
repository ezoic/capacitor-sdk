import type { PluginListenerHandle } from '@capacitor/core';

import type { EzoicAdViewEvent, EzoicFullScreenAdEvent } from './definitions';
import { EzoicAdsNative } from './plugin';
import { sessionReady } from './session';

/**
 * Events delivered before this page's session reset settles come from the
 * previous page's ads: native keeps emitting until the reset, and Capacitor
 * replays undelivered (retained) events to the first listener of a new page.
 * Ids carry a per-page prefix, so such events would match no handler anyway;
 * dropping them is a second line of defence.
 */
let sessionStarted = false;
void sessionReady.then(() => {
  sessionStarted = true;
});

type EventName = 'adViewEvent' | 'rewardedAdEvent' | 'interstitialAdEvent';

interface EventMap {
  adViewEvent: EzoicAdViewEvent;
  rewardedAdEvent: EzoicFullScreenAdEvent;
  interstitialAdEvent: EzoicFullScreenAdEvent;
}

type Handler<K extends EventName> = (event: EventMap[K]) => void;

/**
 * One native listener per event name, shared by every ad instance. Instances
 * register a handler keyed by their id and events are routed to the matching
 * handlers, so the native side never has to track JS subscriptions.
 *
 * Every ad view and full-screen ad is keyed by its own per-instance id, so
 * two ads for the same ad unit never receive each other's events. A key may
 * still hold several handlers; unsubscribing one keeps the others.
 */
class EventHub<K extends EventName> {
  private handlers = new Map<string, Set<Handler<K>>>();

  /** Listens right away (not on first subscribe) so replayed stale events are consumed before any ad exists. */
  constructor(
    private readonly eventName: K,
    private readonly keyOf: (event: EventMap[K]) => string,
  ) {
    // addListener is typed per event name; the cast collapses the overloads.
    // A rejected addListener (e.g. a web runtime without the plugin) should
    // not surface as an unhandled rejection; events simply never arrive.
    new Promise<PluginListenerHandle>((resolve) =>
      resolve(
        (
          EzoicAdsNative.addListener as (
            name: K,
            listener: (event: EventMap[K]) => void,
          ) => Promise<PluginListenerHandle>
        )(this.eventName, (event) => this.dispatch(event)),
      ),
    ).catch(() => undefined);
  }

  /** Routes events for `key` to `handler` (in addition to any other handler for that key). */
  subscribe(key: string, handler: Handler<K>): void {
    let set = this.handlers.get(key);
    if (!set) {
      set = new Set();
      this.handlers.set(key, set);
    }
    set.add(handler);
  }

  /** Removes `handler` for `key`; other handlers registered under the same key are kept. */
  unsubscribe(key: string, handler: Handler<K>): void {
    const set = this.handlers.get(key);
    if (!set) return;
    set.delete(handler);
    if (set.size === 0) this.handlers.delete(key);
  }

  private dispatch(event: EventMap[K]): void {
    if (!sessionStarted || !event || typeof event !== 'object') return;
    const set = this.handlers.get(this.keyOf(event));
    if (!set) return;
    // Copy: a handler may unsubscribe (e.g. on `dismissed`) while dispatching.
    for (const handler of [...set]) handler(event);
  }
}

export const adViewEvents = new EventHub('adViewEvent', (e) => String(e.id));
export const rewardedAdEvents = new EventHub('rewardedAdEvent', (e) => String(e.id));
export const interstitialAdEvents = new EventHub('interstitialAdEvent', (e) => String(e.id));
