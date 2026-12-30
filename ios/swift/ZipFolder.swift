import Compression
import CryptoKit
import Foundation

/// Unpacks a ZIP into the cache. iOS has no public API for this.
/// Every number in the file is checked, because it may be damaged.
enum ZipFolder {
  private static let maxFiles = 10_000
  private static let maxBytes: UInt64 = 2 << 30

  private struct Entry {
    let path: String
    let isDeflated: Bool
    let packedSize: Int
    let size: UInt64
    let headerOffset: Int
    let crc: UInt32
    let isLocked: Bool
    /// What the header of an encrypted file has to end with.
    let check: UInt8
    /// 1 to 3. Nil if it isn't AES.
    let aesStrength: Int?
  }

  /// Unpacked files of a locked ZIP are only found again by the same password,
  /// and until the app is closed.
  private static let session = UUID().uuidString

  /// The folder with the files. An unchanged ZIP is unpacked only once.
  static func unpack(_ file: URL, password: String? = nil) throws -> URL {
    let values = try? file.resourceValues(forKeys: [.fileSizeKey, .contentModificationDateKey])
    let key = "\(file.path)|\(values?.fileSize ?? 0)|\(values?.contentModificationDate?.timeIntervalSince1970 ?? 0)"
      + (password.map { "|\(session)|\($0)" } ?? "")
    let hash = SHA256.hash(data: Data(key.utf8)).map { String(format: "%02x", $0) }.joined()
    let folder = DownloadCache.root.appendingPathComponent("zip-\(hash)", isDirectory: true)
    if FileManager.default.fileExists(atPath: folder.path) { return folder }

    // Moved into place at the end, so a half-unpacked folder is never used.
    let partial = try DownloadCache.newDirectory(prefix: "unzip")
    defer { try? FileManager.default.removeItem(at: partial) }
    let data = try Data(contentsOf: file, options: .mappedIfSafe)
    let entries = try entries(of: data)
    if password == nil, entries.contains(where: \.isLocked) { throw locked }
    for entry in entries {
      let destination = partial.appendingPathComponent(entry.path, isDirectory: false)
      guard !FileManager.default.fileExists(atPath: destination.path) else { continue }
      try FileManager.default.createDirectory(
        at: destination.deletingLastPathComponent(), withIntermediateDirectories: true)
      try write(entry, of: data, password: password ?? "", to: destination)
    }
    try? FileManager.default.moveItem(at: partial, to: folder)
    guard FileManager.default.fileExists(atPath: folder.path) else {
      throw QuickviewError(.io, "The ZIP could not be unpacked.")
    }
    return folder
  }

