import UIKit
import UniformTypeIdentifiers

/// Loads the images for a grid, and keeps recent ones in memory.
final class GridImages {
  /// Stops the work when the tile is reused.
  final class Load {
    fileprivate(set) var isCancelled = false
    fileprivate var onCancel: (() -> Void)?

    func cancel() {
      isCancelled = true
      onCancel?()
      onCancel = nil
    }
  }

  var headers: [String: String] = [:]
  private let downloader = Downloader()
  private let memory = NSCache<NSString, UIImage>()

  init() {
    memory.totalCostLimit = 64 * 1024 * 1024
  }

  deinit {
    downloader.invalidate()
  }

  /// `completion` runs on the main thread, right away if the image is in
  /// memory. It gets nil if there is no image for this file.
  func load(
    _ uri: String, fileName: String?, side: CGFloat, completion: @escaping (UIImage?) -> Void
  ) -> Load? {
    // Steps, so that changing the columns a little reuses the same image.
    let side = (side / 100).rounded(.up) * 100
    let key = "\(uri)|\(side)" as NSString
    if let image = memory.object(forKey: key) {
      completion(image)
      return nil
    }
    let load = Load()
    let finish = { [weak self] (image: UIImage?) in
      DispatchQueue.main.async {
        if let image {
          self?.memory.setObject(image, forKey: key, cost: Int(image.size.width * image.size.height * 4))
        }
        if !load.isCancelled { completion(image) }
      }
    }
    guard let url = URL(string: uri), ["http", "https"].contains(url.scheme?.lowercased() ?? "") else {
      thumbnail(of: try? LocalFile.existing(uri), side: side, load: load, finish: finish)
      return load
    }
    // The same request as the gallery makes, so it finds this copy.
    let request = DownloadRequest(
      id: UUID().uuidString, url: url, fileName: fileName, headers: headers, skipWebPages: true)
    load.onCancel = { [weak self] in self?.downloader.cancel(id: request.id) }
    downloader.download(request, progress: { _, _ in }) { [weak self] result in
      DispatchQueue.main.async {
        self?.thumbnail(of: try? result.get(), side: side, load: load, finish: finish)
      }
    }
    return load
  }

  /// QuickLook draws these on a white page, and the part that fits in a tile is
  /// often empty. Their icon says more.
  private func isPage(_ file: URL) -> Bool {
    guard let type = UTType(filenameExtension: file.pathExtension), !type.conforms(to: .image) else { return false }
    return type.conforms(to: .text) || type.conforms(to: .spreadsheet) || type.conforms(to: .presentation)
      || ["doc", "docx", "pages"].contains(file.pathExtension.lowercased())
  }

  private func thumbnail(of file: URL?, side: CGFloat, load: Load, finish: @escaping (UIImage?) -> Void) {
    guard !load.isCancelled else { return }
    guard let file, !isPage(file) else { return finish(nil) }
    // It has to cover the tile, and wide photos are fitted by their width.
    Thumbnails.create(for: file, size: CGSize(width: side * 1.5, height: side * 1.5)) { result in
      let image = (try? result.get()).flatMap { UIImage(contentsOfFile: $0.path) }
      finish(image?.preparingForDisplay())
    }
  }
}
