import CryptoKit
import Foundation

/// Each download gets its own folder, named after a hash of the request.
enum DownloadCache {
  static var root: URL {
    FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
      .appendingPathComponent("react-native-quickview", isDirectory: true)
  }

  /// Web pages are kept apart, so open() never mistakes one saved by download()
  /// for a file.
  static func directory(for request: DownloadRequest, webPage: Bool = false) -> URL {
    // Headers are part of the key so that a file fetched with one user's
    // credentials is never served to a request made with another's.
    var parts = [request.url.absoluteString, request.fileName ?? ""]
    for (name, value) in request.headers.sorted(by: { $0.key < $1.key }) {
      parts += [name, value]
    }
    // The lengths keep different requests from joining into the same string.
    let key = parts.map { "\($0.utf8.count):\($0)" }.joined()
    let hash = SHA256.hash(data: Data(key.utf8))
    return root.appendingPathComponent(
      hash.map { String(format: "%02x", $0) }.joined() + (webPage ? "-page" : ""), isDirectory: true)
  }

  static func file(for request: DownloadRequest) -> URL? {
    let directories = [directory(for: request)]
      + (request.skipWebPages ? [] : [directory(for: request, webPage: true)])
    return directories.lazy.compactMap {
      try? FileManager.default.contentsOfDirectory(at: $0, includingPropertiesForKeys: nil).first
    }.first
  }

  static func store(_ temporaryFile: URL, named name: String, for request: DownloadRequest, webPage: Bool) throws -> URL {
    let directory = directory(for: request, webPage: webPage)
    try? FileManager.default.removeItem(at: directory)
    try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    let destination = directory.appendingPathComponent(name, isDirectory: false)
    try FileManager.default.moveItem(at: temporaryFile, to: destination)
    return destination
  }

  /// An empty folder for something that isn't a download.
  static func newDirectory(prefix: String) throws -> URL {
    let directory = root.appendingPathComponent("\(prefix)-\(UUID().uuidString)", isDirectory: true)
    try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    return directory
  }

  /// Bytes.
  static var size: Int64 {
    let files = FileManager.default.enumerator(at: root, includingPropertiesForKeys: [.fileSizeKey])
    return (files?.allObjects ?? []).reduce(0) { total, item in
      let bytes = try? (item as? URL)?.resourceValues(forKeys: [.fileSizeKey]).fileSize
      return total + Int64(bytes ?? 0)
    }
  }

  static func clear() throws {
    if FileManager.default.fileExists(atPath: root.path) {
      try FileManager.default.removeItem(at: root)
    }
  }
}