  /// Every file in the folder, with its path inside it.
  static func list(_ folder: URL) -> [[String: Any]] {
    let paths = FileManager.default.enumerator(atPath: folder.path)?.allObjects as? [String] ?? []
    return paths.sorted { $0.localizedStandardCompare($1) == .orderedAscending }.compactMap { path in
      let file = folder.appendingPathComponent(path)
      let values = try? file.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey])
      guard values?.isRegularFile == true else { return nil }
      return ["uri": file.absoluteString, "path": path, "size": values?.fileSize ?? 0]
    }
  }

  private static func entries(of data: Data) throws -> [Entry] {
    guard data.count >= 22 else { throw damaged }
    // The directory is at the end, before a comment of up to 65535 bytes.
    let earliest = max(0, data.count - 22 - 0xFFFF)
    var end = data.count - 22
    while try number(data, end, 4) != 0x0605_4b50 {
      end -= 1
      if end < earliest { throw damaged }
    }
    let count = try number(data, end + 10, 2)
    var position = try number(data, end + 16, 4)
    if count == 0xFFFF || position == 0xFFFF_FFFF {
      throw QuickviewError(.unsupported, "This ZIP is too large to be opened here.")
    }
    guard count <= maxFiles else { throw tooLarge }

    var entries: [Entry] = []
    var total: UInt64 = 0
    for _ in 0..<count {
      guard try number(data, position, 4) == 0x0201_4b50 else { throw damaged }
      let flags = try number(data, position + 8, 2)
      var method = try number(data, position + 10, 2)
      let modified = try number(data, position + 12, 2)
      let crc = UInt32(try number(data, position + 16, 4))
      let packedSize = try number(data, position + 20, 4)
      let size = UInt64(try number(data, position + 24, 4))
      let nameLength = try number(data, position + 28, 2)
      let extraLength = try number(data, position + 30, 2)
      let commentLength = try number(data, position + 32, 2)
      let headerOffset = try number(data, position + 42, 4)
      let name = try bytes(data, position + 46, nameLength)
      let extra = try bytes(data, position + 46 + nameLength, extraLength)
      position += 46 + nameLength + extraLength + commentLength

      let text = String(data: name, encoding: .utf8) ?? String(data: name, encoding: .isoLatin1) ?? ""
      guard let path = safePath(text) else { continue }
      var strength: Int?
      if method == 99 {
        (strength, method) = try aesField(extra)
      }
      guard method == 0 || method == 8 else {
        throw QuickviewError(.unsupported, "This ZIP uses a compression that can't be opened here.")
      }
      total += size
      guard total <= maxBytes else { throw tooLarge }
      entries.append(
        Entry(path: path, isDeflated: method == 8, packedSize: packedSize, size: size, headerOffset: headerOffset,
          crc: crc, isLocked: flags & 1 != 0,
          // With a size after the data, the checksum wasn't known yet.
          check: UInt8(truncatingIfNeeded: flags & 8 != 0 ? modified >> 8 : Int(crc >> 24)), aesStrength: strength))
    }
    return entries
  }

  private static func aesField(_ extra: Data) throws -> (strength: Int, method: Int) {
    var position = 0
    while position + 11 <= extra.count {
      if try number(extra, position, 2) == 0x9901 {
        let strength = try number(extra, position + 8, 1)
        guard (1...3).contains(strength) else { throw damaged }
        return (strength, try number(extra, position + 9, 2))
      }
      position += 4 + (try number(extra, position + 2, 2))
    }
    throw damaged
  }

  /// The encrypted data without what surrounds it, and what decrypts it.
  private static func unlock(_ entry: Entry, _ packed: Data, _ password: String) throws -> (Data, ZipCipher) {
    if let strength = entry.aesStrength {
      let saltSize = ZipAesCipher.saltSize(strength: strength)
      let bodySize = packed.count - saltSize - 2 - ZipAesCipher.macSize
      guard bodySize >= 0 else { throw damaged }
      let body = try bytes(packed, saltSize + 2, bodySize)
      guard
        let cipher = try ZipAesCipher(
          password: password, strength: strength, salt: try bytes(packed, 0, saltSize),
          verifier: try bytes(packed, saltSize, 2), body: body,
          mac: try bytes(packed, saltSize + 2 + bodySize, ZipAesCipher.macSize))
      else { throw locked }
      return (body, cipher)
    }
    let size = ZipCryptoCipher.headerSize
    guard
      let cipher = ZipCryptoCipher(password: password, header: try bytes(packed, 0, size), check: entry.check)
    else { throw locked }
    return (try bytes(packed, size, packed.count - size), cipher)
  }

  /// Nil for folders, for files the system added, and for paths that would
  /// lead out of the folder.
  static func safePath(_ name: String) -> String? {
    let name = name.replacingOccurrences(of: "\\", with: "/")
    guard !name.hasSuffix("/"), !name.contains("\0") else { return nil }
    let parts = name.split(separator: "/").filter { $0 != "." }
    guard let last = parts.last, last != ".DS_Store", parts.first != "__MACOSX", !parts.contains("..") else {
      return nil
    }
    return parts.joined(separator: "/")
  }

  private static func write(_ entry: Entry, of data: Data, password: String, to destination: URL) throws {
    // The older encryption accepts some wrong passwords, and then the data makes no sense.
    let isUnsure = entry.isLocked && entry.aesStrength == nil
    do { try unpack(entry, of: data, password: password, to: destination) } catch let error as QuickviewError
      where isUnsure && error.message == damaged.message { throw locked }
  }

  private static func unpack(_ entry: Entry, of data: Data, password: String, to destination: URL) throws {
    let header = entry.headerOffset
    guard try number(data, header, 4) == 0x0403_4b50 else { throw damaged }
    let start = header + 30 + (try number(data, header + 26, 2)) + (try number(data, header + 28, 2))
    var packed = try bytes(data, start, entry.packedSize)
    var cipher: ZipCipher?
    if entry.isLocked { (packed, cipher) = try unlock(entry, packed, password) }

    guard FileManager.default.createFile(atPath: destination.path, contents: nil) else {
      throw QuickviewError(.io, "There may not be enough space to unpack the ZIP.")
    }
    let output = try FileHandle(forWritingTo: destination)
    defer { try? output.close() }
    var written: UInt64 = 0
    var crc: UInt32 = 0xFFFF_FFFF
    // Stops a file that unpacks to more than it says.
    func append(_ chunk: Data) throws {
      written += UInt64(chunk.count)
      guard written <= entry.size else { throw damaged }
      if cipher != nil { crc = ZipCrc.update(crc, chunk) }
      try output.write(contentsOf: chunk)
    }
    var offset = packed.startIndex
    func read(_ length: Int) throws -> Data? {
      let next = min(offset + length, packed.endIndex)
      defer { offset = next }
      guard offset < next else { return nil }
      let chunk = packed.subdata(in: offset..<next)
      return try cipher?.decrypt(chunk) ?? chunk
    }

    if !entry.isDeflated {
      while let chunk = try autoreleasepool(invoking: { try read(1 << 16) }) { try append(chunk) }
    } else if entry.size > 0 {
      let filter: InputFilter<Data>
      do {
        filter = try InputFilter(.decompress, using: .zlib) { try read($0) }
      } catch { throw damaged }
      while true {
        let more = try autoreleasepool { () -> Bool in
          let chunk: Data?
          do { chunk = try filter.readData(ofLength: 1 << 16) } catch { throw damaged }
          guard let chunk, !chunk.isEmpty else { return false }
          try append(chunk)
          return true
        }
        if !more { break }
      }
    }
    guard written == entry.size else { throw damaged }
    // AES was verified before, and may have no checksum.
    if cipher != nil, entry.aesStrength == nil, ~crc != entry.crc { throw damaged }
  }

  private static func number(_ data: Data, _ offset: Int, _ length: Int) throws -> Int {
    try bytes(data, offset, length).reversed().reduce(0) { $0 << 8 | Int($1) }
  }

  private static func bytes(_ data: Data, _ offset: Int, _ length: Int) throws -> Data {
    guard offset >= 0, length >= 0, offset <= data.count, length <= data.count - offset else { throw damaged }
    let start = data.startIndex + offset
    return data[start..<start + length]
  }

  private static let locked = QuickviewError(.password, "This ZIP is protected with a password.")
  static let damaged = QuickviewError(.io, "This ZIP is damaged.")
  private static let tooLarge = QuickviewError(.tooLarge, "This ZIP has too many files, or is too large.")
}
