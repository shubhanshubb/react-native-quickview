package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.quickview.FileIcon
import com.quickview.GridImages
import com.quickview.PreviewItem
import com.quickview.R

/**
 * Small images of every file in the gallery. The current one is in the middle,
 * and sliding the row goes through the files.
 */
@SuppressLint("ViewConstructor")
class ThumbnailStrip(
  context: Context,
  private val items: List<PreviewItem>,
  private var selected: Int,
  private val onSelect: (Int) -> Unit
) : RecyclerView(context) {
  private val images = GridImages(context)
  private val list = LinearLayoutManager(context, HORIZONTAL, false)
  /** True from the first touch until the row stops. */
  private var isSliding = false
  private val open = Runnable { onSelect(selected) }

  init {
    // Tiles outside the screen would keep an old highlight.
    list.isItemPrefetchEnabled = false
    setItemViewCacheSize(0)
    LinearSnapHelper().attachToRecyclerView(this)
    addOnScrollListener(object : OnScrollListener() {
      override fun onScrollStateChanged(view: RecyclerView, state: Int) {
        if (state == SCROLL_STATE_DRAGGING) {
          isSliding = true
        } else if (state == SCROLL_STATE_IDLE && isSliding) {
          isSliding = false
          removeCallbacks(open)
          open.run()
        }
      }

      override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
        if (!isSliding) return
        val tile = findChildViewUnder(width / 2f, height / 2f) ?: return
        val position = getChildAdapterPosition(tile)
        if (position == NO_POSITION || position == selected) return
        highlight(position)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        // A fast slide shouldn't open, or download, every file on the way.
        removeCallbacks(open)
        postDelayed(open, 100)
      }
    })
    layoutManager = list
    adapter = Tiles()
    itemAnimator = null
    overScrollMode = OVER_SCROLL_NEVER
    clipToPadding = false
  }

  fun select(position: Int) {
    // The row is ahead of the pages while it slides.
    if (isSliding || position == selected) return
    highlight(position)
    center()
  }

  fun update(position: Int) = adapter?.notifyItemChanged(position)

  fun release() {
    removeCallbacks(open)
    images.release()
  }

  private fun highlight(position: Int) {
    val previous = selected
    selected = position
    for (changed in listOf(previous, position)) {
      (findViewHolderForAdapterPosition(changed) as? Tile)?.setCurrent(changed == position)
    }
  }

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
    super.onSizeChanged(width, height, oldWidth, oldHeight)
    if (width == oldWidth) return
    // Lets the first and the last one reach the middle too.
    val side = (width - dp(WIDTH)) / 2
    post {
      setPadding(side, 0, side, 0)
      list.scrollToPositionWithOffset(selected, 0)
    }
  }

  private fun center() = list.startSmoothScroll(object : LinearSmoothScroller(context) {
    override fun calculateDtToFit(viewStart: Int, viewEnd: Int, boxStart: Int, boxEnd: Int, snap: Int) =
      (boxStart + boxEnd - viewStart - viewEnd) / 2
  }.apply { targetPosition = selected })

  private inner class Tiles : Adapter<Tile>() {
    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = Tile(FrameLayout(context).apply {
      layoutParams = LayoutParams(dp(WIDTH), dp(HEIGHT))
      isFocusable = true
    })

    override fun onBindViewHolder(holder: Tile, position: Int) = holder.show(position)

    override fun onViewRecycled(holder: Tile) = holder.clear()
  }

  private inner class Tile(private val box: FrameLayout) : ViewHolder(box) {
    private val picture = ImageView(context)
    private var load: GridImages.Load? = null

    init {
      box.addView(picture, FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
      picture.clipToOutline = true
      picture.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
          outline.setRoundRect(0, 0, view.width, view.height, dp(6).toFloat())
      }
      box.accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(
          host: View, info: android.view.accessibility.AccessibilityNodeInfo
        ) {
          super.onInitializeAccessibilityNodeInfo(host, info)
          info.className = Button::class.java.name
        }
      }
    }

    fun show(position: Int) {
      clear()
      val item = items[position]
      box.setPadding(dp(2), 0, dp(2), 0)
      setCurrent(position == selected)
      box.contentDescription = item.title ?: item.file?.name
        ?: context.getString(R.string.quickview_page, position + 1, items.size)
      box.setOnClickListener { bindingAdapterPosition.takeIf { it != NO_POSITION }?.let(onSelect) }

      picture.scaleType = ImageView.ScaleType.FIT_CENTER
      picture.setImageDrawable(FileIcon(item.label))
      val image = item.image.ifEmpty { item.file?.let { Uri.fromFile(it).toString() } ?: return }
      load = images.load(image, null, dp(HEIGHT)) { bitmap ->
        if (bitmap == null) return@load
        picture.scaleType = ImageView.ScaleType.CENTER_CROP
        picture.setImageBitmap(bitmap)
      }
    }

    fun setCurrent(current: Boolean) {
      box.scaleX = if (current) 1f else 0.86f
      box.scaleY = box.scaleX
      box.alpha = if (current) 1f else 0.6f
      box.isSelected = current
    }

    fun clear() {
      load?.cancel()
      load = null
    }
  }

  private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

  companion object {
    private const val WIDTH = 48
    const val HEIGHT = 56
  }
}
