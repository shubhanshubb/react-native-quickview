package com.quickview

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max

/** Android's own scroll bar can't be dragged. This one shows while scrolling. */
class ScrollThumb(private val list: RecyclerView) : RecyclerView.ItemDecoration(), RecyclerView.OnItemTouchListener {
  var enabled = true
    set(value) {
      field = value
      list.invalidate()
    }
  var color = 0

  private val density = list.resources.displayMetrics.density
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val frame = RectF()
  private var shownAt = -HIDE_AFTER * 2
  private var dragging = false
  /** Between the finger and the top of the thumb. */
  private var grip = 0f

  init {
    list.addItemDecoration(this)
    list.addOnItemTouchListener(this)
    list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
      override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
        if (dy != 0) shownAt = SystemClock.uptimeMillis()
      }
    })
  }

  private val hidden get() = list.computeVerticalScrollRange() - list.height

  private fun place(): Boolean {
    if (!enabled || hidden <= 0 || list.height == 0) return false
    val size = max(48 * density, list.height.toFloat() * list.height / list.computeVerticalScrollRange())
    val top = (list.height - size) * list.computeVerticalScrollOffset() / hidden
    val width = (if (dragging) 8 else 4) * density
    val inset = 3 * density
    if (list.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
      frame.set(inset, top, inset + width, top + size)
    } else {
      frame.set(list.width - inset - width, top, list.width - inset, top + size)
    }
    return true
  }

  override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
    val age = SystemClock.uptimeMillis() - shownAt
    if (!dragging && age > HIDE_AFTER + FADE || !place()) return
    val alpha = if (dragging) 1f else (1 - (age - HIDE_AFTER) / FADE.toFloat()).coerceIn(0f, 1f)
    paint.color = color
    paint.alpha = (alpha * 150).toInt()
    val radius = frame.width() / 2
    canvas.drawRoundRect(frame, radius, radius, paint)
    if (!dragging) list.postInvalidateOnAnimation()
  }

  override fun onInterceptTouchEvent(view: RecyclerView, event: MotionEvent): Boolean {
    if (event.actionMasked != MotionEvent.ACTION_DOWN) return dragging
    // Only while it can be seen, so that it never takes a press on a tile.
    if (SystemClock.uptimeMillis() - shownAt > HIDE_AFTER + FADE || !place()) return false
    val reach = 24 * density
    if (event.x !in frame.left - reach..frame.right + reach || event.y !in frame.top..frame.bottom) return false
    dragging = true
    grip = event.y - frame.top
    list.stopScroll()
    list.parent.requestDisallowInterceptTouchEvent(true)
    list.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    list.invalidate()
    return true
  }

  override fun onTouchEvent(view: RecyclerView, event: MotionEvent) {
    when (event.actionMasked) {
      MotionEvent.ACTION_MOVE -> {
        val way = list.height - frame.height()
        if (!dragging || way <= 0) return
        val target = ((event.y - grip) / way).coerceIn(0f, 1f) * hidden
        list.scrollBy(0, target.toInt() - list.computeVerticalScrollOffset())
      }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        dragging = false
        shownAt = SystemClock.uptimeMillis()
        list.invalidate()
      }
    }
  }

  override fun onRequestDisallowInterceptTouchEvent(disallow: Boolean) = Unit

  private companion object {
    const val HIDE_AFTER = 1200L
    const val FADE = 250L
  }
}
