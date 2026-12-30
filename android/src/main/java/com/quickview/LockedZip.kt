package com.quickview

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.min

/** The password is missing or wrong. */
class ZipPasswordException : IOException()

/**
 * Reads a ZIP with encrypted files, which Android's own ZipFile can't. Keep in
 * sync with ZipFolder.swift and ZipCipher.swift.
 */
class LockedZip(file: File) : Closeable {
  class Entry(
    val name: String,
    val locked: Boolean,
    val method: Int,
    val crc: Long,
    /** What the header of an encrypted file has to end with. */
    val check: Int,
    val packedSize: Long,
    val headerOffset: Long,
    /** 1 to 3. Null if it isn't AES. */
    val aesStrength: Int?
  ) {
    val isDirectory get() = name.endsWith("/") || name.endsWith("\\")
  }

  private val source = RandomAccessFile(file, "r")
  val entries: List<Entry> = try {
    readEntries()
  } catch (error: Exception) {
    source.close()
    throw error
  }

  override fun close() = source.close()

  private fun readEntries(): List<Entry> {
    // The directory is at the end, before a comment of up to 65535 bytes.
    val tail = bytes(maxOf(0, source.length() - 22 - 0xFFFF), min(source.length(), 22 + 0xFFFFL).toInt())
    val end = (tail.size - 22 downTo 0).firstOrNull { tail.number(it, 4) == 0x06054b50L } ?: throw ZipException("No end")
    val count = tail.number(end + 10, 2).toInt()
    val size = tail.number(end + 12, 4)
    val start = tail.number(end + 16, 4)
    if (count == 0xFFFF || start == 0xFFFFFFFFL || size > source.length()) throw ZipException("Too large")
    val directory = bytes(start, size.toInt())
    var at = 0
    return List(count) {
      if (directory.number(at, 4) != 0x02014b50L) throw ZipException("No entry")
      val flags = directory.number(at + 8, 2).toInt()
      val method = directory.number(at + 10, 2).toInt()
      val crc = directory.number(at + 16, 4)
      val nameLength = directory.number(at + 28, 2).toInt()
      val extraLength = directory.number(at + 30, 2).toInt()
      val extra = at + 46 + nameLength
      if (extra + extraLength > directory.size) throw EOFException()
      val aes = if (method == 99) aesField(directory, extra, extra + extraLength) else null
      Entry(
        name = String(directory, at + 46, nameLength, Charsets.UTF_8),
        locked = flags and 1 != 0,
        method = if (aes != null) directory.number(aes + 5, 2).toInt() else method,
        crc = crc,
        // With a size after the data, the checksum wasn't known yet.
        check = (if (flags and 8 != 0) directory.number(at + 13, 1) else crc shr 24).toInt(),
        packedSize = directory.number(at + 20, 4),
        headerOffset = directory.number(at + 42, 4),
        aesStrength = aes?.let { directory.number(it + 4, 1).toInt() }
      ).also { at = extra + extraLength + directory.number(at + 32, 2).toInt() }
    }
  }

  private fun aesField(data: ByteArray, from: Int, to: Int): Int {
    var at = from
    while (at + 11 <= to) {
      if (data.number(at, 2) == 0x9901L && data.number(at + 8, 1) in 1..3) return at + 4
      at += 4 + data.number(at + 2, 2).toInt()
    }
    throw ZipException("No AES field")
  }

  /** Read it to the end, because the checksum is only known then. */
  fun open(entry: Entry, password: String): InputStream {
    val header = bytes(entry.headerOffset, 30)
    if (header.number(0, 4) != 0x04034b50L) throw ZipException("No file")
    if (entry.method != 0 && entry.method != 8) throw ZipException("Unknown compression")
    val start = entry.headerOffset + 30 + header.number(26, 2) + header.number(28, 2)
    val end = start + entry.packedSize
    if (end > source.length()) throw EOFException()
    val plain = when {
      !entry.locked -> Part(start, end)
      entry.aesStrength != null -> aes(entry.aesStrength, start, end, password)
      else -> zipCrypto(start, end, entry.check, password)
    }
    val unpacked = if (entry.method == 0) plain else InflaterInputStream(plain, Inflater(true), 1 shl 14)
    // The newer kind of AES has no checksum. Its data was verified already.
    return if (entry.aesStrength != null) unpacked else Checked(unpacked, entry.crc)
  }

  private fun zipCrypto(start: Long, end: Long, check: Int, password: String): InputStream {
    val cipher = ZipCrypto(password)
    val header = bytes(start, 12).map { cipher.decrypt(it.toInt()) }
    if (header.last() and 0xFF != check) throw ZipPasswordException()
    val input = Part(start + 12, end)
    return Mapped(input) { buffer, offset, count ->
      for (index in offset until offset + count) buffer[index] = cipher.decrypt(buffer[index].toInt()).toByte()
    }
  }

