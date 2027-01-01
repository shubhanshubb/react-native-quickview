package com.quickview

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

object LocalFiles {
  fun cacheRoot(context: Context) = File(context.cacheDir, "react-native-quickview")

  /** An empty folder in our cache, for files that keep their own name. */
  fun newDirectory(context: Context, prefix: String): File {
    val directory = File(cacheRoot(context), "$prefix-${UUID.randomUUID()}")
    if (!directory.mkdirs()) throw QuickviewException(QuickviewException.IO, "Could not save the file.")
    return directory
  }

  /** Accepts a file:// URI or an absolute path. */
  fun existing(uri: String): File {
    val path = when {
      uri.startsWith("/") -> uri
      uri.startsWith("file://", ignoreCase = true) -> Uri.parse(uri).path
      else -> null
    } ?: throw QuickviewException(QuickviewException.INVALID_URI, "Not a local file: $uri")
    val file = File(path)
    if (!file.isFile) {
      throw QuickviewException(QuickviewException.FILE_NOT_FOUND, "No file at $path")
    }
    return file
  }

  fun mimeType(file: File): String =
    MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
      ?: "application/octet-stream"

  fun extensionForMime(mimeType: String): String? =
    MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.lowercase())

  /** A content:// URI that other apps can be allowed to read. */
  fun shareable(context: Context, file: File): Uri =
    try {
      FileProvider.getUriForFile(context, "${context.packageName}.quickview.provider", file)
    } catch (error: IllegalArgumentException) {
      throw QuickviewException(
        QuickviewException.IO, "Files in ${file.parent} can't be shared with other apps."
      )
    }
}
