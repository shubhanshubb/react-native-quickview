package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Animatable
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import com.quickview.Images
import com.quickview.R
import com.quickview.ViewerKind
import java.io.File
import java.util.concurrent.Executors

/** One file, without any bars. Used by the full-screen viewer and the embedded view. */
@SuppressLint("ViewConstructor")
class FileView(
  context: Context,
  private val file: File,
  kind: ViewerKind,
  private var colors: ViewerColors,
  private val listener: Listener,
  title: String = file.name,
  autoPlay: Boolean = false,
  onRotate: (() -> Unit)? = null
) : FrameLayout(context) {
  interface Listener {
    /** Ask for it, and call `answer`. Null shows the message without a password. */
    fun onPassword(wrong: Boolean, answer: (String?) -> Unit) = answer(null)
    fun onTap() = Unit
    fun onLoad() = Unit
    fun onPage(page: Int, count: Int) = Unit
    fun onError(message: String) = Unit
  }

  /** Null unless this is a video or audio file. */
  val controls: View? get() = media?.controls
  /** For PDFs with several pages, such as "2 of 12". */
  var pageText = ""
    private set
  val isZoomed get() = zoomed()
  /** Whether it scrolls by itself, up or down. */
  val scrolls get() = scroller?.let { it.canScrollVertically(-1) || it.canScrollVertically(1) } == true
  /** Whether dragging down can close the viewer. */
  val canDragDown get() = !isZoomed && scroller?.canScrollVertically(-1) != true && !selecting()

  private val main = Handler(Looper.getMainLooper())
  private val worker = lazy { Executors.newSingleThreadExecutor() }
  private var released = false
  private var zoomed: () -> Boolean = { false }
  private var selecting: () -> Boolean = { false }
  private var padContent: (top: Int, bottom: Int) -> Unit = { _, _ -> }
  private var scroller: View? = null
  private var pdf: PdfView? = null
  private var media: MediaView? = null
  private var web: StaticWebView? = null
  @Volatile private var document: DocxReader? = null

  /** Everything drawn in the ink color. */
  private val inked = ArrayList<TextView>()

  init {
    setBackgroundColor(colors.background)
    val content = when (kind) {
      ViewerKind.IMAGE -> createImage(title)
      ViewerKind.PDF -> createPdf()
      ViewerKind.TEXT -> createText()
      ViewerKind.MEDIA -> createMedia(autoPlay, onRotate)
      ViewerKind.SVG -> createSvg(title)
      ViewerKind.DOC -> createDocument(title)
    }
    addView(content, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    setInsets(0, 0)
  }

  /** Space that bars cover. The content scrolls under it. */
  fun setInsets(top: Int, bottom: Int) = padContent(top, bottom)

  /** For a switch between light and dark, without loading the file again. */
  fun recolor(next: ViewerColors) {
    colors = next
    setBackgroundColor(next.background)
    inked.forEach { it.setTextColor(next.ink) }
  }

  fun pause() {
    media?.pause()
  }

  fun release() {
    if (released) return
    released = true
    // After the work before it, which may still be opening the document.
    if (worker.isInitialized()) worker.value.run {
      execute { document?.close() }
      shutdown()
    }
    pdf?.release()
    media?.release()
    web?.destroy()
  }

  private fun createImage(title: String): View {
    val image = ZoomImageView(context, onTap = listener::onTap)
    image.contentDescription = title
    zoomed = { image.isZoomed }
    val maxSide = resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) } * 2
    load({ Images.drawable(resources, file, minOf(maxSide, 4096)) }) {
      image.setImageDrawable(it)
      (it as? Animatable)?.start()
    }
    return image
  }

  private fun createPdf(): View {
    var loaded = false
    lateinit var view: PdfView
    view = PdfView(
      context,
      onLocked = { wrong ->
        askForPassword(wrong) { view.load(file, it) }
      },
      onPage = { page, count ->
        pageText = if (count > 1) context.getString(R.string.quickview_page, page, count) else ""
        listener.onPage(page, count)
        if (!loaded) {
          loaded = true
          listener.onLoad()
        }
      },
      onError = {
        showError(if (it is SecurityException) R.string.quickview_password else R.string.quickview_failed)
      }
    )
    pdf = view
    scroller = view
    zoomed = { view.isZoomed }
    padContent = { top, bottom -> view.setPadding(0, maxOf(top, dp(10)), 0, bottom) }
    view.load(file)
    return view
  }

  private fun createMedia(autoPlay: Boolean, onRotate: (() -> Unit)?): View {
    val view = MediaView(
      context, file, colors.ink, autoPlay,
      onTap = listener::onTap,
      onRotate = onRotate,
      onReady = listener::onLoad,
      onError = { showError(R.string.quickview_failed) }
    )
    media = view
    zoomed = { view.isZoomed }
    return view
  }

  private fun createSvg(title: String): View {
    val view = webView { SvgView(context, listener::onTap) } ?: return FrameLayout(context)
    view.contentDescription = title
    zoomed = { view.isZoomed }
    load({ Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }, show = view::show)
    return view
  }

  private fun createDocument(title: String): View {
    val view = webView { DocView(context, listener::onTap) { document?.open(it) } } ?: return FrameLayout(context)
    view.contentDescription = title
    scroller = view
    zoomed = { view.isZoomed }
    padContent = view::setInsets
    load({ DocxReader(file).also { document = it }.read() }, R.string.quickview_doc_failed) {
      val note = if (it.truncated) "<p><i>${context.getString(R.string.quickview_document_truncated)}</i></p>" else ""
      view.show(it.body + note)
    }
    return view
  }

  /** The web engine can be missing, or in the middle of an update. */
  private fun <T : StaticWebView> webView(create: () -> T): T? = try {
    create().also { web = it }
  } catch (error: RuntimeException) {
    main.post { showError(R.string.quickview_failed) }
    null
  }

  private fun createText(): View {
    val text = TextView(context).apply {
      inked += this
      setTextColor(colors.ink)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
      typeface = Typeface.MONOSPACE
      setLineSpacing(0f, 1.25f)
      setTextIsSelectable(true)
    }
    val scroll = NestedScrollView(context).apply {
      clipToPadding = false
      addView(text, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
    scroller = scroll
    selecting = { text.hasSelection() }
    padContent = { top, bottom -> scroll.setPadding(dp(20), top + dp(8), dp(20), bottom + dp(16)) }
    load({ TextReader.read(file) }) {
      text.text = it.content
      if (it.truncated) {
        val limit = Formatter.formatShortFileSize(context, TextReader.LIMIT.toLong())
        text.append("\n\n" + context.getString(R.string.quickview_truncated, limit))
      }
    }
    return scroll
  }

  private fun <T> load(work: () -> T, failed: Int = R.string.quickview_failed, show: (T) -> Unit) = worker.value.execute {
    // OutOfMemoryError is an Error, and can happen with a huge image.
    val result = try {
      Result.success(work())
    } catch (error: Exception) {
      Result.failure(error)
    } catch (error: OutOfMemoryError) {
      Result.failure(error)
    }
    main.post {
      if (released) return@post
      result.fold({ show(it); listener.onLoad() }, { showError(failed) })
    }
  }

  /** After a cancel, a button lets the user try again. */
  private fun askForPassword(wrong: Boolean, open: (String) -> Unit): Unit = listener.onPassword(wrong) { password ->
    when {
      released -> Unit
      password != null -> open(password)
      else -> {
        val box = LinearLayout(context).apply {
          orientation = LinearLayout.VERTICAL
          gravity = Gravity.CENTER_HORIZONTAL
          addView(messageLabel(context, R.string.quickview_password, colors.ink).also { inked += it })
        }
        box.addView(Button(context, null, android.R.attr.borderlessButtonStyle).apply {
          setText(R.string.quickview_password_enter)
          inked += this
          setTextColor(colors.ink)
          isAllCaps = false
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
          paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
          setOnClickListener {
            removeView(box)
            askForPassword(false, open)
          }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        addView(box, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
        listener.onError(context.getString(R.string.quickview_password))
      }
    }
  }

  private fun showError(message: Int) {
    addView(messageLabel(context, message, colors.ink).also { inked += it }, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
    listener.onError(context.getString(message))
  }

  private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

  companion object {
    fun messageLabel(context: Context, message: Int, color: Int) = TextView(context).apply {
      val side = (40 * resources.displayMetrics.density).toInt()
      setText(message)
      setTextColor(color)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
      gravity = Gravity.CENTER
      setPadding(side, 0, side, 0)
    }
  }
}
