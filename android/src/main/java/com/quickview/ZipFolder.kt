package com.quickview

import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** Unpacks a ZIP into the cache. */
class ZipFolder(
  private val cacheRoot: File,
  private val maxFiles: Int = 10_000,
  private val maxBytes: Long = 2L shl 30
) {
  /** The folder with the files. An unchanged ZIP is unpacked only once. */
  fun unpack(file: File, password: String? = null): File {
    val secret = if (password == null) "" else "|$session|$password"
    val key = Downloader.sha256("${file.path}|${file.length()}|${file.lastModified()}$secret")
    val folder = File(cacheRoot, "zip-$key")
    if (folder.isDirectory) return folder

    // Moved into place at the end, so a half-unpacked folder is never used.
    val partial = File(cacheRoot, "unzip-${System.nanoTime()}")
    try {
      if (!partial.mkdirs()) throw IOException("The ZIP could not be unpacked.")
      // If it can't be read at all, ZipFile says why.
      val locked = runCatching { LockedZip(file) }.getOrNull()
      if (locked?.entries?.any { it.locked } == true) {
        locked.use { zip ->
          if (password == null) throw ZipPasswordException()
          unpack(zip.entries, partial, { it.name }, { it.isDirectory }) { entry -> openLocked(zip, entry, password) }
        }
      } else {
        locked?.close()
        ZipFile(file).use { zip ->
          unpack(zip.entries().toList(), partial, { it.name }, { it.isDirectory }) { zip.getInputStream(it) }
        }
      }
      if (!partial.renameTo(folder) && !folder.isDirectory) throw IOException("The ZIP could not be unpacked.")
    } catch (error: ZipPasswordException) {
      throw QuickviewException(QuickviewException.PASSWORD, "This ZIP is protected with a password.")
    } catch (error: ZipException) {
      throw damaged(error)
    } catch (error: IllegalArgumentException) {
      // Names that aren't valid text.
      throw damaged(error)
    } catch (error: java.io.EOFException) {
      throw damaged(error)
    } finally {
      partial.deleteRecursively()
    }
    return folder
  }

  /** The older encryption accepts some wrong passwords, and then the data makes no sense. */
  private fun openLocked(zip: LockedZip, entry: LockedZip.Entry, password: String): InputStream {
    val input = zip.open(entry, password)
    if (!entry.locked || entry.aesStrength != null) return input
    return object : FilterInputStream(input) {
      override fun read(buffer: ByteArray, offset: Int, count: Int) = try {
        super.read(buffer, offset, count)
      } catch (error: IOException) {
        throw ZipPasswordException()
      }
    }
  }

  private fun <T> unpack(
    entries: List<T>, folder: File, nameOf: (T) -> String, isFolder: (T) -> Boolean, open: (T) -> InputStream?
  ) {
    if (entries.size > maxFiles) throw tooLarge()
    var total = 0L
    val buffer = ByteArray(1 shl 16)
    for (entry in entries) {
      val path = if (isFolder(entry)) null else safePath(nameOf(entry))
      val target = path?.let { File(folder, it) } ?: continue
      if (target.exists()) continue
      target.parentFile?.mkdirs()
      val input = open(entry) ?: throw ZipException("No data")
      input.use { source ->
        target.outputStream().use { output ->
          while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            // Counted here, because the sizes in the file may be wrong.
            total += count
            if (total > maxBytes) throw tooLarge()
            output.write(buffer, 0, count)
          }
        }
      }
    }
  }

  private fun damaged(cause: Exception) =
    QuickviewException(QuickviewException.IO, "This ZIP is damaged.").apply { initCause(cause) }

  private fun tooLarge() =
    QuickviewException(QuickviewException.TOO_LARGE, "This ZIP has too many files, or is too large.")

  companion object {
    /**
     * Unpacked files of a locked ZIP are only found again by the same password,
     * and until the app is closed.
     */
    private val session = java.util.UUID.randomUUID().toString()

    /** Null for files the system added, and for paths that would lead out of the folder. */
    fun safePath(name: String): String? {
      val parts = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
      return when {
        parts.isEmpty() || '\u0000' in name || ".." in parts -> null
        parts.first() == "__MACOSX" || parts.last() == ".DS_Store" -> null
        else -> parts.joinToString("/")
      }
    }

    /** Every file in the folder, with its path inside it. */
    fun list(folder: File): List<Pair<String, File>> =
      folder.walk().filter { it.isFile }.map { it.relativeTo(folder).path to it }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first }).toList()
  }
}
