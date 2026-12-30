import AVFoundation
import CryptoKit
import ImageIO
import QuickLookThumbnailing
import UIKit

enum Thumbnails {
  /// Fits the thumbnail inside `size`, in points. Call on the main thread.
  static func create(
    for file: URL,
    size: CGSize,
    completion: @escaping (Result<URL, QuickviewError>) -> Void
  ) {
    let output = cachedFile(for: file, size: size)
    if FileManager.default.fileExists(atPath: output.path) {
      completion(.success(output))
      return
    }
    if DamagedFile.isCutOff(file) {
      completion(.failure(QuickviewError(.unsupported, "\(file.lastPathComponent) is damaged")))
      return
    }
    let request = QLThumbnailGenerator.Request(
      fileAt: file,
      size: CGSize(width: min(max(size.width, 1), 1024), height: min(max(size.height, 1), 1024)),
      scale: max(UITraitCollection.current.displayScale, 1),
      // Without this we would also get plain file icons.
      representationTypes: .thumbnail)
    QLThumbnailGenerator.shared.generateBestRepresentation(for: request) { thumbnail, error in
      guard let data = thumbnail?.uiImage.pngData() ?? imageData(of: file, size: size) else {
        let reason = error.map { ": \($0.localizedDescription)" } ?? ""
        completion(.failure(QuickviewError(.unsupported, "No thumbnail for \(file.lastPathComponent)\(reason)")))
        return
      }
      completion(save(data, to: output))
    }
  }

  /// Reads only the parts of the video that it needs, if the server allows it.
  static func create(
    forRemoteVideo url: URL,
    size: CGSize,
    completion: @escaping (Result<URL, QuickviewError>) -> Void
  ) {
    let output = cachedFile(key: "\(url.absoluteString)|\(size.width)|\(size.height)")
    if FileManager.default.fileExists(atPath: output.path) {
      completion(.success(output))
      return
    }
    let scale = max(UITraitCollection.current.displayScale, 1)
    let generator = AVAssetImageGenerator(asset: AVURLAsset(url: url))
    generator.appliesPreferredTrackTransform = true
    generator.maximumSize = CGSize(
      width: min(max(size.width, 1), 1024) * scale, height: min(max(size.height, 1), 1024) * scale)
    // The first frame is often black.
    let time = NSValue(time: CMTime(seconds: 1, preferredTimescale: 600))
    generator.generateCGImagesAsynchronously(forTimes: [time]) { _, image, _, _, error in
      // Without this the generator would be gone before it is done.
      withExtendedLifetime(generator) {
        guard let image, let data = UIImage(cgImage: image).pngData() else {
          let reason = error.map { ": \($0.localizedDescription)" } ?? ""
          completion(.failure(QuickviewError(.unsupported, "No thumbnail for \(url.lastPathComponent)\(reason)")))
          return
        }
        completion(save(data, to: output))
      }
    }
  }

  private static func save(_ data: Data, to output: URL) -> Result<URL, QuickviewError> {
    do {
      try FileManager.default.createDirectory(
        at: output.deletingLastPathComponent(), withIntermediateDirectories: true)
      try data.write(to: output, options: .atomic)
      return .success(output)
    } catch {
      return .failure(QuickviewError(.io, error.localizedDescription))
    }
  }

  /// Looks at the content only, for photos that are named as another type.
  private static func imageData(of file: URL, size: CGSize) -> Data? {
    let options: [CFString: Any] = [
      kCGImageSourceCreateThumbnailFromImageAlways: true,
      kCGImageSourceCreateThumbnailWithTransform: true,
      kCGImageSourceThumbnailMaxPixelSize: min(max(size.width, size.height), 1024) * 2,
    ]
    guard let source = CGImageSourceCreateWithURL(file as CFURL, nil),
      let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    else { return nil }
    return UIImage(cgImage: image).pngData()
  }

  /// The date and size make an edited file get a new thumbnail.
  private static func cachedFile(for file: URL, size: CGSize) -> URL {
    let attributes = try? FileManager.default.attributesOfItem(atPath: file.path)
    let modified = (attributes?[.modificationDate] as? Date)?.timeIntervalSince1970 ?? 0
    let bytes = (attributes?[.size] as? Int64) ?? 0
    return cachedFile(key: "\(file.path)|\(modified)|\(bytes)|\(size.width)|\(size.height)")
  }

  private static func cachedFile(key: String) -> URL {
    let name = SHA256.hash(data: Data(key.utf8)).map { String(format: "%02x", $0) }.joined()
    return DownloadCache.root.appendingPathComponent("thumbnails/\(name).png")
  }
}
