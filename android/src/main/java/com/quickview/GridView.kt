package com.quickview

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.uimanager.ThemedReactContext
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.max

/** A grid of files, like the one in a photos app. */
@SuppressLint("ViewConstructor")
class GridView(context: ThemedReactContext) : HostView(context) {
  // Set by the view manager. Applied together in commit().
  var files = emptyList<GridItem>()
  /** All files, also the ones that the filter hides. */
  var fileCount = 0
  var showsScrollBar = true
  var dates = emptyList<GridDate>()
  var headers = emptyMap<String, String>()
  var layout = GridArrangement.GRID
  var requestedColumns = 3
  var spacing = 2f
  var cornerRadius = 0f
  var tileColor: Int? = null
  var filters = emptyList<String>()
  var selectedFilter = 0
  var menu = emptyList<FileMenuEntry>()

  private data class Arrangement(val layout: GridArrangement, val columns: Int, val spacing: Int)

  private val density = resources.displayMetrics.density
  private var night = isNight(resources.configuration)
  private val ink get() = Color.parseColor(if (night) "#F1F5F8" else "#14202B")
  private val muted get() = Color.parseColor(if (night) "#A9B5C0" else "#5A6875")
  private val soft get() = Color.parseColor(if (night) "#232B33" else "#E4E8EC")

  private val images = GridImages(context)
  private val manager = GridLayoutManager()
  private val tiles = Tiles()
  private val list = PinchList()
  private val dateLabels = GridDates(list, manager)
  private val thumb = ScrollThumb(list)
  private val chips = LinearLayout(context).apply { setPadding(dp(8), 0, dp(8), 0) }
  private val filterBar = HorizontalScrollView(context).apply {
    isHorizontalScrollBarEnabled = false
    isVisible = false
    addView(chips)
  }
  private var shown = emptyList<GridItem>()
  private var shownFilters: Pair<List<String>, Int>? = null
  private var columns = 3
  private var columnsProp = 0
  private var arrangement: Arrangement? = null
  private var tileStyle: TileStyle? = null
  /** How many files there were when the end was reported. */
  private var endCount = 0

