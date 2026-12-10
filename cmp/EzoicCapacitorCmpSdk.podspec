require 'json'

package = JSON.parse(File.read(File.join(__dir__, 'package.json')))
frameworks = %w[EzoicConsentCoreBinary EzoicCmpSDKBinary].map { |name| "ios/Frameworks/#{name}.xcframework" }

frameworks.each do |framework|
  next if File.exist?(File.join(__dir__, framework, 'Info.plist'))

  raise Pod::Informative, "EzoicCapacitorCmpSdk: #{framework} is missing. " \
    'It ships in the npm package; in a git checkout run `npm run fetch:ios` in ' \
    "#{__dir__} to download the Ezoic CMP SDK #{package['version']}"
end

Pod::Spec.new do |s|
  s.name = 'EzoicCapacitorCmpSdk'
  s.version = package['version']
  s.summary = package['description']
  s.license = package['license']
  s.homepage = 'https://github.com/ezoic/capacitor-sdk'
  s.author = package['author']
  s.source = { :git => 'https://github.com/ezoic/capacitor-sdk.git', :tag => "v#{s.version}" }
  s.source_files = 'ios/Sources/**/*.{swift,h,m,c,cc,mm,cpp}'
  s.ios.deployment_target = '15.0'
  s.swift_version = '5.9'
  s.static_framework = true

  s.dependency 'Capacitor'

  # The native CMP (module `EzoicCmpSDKBinary`) and the consent core it imports
  # and re-exports (`EzoicConsentCoreBinary`), the `-cocoapods` XCFrameworks
  # from the ezoic-swift-sdk-dist GitHub release, bundled in the npm package by
  # scripts/fetch-ios-sdk.js. No other pods. When the app also installs
  # @ezoic/capacitor-sdk, that pod depends on this one for both frameworks
  # instead of vendoring them again.
  s.vendored_frameworks = frameworks

  # Privacy manifests. From 1.28.0 each framework carries PrivacyInfo.xcprivacy at
  # its root, but CocoaPods does not copy anything out of a vendored *static*
  # framework, so on its own the manifest never reaches the app bundle or
  # Xcode's privacy report. Ship each one in its own resource bundle, as
  # Google's Google-Mobile-Ads-SDK pod does (GoogleMobileAdsResources.bundle).
  s.resource_bundles = %w[EzoicConsentCoreBinary EzoicCmpSDKBinary].to_h do |name|
    [name.sub(/Binary\z/, 'Resources'), ["ios/Frameworks/#{name}.xcframework/ios-arm64/#{name}.framework/PrivacyInfo.xcprivacy"]]
  end
end
