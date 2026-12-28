package com.quickview

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.IOException
import java.util.UUID

class Clipboard(private val context: Context) {
  private val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

  /** Doesn't read the content, so Android shows no "pasted from" notice. */
  fun hasContent(): Boolean = manager.hasPrimaryClip()

  /**
   * Returns a web link as it is. Anything else is copied into our cache and
   * returned as a file:// URI. Call off the main thread.
   */
  fun read(): String? {
    val item = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return null
    item.uri?.takeIf { it.scheme == "content" }?.let { return Uri.fromFile(copy(it)).toString() }
    val text = item.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() } ?: return null
    val trimmed = text.trim()
    if (LINK.matches(trimmed)) return trimmed
    return Uri.fromFile(newFile("Pasted text.txt").apply { writeText(text) }).toString()
  }

  private fun copy(uri: Uri): File {
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri)
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
      ?.use { if (it.moveToFirst()) it.getString(0) else null }
    val extension = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
    val file = newFile(DownloadNames.choose(name ?: "Pasted file", null, null, extension))
    try {
      val input = resolver.openInputStream(uri) ?: throw IOException("The file is no longer available.")
      input.use { source -> file.outputStream().use { source.copyTo(it) } }
    } catch (error: Exception) {
      // Also a SecurityException, when the other app's permission has expired.
      file.parentFile?.deleteRecursively()
      throw QuickviewException(QuickviewException.IO, error.message ?: "Could not read the clipboard.")
    }
    return file
  }

  private fun newFile(name: String): File {
    val directory = File(LocalFiles.cacheRoot(context), "clipboard-${UUID.randomUUID()}")
    if (!directory.mkdirs()) {
      throw QuickviewException(QuickviewException.IO, "Could not save the clipboard content.")
    }
    return File(directory, name)
  }

  private companion object {
    val LINK = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
  }
}
