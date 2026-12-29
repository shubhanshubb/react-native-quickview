package com.quickview

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException

/** Copies a file to where the user's gallery and file apps can find it. */
object SaveToDevice {
  /** Needs no permission. Returns the name of the folder. */
  @RequiresApi(29)
  fun save(context: Context, file: File): String {
    val mimeType = LocalFiles.mimeType(file)
    val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
    val (collection, folder) = when (mimeType.substringBefore('/')) {
      "image" -> MediaStore.Images.Media.getContentUri(volume) to Environment.DIRECTORY_PICTURES
      "video" -> MediaStore.Video.Media.getContentUri(volume) to Environment.DIRECTORY_MOVIES
      "audio" -> MediaStore.Audio.Media.getContentUri(volume) to Environment.DIRECTORY_MUSIC
      else -> MediaStore.Downloads.getContentUri(volume) to Environment.DIRECTORY_DOWNLOADS
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
      put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
      put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
      put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
      // Hidden from other apps until the copy is complete.
      put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val saved = resolver.insert(collection, values) ?: throw IOException("Could not create the file")
    try {
      copy(context, file, saved)
      resolver.update(saved, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
    } catch (error: Exception) {
      resolver.delete(saved, null, null)
      throw error
    }
    return folder
  }

  /** Before Android 10, saving without a permission needs a place that the user chose. */
  fun chooseDestination(file: File): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE)
    .setType(LocalFiles.mimeType(file))
    .putExtra(Intent.EXTRA_TITLE, file.name)

  const val REQUEST_CODE = 47_302

  fun copy(context: Context, file: File, destination: Uri) {
    val output = context.contentResolver.openOutputStream(destination)
      ?: throw IOException("Could not open the file")
    output.use { file.inputStream().use { input -> input.copyTo(it) } }
  }
}
