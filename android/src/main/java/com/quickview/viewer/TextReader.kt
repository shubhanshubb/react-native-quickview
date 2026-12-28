package com.quickview.viewer

import java.io.File
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

object TextReader {
  data class Text(val content: String, val truncated: Boolean)

  /** A TextView gets very slow with more than this. */
  const val LIMIT = 512 * 1024

  fun read(file: File, limit: Int = LIMIT): Text {
    val bytes = file.inputStream().use { input ->
      val buffer = ByteArray(minOf(file.length(), limit.toLong()).toInt())
      var count = 0
      while (count < buffer.size) {
        val read = input.read(buffer, count, buffer.size - count)
        if (read < 0) break
        count += read
      }
      buffer.copyOf(count)
    }
    val truncated = file.length() > bytes.size
    val (charset, skip) = detect(bytes)
    var text = String(bytes, skip, bytes.size - skip, charset)
    // The cut may have split a character in two.
    if (truncated) text = text.trimEnd('\uFFFD')
    return Text(text, truncated)
  }

  private fun detect(bytes: ByteArray): Pair<Charset, Int> {
    fun startsWith(vararg mark: Int) =
      bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
    return when {
      startsWith(0xEF, 0xBB, 0xBF) -> StandardCharsets.UTF_8 to 3
      startsWith(0xFF, 0xFE) -> StandardCharsets.UTF_16LE to 2
      startsWith(0xFE, 0xFF) -> StandardCharsets.UTF_16BE to 2
      else -> StandardCharsets.UTF_8 to 0
    }
  }
}
