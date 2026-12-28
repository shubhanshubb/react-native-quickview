import CryptoKit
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
    let request = QLThumbnailGenerator.Request(
      fileAt: file,
      size: CGSize(width: min(max(size.width, 1), 1024), height: min(max(size.height, 1), 1024)),
      scale: max(UITraitCollection.current.displayScale, 1),
      // Without this we would also get plain file icons.
      representationTypes: .thumbnail)
    QLThumbnailGenerator.shared.generateBestRepresentation(for: request) { thumbnail, error in
      guard let data = thumbnail?.uiImage.pngData() else {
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
