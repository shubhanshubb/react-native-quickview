package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.graphics.createBitmap
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.math.roundToInt

/** Scrolling pages with pinch and double-tap zoom. */
@SuppressLint("ViewConstructor")
class PdfView(
  context: Context,
  private val onPage: (page: Int, count: Int) -> Unit,
  /** It is protected. Call `load` again with a password. */
  private val onLocked: (wrong: Boolean) -> Unit,
  private val onError: (Exception) -> Unit
) : RecyclerView(context) {
  val isZoomed get() = scale > 1.01f

  private val main = Handler(Looper.getMainLooper())
  // PdfRenderer allows only one open page at a time.
  private val worker = Executors.newSingleThreadExecutor()
  private var renderer: PdfRenderer? = null
  private var descriptor: ParcelFileDescriptor? = null
  @Volatile private var closed = false
  private var pageCount = 0
  private var firstPageRatio = 1.414f
  private val ratios = HashMap<Int, Float>()
  private val gap = (10 * resources.displayMetrics.density).toInt()

  private val bitmaps = object : LruCache<Int, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 1024 / 6).toInt()
  ) {
    override fun sizeOf(key: Int, value: Bitmap) = value.byteCount / 1024
  }

  private var scale = 1f
  private var offsetX = 0f
  private var offsetY = 0f

  private val scaleDetector = ScaleGestureDetector(
    context,
    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
      override fun onScale(detector: ScaleGestureDetector): Boolean {
        zoomTo(scale * detector.scaleFactor, detector.focusX, detector.focusY)
        return true
      }
    }
  )

  private val gestures = GestureDetector(
    context,
    object : GestureDetector.SimpleOnGestureListener() {
      override fun onDown(event: MotionEvent) = true

      override fun onDoubleTap(event: MotionEvent): Boolean {
        zoomTo(if (isZoomed) 1f else 2.2f, event.x, event.y)
        return true
      }

      override fun onScroll(first: MotionEvent?, event: MotionEvent, dx: Float, dy: Float): Boolean {
        if (isZoomed) pan(dx, dy)
        return true
      }

      override fun onFling(first: MotionEvent?, event: MotionEvent, vx: Float, vy: Float): Boolean {
        if (isZoomed) fling(0, (-vy / scale).toInt())
        return true
      }
    }
  )

  init {
    layoutManager = LinearLayoutManager(context)
    adapter = Pages()
    clipToPadding = false
    addOnScrollListener(object : OnScrollListener() {
      override fun onScrolled(view: RecyclerView, dx: Int, dy: Int) {
        val middle = findChildViewUnder(width / 2f, height / 2f) ?: return
        onPage(getChildAdapterPosition(middle) + 1, pageCount)
      }
    })
  }

  fun load(file: File, password: String? = null) = worker.execute {
    try {
      descriptor?.close()
      val opened = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
      descriptor = opened
      val pdf = open(opened, password)
      renderer = pdf
      val ratio = pdf.openPage(0).use { it.height / it.width.toFloat() }
      val count = pdf.pageCount
      main.post {
        if (closed) return@post
        firstPageRatio = ratio
        pageCount = count
        @SuppressLint("NotifyDataSetChanged")
        adapter?.notifyDataSetChanged()
        onPage(1, count)
      }
    } catch (error: SecurityException) {
      main.post {
        when {
          closed -> Unit
          canUnlock -> onLocked(password != null)
          else -> onError(error)
        }
      }
    } catch (error: Exception) {
      main.post { if (!closed) onError(error) }
    }
  }

  private val canUnlock get() = Build.VERSION.SDK_INT >= 35

  private fun open(file: ParcelFileDescriptor, password: String?) =
    if (password != null && Build.VERSION.SDK_INT >= 35) {
      PdfRenderer(file, LoadParams.Builder().setPassword(password).build())
    } else {
      PdfRenderer(file)
    }

  fun release() {
    closed = true
    worker.execute {
      renderer?.close()
      descriptor?.close()
    }
    worker.shutdown()
  }

  override fun dispatchDraw(canvas: Canvas) {
    canvas.save()
    canvas.translate(offsetX, offsetY)
    canvas.scale(scale, scale)
    super.dispatchDraw(canvas)
    canvas.restore()
  }

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    scaleDetector.onTouchEvent(event)
    gestures.onTouchEvent(event)
    return if (scaleDetector.isInProgress || isZoomed) true else super.onTouchEvent(event)
  }

  private fun zoomTo(target: Float, focusX: Float, focusY: Float) {
    val next = target.coerceIn(1f, 5f)
    val ratio = next / scale
    offsetX = focusX - (focusX - offsetX) * ratio
    offsetY = focusY - (focusY - offsetY) * ratio
    scale = next
    clamp()
  }

  /** Moves inside the zoomed screen first, then scrolls to more pages. */
  private fun pan(dx: Float, dy: Float) {
    offsetX -= dx
    val wanted = offsetY - dy
    offsetY = wanted
    clamp()
    val rest = offsetY - wanted
    if (rest != 0f) scrollBy(0, (rest / scale).roundToInt())
  }

  private fun clamp() {
    offsetX = offsetX.coerceIn(width * (1 - scale), 0f)
    offsetY = offsetY.coerceIn(height * (1 - scale), 0f)
    invalidate()
  }

  private inner class Pages : RecyclerView.Adapter<PageHolder>() {
    override fun getItemCount() = pageCount

    override fun onCreateViewHolder(parent: ViewGroup, type: Int) = PageHolder(
      ImageView(context).apply {
        setBackgroundColor(Color.WHITE)
        scaleType = ImageView.ScaleType.FIT_XY
        layoutParams = LayoutParams(0, 0).apply { setMargins(gap, 0, gap, gap) }
      }
    )

    override fun onBindViewHolder(holder: PageHolder, position: Int) {
      val pageWidth = this@PdfView.width - 2 * gap
      holder.page = position
      setSize(holder, position, pageWidth)
      holder.image.contentDescription = "${position + 1}"
      val cached = bitmaps.get(position)
      holder.image.setImageBitmap(cached)
      if (cached == null) render(holder, position, pageWidth)
    }
  }

  private fun setSize(holder: PageHolder, position: Int, pageWidth: Int) {
    val ratio = ratios[position] ?: firstPageRatio
    // RecyclerView keeps its own data in these, so they must not be replaced.
    holder.image.updateLayoutParams {
      width = pageWidth
      height = (pageWidth * ratio).roundToInt()
    }
  }

  private fun render(holder: PageHolder, position: Int, pageWidth: Int) = worker.execute {
    // Closed, or scrolled past before its turn came.
    if (closed || holder.page != position) return@execute
    val pdf = renderer ?: return@execute
    try {
      pdf.openPage(position).use { page ->
        val ratio = page.height / page.width.toFloat()
        // Sharper than the screen, so zooming in stays readable.
        val renderWidth = min((pageWidth * 1.6f).roundToInt(), 2400)
        val bitmap = createBitmap(renderWidth, (renderWidth * ratio).roundToInt().coerceIn(1, 6000))
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        main.post {
          if (closed) return@post
          ratios[position] = ratio
          bitmaps.put(position, bitmap)
          if (holder.page == position) {
            setSize(holder, position, pageWidth)
            holder.image.setImageBitmap(bitmap)
          }
        }
      }
    } catch (error: Exception) {
      main.post { if (!closed && pageCount <= 1) onError(error) }
    }
  }

  private class PageHolder(val image: ImageView) : ViewHolder(image) {
    /** Set even while RecyclerView is only preparing the page, off screen. */
    @Volatile var page = NO_POSITION
  }
}
