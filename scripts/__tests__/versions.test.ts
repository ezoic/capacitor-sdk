// @vitest-environment node
// Release consistency: both packages share one version, and every native pin
// (iOS and Android, ads and CMP) names the native releases below. A plugin-only
// release bumps the package version without a new native release.
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const root = resolve(__dirname, '..', '..');
const read = (file: string): string => readFileSync(resolve(root, file), 'utf8');

interface IosSdk {
  version: string;
  podDependencies: Record<string, string>;
  metaPodDependencies: Record<string, string>;
}

const pkg = JSON.parse(read('package.json')) as { version: string; ezoic: { iosSdk: IosSdk } };
const version = pkg.version;
const iosSdk = pkg.ezoic.iosSdk;
// The native Ezoic SDK releases this version is built against.
const nativeAndroidVersion = '1.35.0';
const nativeIosVersion = '1.35.1';

/** Every match of `pattern`'s first group in `file`. */
function pins(file: string, pattern: RegExp): string[] {
  return [...read(file).matchAll(pattern)].map((match) => match[1]);
}

describe('release versions', () => {
  it('keeps both packages on one version and the iOS framework pin on the native release', () => {
    expect((JSON.parse(read('cmp/package.json')) as { version: string }).version).toBe(version);
    expect(iosSdk.version).toBe(nativeIosVersion);
  });

  it.each(['android/build.gradle', 'cmp/android/build.gradle'])('%s versionName and native pin', (file) => {
    expect(pins(file, /versionName "([^"]+)"/g)).toEqual([version]);
    expect(pins(file, /com\.ezoic\.sdk:ezoic-(?:ads|cmp)-sdk:([^"]+)"/g)).toEqual([nativeAndroidVersion]);
  });

  it.each(['Package.swift', 'cmp/Package.swift'])('%s pins ezoic-swift-sdk-dist exactly', (file) => {
    expect(pins(file, /ezoic-swift-sdk-dist\.git", exact: "([^"]+)"/g)).toEqual([nativeIosVersion]);
  });

  it('pins the Meta adapter pod exactly, apart from the unconditional pods', () => {
    // The podspec adds `podDependencies` always and `metaPodDependencies`
    // only when the app doesn't set `"ezoic": { "includeMeta": false }`.
    expect(iosSdk.metaPodDependencies).toEqual({
      GoogleMobileAdsMediationFacebook: expect.stringMatching(/^\d+(\.\d+)+$/),
    });
    for (const name of Object.keys(iosSdk.metaPodDependencies)) {
      expect(iosSdk.podDependencies).not.toHaveProperty(name);
    }
    expect(read('EzoicCapacitorSdk.podspec')).toContain("ios_sdk['metaPodDependencies']");
  });

  it('always includes the InMobi adapter pod and the Google Mobile Ads 13.3 floor it needs', () => {
    expect(iosSdk.podDependencies).toMatchObject({
      GoogleMobileAdsMediationInMobi: expect.stringMatching(/^\d+(\.\d+)+$/),
      'Google-Mobile-Ads-SDK': '~> 13.3',
    });
    expect(pins('Package.swift', /google-mobile-ads\.git",\s*"([^"]+)" \.\.< "14\.0\.0"/g)).toEqual(['13.3.0']);
    // The link condition is set whether or not Meta is included.
    const podspec = read('EzoicCapacitorSdk.podspec');
    expect(podspec).toContain("conditions = ['EZOIC_INCLUDE_INMOBI']");
    expect(podspec.indexOf("conditions = ['EZOIC_INCLUDE_INMOBI']")).toBeLessThan(podspec.indexOf('if include_meta'));
  });

  it('links the InMobi adapter from the CocoaPods-only sources, outside the SwiftPM target', () => {
    expect(read('Package.swift')).toContain('path: "ios/Sources/EzoicAdsPlugin"');
    expect(read('ios/Sources/EzoicInMobiLink/EzoicInMobiLink.c')).toContain(
      '"_OBJC_CLASS_$_GADMediationAdapterInMobi"',
    );
    expect(read('ios/Sources/EzoicAdsPlugin/EzoicAdsPlugin.swift')).toMatch(
      /#if EZOIC_INCLUDE_INMOBI\n.*\n\s*_ = ezoic_capacitor_inmobi_adapter_class\(\)\n\s*#endif/,
    );
  });
});
