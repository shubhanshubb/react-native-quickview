package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.GestureDetector
import android.view.MotionEvent
import android.webkit.WebView
import android.webkit.WebViewClient

/** SVG, drawn by the system's web engine. Pinch and double-tap zoom are built in. */
@SuppressLint("ViewConstructor")
class SvgView(context: Context, private val onTap: () -> Unit) : WebView(context) {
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
      blockNetworkLoads = true
      builtInZoomControls = true
      displayZoomControls = false
    }
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    setBackgroundColor(Color.WHITE)
    webViewClient = object : WebViewClient() {
      private var firstScale = 0f

      override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
        if (firstScale == 0f) firstScale = oldScale
        zoomedBy = newScale / firstScale
      }
    }
  }

  /** Inside an img tag, an SVG can't run scripts or load anything else. */
  fun show(base64: String) = loadDataWithBaseURL(
    null,
    """<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=8">
<style>html,body{margin:0;height:100%}img{width:100%;height:100%;object-fit:contain}</style>
<img src="data:image/svg+xml;base64,$base64">""",
    "text/html", "utf-8", null
  )

  // WebView handles its own touches. This only listens for taps.
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    gestures.onTouchEvent(event)
    return super.onTouchEvent(event)
  }
}
