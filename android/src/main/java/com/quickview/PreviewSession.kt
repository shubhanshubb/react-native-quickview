package com.quickview

import java.io.File
import java.lang.ref.WeakReference

class PreviewItem(
  val title: String?,
  val subtitle: String?,
  val caption: String?,
  file: File? = null,
  /** For the row of thumbnails. Empty if there is none until it is downloaded. */
  val image: String = "",
  /** Its extension, in capitals. */
  val label: String = ""
) {
  /** Null while it is downloading, or if it `failed`. */
  var file: File? = file
    private set
  var failed = false
    private set

  fun set(file: File?) {
    this.file = file
    failed = file == null
  }
}

/** Connects the module to the viewer activity. Main thread only. */
class PreviewSession(
  val id: String,
  val items: List<PreviewItem>,
  /** Kept up to date, so the viewer can be recreated on the same file. */
  var index: Int,
  val onShown: () -> Unit,
  val onClosed: () -> Unit,
  val showThumbnails: Boolean = false,
  val onIndexChange: (Int) -> Unit = {}
) {
  /** Read from other threads. */
  @Volatile var closed = false
    private set

  /** Set if a tile of a grid was tapped. Every file has its own tile then. */
  var grid: WeakReference<GridView>? = null

  /** Set by the viewer. */
  var onItemChanged: ((Int) -> Unit)? = null

  /** Null means that it can't be shown. */
  fun setFile(index: Int, file: File?) {
    val item = items.getOrNull(index) ?: return
    item.set(file)
    onItemChanged?.invoke(index)
  }

  fun close() {
    if (closed) return
    closed = true
    onItemChanged = null
    current = null
    onClosed()
  }

  companion object {
    var current: PreviewSession? = null
  }
}
