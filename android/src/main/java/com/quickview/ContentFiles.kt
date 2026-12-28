package com.quickview

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Files behind content:// URIs, which file and photo pickers return. */
class ContentFiles(private val context: Context) {
  private class Info(val name: String, val size: Long?, val modified: Long?)

  /**
   * Copies the file into our cache. An unchanged file is copied only once.
   * Call off the main thread.
   */
  fun localCopy(uri: String): File = orFail {
    val source = Uri.parse(uri)
    val info = info(source)
    val key = Downloader.sha256("$source|${info.size}|${info.modified}")
    val file = File(File(LocalFiles.cacheRoot(context), "content-$key"), info.name)
    // Without a date we can't tell whether the file has changed.
    if (info.modified == null || !file.isFile) copy(source, file)
    file
  }

  /** Copies the file into `directory`, under its own name. */
  fun copyInto(directory: File, uri: Uri): File = orFail {
    File(directory, info(uri).name).also { copy(uri, it) }
  }

  fun nameOf(uri: String): String = orFail { info(Uri.parse(uri)).name }

  private fun info(uri: Uri): Info {
    val extension = context.contentResolver.getType(uri)?.let(LocalFiles::extensionForMime)
    // Providers may ignore a list of columns, or fail on ones they don't know.
    return context.contentResolver.query(uri, null, null, null, null).use { cursor ->
      val row = cursor?.takeIf { it.moveToFirst() }
      val name = row?.value(OpenableColumns.DISPLAY_NAME) { getString(it) }
      Info(
        DownloadNames.choose(name ?: "File", null, null, extension),
        row?.value(OpenableColumns.SIZE) { getLong(it) },
        row?.value(DocumentsContract.Document.COLUMN_LAST_MODIFIED) { getLong(it) }
          ?: row?.value(MediaStore.MediaColumns.DATE_MODIFIED) { getLong(it) }
      )
    }
  }

  private fun <T> Cursor.value(column: String, read: Cursor.(Int) -> T): T? =
    getColumnIndex(column).takeIf { it >= 0 && !isNull(it) }?.let { read(it) }

  private fun copy(uri: Uri, file: File) {
    file.parentFile?.mkdirs()
    // Written under another name first, so a half-copied file is never used.
    val partial = File(file.path + "-${System.nanoTime()}")
    try {
      val input = context.contentResolver.openInputStream(uri)
        ?: throw FileNotFoundException("The file is no longer available.")
      input.use { source -> partial.outputStream().use { source.copyTo(it) } }
      if (!partial.renameTo(file)) throw IOException("Could not save ${file.name}.")
    } finally {
      partial.delete()
    }
  }

  private fun <T> orFail(work: () -> T): T = try {
    work()
  } catch (error: QuickviewException) {
    throw error
  } catch (error: FileNotFoundException) {
    throw QuickviewException(QuickviewException.FILE_NOT_FOUND, error.message ?: "The file is gone.")
  } catch (error: SecurityException) {
    throw QuickviewException(
      QuickviewException.IO, "The app has no access to this file. Its permission may have expired."
    )
  } catch (error: Exception) {
    // Other apps' providers can throw anything.
    throw QuickviewException(QuickviewException.IO, error.message ?: "Could not read the file.")
  }

  companion object {
    fun isContent(uri: String) = uri.startsWith("content://", ignoreCase = true)
  }
}
