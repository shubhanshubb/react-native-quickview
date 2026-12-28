package com.quickview

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.WritableMap
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.UIManagerHelper
import com.facebook.react.uimanager.events.Event
import com.quickview.viewer.FileView
import com.quickview.viewer.ViewerColors
import java.io.File
import java.util.concurrent.Executors

/** Shows a file inside a React Native screen. */
@SuppressLint("ViewConstructor")
class EmbedView(private val reactContext: ThemedReactContext) : FrameLayout(reactContext), FileView.Listener {
  private var uri = ""
  private var content: FileView? = null
  private var pageLabel: TextView? = null

  fun show(next: String) {
    if (next == uri) return
    uri = next
    clear()
    if (next.isEmpty()) return
    // A content:// file is copied first, which can take a while.
    files.execute {
      val file = runCatching {
        if (ContentFiles.isContent(next)) ContentFiles(reactContext).localCopy(next) else LocalFiles.existing(next)
      }
      post { if (uri == next) file.fold(::show, ::fail) }
    }
  }

  fun release() {
    uri = ""
    clear()
  }

  private fun clear() {
    content?.release()
    content = null
    pageLabel = null
    removeAllViews()
  }

  private fun show(file: File) {
    val kind = FileTypes.viewerFor(file.extension, Build.VERSION.SDK_INT)
      ?: return fail(QuickviewException(QuickviewException.UNSUPPORTED, "${file.name} can't be previewed in the app"))
    val colors = ViewerColors.of(context, kind)
    val view = FileView(context, file, kind, colors, this)
    content = view
    addView(view, LayoutParams(MATCH_PARENT, MATCH_PARENT))
    view.controls?.let {
      it.setBackgroundColor(ColorUtils.setAlphaComponent(colors.background, 170))
      it.setPadding(dp(8), 0, dp(12), 0)
      addView(it, LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
    }
    if (kind == ViewerKind.PDF) {
      pageLabel = TextView(context).apply {
        isVisible = false
        textSize = 12f
        setTextColor(Color.WHITE)
        setPadding(dp(10), dp(4), dp(10), dp(4))
        background = GradientDrawable().apply {
          cornerRadius = dp(12).toFloat()
          setColor(Color.parseColor("#B3101820"))
        }
      }
      addView(pageLabel, LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
        bottomMargin = dp(12)
      })
    }
  }

  override fun onTap() {
    content?.controls?.let { it.isVisible = !it.isVisible }
  }

  override fun onPage(page: Int, count: Int) {
    pageLabel?.apply {
      text = content?.pageText
      isVisible = count > 1
    }
  }

  override fun onLoad() = emit("topFileLoad", Arguments.createMap())

  override fun onError(message: String) = fail(QuickviewException(QuickviewException.IO, message))

  private fun fail(error: Throwable) = emit("topFileError", Arguments.createMap().apply {
    putString("code", (error as? QuickviewException)?.code ?: QuickviewException.IO)
    putString("message", error.message ?: error.javaClass.simpleName)
  })

  // The replacement doesn't exist in React Native 0.80.
  @Suppress("DEPRECATION")
  private fun emit(name: String, data: WritableMap) {
    val surface = UIManagerHelper.getSurfaceId(this)
    UIManagerHelper.getEventDispatcherForReactTag(reactContext, id)?.dispatchEvent(FileEvent(surface, id, name, data))
  }

  /** While a finger is on content that moves by itself, the screen around it stays still. */
  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    val action = event.actionMasked
    if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
      val view = content
      val keep = action == MotionEvent.ACTION_POINTER_DOWN || view != null && (view.scrolls || view.isZoomed)
      if (keep) parent?.requestDisallowInterceptTouchEvent(true)
    }
    return super.dispatchTouchEvent(event)
  }

  /** React Native lays out its own views only, and ignores requests from inside this one. */
  override fun requestLayout() {
    super.requestLayout()
    // Also called by the superclass's constructor.
    if (width == 0 || height == 0) return
    post {
      measure(
        MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
      )
      layout(left, top, right, bottom)
    }
  }

  override fun onDetachedFromWindow() {
    super.onDetachedFromWindow()
    content?.pause()
  }

  /** The app went to the background. */
  override fun onWindowVisibilityChanged(visibility: Int) {
    super.onWindowVisibilityChanged(visibility)
    if (visibility != View.VISIBLE) content?.pause()
  }

  private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

  private class FileEvent(surface: Int, view: Int, private val name: String, private val data: WritableMap) :
    Event<FileEvent>(surface, view) {
    override fun getEventName() = name
    override fun getEventData() = data
  }

  private companion object {
    val files = Executors.newCachedThreadPool()
  }
}
