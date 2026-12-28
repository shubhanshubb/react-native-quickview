package com.quickview

/** Connects the module to the viewer activity. Main thread only. */
class PreviewSession(val onShown: () -> Unit, val onClosed: () -> Unit) {
  companion object {
    var current: PreviewSession? = null
  }
}
