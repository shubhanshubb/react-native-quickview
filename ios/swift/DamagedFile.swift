import AVFoundation
import CoreGraphics
import ImageIO

/// QuickLook shows an empty page for many damaged files, without saying why.
enum DamagedFile {
  static let message = "This file can't be displayed. It may be damaged."
  private static let office: Set = ["docx", "xlsx", "pptx"]
  private static let images: Set = ["jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "tiff"]
  private static let media: Set = ["mp4", "m4v", "mov", "3gp", "mp3", "m4a", "aac", "wav"]

  /// Calls `found` on the main thread, and only if the file is damaged.
  static func check(_ file: URL, found: @escaping () -> Void) {
    Task.detached(priority: .userInitiated) {
      guard await isDamaged(file) else { return }
      await MainActor.run(body: found)
    }
  }

  private static func isDamaged(_ file: URL) async -> Bool {
    let type = file.pathExtension.lowercased()
    if type == "pdf" {
      guard let document = CGPDFDocument(file as CFURL) else { return true }
      // Nothing is known about a locked one yet.
      return document.isUnlocked && document.numberOfPages == 0
    }
    if office.contains(type) {
      let start = try? FileHandle(forReadingFrom: file).read(upToCount: 4)
      // The second one is a document with a password.
      return start != Data([0x50, 0x4B, 0x03, 0x04]) && start != Data([0xD0, 0xCF, 0x11, 0xE0])
    }
    if images.contains(type) {
      guard let source = CGImageSourceCreateWithURL(file as CFURL, nil), CGImageSourceGetCount(source) > 0 else {
        return true
      }
      return isCutOff(file)
    }
    if media.contains(type) {
      return (try? await AVURLAsset(url: file).load(.isPlayable)) != true
    }
    return false
  }

  /// The system draws the missing part of a PNG in black.
  static func isCutOff(_ file: URL) -> Bool {
    guard let handle = try? FileHandle(forReadingFrom: file) else { return false }
    defer { try? handle.close() }
    guard (try? handle.read(upToCount: 4)) == Data([0x89, 0x50, 0x4E, 0x47]),
      let size = try? handle.seekToEnd()
    else { return false }
    try? handle.seek(toOffset: size > 1024 ? size - 1024 : 0)
    return (try? handle.readToEnd())?.range(of: Data("IEND".utf8)) == nil
  }
}
