import UIKit
import UniformTypeIdentifiers

enum Clipboard {
  /// Only counts the items. Reading them is what makes iOS ask for permission.
  static var hasContent: Bool { UIPasteboard.general.numberOfItems > 0 }

  /// Returns a web link as it is. Anything else is copied into our cache and
  /// returned as a file:// URI.
  static func read(
    from pasteboard: UIPasteboard = .general,
    completion: @escaping (Result<String?, QuickviewError>) -> Void
  ) {
    guard let provider = pasteboard.itemProviders.first else {
      completion(.success(nil))
      return
    }
    if let type = fileType(of: provider) {
      readFile(provider, type: type, completion: completion)
    } else if provider.canLoadObject(ofClass: NSString.self) || provider.canLoadObject(ofClass: NSURL.self) {
      let isText = provider.canLoadObject(ofClass: NSString.self)
      _ = provider.loadObject(ofClass: isText ? NSString.self : NSURL.self) { object, error in
        let text = (object as? String) ?? (object as? URL)?.absoluteString
        completion(result { try save(text, error: error) })
      }
    } else {
      completion(.success(nil))
    }
  }

  private static let plainText: Set<String> = [
    UTType.plainText.identifier, UTType.utf8PlainText.identifier, UTType.utf16PlainText.identifier,
    UTType.utf16ExternalPlainText.identifier,
  ]

  /// The type to save as a file, or nil if this is ordinary copied text or a link.
  private static func fileType(of provider: NSItemProvider) -> String? {
    let identifiers = provider.registeredTypeIdentifiers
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

  private static func readFile(
    _ provider: NSItemProvider,
    type: String,
    completion: @escaping (Result<String?, QuickviewError>) -> Void
  ) {
    let suggestedName = provider.suggestedName
    _ = provider.loadFileRepresentation(forTypeIdentifier: type) { file, error in
      // The file is deleted as soon as this returns.
      completion(result {
        guard let file else {
          throw refused(error)
        }
        let copy = try DownloadCache.newDirectory(prefix: "clipboard")
          .appendingPathComponent(name(for: file, suggested: suggestedName))
        try FileManager.default.copyItem(at: file, to: copy)
        return copy.absoluteString
      })
    }
  }

  /// Without a suggested name, the temporary file is named after a hash.
  private static func name(for file: URL, suggested: String?) -> String {
    let name = (suggested ?? "").split(separator: "/").last.map(String.init) ?? "Pasted file"
    let fileExtension = file.pathExtension
    if fileExtension.isEmpty || name.lowercased().hasSuffix(".\(fileExtension.lowercased())") {
      return name
    }
    return "\(name).\(fileExtension)"
  }

  private static func save(_ text: String?, error: Error?) throws -> String? {
    if let error { throw refused(error) }
    guard let text else { return nil }
    let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
    if trimmed.isEmpty { return nil }
    if trimmed.range(of: "^https?://\\S+$", options: [.regularExpression, .caseInsensitive]) != nil {
      return trimmed
    }
    let file = try DownloadCache.newDirectory(prefix: "clipboard").appendingPathComponent("Pasted text.txt")
    try text.write(to: file, atomically: true, encoding: .utf8)
    return file.absoluteString
  }

  /// The system's own message doesn't mention that the user may have said no.
  private static func refused(_ error: Error?) -> QuickviewError {
    let reason = error.map { " (\($0.localizedDescription))" } ?? ""
    return QuickviewError(.io, "Could not read the clipboard. The user may not have allowed it.\(reason)")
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
