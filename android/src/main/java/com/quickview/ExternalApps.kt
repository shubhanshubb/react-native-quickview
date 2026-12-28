package com.quickview

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import java.io.File

/** Everything that hands a file to another app. Main thread only. */
object ExternalApps {
  fun share(context: Context, file: File) {
    val uri = LocalFiles.shareable(context, file)
    val intent = Intent(Intent.ACTION_SEND)
      .setType(LocalFiles.mimeType(file))
      .putExtra(Intent.EXTRA_STREAM, uri)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The share sheet needs this to read the file for its own preview.
    intent.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(intent, null))
  }

  fun confirmAndOpen(
    activity: Activity,
    name: String,
    open: () -> Unit,
    onOpened: () -> Unit,
    onError: (QuickviewException) -> Unit
  ) {
    val decline = {
      onError(QuickviewException(QuickviewException.CANCELLED, "The user chose not to leave the app."))
    }
    AlertDialog.Builder(activity)
      .setTitle(R.string.quickview_external_title)
      .setMessage(activity.getString(R.string.quickview_external_message, name))
      .setNegativeButton(R.string.quickview_cancel) { _, _ -> decline() }
      .setPositiveButton(R.string.quickview_open) { _, _ ->
        try {
          open()
          onOpened()
        } catch (error: QuickviewException) {
          onError(error)
        }
      }
      .setOnCancelListener { decline() }
      .show()
  }

  fun open(activity: Activity, file: File) {
    val intent = Intent(Intent.ACTION_VIEW)
      .setDataAndType(LocalFiles.shareable(activity, file), LocalFiles.mimeType(file))
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
      activity.startActivity(intent)
    } catch (error: ActivityNotFoundException) {
      throw QuickviewException(
        QuickviewException.UNSUPPORTED, "No installed app can open ${file.name}"
      )
    }
  }
}
