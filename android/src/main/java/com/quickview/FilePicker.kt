package com.quickview

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.util.UUID

class PickedFile(val file: File, val mimeType: String?)

/**
 * The system's file and photo pickers. Both run in another app, which gives us
 * access to the picked files only, so neither needs a permission.
 */
class FilePicker(private val context: Context, private val files: ContentFiles) {
  fun intent(media: Boolean, multiple: Boolean, mimeTypes: List<String>): Intent {
    val types = when {
      !media -> mimeTypes
      else -> listOf("image", "video").filter { kind ->
        mimeTypes.isEmpty() || mimeTypes.any { it.startsWith("$kind/", ignoreCase = true) }
      }.ifEmpty { listOf("image", "video") }.map { "$it/*" }
    }
    if (media && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      return Intent(MediaStore.ACTION_PICK_IMAGES).apply {
        types.singleOrNull()?.let { type = it }
        if (multiple) putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MediaStore.getPickImagesMaxLimit())
      }
    }
    return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      addCategory(Intent.CATEGORY_OPENABLE)
      type = types.singleOrNull() ?: "*/*"
      if (types.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
      putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple)
    }
  }

  /** Empty if the user cancelled. */
  fun uris(resultCode: Int, data: Intent?): List<Uri> {
    if (resultCode != Activity.RESULT_OK || data == null) return emptyList()
    val clip = data.clipData
    val uris = if (clip != null) List(clip.itemCount) { clip.getItemAt(it).uri } else listOf(data.data)
    // Another app sent these. A file:// URI could point at our own private files.
    return uris.filterNotNull().filter { it.scheme == "content" }.distinct()
  }

  /** Copies the files into our cache. Call off the main thread. */
  fun keep(uris: List<Uri>): List<PickedFile> = uris.map { uri ->
    val directory = File(LocalFiles.cacheRoot(context), "picked-${UUID.randomUUID()}")
    val file = files.copyInto(directory, uri)
    PickedFile(file, context.contentResolver.getType(uri))
  }

  companion object {
    const val REQUEST_CODE = 47_301

    fun noPicker(error: ActivityNotFoundException) = QuickviewException(
      QuickviewException.UNSUPPORTED, error.message ?: "This device has no app to pick files with."
    )
  }
}
