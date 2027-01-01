package com.quickview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import kotlin.math.max
import kotlin.math.min

data class GridItem(
  val uri: String,
  val fileName: String?,
  val image: String,
  val name: String,
  val detail: String,
  /** Its extension, in capitals. */
  val label: String,
  val isVideo: Boolean,
  /** Tells the same file apart when it is in the list twice. */
  val copy: Int
) {
  /** A grey tile, while the app loads more. Keep in sync with QuickViewGrid.tsx. */
  val isLoading get() = uri.startsWith("quickview:loading/")

  /** The gallery leaves the others out. Keep in sync with `swipeable` in QuickViewGrid.tsx. */
  val isInGallery get() = !isLoading && label !in setOf("LINK", "ZIP", "FOLDER")
}

data class TileStyle(val color: Int, val ink: Int, val muted: Int, val radius: Float, val isList: Boolean) {
  /** Circles stay circles in a list. Other shapes are too small to see there. */
  fun rowRadius(density: Float) = (if (radius >= 1000 * density) 24 else 8) * density
}

@SuppressLint("ViewConstructor")
class GridTile(context: Context) : FrameLayout(context) {
  /** What the gallery grows out of: the tile, or the small image in a row. */
  val thumbnail = FrameLayout(context)
  private val icon = ImageView(context)
  private val picture = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
  private val play = ImageView(context).apply { setImageResource(R.drawable.quickview_ic_play) }
  private val title = TextView(context).apply {
    textSize = 16f
    isSingleLine = true
    ellipsize = TextUtils.TruncateAt.MIDDLE
  }
  private val detail = TextView(context).apply {
    textSize = 13f
    isSingleLine = true
    ellipsize = TextUtils.TruncateAt.END
  }
  private val texts = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
    addView(title)
    addView(detail)
  }
  private val skeleton = SkeletonView(context)
  private var style: TileStyle? = null
  private var item: GridItem? = null
  private var loadedSide = 0
  private var load: GridImages.Load? = null

  init {
    val match = LayoutParams.MATCH_PARENT
    thumbnail.addView(icon, LayoutParams(match, match, Gravity.CENTER))
    thumbnail.addView(picture, LayoutParams(match, match))
    thumbnail.addView(play)
    play.setColorFilter(Color.WHITE)
    addView(thumbnail)
    addView(texts, LayoutParams(match, LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL).apply {
      leftMargin = dp(78)
      rightMargin = dp(16)
    })
    addView(skeleton, LayoutParams(match, match))
    val ripple = TypedValue()
    context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
    foreground = context.getDrawable(ripple.resourceId)
    thumbnail.outlineProvider = object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: Outline) =
        outline.setRoundRect(0, 0, view.width, view.height, min(radius, min(view.width, view.height) / 2f))
    }
    thumbnail.clipToOutline = true
  }

  private val radius get() = style?.let { if (it.isList) it.rowRadius(resources.displayMetrics.density) else it.radius } ?: 0f

  fun show(next: GridItem, style: TileStyle) {
    clear()
    this.style = style
    item = next
    skeleton.isVisible = next.isLoading
    skeleton.imageOnly = !next.isLoading
    skeleton.style = style
    thumbnail.isVisible = !next.isLoading
    isEnabled = !next.isLoading
    importantForAccessibility =
      if (next.isLoading) IMPORTANT_FOR_ACCESSIBILITY_NO else IMPORTANT_FOR_ACCESSIBILITY_YES
    val match = LayoutParams.MATCH_PARENT
    val list = style.isList
    thumbnail.layoutParams =
      if (list) LayoutParams(dp(48), dp(48), Gravity.CENTER_VERTICAL).apply { leftMargin = dp(16) }
      else LayoutParams(match, match)
    val size = dp(22)
    play.layoutParams = LayoutParams(size, size, if (list) Gravity.CENTER else Gravity.BOTTOM or Gravity.START).apply {
      if (!list) setMargins(dp(6), 0, 0, dp(6))
    }
    texts.isVisible = list && !next.isLoading
    title.text = next.name
    title.setTextColor(style.ink)
    detail.text = next.detail
    detail.isVisible = next.detail.isNotEmpty()
    detail.setTextColor(style.muted)
    icon.setImageDrawable(FileIcon(next.label))
    contentDescription = next.name
    showIcon(next.image.isEmpty())
    // Also when nothing changed, so that the image is loaded after it.
    requestLayout()
  }

  private fun showIcon(visible: Boolean) {
    val style = style ?: return
    icon.isVisible = visible
    play.isVisible = item?.isVideo == true && !visible
    // A row's icon needs no box around it.
    thumbnail.setBackgroundColor(if (visible && style.isList) Color.TRANSPARENT else style.color)
    thumbnail.invalidateOutline()
  }

  override fun onMeasure(widthSpec: Int, heightSpec: Int) {
    val height = MeasureSpec.getSize(heightSpec)
    val space = if (style?.isList == true) 0 else ((height - minOf(height * 0.62f, dp(96).toFloat())) / 2).toInt()
    icon.setPadding(0, space, 0, space)
    super.onMeasure(widthSpec, heightSpec)
  }

  /** Once its size is known, because that decides how large the image has to be. */
  fun loadImage(images: GridImages) {
    val item = item ?: return
    val side = max(thumbnail.width, thumbnail.height)
    if (item.image.isEmpty() || side <= loadedSide) return
    loadedSide = side
    load?.cancel()
    var immediate = true
    load = images.load(item.image, item.fileName.takeIf { item.image == item.uri }, side) { bitmap ->
      skeleton.isVisible = false
      // Keep a smaller one if the larger one failed.
      if (bitmap == null && picture.drawable != null) return@load
      show(bitmap, fade = !immediate && picture.drawable == null)
    }
    immediate = false
    // Until its image is there. A larger one replaces it without that.
    skeleton.isVisible = load != null && picture.drawable == null
  }

  private fun show(bitmap: Bitmap?, fade: Boolean) {
    picture.setImageBitmap(bitmap)
    showIcon(bitmap == null)
    picture.animate().cancel()
    picture.alpha = if (fade) 0f else 1f
    if (fade) picture.animate().alpha(1f).setDuration(200)
  }

  fun clear() {
    load?.cancel()
    load = null
    loadedSide = 0
    picture.animate().cancel()
    picture.setImageDrawable(null)
  }

  private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

  override fun getAccessibilityClassName(): CharSequence = Button::class.java.name
}
