// @vitest-environment node
// Release consistency: both packages and every native pin move in lockstep.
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

/** Every match of `pattern`'s first group in `file`. */
function pins(file: string, pattern: RegExp): string[] {
  return [...read(file).matchAll(pattern)].map((match) => match[1]);
}

describe('release versions', () => {
  it('keeps both packages and the iOS framework pin on one version', () => {
    expect((JSON.parse(read('cmp/package.json')) as { version: string }).version).toBe(version);
    expect(iosSdk.version).toBe(version);
  });

  it.each(['android/build.gradle', 'cmp/android/build.gradle'])('%s versionName and native pin', (file) => {
    expect(pins(file, /versionName "([^"]+)"/g)).toEqual([version]);
    expect(pins(file, /com\.ezoic\.sdk:ezoic-(?:ads|cmp)-sdk:([^"]+)"/g)).toEqual([version]);
  });

  it.each(['Package.swift', 'cmp/Package.swift'])('%s pins ezoic-swift-sdk-dist exactly', (file) => {
    expect(pins(file, /ezoic-swift-sdk-dist\.git", exact: "([^"]+)"/g)).toEqual([version]);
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
});
