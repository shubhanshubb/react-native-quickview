package com.quickview

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.min

/** `index` is the first file of the group. */
data class GridDate(val index: Int, val title: String)

/**
 * Labels such as "May 2026" over the grid. The one of the files at the top stays
 * there until the next one pushes it away. Keep in sync with GridDates.swift.
 */
class GridDates(private val list: RecyclerView, private val manager: GridLayoutManager) : RecyclerView.ItemDecoration() {
  var dates = emptyList<GridDate>()
    set(value) {
      if (field == value) return
      field = value
      list.invalidate()
    }
  var hidden = false

  private val density = list.resources.displayMetrics.density
  private val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 13, 13, 13) }
  private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = Color.WHITE
    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, list.resources.displayMetrics)
  }

  init {
    list.addItemDecoration(this)
  }

  override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
    if (hidden || dates.isEmpty()) return
    val margin = 8 * density
    val gap = 4 * density
    val height = text.textSize * 1.25f + 10 * density
    val tops = dates.map { manager.topOf(it.index)?.toFloat() }
    // The last group that begins above the edge is the pinned one.
    val pinned = tops.indexOfLast { it != null && it <= 0 }.coerceAtLeast(0)
    var free = Float.NEGATIVE_INFINITY
    for (index in pinned until dates.size) {
      val top = tops[index] ?: break
      if (top > list.height) break
      var y = top + margin
      if (y < margin) {
        y = margin
        tops.getOrNull(index + 1)?.let { y = min(y, it + margin - height - gap) }
      }
      // Too close to the one before.
      if (y < free) continue
      free = y + height + gap
      val title = dates[index].title
      val width = text.measureText(title) + 20 * density
      val x = if (list.layoutDirection == View.LAYOUT_DIRECTION_RTL) list.width - margin - width else margin
      canvas.drawRoundRect(x, y, x + width, y + height, 8 * density, 8 * density, box)
      canvas.drawText(title, x + 10 * density, y + (height - text.ascent() - text.descent()) / 2, text)
    }
  }
}
