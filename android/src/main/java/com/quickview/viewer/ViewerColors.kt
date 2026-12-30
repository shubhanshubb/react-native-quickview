package com.quickview.viewer

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import com.quickview.ViewerKind

data class ViewerColors(val background: Int, val ink: Int, val muted: Int) {
  companion object {
    /** A null kind is a file that is still downloading, or can't be shown. */
    fun of(context: Context, kind: ViewerKind?): ViewerColors {
      val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
      val onBlack = kind == null || kind == ViewerKind.IMAGE || kind == ViewerKind.MEDIA
      // Many SVGs are black drawings without a background, and the colors in
      // a document are chosen for paper.
      val onWhite = kind == ViewerKind.SVG || kind == ViewerKind.DOC
      val dark = (night || onBlack) && !onWhite
      return ViewerColors(
        background = when {
          onBlack -> Color.BLACK
          onWhite -> Color.WHITE
          night -> Color.parseColor("#11161B")
          kind == ViewerKind.PDF -> Color.parseColor("#E4E8EC")
          else -> Color.WHITE
        },
        ink = Color.parseColor(if (dark) "#F1F5F8" else "#14202B"),
        muted = Color.parseColor(if (dark) "#A9B5C0" else "#5A6875")
      )
    }
  }
}
