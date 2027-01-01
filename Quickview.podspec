require "json"

package = JSON.parse(File.read(File.join(__dir__, "package.json")))

Pod::Spec.new do |s|
  s.name         = "Quickview"
  s.version      = package["version"]
  s.summary      = package["description"]
  s.homepage     = package["homepage"]
  s.license      = package["license"]
  s.authors      = package["author"]

  s.platforms    = { :ios => min_ios_version_supported }
  s.source       = { :git => "https://github.com/shubhanshubb/react-native-quickview.git", :tag => "v#{s.version}" }

  s.source_files = "ios/**/*.{h,m,mm,swift,cpp}"
  s.public_header_files = "ios/include/*.h", "ios/interface/include/*.h"

  s.resource_bundles = { "QuickviewPrivacy" => ["ios/swift/PrivacyInfo.xcprivacy"] }

  s.frameworks = "Photos", "PhotosUI", "QuickLook", "QuickLookThumbnailing", "SafariServices", "UIKit", "UniformTypeIdentifiers"
  s.swift_version = "5.0"

  install_modules_dependencies(s)
end
