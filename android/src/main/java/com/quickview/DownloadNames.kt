package com.quickview

import java.net.URLDecoder

object DownloadNames {
  private val ENCODED = Regex("""filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)""")
  private val PLAIN = Regex("""filename\s*=\s*(?:"((?:\\.|[^"\\])*)"|([^;]+))""")

  fun choose(
    requested: String?,
    contentDisposition: String?,
    urlSegment: String?,
    extensionFromMime: String?
  ): String {
    var name = sanitize(requested ?: fromDisposition(contentDisposition) ?: urlSegment ?: "")
    if (extensionOf(name).isEmpty()) {
      val extension = extensionOf(urlSegment ?: "").ifEmpty { extensionFromMime ?: "" }
      if (extension.isNotEmpty()) name += ".$extension"
    }
    return name
  }

  fun extensionOf(name: String): String {
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(dot + 1) else ""
  }

  private fun fromDisposition(header: String?): String? {
    if (header == null) return null
    ENCODED.find(header)?.let {
      val decoded = runCatching { URLDecoder.decode(it.groupValues[1].replace("+", "%2B"), "UTF-8") }
      decoded.getOrNull()?.let { name -> return name }
    }
    val match = PLAIN.find(header) ?: return null
    return match.groupValues[1].replace("\\\"", "\"").ifEmpty { match.groupValues[2].trim() }
      .ifEmpty { null }
  }

  /** Keeps a server or caller from choosing another folder. */
  fun sanitize(name: String): String {
    val last = name.substringAfterLast('/').substringAfterLast('\\').filter { it >= ' ' }.trim()
    return if (last.isEmpty() || last == "." || last == "..") "file" else last
  }
}
