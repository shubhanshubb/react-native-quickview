package com.quickview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import kotlin.math.min

/** Loads the images for a grid, and keeps recent ones in memory. Main thread only. */
class GridImages(private val context: Context) {
  /** Stops the work when the tile is reused. */
  class Load {
    @Volatile var cancelled = false
      private set
    var onCancel: (() -> Unit)? = null

    fun cancel() {
      cancelled = true
      onCancel?.invoke()
    }
  }

  var headers = emptyMap<String, String>()
  private val main = Handler(Looper.getMainLooper())
  private val network = Executors.newFixedThreadPool(6)
  private val decoding = Executors.newFixedThreadPool(2)
  private val root = LocalFiles.cacheRoot(context)
  private val downloader = Downloader(root, context.cacheDir, network, LocalFiles::extensionForMime)
  private val memory = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
    override fun sizeOf(key: String, bitmap: Bitmap) = bitmap.allocationByteCount
  }

  /** `done` runs right away if the image is in memory. It gets null if there is no image. */
  fun load(uri: String, fileName: String?, side: Int, done: (Bitmap?) -> Unit): Load? {
    // Steps, so that changing the columns a little reuses the same image.
    val rounded = min((side + 199) / 200 * 200, 1200)
    val key = "$uri|$rounded"
    memory[key]?.let {
      done(it)
      return null
    }
    val load = Load()
    val finish: (Bitmap?) -> Unit = { bitmap ->
      main.post {
        if (bitmap != null) memory.put(key, bitmap)
        if (!load.cancelled) done(bitmap)
      }
    }
    if (uri.startsWith("http://", true) || uri.startsWith("https://", true)) {
      // The same request as the gallery makes, so it finds this copy.
      val request = DownloadRequest(
        UUID.randomUUID().toString(), uri, fileName, headers, skipWebPages = true
      )
      load.onCancel = { downloader.cancel(request.id) }
      downloader.download(request, onProgress = { _, _ -> }) { result ->
        val file = result.getOrNull()
        if (file == null) finish(null) else decode(load, rounded, finish) { file }
      }
    } else {
      decode(load, rounded, finish) {
        if (ContentFiles.isContent(uri)) ContentFiles(context).localCopy(uri) else LocalFiles.existing(uri)
      }
    }
    return load
  }

  private fun decode(load: Load, side: Int, finish: (Bitmap?) -> Unit, file: () -> File) {
    try {
      decoding.execute {
        if (load.cancelled) return@execute
        // It has to cover the tile, and wide photos are fitted by their width.
        val size = side * 3 / 2
        finish(runCatching {
          BitmapFactory.decodeFile(Thumbnails.create(file(), root, size, size).path)
        }.getOrNull())
      }
    } catch (error: RejectedExecutionException) {
      // The grid is gone.
    }
  }

  fun release() {
    downloader.cancelAll()
    network.shutdown()
    decoding.shutdown()
    memory.evictAll()
  }
}
