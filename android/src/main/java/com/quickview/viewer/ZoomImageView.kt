package com.quickview.viewer

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.animation.PathInterpolator
import android.widget.OverScroller
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.max
import kotlin.math.min

/** Pinch, double-tap and pan. */
@SuppressLint("ViewConstructor")
class ZoomImageView(context: Context, private val onTap: () -> Unit) : AppCompatImageView(context) {
  val isZoomed get() = scale > 1.01f

  /** Relative to the size that fits the screen. */
  private var scale = 1f
  private var offsetX = 0f
  private var offsetY = 0f
  private var animator: ValueAnimator? = null
  private val scroller = OverScroller(context)

  private val scaleDetector = ScaleGestureDetector(
    context,
    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
      override fun onScale(detector: ScaleGestureDetector): Boolean {
        // Below 1 it resists, and springs back when released.
        zoomTo(
          (scale * detector.scaleFactor).coerceIn(0.8f, MAX_SCALE), detector.focusX, detector.focusY
        )
        return true
      }

      override fun onScaleEnd(detector: ScaleGestureDetector) {
        if (scale < 1f) animateTo(1f, width / 2f, height / 2f)
      }
    }
  )

  private val gestures = GestureDetector(
    context,
    object : GestureDetector.SimpleOnGestureListener() {
      override fun onDown(event: MotionEvent): Boolean {
        scroller.forceFinished(true)
        return true
      }

      override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
        onTap()
        return true
      }

      override fun onDoubleTap(event: MotionEvent): Boolean {
        animateTo(if (isZoomed) 1f else DOUBLE_TAP_SCALE, event.x, event.y)
        return true
      }

      override fun onScroll(first: MotionEvent?, event: MotionEvent, dx: Float, dy: Float): Boolean {
        if (isZoomed) {
          offsetX -= dx
          offsetY -= dy
          update()
        }
        return true
      }

      override fun onFling(first: MotionEvent?, event: MotionEvent, vx: Float, vy: Float): Boolean {
        if (!isZoomed) return false
        val limitX = limit(contentWidth(), width).toInt()
        val limitY = limit(contentHeight(), height).toInt()
        scroller.fling(
          offsetX.toInt(), offsetY.toInt(), vx.toInt(), vy.toInt(), -limitX, limitX, -limitY, limitY
        )
        postInvalidateOnAnimation()
        return true
      }
    }
  )

  init {
    scaleType = ScaleType.MATRIX
  }

  override fun setImageDrawable(drawable: Drawable?) {
    super.setImageDrawable(drawable)
    reset()
  }

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
    super.onSizeChanged(width, height, oldWidth, oldHeight)
    reset()
  }

  // Taps are reported through GestureDetector, and the bar has its own buttons.
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    scaleDetector.onTouchEvent(event)
    if (!scaleDetector.isInProgress) gestures.onTouchEvent(event)
    return true
  }

  override fun computeScroll() {
    if (scroller.computeScrollOffset()) {
      offsetX = scroller.currX.toFloat()
      offsetY = scroller.currY.toFloat()
      update()
      postInvalidateOnAnimation()
    }
  }

  private fun reset() {
    scale = 1f
    offsetX = 0f
    offsetY = 0f
    update()
  }

  private fun animateTo(target: Float, focusX: Float, focusY: Float) {
    animator?.cancel()
    animator = ValueAnimator.ofFloat(scale, target).apply {
      duration = 320
      interpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
      addUpdateListener { zoomTo(it.animatedValue as Float, focusX, focusY) }
      start()
    }
  }

  /** Keeps the point under the fingers where it is. */
  private fun zoomTo(target: Float, focusX: Float, focusY: Float) {
    val ratio = target / scale
    val fromCenterX = focusX - width / 2f
    val fromCenterY = focusY - height / 2f
    offsetX = fromCenterX - (fromCenterX - offsetX) * ratio
    offsetY = fromCenterY - (fromCenterY - offsetY) * ratio
    scale = target
    update()
  }

  private fun fitScale(): Float {
    val image = drawable ?: return 1f
    return min(width / image.intrinsicWidth.toFloat(), height / image.intrinsicHeight.toFloat())
  }

  private fun contentWidth() = (drawable?.intrinsicWidth ?: 0) * fitScale() * scale
  private fun contentHeight() = (drawable?.intrinsicHeight ?: 0) * fitScale() * scale
  private fun limit(content: Float, view: Int) = max(0f, (content - view) / 2)

  private fun update() {
    if (drawable == null || width == 0) return
    val limitX = limit(contentWidth(), width)
    val limitY = limit(contentHeight(), height)
    offsetX = offsetX.coerceIn(-limitX, limitX)
    offsetY = offsetY.coerceIn(-limitY, limitY)
    imageMatrix = Matrix().apply {
      setScale(fitScale() * scale, fitScale() * scale)
      postTranslate(
        (width - contentWidth()) / 2 + offsetX, (height - contentHeight()) / 2 + offsetY
      )
    }
  }

  private companion object {
    const val MAX_SCALE = 6f
    const val DOUBLE_TAP_SCALE = 2.5f
  }
}
