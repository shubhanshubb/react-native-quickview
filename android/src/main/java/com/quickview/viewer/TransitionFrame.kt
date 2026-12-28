package com.quickview.viewer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.RectF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs

/**
 * Grows [card] out of the tapped thumbnail and shrinks it back. The card can
 * also be dragged down, or pulled by the system back gesture, to close it.
 */
class TransitionFrame(context: Context) : FrameLayout(context) {
  val card = FrameLayout(context)

  /** Window coordinates in pixels. Null opens from the middle of the screen. */
  var source: RectF? = null
  var sourceRadius = 0f

  /** Whether a downward drag may start, so scrolling and zooming go first. */
  var canDrag: () -> Boolean = { true }
  var onClosing: () -> Unit = {}
  var onClosed: () -> Unit = {}

  private val density = resources.displayMetrics.density
  private val scrim = View(context).apply { setBackgroundColor(Color.BLACK) }

  /** 0 is the thumbnail, 1 is full screen. */
  private var progress = 0f
  private var dragX = 0f
  private var dragY = 0f
  private var dragScale = 1f
  /** 1 applies the drag fully. Springs to 0 when it is released. */
  private var dragAmount = 0f

  private var closing = false
  private var dragging = false
  private var pastThreshold = false
  private var downX = 0f
  private var downY = 0f
  private var velocity: VelocityTracker? = null
  private var spring: SpringAnimation? = null
  private var pendingOpen = false
  private var clipHeight = 0
  private var clipRadius = 0f

  init {
    addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    card.pivotX = 0f
    card.pivotY = 0f
    card.clipToOutline = true
    card.outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: Outline) =
        outline.setRoundRect(0, 0, view.width, clipHeight, clipRadius)
    }
    scrim.alpha = 0f
    card.alpha = 0f
  }

  fun open(animated: Boolean) {
    if (!animated) {
      progress = 1f
      apply()
    } else if (width == 0) {
      pendingOpen = true
    } else {
      animate(from = progress, to = 1f, damping = 0.95f, stiffness = 320f) { progress = it }
    }
  }

  fun close() {
    if (closing) return
    closing = true
    onClosing()
    animate(progress, 0f, damping = 1f, stiffness = 380f, onEnd = onClosed) { progress = it }
  }

  /** The system back gesture, before the finger is lifted. */
  fun backProgress(amount: Float, fromLeft: Boolean) {
    if (closing) return
    spring?.cancel()
    progress = 1f
    dragAmount = 1f
    dragScale = 1f - 0.12f * amount
    dragX = (if (fromLeft) 1 else -1) * 12 * density * amount
    dragY = 0f
    apply()
  }

  fun cancelDrag() =
    animate(dragAmount, 0f, damping = 0.78f, stiffness = 420f) { dragAmount = it }

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
    super.onSizeChanged(width, height, oldWidth, oldHeight)
    // After a rotation the thumbnail is somewhere else.
    if (oldWidth != 0) source = null
    if (pendingOpen) {
      pendingOpen = false
      post { open(animated = true) }
    }
    apply()
  }

  private fun animate(
    from: Float,
    to: Float,
    damping: Float,
    stiffness: Float,
    onEnd: () -> Unit = {},
    update: (Float) -> Unit
  ) {
    spring?.cancel()
    if (!animationsEnabled()) {
      update(to)
      apply()
      onEnd()
      return
    }
    spring = SpringAnimation(FloatValueHolder(from)).apply {
      spring = SpringForce(to).setDampingRatio(damping).setStiffness(stiffness)
      minimumVisibleChange = 0.001f
      addUpdateListener { _, value, _ ->
        update(value)
        apply()
      }
      addEndListener { _, canceled, _, _ -> if (!canceled) onEnd() }
      start()
    }
  }

  private fun animationsEnabled() =
    Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()

  private fun apply() {
    if (width == 0 || height == 0) return
    val p = progress.coerceIn(0f, 1f)
    val scale = 1f - (1f - dragScale) * dragAmount
    val left = width * (1 - scale) / 2 + dragX * dragAmount
    val top = height * (1 - scale) / 2 + dragY * dragAmount
    val open = RectF(left, top, left + width * scale, top + height * scale)
    val start = source ?: RectF(width * 0.06f, height * 0.06f, width * 0.94f, height * 0.94f)

    val currentLeft = mix(start.left, open.left, p)
    val currentTop = mix(start.top, open.top, p)
    val currentWidth = mix(start.width(), open.width(), p)
    val currentHeight = mix(start.height(), open.height(), p)
    val cardScale = currentWidth / width

    card.scaleX = cardScale
    card.scaleY = cardScale
    card.translationX = currentLeft
    card.translationY = currentTop
    clipHeight = (currentHeight / cardScale).toInt().coerceAtMost(height)
    // Follows the shrinking, so corners are square once it fills the screen.
    val shrunk = ((1f - scale) / 0.1f).coerceIn(0f, 1f)
    clipRadius = mix(if (source == null) 28 * density else sourceRadius, 28 * density * shrunk, p) / cardScale
    card.invalidateOutline()

    card.alpha = if (source == null) p else (p / 0.2f).coerceAtMost(1f)
    val pulled = (abs(dragY) / height * dragAmount + (1 - scale)).coerceIn(0f, 1f)
    scrim.alpha = p * (0.9f - pulled).coerceAtLeast(0f)
  }

  private fun mix(from: Float, to: Float, amount: Float) = from + (to - from) * amount

  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    if (closing) return true
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downX = event.x
        downY = event.y
        velocity?.recycle()
        velocity = VelocityTracker.obtain()
      }
      MotionEvent.ACTION_MOVE -> {
        val dx = event.x - downX
        val dy = event.y - downY
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        if (event.pointerCount == 1 && dy > slop && dy > abs(dx) * 1.5f && canDrag()) {
          dragging = true
          pastThreshold = false
          downX = event.x
          downY = event.y
          spring?.cancel()
          progress = 1f
          return true
        }
      }
    }
    velocity?.addMovement(event)
    return false
  }

  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (!dragging) return closing
    velocity?.addMovement(event)
    when (event.actionMasked) {
      MotionEvent.ACTION_MOVE -> {
        dragX = event.x - downX
        dragY = event.y - downY
        dragAmount = 1f
        dragScale = 1f - 0.25f * (dragY / height).coerceIn(0f, 1f)
        val past = dragY > height * CLOSE_DISTANCE
        if (past && !pastThreshold) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        pastThreshold = past
        apply()
      }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        dragging = false
        velocity?.computeCurrentVelocity(1000)
        val speed = velocity?.yVelocity ?: 0f
        val flung = speed > CLOSE_SPEED * density
        // Flicking back up means the user changed their mind.
        val returning = speed < -CLOSE_SPEED * density / 2
        if (event.actionMasked == MotionEvent.ACTION_UP && (flung || pastThreshold) && !returning) {
          close()
        } else {
          cancelDrag()
        }
      }
    }
    return true
  }

  private companion object {
    const val CLOSE_DISTANCE = 0.16f
    /** dp per second. */
    const val CLOSE_SPEED = 900f
  }
}