  private fun aes(strength: Int, start: Long, end: Long, password: String): InputStream {
    val saltSize = 4 + strength * 4
    val keySize = 8 + strength * 8
    val bodyStart = start + saltSize + 2
    val bodyEnd = end - 10
    if (bodyEnd < bodyStart || password.isEmpty()) throw ZipPasswordException()
    val spec = PBEKeySpec(password.toCharArray(), bytes(start, saltSize), 1000, (keySize * 2 + 2) * 8)
    val keys = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    if (!keys.copyOfRange(keySize * 2, keys.size).contentEquals(bytes(start + saltSize, 2))) throw ZipPasswordException()

    val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(keys, keySize, keySize, "HmacSHA1")) }
    val buffer = ByteArray(1 shl 16)
    Part(bodyStart, bodyEnd).use { input ->
      while (true) mac.update(buffer, 0, input.read(buffer).takeIf { it > 0 } ?: break)
    }
    if (!mac.doFinal().copyOf(10).contentEquals(bytes(bodyEnd, 10))) throw ZipException("Changed")

    // Java's own counter mode counts in the other direction.
    val cipher = Cipher.getInstance("AES/ECB/NoPadding").apply {
      init(Cipher.ENCRYPT_MODE, SecretKeySpec(keys, 0, keySize, "AES"))
    }
    val counters = ByteArray(1 shl 12)
    var stream = ByteArray(0)
    var used = 0
    var counter = 0L
    return Mapped(Part(bodyStart, bodyEnd)) { bytes, offset, count ->
      for (index in offset until offset + count) {
        if (used == stream.size) {
          for (block in counters.indices step 16) {
            counter++
            for (byte in 0 until 8) counters[block + byte] = (counter ushr (8 * byte)).toByte()
          }
          stream = cipher.update(counters)
          used = 0
        }
        bytes[index] = (bytes[index].toInt() xor stream[used++].toInt()).toByte()
      }
    }
  }

  private fun bytes(offset: Long, count: Int): ByteArray {
    if (offset < 0 || count < 0 || offset + count > source.length()) throw EOFException()
    return ByteArray(count).also {
      source.seek(offset)
      source.readFully(it)
    }
  }

  private fun ByteArray.number(at: Int, count: Int): Long {
    if (at < 0 || at + count > size) throw EOFException()
    return (count - 1 downTo 0).fold(0L) { value, index -> value shl 8 or (this[at + index].toLong() and 0xFF) }
  }

  /** The bytes of the file from `position` to `end`. */
  private inner class Part(private var position: Long, private val end: Long) : InputStream() {
    override fun read(): Int {
      val one = ByteArray(1)
      return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
      if (count == 0) return 0
      if (position >= end) return -1
      source.seek(position)
      val read = source.read(buffer, offset, min(count.toLong(), end - position).toInt())
      if (read < 0) throw EOFException()
      position += read
      return read
    }
  }

  private class Mapped(input: InputStream, private val change: (ByteArray, Int, Int) -> Unit) : InputStream() {
    private val input = BufferedInputStream(input, 1 shl 14)

    override fun read(): Int {
      val one = ByteArray(1)
      return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(buffer: ByteArray, offset: Int, count: Int): Int =
      input.read(buffer, offset, count).also { if (it > 0) change(buffer, offset, it) }
  }

  private class Checked(private val input: InputStream, private val expected: Long) : InputStream() {
    private val crc = CRC32()

    override fun read(): Int {
      val one = ByteArray(1)
      return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(buffer: ByteArray, offset: Int, count: Int): Int {
      val read = input.read(buffer, offset, count)
      if (read > 0) crc.update(buffer, offset, read)
      if (read < 0 && crc.value != expected) throw ZipException("Wrong checksum")
      return read
    }

    override fun close() = input.close()
  }

  /** The original encryption of ZIP. Weak, but still the most common one. */
  private class ZipCrypto(password: String) {
    private var key0 = 0x12345678
    private var key1 = 0x23456789
    private var key2 = 0x34567890

    init {
      password.toByteArray().forEach { update(it.toInt()) }
    }

    fun decrypt(byte: Int): Int {
      val mask = key2 and 0xFFFF or 2
      val plain = (byte xor (mask * (mask xor 1) ushr 8)) and 0xFF
      update(plain)
      return plain
    }

    private fun update(byte: Int) {
      key0 = crc(key0, byte)
      key1 = (key1 + (key0 and 0xFF)) * 134775813 + 1
      key2 = crc(key2, key1 ushr 24)
    }

    private fun crc(value: Int, byte: Int) = TABLE[(value xor byte) and 0xFF] xor (value ushr 8)
  }

  private companion object {
    val TABLE = IntArray(256) { index ->
      (0 until 8).fold(index) { value, _ -> if (value and 1 != 0) 0xEDB88320.toInt() xor (value ushr 1) else value ushr 1 }
    }
  }
}
