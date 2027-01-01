package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import java.io.InputStream

/** The text, tables and pictures of a Word document, on one long page. */
@SuppressLint("ViewConstructor")
class DocView(context: Context, onTap: () -> Unit, open: (path: String) -> InputStream?) :
  StaticWebView(context, onTap, open) {
  private var body: String? = null
  private var padding = 0 to 0

  fun show(body: String) {
    this.body = body
    load()
  }

  /** In pixels. */
  fun setInsets(top: Int, bottom: Int) {
    if (padding == top to bottom) return
    padding = top to bottom
    load()
  }

  private fun load() {
    val body = body ?: return
    val density = resources.displayMetrics.density
    val (top, bottom) = padding
    showHtml(
      """<!doctype html><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=6">
<style>
body{margin:0;padding:${(top / density).toInt() + 12}px 20px ${(bottom / density).toInt() + 24}px;font:16px/1.5 sans-serif;color:#14202b;background:#fff;overflow-wrap:break-word}
.p{margin:0 0 .5em}h1,h2,h3,h4,h5,h6{line-height:1.25;margin:1em 0 .4em}h1{font-size:1.75em}h2{font-size:1.4em}h3{font-size:1.2em}h4,h5,h6{font-size:1em}
.mark{display:inline-block;min-width:20px;margin-left:-24px;padding-right:4px;box-sizing:border-box}
table{border-collapse:collapse;max-width:100%;margin:.5em 0 1em}td{border:1px solid #c3ccd4;padding:6px 8px;vertical-align:top}td.more{border-top:0}td>.p:last-child{margin:0}
img{max-width:100%;height:auto}
</style><body>$body"""
    )
  }
}