  init {
    list.layoutManager = manager
    // Changed tiles would fade out and in again.
    (list.itemAnimator as? DefaultItemAnimator)?.supportsChangeAnimations = false
    list.adapter = tiles
    list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
      override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) = checkEnd()
    })
    val column = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      addView(filterBar, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48)))
      addView(list, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }
    addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
  }

  fun commit() {
    images.headers = headers
    thumb.color = ink
    thumb.enabled = showsScrollBar
    dateLabels.hidden = layout == GridArrangement.LIST
    dateLabels.dates = dates
    val style = TileStyle(
      tileColor ?: soft, ink, muted, cornerRadius * density, isList = layout == GridArrangement.LIST
    )
    if (style != tileStyle) {
      tileStyle = style
      tiles.notifyItemRangeChanged(0, shown.size)
    }
    // Only when the app changes it, so other updates don't undo a pinch.
    if (requestedColumns != columnsProp) {
      columnsProp = requestedColumns
      columns = requestedColumns
    }
    arrange()
    if (files != shown) {
      val old = shown
      val next = files
      val changes = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
        override fun getOldListSize() = old.size
        override fun getNewListSize() = next.size
        override fun areItemsTheSame(from: Int, to: Int) = old[from].uri == next[to].uri && old[from].copy == next[to].copy
        override fun areContentsTheSame(from: Int, to: Int) = old[from] == next[to]
      }, false)
      shown = next
      changes.dispatchUpdatesTo(tiles)
      // Another filter starts at its first file.
      if (shownFilters != null && shownFilters?.second != selectedFilter) list.scrollToPosition(0)
    }
    if (shownFilters != filters to selectedFilter) showFilters()
    if (fileCount < endCount) endCount = 0
    post(::checkEnd)
  }

  /** React Native apps stay open when the phone switches to dark mode. */
  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    if (isNight(newConfig) == night) return
    night = !night
    shownFilters = null
    commit()
  }

  private fun isNight(configuration: Configuration) =
    configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

  fun release() {
    images.release()
  }

  private fun arrange() {
    val next = Arrangement(layout, columns, (spacing * density).toInt())
    if (next == arrangement) return
    // Rows grow with the user's text size.
    val rowHeight = (64 * density * max(1f, resources.configuration.fontScale)).toInt()
    manager.arrange(next.layout, next.columns, next.spacing, rowHeight, animated = arrangement != null)
    arrangement = next
  }

  private fun showFilters() {
    shownFilters = filters to selectedFilter
    filterBar.isVisible = filters.isNotEmpty()
    chips.removeAllViews()
    filters.forEachIndexed { index, title ->
      val selected = index == selectedFilter
      chips.addView(TextView(context).apply {
        text = title
        textSize = 14f
        gravity = Gravity.CENTER
        isSelected = selected
        setTextColor(if (!selected) ink else if (night) Color.BLACK else Color.WHITE)
        val shape = GradientDrawable().apply {
          cornerRadius = 18 * density
          setColor(if (selected) ink else soft)
        }
        // Looks smaller than the area that can be tapped.
        background = InsetDrawable(shape, dp(4), dp(6), dp(4), dp(6))
        // After the background, which sets its own.
        setPadding(dp(20), 0, dp(20), 0)
        setOnClickListener {
          emit("topFilterSelect", Arguments.createMap().apply { putInt("index", index) })
        }
      }, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(48)))
    }
  }

  private fun checkEnd() {
    if (fileCount == 0 || list.height == 0 || manager.itemCount != shown.size) return
    if (shown.lastOrNull()?.isLoading == true) return
    if (manager.remaining >= list.height) {
      // Coming back to the end is another try.
      endCount = 0
      return
    }
    if (fileCount == endCount) return
    endCount = fileCount
    emit("topGridEnd", Arguments.createMap())
  }

  private fun press(index: Int) {
    if (shown.getOrNull(index)?.isLoading != false) return
    val rect = rectOf(index) ?: return
    val x = rect.left / density
    val y = rect.top / density
    tapped = Tapped(WeakReference(this), index, x, y)
    emit("topTilePress", Arguments.createMap().apply {
      putInt("index", index)
      putDouble("x", x.toDouble())
      putDouble("y", y.toDouble())
      putDouble("width", (rect.width() / density).toDouble())
      putDouble("height", (rect.height() / density).toDouble())
    })
  }

  private fun openMenu(tile: GridTile, index: Int): Boolean {
    val activity = reactContext.currentActivity
    if (menu.isEmpty() || activity == null || shown.getOrNull(index)?.isLoading != false) return false
    FileMenu.show(activity, tile, menu) { item ->
      emit("topMenuSelect", Arguments.createMap().apply {
        putInt("index", index)
        putString("item", item)
      })
    }
    return true
  }

  /** The tile of a file in the gallery. */
  private fun tileOf(galleryIndex: Int): Int? =
    shown.indices.asSequence().filter { shown[it].isInGallery }.drop(galleryIndex).firstOrNull()

  /** Scrolls just enough to show the tile of this file, behind the gallery. */
  fun reveal(galleryIndex: Int) {
    val index = tileOf(galleryIndex) ?: return
    if (!manager.isFullyVisible(index)) list.scrollToPosition(index)
  }

  /** Where the gallery shrinks into when it closes on this file. */
  fun galleryRect(galleryIndex: Int): RectF? = tileOf(galleryIndex)?.let(::rectOf)

  /** In the window, in pixels. Null if the tile isn't on screen. */
  private fun rectOf(index: Int): RectF? {
    val tile = (list.findViewHolderForAdapterPosition(index) as? TileHolder)?.tile?.thumbnail ?: return null
    if (!isAttachedToWindow || tile.width == 0) return null
    val position = IntArray(2).also(tile::getLocationInWindow)
    val left = position[0].toFloat()
    val top = position[1].toFloat()
    return RectF(left, top, left + tile.width, top + tile.height)
  }

  /** Fingers moving apart make the tiles bigger. */
  private inner class PinchList : RecyclerView(reactContext) {
    private var pinching = false
    private var start = 1f
    private val pinch = ScaleGestureDetector(
      reactContext,
      object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
          start *= detector.scaleFactor
          val change = if (start > 1.35f) -1 else if (start < 0.74f) 1 else return true
          start = 1f
          val next = (columns + change).coerceIn(1, MAX_COLUMNS)
          if (next != columns) {
            columns = next
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            arrange()
          }
          return true
        }
      }
    )

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
      if (layout != GridArrangement.GRID) return super.dispatchTouchEvent(event)
      pinch.onTouchEvent(event)
      if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && !pinching) {
        pinching = true
        start = 1f
        parent.requestDisallowInterceptTouchEvent(true)
        // Stops the scroll, or the press on a tile.
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
      }
      if (!pinching) return super.dispatchTouchEvent(event)
      if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
        pinching = false
      }
      return true
    }
  }

  private inner class Tiles : RecyclerView.Adapter<TileHolder>() {
    override fun getItemCount() = shown.size

    override fun onCreateViewHolder(parent: ViewGroup, type: Int): TileHolder {
      val holder = TileHolder(GridTile(context))
      holder.tile.setOnClickListener {
        val position = holder.bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) press(position)
      }
      holder.tile.setOnLongClickListener {
        val position = holder.bindingAdapterPosition
        position != RecyclerView.NO_POSITION && openMenu(holder.tile, position)
      }
      holder.tile.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> holder.tile.loadImage(images) }
      return holder
    }

    override fun onBindViewHolder(holder: TileHolder, position: Int) {
      holder.tile.show(shown[position], tileStyle!!)
    }

    override fun onViewRecycled(holder: TileHolder) = holder.tile.clear()
  }

  private class TileHolder(val tile: GridTile) : RecyclerView.ViewHolder(tile)

  private class Tapped(val grid: WeakReference<GridView>, val index: Int, val x: Float, val y: Float)

  companion object {
    /** As small as in a photos app. Keep in sync with QuickviewGridImpl.swift. */
    const val MAX_COLUMNS = 15

    /** The tile that was tapped last, for the gallery that it opens. */
    private var tapped: Tapped? = null

    /** The grid whose tile was tapped to open this gallery, if there is one. */
    fun takeOrigin(index: Int, sourceRect: ReadableMap?): WeakReference<GridView>? {
      val origin = tapped
      tapped = null
      if (origin == null || sourceRect == null || origin.grid.get()?.tileOf(index) != origin.index) return null
      val matches = abs(origin.x - sourceRect.getDouble("x")) < 1 && abs(origin.y - sourceRect.getDouble("y")) < 1
      return if (matches) origin.grid else null
    }
  }
}
