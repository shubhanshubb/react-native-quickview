package com.quickview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

class Clipboard(private val context: Context, private val files: ContentFiles) {
  private val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

  /** Doesn't read the content, so Android shows no "pasted from" notice. */
  fun hasContent(): Boolean = manager.hasPrimaryClip()

  /**
   * Returns a web link as it is. Anything else is copied into our cache and
   * returned as a file:// URI. Call off the main thread.
   */
  fun read(): String? {
    val item = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0) ?: return null
    item.uri?.takeIf { it.scheme == "content" }?.let { return Uri.fromFile(files.copyInto(newDirectory(), it)).toString() }
    val text = item.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() } ?: return null
    val trimmed = text.trim()
    if (LINK.matches(trimmed)) return trimmed
    return Uri.fromFile(File(newDirectory(), "Pasted text.txt").apply { writeText(text) }).toString()
  }

  fun write(file: File) {
    val uri = LocalFiles.shareable(context, file)
    manager.setPrimaryClip(ClipData.newUri(context.contentResolver, file.name, uri))
  }

  private fun newDirectory(): File {
    val directory = File(LocalFiles.cacheRoot(context), "clipboard-${UUID.randomUUID()}")
    if (!directory.mkdirs()) {
      throw QuickviewException(QuickviewException.IO, "Could not save the clipboard content.")
    }
    return directory
  }

  private companion object {
    val LINK = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
  }
}
