package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context

/** SVG, drawn by the system's web engine. */
@SuppressLint("ViewConstructor")
class SvgView(context: Context, onTap: () -> Unit) : StaticWebView(context, onTap) {
  init {
    isVerticalScrollBarEnabled = false
  }

  /** Inside an img tag, an SVG can't run scripts or load anything else. */
  fun show(base64: String) = showHtml(
    """<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=8">
<style>html,body{margin:0;height:100%}img{width:100%;height:100%;object-fit:contain}</style>
<img src="data:image/svg+xml;base64,$base64">"""
  )
}
