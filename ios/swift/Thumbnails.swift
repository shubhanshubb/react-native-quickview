import AVFoundation
import CryptoKit
import ImageIO
import QuickLookThumbnailing
import UIKit
import UniformTypeIdentifiers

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
      guard let image = thumbnail?.uiImage ?? image(of: file, size: size), let data = data(of: image, for: output) else {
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
    let output = cachedFile(key: "\(url.absoluteString)|\(size.width)|\(size.height)", isOpaque: true)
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
        guard let image, let data = data(of: UIImage(cgImage: image), for: output) else {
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
  private static func image(of file: URL, size: CGSize) -> UIImage? {
    let options: [CFString: Any] = [
      kCGImageSourceCreateThumbnailFromImageAlways: true,
      kCGImageSourceCreateThumbnailWithTransform: true,
      kCGImageSourceThumbnailMaxPixelSize: min(max(size.width, size.height), 1024) * 2,
    ]
    guard let source = CGImageSourceCreateWithURL(file as CFURL, nil),
      let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    else { return nil }
    return UIImage(cgImage: image)
  }

  private static func data(of image: UIImage, for output: URL) -> Data? {
    output.pathExtension == "jpg" ? image.jpegData(compressionQuality: 0.85) : image.pngData()
  }

  /// Photos and videos without transparency, which are far smaller as JPEG.
  private static func isOpaque(_ file: URL) -> Bool {
    guard let type = UTType(filenameExtension: file.pathExtension) else { return false }
    if type.conforms(to: .movie) { return true }
    guard type.conforms(to: .image), let source = CGImageSourceCreateWithURL(file as CFURL, nil),
      let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any]
    else { return false }
    return properties[kCGImagePropertyHasAlpha] as? Bool != true
  }

  /// The date and size make an edited file get a new thumbnail.
  private static func cachedFile(for file: URL, size: CGSize) -> URL {
    let attributes = try? FileManager.default.attributesOfItem(atPath: file.path)
    let modified = (attributes?[.modificationDate] as? Date)?.timeIntervalSince1970 ?? 0
    let bytes = (attributes?[.size] as? Int64) ?? 0
    return cachedFile(key: "\(file.path)|\(modified)|\(bytes)|\(size.width)|\(size.height)", isOpaque: isOpaque(file))
  }

  private static func cachedFile(key: String, isOpaque: Bool) -> URL {
    let name = SHA256.hash(data: Data(key.utf8)).map { String(format: "%02x", $0) }.joined()
    return DownloadCache.root.appendingPathComponent("thumbnails/\(name).\(isOpaque ? "jpg" : "png")")
  }
}
