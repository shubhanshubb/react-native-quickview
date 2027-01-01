package com.quickview

/** `code` is one of the codes in src/errors.ts. */
class QuickviewException(val code: String, message: String) : Exception(message) {
  companion object {
    const val BUSY = "E_BUSY"
    const val CANCELLED = "E_CANCELLED"
    const val FILE_NOT_FOUND = "E_FILE_NOT_FOUND"
    const val HTTP = "E_HTTP"
    const val INVALID_URI = "E_INVALID_URI"
    const val IO = "E_IO"
    const val NETWORK = "E_NETWORK"
    const val NO_ACTIVITY = "E_NO_VIEW_CONTROLLER"
    const val PASSWORD = "E_PASSWORD"
    const val PERMISSION = "E_PERMISSION"
    const val TOO_LARGE = "E_TOO_LARGE"
    const val UNSUPPORTED = "E_UNSUPPORTED"
    /** Internal. Never reaches JS. */
    const val WEB_PAGE = "E_WEB_PAGE"
  }
}
