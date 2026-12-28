package com.quickview

/** Free of Android classes so it can be tested on the JVM. */
object WebPage {
  private val MIME_TYPES = setOf("text/html", "application/xhtml+xml")
  private val EXTENSIONS = setOf("html", "htm", "xhtml")

  private fun hasPageExtension(name: String) = DownloadNames.extensionOf(name).lowercase() in EXTENSIONS

  /** Keep in sync with WebPage.swift. */
  fun isPage(
    fileName: String?, urlSegment: String, status: Int, mimeType: String?, contentDisposition: String?
  ): Boolean {
    if (fileName != null || mimeType?.lowercase() !in MIME_TYPES) return false
    if (contentDisposition.orEmpty().startsWith("attachment", ignoreCase = true)) return false
    if (status in 200..299) return true
    // Many sites turn away anything that isn't a browser, so let one try. For a
    // link to a file, this is a real error.
    return status in setOf(403, 429, 503) &&
      (DownloadNames.extensionOf(urlSegment).isEmpty() || hasPageExtension(urlSegment))
  }
}
