import UIKit
import UniformTypeIdentifiers

enum Clipboard {
  /// Only counts the items. Reading them is what makes iOS ask for permission.
  static var hasContent: Bool { UIPasteboard.general.numberOfItems > 0 }

  /// True for a photo or file, and false for text and links. Text may come with
  /// a picture of itself, from a spreadsheet for example. Doesn't read it either.
  static var hasFile: Bool {
    let types = UIPasteboard.general.types
    return plainText.isDisjoint(with: types) && fileType(in: types) != nil
  }

  private static let seenKey = "react-native-quickview.clipboard"

  /// True once for everything that is copied. Doesn't read it either.
  static func hasNewContent() -> Bool {
    let count = UIPasteboard.general.changeCount
    guard hasContent, UserDefaults.standard.object(forKey: seenKey) as? Int != count else { return false }
    UserDefaults.standard.set(count, forKey: seenKey)
    return true
  }

  /// Returns a web link as it is. Anything else is copied into our cache and
  /// returned as a file:// URI.
  ///
  /// Reads the data directly instead of loading it from the item provider. On a
  /// real iPhone the provider gave us nothing, without asking for permission.
  /// A direct read asks, and waits for the answer.
  static func read(
    from pasteboard: UIPasteboard = .general,
    completion: @escaping (Result<String?, QuickviewError>) -> Void
  ) {
    let types = pasteboard.types
    guard pasteboard.numberOfItems > 0, !types.isEmpty else {
      completion(.success(nil))
      return
    }
    if let type = fileType(in: types) {
      let suggestedName = pasteboard.itemProviders.first?.suggestedName
      guard let data = pasteboard.data(forPasteboardType: type) else {
        completion(.failure(refused()))
        return
      }
      // Photos and videos can be large, so don't write them on the main thread.
      DispatchQueue.global(qos: .userInitiated).async {
        completion(result { try save(data, type: type, suggestedName: suggestedName) })
      }
    } else if pasteboard.hasStrings || pasteboard.hasURLs {
      guard let text = pasteboard.string ?? pasteboard.url?.absoluteString else {
        completion(.failure(refused()))
        return
      }
      completion(result { try save(text) })
    } else {
      completion(.success(nil))
    }
  }

  private static let plainText: Set<String> = [
    UTType.plainText.identifier, UTType.utf8PlainText.identifier, UTType.utf16PlainText.identifier,
    UTType.utf16ExternalPlainText.identifier,
  ]

  /// Apps that read files get the file, and others get the image or text in it.
  static func write(_ file: URL) throws {
    guard let provider = NSItemProvider(contentsOf: file) else {
      throw QuickviewError(.io, "Could not read \(file.lastPathComponent)")
    }
    provider.suggestedName = file.deletingPathExtension().lastPathComponent
    UIPasteboard.general.itemProviders = [provider]
    // The user knows about this one.
    UserDefaults.standard.set(UIPasteboard.general.changeCount, forKey: seenKey)
  }

  /// The type to save as a file, or nil if this is ordinary copied text or a link.
  private static func fileType(in identifiers: [String]) -> String? {
    let media = identifiers.first { identifier in
      guard let type = UTType(identifier) else { return false }
      return type.conforms(to: .image) || type.conforms(to: .pdf) || type.conforms(to: .audiovisualContent)
    }
    // Copied text also comes with rich text versions of itself. A copied
    // document doesn't come with plain text.
    if media != nil || !plainText.isDisjoint(with: identifiers) {
      return media
    }
    return identifiers.first { identifier in
      guard let type = UTType(identifier) else { return false }
      return type.conforms(to: .data) && !type.conforms(to: .url)
    }
  }

  private static func save(_ data: Data, type: String, suggestedName: String?) throws -> String {
    let name = (suggestedName ?? "").split(separator: "/").last.map(String.init) ?? "Pasted file"
    var file = try DownloadCache.newDirectory(prefix: "clipboard").appendingPathComponent(name)
    if let type = UTType(type), let fileExtension = type.preferredFilenameExtension,
      UTType(filenameExtension: file.pathExtension) != type {
      file.appendPathExtension(fileExtension)
    }
    try data.write(to: file, options: .atomic)
    return file.absoluteString
  }

  private static func save(_ text: String) throws -> String? {
    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
    if trimmed.isEmpty { return nil }
    if trimmed.range(of: "^https?://\\S+$", options: [.regularExpression, .caseInsensitive]) != nil {
      return trimmed
    }
    let file = try DownloadCache.newDirectory(prefix: "clipboard").appendingPathComponent("Pasted text.txt")
    try text.write(to: file, atomically: true, encoding: .utf8)
    return file.absoluteString
  }

  /// iOS doesn't say why it gives us nothing.
  private static func refused() -> QuickviewError {
    QuickviewError(.io, "Could not read the clipboard. The user may not have allowed it.")
  }

  private static func result(_ work: () throws -> String?) -> Result<String?, QuickviewError> {
    do {
      return .success(try work())
    } catch let error as QuickviewError {
      return .failure(error)
    } catch {
      return .failure(QuickviewError(.io, error.localizedDescription))
    }
  }
}
