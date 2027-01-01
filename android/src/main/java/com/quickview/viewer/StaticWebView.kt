package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.GestureDetector
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.InputStream

/**
 * The system's web engine, only for drawing. It can't run scripts, use the
 * network or leave the page. Pinch and double-tap zoom are built in.
 */
@SuppressLint("ViewConstructor")
open class StaticWebView(
  context: Context,
  private val onTap: () -> Unit,
  /** Files for the page. Called on another thread. */
  private val open: (path: String) -> InputStream? = { null }
) : WebView(context) {
  val isZoomed get() = zoomedBy > 1.01f

  private var zoomedBy = 1f
  private val gestures = GestureDetector(
    context,
    object : GestureDetector.SimpleOnGestureListener() {
      override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
        onTap()
        return true
      }
    }
  )

  init {
    settings.apply {
      javaScriptEnabled = false
      allowFileAccess = false
      allowContentAccess = false
      // Requests have to reach shouldInterceptRequest, which answers all of them.
      blockNetworkLoads = false
      builtInZoomControls = true
      displayZoomControls = false
    }
    isHorizontalScrollBarEnabled = false
    setBackgroundColor(Color.WHITE)
    webViewClient = object : WebViewClient() {
      private var firstScale = 0f

      override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
        if (firstScale == 0f) firstScale = oldScale
        zoomedBy = newScale / firstScale
      }

      override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

      override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        if (request.url.scheme == "data") return null
        val content = request.url.takeIf { it.host == HOST }?.path?.drop(1)?.let { runCatching { open(it) }.getOrNull() }
        return WebResourceResponse(null, null, content ?: ByteArray(0).inputStream())
      }
    }
  }

  protected fun showHtml(html: String) = loadDataWithBaseURL("https://$HOST/", html, "text/html", "utf-8", null)

  // WebView handles its own touches. This only listens for taps.
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    gestures.onTouchEvent(event)
    return super.onTouchEvent(event)
  }

  private companion object {
    /** Never exists. See RFC 2606. */
    const val HOST = "quickview.invalid"
  }
}
