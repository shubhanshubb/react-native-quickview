package com.quickview

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import kotlin.math.min

/** Grey shapes with a soft light passing over them, while something loads. */
class SkeletonView(context: Context) : View(context) {
  var style: TileStyle? = null
    set(value) {
      field = value
      updateLight()
      invalidate()
    }

  /** Without the lines of text in a list. */
  var imageOnly = false

  private val density = resources.displayMetrics.density
  private val base = Paint(Paint.ANTI_ALIAS_FLAG)
  private val light = Paint(Paint.ANTI_ALIAS_FLAG)
  private val move = Matrix()

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) = updateLight()

  private fun updateLight() {
    val style = style ?: return
    if (width == 0) return
    base.color = style.color
    val shine = (style.ink and 0xFFFFFF) or (0x14 shl 24)
    light.shader = LinearGradient(
      0f, 0f, width.toFloat(), width * 0.2f,
      intArrayOf(Color.TRANSPARENT, shine, Color.TRANSPARENT), null, Shader.TileMode.CLAMP
    )
  }

  override fun onDraw(canvas: Canvas) {
    val style = style ?: return
    draw(canvas, style, base)
    if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) return
    // The same moment for every tile, however late it appears.
    val progress = SystemClock.uptimeMillis() % DURATION / DURATION.toFloat()
    move.setTranslate((progress * 2.4f - 1.2f) * width, 0f)
    light.shader?.setLocalMatrix(move)
    draw(canvas, style, light)
    postInvalidateOnAnimation()
  }

  private fun draw(canvas: Canvas, style: TileStyle, paint: Paint) {
    val width = width.toFloat()
    val height = height.toFloat()
    if (!style.isList) {
      val radius = min(style.radius, min(width, height) / 2)
      canvas.drawRoundRect(0f, 0f, width, height, radius, radius, paint)
      return
    }
    fun bar(left: Float, top: Float, right: Float, bottom: Float, radius: Float) =
      canvas.drawRoundRect(left * density, top, right, bottom, radius, radius, paint)
    val middle = height / 2
    bar(16f, middle - 24 * density, 64 * density, middle + 24 * density, style.rowRadius(density))
    if (imageOnly) return
    val space = width - 94 * density
    bar(78f, middle - 16 * density, 78 * density + space * 0.6f, middle - 2 * density, 5 * density)
    bar(78f, middle + 6 * density, 78 * density + space * 0.3f, middle + 16 * density, 5 * density)
  }

  private companion object {
    const val DURATION = 1400L
  }
}
