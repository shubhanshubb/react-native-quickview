package com.quickview

import android.graphics.Rect
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.roundToInt

enum class GridArrangement { GRID, MOSAIC, LIST }

/** Android's own grid can't mix tiles of different heights without gaps. */
class GridLayoutManager : RecyclerView.LayoutManager() {
  private var columns = 3
  private var spacing = 0
  private var arrangement = GridArrangement.GRID
  private var rowHeight = 0
  private var frames = emptyList<Rect>()
  private var contentHeight = 0
  private var scroll = 0
  /** A tile to scroll to in the next layout, and where its top should be. */
  private var target: Pair<Int, Int?>? = null

  val remaining get() = contentHeight - scroll - height

  /** `rowHeight` is for the list only. */
  fun arrange(arrangement: GridArrangement, columns: Int, spacing: Int, rowHeight: Int, animated: Boolean) {
    // Stay at the same files.
    val first = frames.indexOfFirst { it.bottom > scroll }
    if (first > 0) target = first to frames[first].top - scroll
    this.arrangement = arrangement
    this.columns = when (arrangement) {
      GridArrangement.GRID -> columns
      GridArrangement.MOSAIC -> GridSlots.MOSAIC_COLUMNS
      GridArrangement.LIST -> 1
    }
    this.spacing = if (arrangement == GridArrangement.LIST) 0 else spacing
    this.rowHeight = rowHeight
    if (animated) requestSimpleAnimationsInNextLayout()
    requestLayout()
  }

  /** Below the top edge of the list. Null if there is no such tile yet. */
  fun topOf(position: Int): Int? = frames.getOrNull(position)?.let { it.top - scroll }

  fun isFullyVisible(position: Int): Boolean {
    val frame = frames.getOrNull(position) ?: return false
    return frame.top >= scroll && frame.bottom <= scroll + height
  }

  override fun generateDefaultLayoutParams() = RecyclerView.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)

  override fun supportsPredictiveItemAnimations() = false

  override fun canScrollVertically() = true

  /** Puts the tile in the middle of the screen. */
  override fun scrollToPosition(position: Int) {
    target = position to null
    requestLayout()
  }

  override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
    place(state.itemCount)
    target?.let { (position, top) ->
      frames.getOrNull(position)?.let { scroll = it.top - (top ?: ((height - it.height()) / 2)) }
    }
    if (width > 0) target = null
    scroll = scroll.coerceIn(0, max(0, contentHeight - height))
    detachAndScrapAttachedViews(recycler)
    fill(recycler)
  }

  override fun scrollVerticallyBy(dy: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): Int {
    val moved = (scroll + dy).coerceIn(0, max(0, contentHeight - height)) - scroll
    scroll += moved
    offsetChildrenVertical(-moved)
    for (index in childCount - 1 downTo 0) {
      val child = getChildAt(index)!!
      if (child.bottom <= 0 || child.top >= height) removeAndRecycleView(child, recycler)
    }
    fill(recycler)
    return moved
  }

  private fun place(count: Int) {
    val slots = if (arrangement == GridArrangement.MOSAIC) GridSlots.mosaic(count) else GridSlots.squares(count, columns)
    val step = (width + spacing) / columns.toFloat()
    // Rounding the edges, not the sizes, keeps every column aligned.
    fun edge(position: Int) = (position * step).roundToInt()
    fun rowEdge(position: Int) =
      if (arrangement == GridArrangement.LIST) position * rowHeight else edge(position)
    frames = slots.map {
      Rect(edge(it.column), rowEdge(it.row), edge(it.column + it.width) - spacing, rowEdge(it.row + it.height) - spacing)
    }
    contentHeight = frames.maxOfOrNull { it.bottom } ?: 0
  }

  private fun fill(recycler: RecyclerView.Recycler) {
    val shown = (0 until childCount).mapTo(HashSet()) { getPosition(getChildAt(it)!!) }
    frames.forEachIndexed { position, frame ->
      if (frame.bottom <= scroll || frame.top >= scroll + height || position in shown) return@forEachIndexed
      val view = recycler.getViewForPosition(position)
      addView(view)
      view.layoutParams.width = frame.width()
      view.layoutParams.height = frame.height()
      measureChildWithMargins(view, 0, 0)
      layoutDecorated(view, frame.left, frame.top - scroll, frame.right, frame.bottom - scroll)
    }
  }

  override fun computeVerticalScrollOffset(state: RecyclerView.State) = scroll
  override fun computeVerticalScrollExtent(state: RecyclerView.State) = height
  override fun computeVerticalScrollRange(state: RecyclerView.State) = contentHeight
}
