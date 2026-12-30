package com.quickview

enum class ViewerKind { IMAGE, SVG, PDF, TEXT, MEDIA, DOC }

object FileTypes {
  private val IMAGES = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
  private val HEIF = setOf("heic", "heif")
  private const val HEIF_MIN_SDK = 28

  // Whether one plays still depends on the codecs inside it.
  private val MEDIA = setOf(
    "mp4", "m4v", "mov", "3gp", "webm", "mp3", "m4a", "aac", "wav", "ogg", "flac"
  )

  private val TEXT = setOf(
    "txt", "text", "log", "csv", "tsv", "json", "xml", "yaml", "yml", "toml", "ini", "conf",
    "md", "markdown", "html", "htm", "css", "scss", "js", "jsx", "mjs", "cjs", "ts", "tsx",
    "kt", "kts", "java", "swift", "m", "mm", "h", "c", "cc", "cpp", "hpp", "cs", "go", "rs",
    "py", "rb", "php", "sh", "sql", "gradle", "properties", "diff", "patch", "srt", "vtt"
  )

  /** The viewer for a file, or null if another app has to open it. */
  fun viewerFor(extension: String, sdk: Int): ViewerKind? {
    val ext = extension.lowercase()
    return when {
      ext == "pdf" -> ViewerKind.PDF
      ext == "docx" -> ViewerKind.DOC
      ext == "svg" -> ViewerKind.SVG
      ext in IMAGES -> ViewerKind.IMAGE
      ext in HEIF && sdk >= HEIF_MIN_SDK -> ViewerKind.IMAGE
      ext in TEXT -> ViewerKind.TEXT
      ext in MEDIA -> ViewerKind.MEDIA
      else -> null
    }
  }
}
