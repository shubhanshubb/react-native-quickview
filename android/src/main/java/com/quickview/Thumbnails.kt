package com.quickview

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

object Thumbnails {
  /** Fits the thumbnail inside width x height pixels. Call off the main thread. */
  fun create(file: File, cacheRoot: File, width: Int, height: Int): File {
    // The date and size make an edited file get a new thumbnail.
    val key = Downloader.sha256("${file.path}|${file.lastModified()}|${file.length()}|$width|$height")
    return cached(key, cacheRoot, file.name) { render(file, width, height) }
  }

  /** Reads only the parts of the video that it needs, if the server allows it. */
  fun createForRemoteVideo(url: String, cacheRoot: File, width: Int, height: Int): File =
    cached(Downloader.sha256("$url|$width|$height"), cacheRoot, url) {
      fit(videoFrame(url, width, height) { setDataSource(url, emptyMap()) }, width, height)
    }

  private fun cached(key: String, cacheRoot: File, name: String, render: () -> Bitmap): File {
    val folder = File(cacheRoot, "thumbnails")
    listOf("jpg", "png").map { File(folder, "$key.$it") }.firstOrNull { it.isFile }?.let { return it }

    val bitmap = try {
      render()
    } catch (error: QuickviewException) {
      throw error
    } catch (error: Exception) {
      throw QuickviewException(QuickviewException.IO, "Can't read $name: ${error.message}")
    }
    // Photos and videos are far smaller as JPEG, which has no transparency.
    val isOpaque = !bitmap.hasAlpha()
    val format = if (isOpaque) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
    val output = File(folder, if (isOpaque) "$key.jpg" else "$key.png")
    folder.mkdirs()
    // Written under another name first, so a half-written file is never used.
    val partial = File(output.path + "-${System.nanoTime()}")
    try {
      partial.outputStream().use { bitmap.compress(format, 85, it) }
      if (!partial.renameTo(output)) {
        throw QuickviewException(QuickviewException.IO, "Could not save the thumbnail.")
      }
    } finally {
      partial.delete()
    }
    return output
  }

  private fun render(file: File, width: Int, height: Int): Bitmap {
    val mimeType = LocalFiles.mimeType(file)
    return when {
      FileTypes.viewerFor(file.extension, Build.VERSION.SDK_INT) == ViewerKind.IMAGE ->
        // Decode a little larger, then scale down smoothly.
        fit(Images.bitmap(file, maxOf(width, height) * 2), width, height)
      file.extension.equals("pdf", ignoreCase = true) -> pdf(file, width, height)
      mimeType.startsWith("video/") -> 
        fit(videoFrame(file.name, width, height) { setDataSource(file.path) }, width, height)
      else -> throw QuickviewException(
        QuickviewException.UNSUPPORTED, "No thumbnail for ${file.name}"
      )
    }
  }

  private fun pdf(file: File, width: Int, height: Int): Bitmap =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
      PdfRenderer(descriptor).use { renderer ->
        renderer.openPage(0).use { page ->
          val scale = min(width / page.width.toFloat(), height / page.height.toFloat())
          val bitmap = createBitmap(
            (page.width * scale).roundToInt().coerceAtLeast(1),
            (page.height * scale).roundToInt().coerceAtLeast(1)
          )
          bitmap.eraseColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap
        }
      }
    }

  private fun videoFrame(
    name: String, width: Int, height: Int, setSource: MediaMetadataRetriever.() -> Unit
  ): Bitmap {
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setSource()
      val frame = smallFrame(retriever, width, height) ?: retriever.getFrameAtTime(-1)
        ?: throw QuickviewException(QuickviewException.UNSUPPORTED, "No thumbnail for $name")
      return frame.apply { setHasAlpha(false) }
    } finally {
      retriever.release()
    }
  }

  /** A full frame of a 4K video takes over 30 MB. Null if it isn't larger than needed. */
  private fun smallFrame(retriever: MediaMetadataRetriever, width: Int, height: Int): Bitmap? {
    if (Build.VERSION.SDK_INT < 27) return null
    val sides = listOf(
      MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
    ).map { retriever.extractMetadata(it)?.toIntOrNull() ?: return null }
    if (sides.max() <= maxOf(width, height)) return null
    return retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, width, height)
  }

  private fun fit(bitmap: Bitmap, width: Int, height: Int): Bitmap {
    val scale = min(width / bitmap.width.toFloat(), height / bitmap.height.toFloat())
    if (scale >= 1) return bitmap
    return bitmap.scale(
      (bitmap.width * scale).roundToInt().coerceAtLeast(1),
      (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    )
  }
}
