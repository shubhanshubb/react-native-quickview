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
    if isCutOff(file) {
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
      do {
        try FileManager.default.createDirectory(
          at: output.deletingLastPathComponent(), withIntermediateDirectories: true)
        try data.write(to: output, options: .atomic)
        completion(.success(output))
      } catch {
        completion(.failure(QuickviewError(.io, error.localizedDescription)))
      }
    }
  }

  /// The system draws the missing part of a PNG in black.
  private static func isCutOff(_ file: URL) -> Bool {
    guard let handle = try? FileHandle(forReadingFrom: file) else { return false }
    defer { try? handle.close() }
    guard (try? handle.read(upToCount: 4)) == Data([0x89, 0x50, 0x4E, 0x47]),
      let size = try? handle.seekToEnd()
    else { return false }
    try? handle.seek(toOffset: size > 1024 ? size - 1024 : 0)
    return (try? handle.readToEnd())?.range(of: Data("IEND".utf8)) == nil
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
    let key = "\(file.path)|\(modified)|\(bytes)|\(size.width)|\(size.height)"
    let name = SHA256.hash(data: Data(key.utf8)).map { String(format: "%02x", $0) }.joined()
    return DownloadCache.root.appendingPathComponent("thumbnails/\(name).png")
  }
}
