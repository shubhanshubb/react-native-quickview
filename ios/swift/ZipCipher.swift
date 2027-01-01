import CommonCrypto
import Foundation

/// Decrypts one file of a ZIP, a part at a time and in order.
protocol ZipCipher: AnyObject {
  func decrypt(_ data: Data) throws -> Data
}

enum ZipCrc {
  static let table: [UInt32] = (0..<256).map { index in
    (0..<8).reduce(UInt32(index)) { value, _ in value & 1 != 0 ? 0xEDB8_8320 ^ (value >> 1) : value >> 1 }
  }

  /// Start with 0xFFFFFFFF, and invert the bits at the end.
  static func update(_ crc: UInt32, _ byte: UInt8) -> UInt32 {
    table[Int((crc ^ UInt32(byte)) & 0xFF)] ^ (crc >> 8)
  }

  static func update(_ crc: UInt32, _ data: Data) -> UInt32 {
    table.withUnsafeBufferPointer { table in
      data.reduce(crc) { table[Int(($0 ^ UInt32($1)) & 0xFF)] ^ ($0 >> 8) }
    }
  }
}

/// The original encryption of ZIP. Weak, but still the most common one.
final class ZipCryptoCipher: ZipCipher {
  static let headerSize = 12
  private var key0: UInt32 = 0x1234_5678
  private var key1: UInt32 = 0x2345_6789
  private var key2: UInt32 = 0x3456_7890

  /// Nil if the password is wrong. One in 256 wrong ones gets through.
  init?(password: String, header: Data, check: UInt8) {
    password.utf8.forEach(update)
    guard header.count == Self.headerSize, decrypt(header).last == check else { return nil }
  }

  func decrypt(_ data: Data) -> Data {
    var result = Data(count: data.count)
    result.withUnsafeMutableBytes { (output: UnsafeMutableRawBufferPointer) -> Void in
      for (index, byte) in data.enumerated() {
        let mask = UInt16(truncatingIfNeeded: key2) | 2
        let plain = byte ^ UInt8(truncatingIfNeeded: (mask &* (mask ^ 1)) >> 8)
        update(plain)
        output[index] = plain
      }
    }
    return result
  }

  private func update(_ byte: UInt8) {
    key0 = ZipCrc.update(key0, byte)
    key1 = (key1 &+ (key0 & 0xFF)) &* 134_775_813 &+ 1
    key2 = ZipCrc.update(key2, UInt8(truncatingIfNeeded: key1 >> 24))
  }
}

/// AES as WinZip, 7-Zip and others write it.
final class ZipAesCipher: ZipCipher {
  static let macSize = 10
  private var cryptor: CCCryptorRef?
  private var counter: UInt64 = 0
  private var stream = Data()

  static func saltSize(strength: Int) -> Int { 4 + strength * 4 }

  /// Nil if the password is wrong. `body` is all of the encrypted data.
  init?(password: String, strength: Int, salt: Data, verifier: Data, body: Data, mac: Data) throws {
    let keySize = 8 + strength * 8
    var keys = [UInt8](repeating: 0, count: keySize * 2 + 2)
    let passwordBytes = Array(password.utf8).map { CChar(bitPattern: $0) }
    let saltBytes = [UInt8](salt)
    CCKeyDerivationPBKDF(
      CCPBKDFAlgorithm(kCCPBKDF2), passwordBytes, passwordBytes.count, saltBytes, saltBytes.count,
      CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA1), 1000, &keys, keys.count)
    guard Data(keys.suffix(2)) == verifier else { return nil }

    var digest = [UInt8](repeating: 0, count: Int(CC_SHA1_DIGEST_LENGTH))
    let macKey = Array(keys[keySize..<keySize * 2])
    body.withUnsafeBytes { (bytes: UnsafeRawBufferPointer) -> Void in
      CCHmac(CCHmacAlgorithm(kCCHmacAlgSHA1), macKey, macKey.count, bytes.baseAddress, bytes.count, &digest)
    }
    guard Data(digest.prefix(Self.macSize)) == mac else { throw ZipFolder.damaged }

    CCCryptorCreate(
      CCOperation(kCCEncrypt), CCAlgorithm(kCCAlgorithmAES), CCOptions(kCCOptionECBMode),
      Array(keys[..<keySize]), keySize, nil, &cryptor)
    guard cryptor != nil else { throw ZipFolder.damaged }
  }

  deinit {
    if let cryptor { CCCryptorRelease(cryptor) }
  }

  func decrypt(_ data: Data) throws -> Data {
    while stream.count < data.count { try extendStream(by: data.count - stream.count) }
    var result = Data(count: data.count)
    result.withUnsafeMutableBytes { (output: UnsafeMutableRawBufferPointer) -> Void in
      data.withUnsafeBytes { (input: UnsafeRawBufferPointer) -> Void in
        stream.withUnsafeBytes { (mask: UnsafeRawBufferPointer) -> Void in
          for index in 0..<input.count { output[index] = input[index] ^ mask[index] }
        }
      }
    }
    stream = Data(stream.dropFirst(data.count))
    return result
  }

  /// The system's own counter mode counts in the other direction.
  private func extendStream(by count: Int) throws {
    let blocks = (count + 15) / 16
    var counters = Data(count: blocks * 16)
    counters.withUnsafeMutableBytes { (bytes: UnsafeMutableRawBufferPointer) -> Void in
      for block in 0..<blocks {
        counter += 1
        bytes.storeBytes(of: counter.littleEndian, toByteOffset: block * 16, as: UInt64.self)
      }
    }
    var encrypted = Data(count: counters.count)
    var written = 0
    let status = encrypted.withUnsafeMutableBytes { (output: UnsafeMutableRawBufferPointer) -> CCCryptorStatus in
      counters.withUnsafeBytes { (input: UnsafeRawBufferPointer) -> CCCryptorStatus in
        CCCryptorUpdate(cryptor, input.baseAddress, input.count, output.baseAddress, output.count, &written)
      }
    }
    guard status == kCCSuccess, written == counters.count else { throw ZipFolder.damaged }
    stream.append(encrypted)
  }
}
