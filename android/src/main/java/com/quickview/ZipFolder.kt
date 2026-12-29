package com.quickview

import java.io.File
import java.io.IOException
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** Unpacks a ZIP into the cache. */
class ZipFolder(
  private val cacheRoot: File,
  private val maxFiles: Int = 10_000,
  private val maxBytes: Long = 2L shl 30
) {
  /** The folder with the files. An unchanged ZIP is unpacked only once. */
  fun unpack(file: File): File {
    val key = Downloader.sha256("${file.path}|${file.length()}|${file.lastModified()}")
    val folder = File(cacheRoot, "zip-$key")
    if (folder.isDirectory) return folder

    // Moved into place at the end, so a half-unpacked folder is never used.
    val partial = File(cacheRoot, "unzip-${System.nanoTime()}")
    try {
      if (!partial.mkdirs()) throw IOException("The ZIP could not be unpacked.")
      ZipFile(file).use { unpack(it, partial) }
      if (!partial.renameTo(folder) && !folder.isDirectory) throw IOException("The ZIP could not be unpacked.")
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

  private fun unpack(zip: ZipFile, folder: File) {
    if (zip.size() > maxFiles) throw tooLarge()
    var total = 0L
    val buffer = ByteArray(1 shl 16)
    for (entry in zip.entries()) {
      val path = if (entry.isDirectory) null else safePath(entry.name)
      val target = path?.let { File(folder, it) } ?: continue
      if (target.exists()) continue
      target.parentFile?.mkdirs()
      val input = zip.getInputStream(entry) ?: throw ZipException("No data")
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
    QuickviewException(QuickviewException.IO, "This ZIP is damaged, or protected with a password.").apply { initCause(cause) }

  private fun tooLarge() =
    QuickviewException(QuickviewException.TOO_LARGE, "This ZIP has too many files, or is too large.")

  companion object {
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
