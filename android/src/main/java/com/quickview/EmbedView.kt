package com.quickview

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.facebook.react.bridge.Arguments
import com.facebook.react.uimanager.ThemedReactContext
import com.quickview.viewer.FileView
import com.quickview.viewer.ViewerColors
import java.io.File
import java.util.concurrent.Executors

/** Shows a file inside a React Native screen. */
@SuppressLint("ViewConstructor")
class EmbedView(context: ThemedReactContext) : HostView(context), FileView.Listener {
  private var uri = ""
  private var fileName = ""
  private var content: FileView? = null
  private var kind: ViewerKind? = null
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
    fileName = file.name
    val kind = FileTypes.viewerFor(file.extension, Build.VERSION.SDK_INT)
      ?: return fail(QuickviewException(QuickviewException.UNSUPPORTED, "${file.name} can't be previewed in the app"))
    this.kind = kind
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

  override fun onPassword(wrong: Boolean, answer: (String?) -> Unit) {
    val activity = reactContext.currentActivity
    if (activity == null || !isAttachedToWindow) answer(null)
    else PasswordPrompt.forPdf(activity, fileName, wrong, answer)
  }

  override fun onLoad() = emit("topFileLoad", Arguments.createMap())

  override fun onError(message: String) = fail(QuickviewException(QuickviewException.IO, message))

  private fun fail(error: Throwable) = emit("topFileError", Arguments.createMap().apply {
    putString("code", (error as? QuickviewException)?.code ?: QuickviewException.IO)
    putString("message", error.message ?: error.javaClass.simpleName)
  })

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

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    content?.recolor(ViewerColors.of(context, kind))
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

  private companion object {
    val files = Executors.newCachedThreadPool()
  }
}
