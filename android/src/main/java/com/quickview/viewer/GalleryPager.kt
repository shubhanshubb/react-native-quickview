package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.quickview.PreviewItem
import com.quickview.R

/** One full-screen page per file. Pages next to the current one may exist too. */
@SuppressLint("ViewConstructor")
class GalleryPager(
  context: Context,
  private val items: List<PreviewItem>,
  index: Int,
  /** Returns null if the item can't be shown. */
  private val createPage: (position: Int) -> FileView?,
  private val onIndexChange: (Int) -> Unit
) : RecyclerView(context) {
  var index = index
    private set
  val current get() = pageAt(index)

  private val live = HashSet<FileView>()
  private var insets = 0 to 0

  init {
    layoutManager = LinearLayoutManager(context, HORIZONTAL, false)
    adapter = Pages()
    itemAnimator = null
    overScrollMode = OVER_SCROLL_NEVER
    PagerSnapHelper().attachToRecyclerView(this)
    scrollToPosition(index)
    addOnScrollListener(object : OnScrollListener() {
      override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
        // Also called after a layout, when nothing moved.
        if (dx == 0) return
        val page = findChildViewUnder(width / 2f, height / 2f) ?: return
        val next = getChildAdapterPosition(page)
        if (next == NO_POSITION || next == this@GalleryPager.index) return
        current?.pause()
        this@GalleryPager.index = next
        onIndexChange(next)
      }
    })
  }

  fun pageAt(position: Int) = (findViewHolderForAdapterPosition(position) as? PageHolder)?.page

  /** Jumps there, without passing the pages in between. */
  fun show(position: Int) {
    if (position == index) return
    current?.pause()
    stopScroll()
    index = position
    scrollToPosition(position)
    post { if (index == position) onIndexChange(position) }
  }

  fun setInsets(top: Int, bottom: Int) {
    insets = top to bottom
    live.forEach { it.setInsets(top, bottom) }
  }

  fun update(position: Int) = adapter?.notifyItemChanged(position)

  fun release() {
    live.forEach { it.release() }
    live.clear()
  }

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
    super.onSizeChanged(width, height, oldWidth, oldHeight)
    // A rotation in the middle of the list would stop between two pages.
    if (oldWidth != 0) post { scrollToPosition(index) }
  }

  /** A zoomed page is panned, not swiped away. */
  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    if (event.pointerCount > 1 || current?.isZoomed == true) return false
    return super.onInterceptTouchEvent(event)
  }

  private inner class Pages : Adapter<PageHolder>() {
    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = PageHolder(
      FrameLayout(context).apply { layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT) }
    )

    override fun onBindViewHolder(holder: PageHolder, position: Int) {
      clear(holder)
      val item = items[position]
      val page = if (item.file == null) null else createPage(position)
      if (page != null) {
        page.setInsets(insets.first, insets.second)
        live += page
        holder.page = page
        holder.box.addView(page)
        return
      }
      val ink = ViewerColors.of(context, null).ink
      val placeholder = if (item.file == null && !item.failed) {
        ProgressBar(context).apply {
          indeterminateTintList = ColorStateList.valueOf(ink)
          contentDescription = context.getString(R.string.quickview_loading)
        }
      } else {
        FileView.messageLabel(
          context, if (item.failed) R.string.quickview_unavailable else R.string.quickview_unsupported, ink
        )
      }
      holder.box.addView(placeholder, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
    }

    override fun onViewRecycled(holder: PageHolder) = clear(holder)

    private fun clear(holder: PageHolder) {
      holder.page?.let {
        live -= it
        it.release()
      }
      holder.page = null
      holder.box.removeAllViews()
    }
  }

  private class PageHolder(val box: FrameLayout) : ViewHolder(box) {
    var page: FileView? = null
  }
}
