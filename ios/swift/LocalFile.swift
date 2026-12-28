import Foundation
import UniformTypeIdentifiers

enum LocalFile {
  /// Parses a file:// URI or an absolute path. Returns nil for anything else.
  static func url(from uri: String) -> URL? {
    if uri.hasPrefix("/") {
      return URL(fileURLWithPath: uri)
    }
    guard uri.lowercased().hasPrefix("file://") else {
      return nil
    }
    if let path = URL(string: uri)?.path, !path.isEmpty {
      return URL(fileURLWithPath: path)
    }
    // Not percent-encoded, so URL rejected it.
    let path = String(uri.dropFirst("file://".count))
    return path.hasPrefix("/") ? URL(fileURLWithPath: path) : nil
  }

  static func existing(_ uri: String) throws -> URL {
    guard let file = url(from: uri) else {
      throw QuickviewError(.invalidUri, "Not a local file: \(uri)")
    }
    var isDirectory: ObjCBool = false
    let exists = FileManager.default.fileExists(atPath: file.path, isDirectory: &isDirectory)
    // Package formats such as .pages can be directories, so those are allowed.
    guard exists, !isDirectory.boolValue || !file.pathExtension.isEmpty else {
      throw QuickviewError(.fileNotFound, "No file at \(file.path)")
    }
    return file
  }

  static func fileExtension(forMimeType mimeType: String?) -> String? {
    mimeType.flatMap { UTType(mimeType: $0)?.preferredFilenameExtension }
  }
}
