package com.quickview

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.min

/** How a type of file is drawn. Keep in sync with FileIcon.swift. */
enum class FileGlyph {
  LINES, IMAGE, AUDIO, VIDEO, TABLE, BRACES, WORD, RICH_TEXT, FOLDER, LINK;

  companion object {
    fun styleFor(extension: String): Pair<FileGlyph, String> = when (extension.lowercase()) {
      "pdf" -> LINES to "#D93A32"
      "doc", "docx", "docm", "dotx" -> WORD to "#2360C5"
      "pages", "odt" -> LINES to "#2360C5"
      "rtf", "rtfd" -> RICH_TEXT to "#7049C2"
      "ppt", "pptx", "key", "odp" -> LINES to "#C4471C"
      "xls", "xlsx", "xlsm", "csv", "tsv", "numbers", "ods" -> TABLE to "#1E8A4F"
      "json", "xml", "yaml", "yml", "html", "htm", "css", "scss", "js", "jsx", "ts", "tsx", "kt", "java", "swift",
      "m", "mm", "h", "c", "cpp", "cs", "go", "rs", "py", "rb", "php", "sh", "sql" -> BRACES to "#9A6B00"
      "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "svg", "tif", "tiff", "avif", "dng" ->
        IMAGE to "#1F7F9E"
      "mp4", "m4v", "mov", "3gp", "webm", "avi", "mkv" -> VIDEO to "#7A3FC0"
      "mp3", "m4a", "aac", "wav", "ogg", "flac", "aif", "aiff", "caf" -> AUDIO to "#CF5A17"
      "zip", "folder" -> FOLDER to "#E0A021"
      "link" -> LINK to "#2F6FDE"
      else -> LINES to "#5B6B7A"
    }
  }
}

/** A page with its extension on it, or a folder. Drawn, so any type has one. */
class FileIcon(private val extension: String) : Drawable() {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
  }

  override fun draw(canvas: Canvas) {
    val scale = min(bounds.width() / 66f, bounds.height() / 84f)
    canvas.save()
    canvas.translate(bounds.exactCenterX() - 33 * scale, bounds.exactCenterY() - 42 * scale)
    canvas.scale(scale, scale)
    val (glyph, hex) = FileGlyph.styleFor(extension)
    val color = Color.parseColor(hex)
    if (glyph == FileGlyph.FOLDER) canvas.folder(color) else canvas.page(glyph, color)
    canvas.restore()
  }

  private fun Canvas.page(glyph: FileGlyph, color: Int) {
    val edge = Color.parseColor("#C3CCD4")
    val page = Path().apply {
      moveTo(7f, 1f)
      lineTo(43f, 1f)
      lineTo(65f, 23f)
      lineTo(65f, 77f)
      quadTo(65f, 83f, 59f, 83f)
      lineTo(7f, 83f)
      quadTo(1f, 83f, 1f, 77f)
      lineTo(1f, 7f)
      quadTo(1f, 1f, 7f, 1f)
      close()
    }
    fill(page, Color.WHITE)
    stroke(page, edge, 1f)
    glyph(glyph, color)
    val fold = Path().apply {
      moveTo(43f, 1f)
      lineTo(65f, 23f)
      lineTo(48f, 23f)
      quadTo(43f, 23f, 43f, 18f)
      close()
    }
    fill(fold, Color.parseColor("#DCE3E9"))
    stroke(fold, edge, 1f)
    val band = Path().apply {
      addRoundRect(RectF(1f, 57f, 65f, 83f), floatArrayOf(0f, 0f, 0f, 0f, 6f, 6f, 6f, 6f), Path.Direction.CW)
    }
    fill(band, color)
    label(extension.ifEmpty { "FILE" }, 70f, Color.WHITE)
  }

  private fun Canvas.glyph(glyph: FileGlyph, color: Int) {
    when (glyph) {
      FileGlyph.LINES -> {
        val gray = Color.parseColor("#C9D2DA")
        fill(bar(14f, 14f, 20f, 5f, 2f), color)
        fill(bar(14f, 25f, 38f, 3.4f, 1.7f), gray)
        fill(bar(14f, 32.5f, 38f, 3.4f, 1.7f), gray)
        fill(bar(14f, 40f, 24f, 3.4f, 1.7f), gray)
        return
      }
      FileGlyph.IMAGE -> {
        fill(circle(22f, 23f, 5.5f), Color.parseColor("#F2B632"))
        val hills = line(11f, 47f, 24f, 34f, 31f, 41f, 42f, 27f, 55f, 47f, closed = true)
        fill(hills, color)
        stroke(hills, color, 3f)
        return
      }
      else -> Unit
    }
    save()
    translate(5.9f, 11.5f)
    scale(0.82f, 0.82f)
    when (glyph) {
      FileGlyph.AUDIO -> listOf(
        Triple(14f, 30f, 36f), Triple(22f, 24f, 42f), Triple(30f, 17f, 49f),
        Triple(38f, 25f, 41f), Triple(46f, 20f, 46f), Triple(53.5f, 30f, 36f)
      ).forEach { (x, top, bottom) -> stroke(line(x, top, x, bottom), color, 4.2f) }
      FileGlyph.VIDEO -> {
        fill(circle(33f, 33f, 16f), color)
        val play = line(28.5f, 25.5f, 28.5f, 40.5f, 40.5f, 33f, closed = true)
        fill(play, Color.WHITE)
        stroke(play, Color.WHITE, 2f)
      }
      FileGlyph.TABLE -> {
        fill(bar(13f, 18f, 40f, 30f, 3f), Color.parseColor("#E3F2E9"))
        fill(bar(13f, 18f, 40f, 9f, 3f), color)
        stroke(line(13f, 27f, 53f, 27f), color, 2f)
        stroke(line(13f, 37.5f, 53f, 37.5f), color, 2f)
        stroke(line(26.3f, 27f, 26.3f, 48f), color, 2f)
        stroke(line(39.7f, 27f, 39.7f, 48f), color, 2f)
        stroke(bar(13f, 18f, 40f, 30f, 3f), color, 2.2f)
      }
      // One side, and its mirror image.
      FileGlyph.BRACES -> for (side in listOf(1f, -1f)) {
        fun x(value: Float) = 33 + (value - 33) * side
        stroke(Path().apply {
          moveTo(x(26f), 18f)
          quadTo(x(20f), 18f, x(20f), 24f)
          lineTo(x(20f), 28f)
          quadTo(x(20f), 33f, x(15f), 33f)
          quadTo(x(20f), 33f, x(20f), 38f)
          lineTo(x(20f), 42f)
          quadTo(x(20f), 48f, x(26f), 48f)
        }, color, 4.2f)
      }
      FileGlyph.WORD -> stroke(line(16f, 21f, 22f, 43f, 33f, 24f, 44f, 43f, 50f, 21f), color, 5f)
      FileGlyph.RICH_TEXT -> {
        stroke(line(14f, 44f, 24f, 18f, 34f, 44f), color, 4.6f)
        stroke(line(17.5f, 35.5f, 30.5f, 35.5f), color, 4.6f)
        stroke(circle(45f, 37f, 6f), color, 4.2f)
        stroke(line(52f, 30.5f, 52f, 44f), color, 4.2f)
      }
      // Two halves of a chain, and the bar that joins them.
      FileGlyph.LINK -> {
        for (side in listOf(1f, -1f)) {
          fun x(value: Float) = 33 + (value - 33) * side
          stroke(Path().apply {
            moveTo(x(28f), 23f)
            lineTo(x(23f), 23f)
            cubicTo(x(9.7f), 23f, x(9.7f), 43f, x(23f), 43f)
            lineTo(x(28f), 43f)
          }, color, 4.6f)
        }
        stroke(line(25f, 33f, 41f, 33f), color, 4.6f)
      }
      else -> Unit
    }
    restore()
  }

  private fun Canvas.folder(color: Int) {
    fill(bar(1f, 13f, 30f, 20f, 5f), color)
    fill(bar(1f, 20f, 64f, 51f, 6f), color)
    fill(bar(1f, 28f, 64f, 43f, 6f), Color.parseColor("#F7C64F"))
    if (!extension.equals("folder", ignoreCase = true)) label(extension, 50f, Color.parseColor("#6B4700"))
  }

  private fun Canvas.label(value: String, centerY: Float, color: Int) {
    val text = value.uppercase().take(8)
    paint.style = Paint.Style.FILL
    paint.color = color
    // Long extensions get smaller letters.
    paint.textSize = min(15f, 60 / (text.length.coerceAtLeast(1) * 0.75f))
    drawText(text, 33f, centerY - (paint.ascent() + paint.descent()) / 2, paint)
  }

  private fun bar(x: Float, y: Float, width: Float, height: Float, radius: Float) =
    Path().apply { addRoundRect(RectF(x, y, x + width, y + height), radius, radius, Path.Direction.CW) }

  private fun circle(x: Float, y: Float, radius: Float) = Path().apply { addCircle(x, y, radius, Path.Direction.CW) }

  private fun line(vararg points: Float, closed: Boolean = false) = Path().apply {
    moveTo(points[0], points[1])
    for (index in 2 until points.size step 2) lineTo(points[index], points[index + 1])
    if (closed) close()
  }

  private fun Canvas.fill(path: Path, color: Int) {
    paint.style = Paint.Style.FILL
    paint.color = color
    drawPath(path, paint)
  }

  private fun Canvas.stroke(path: Path, color: Int, width: Float) {
    paint.style = Paint.Style.STROKE
    paint.color = color
    paint.strokeWidth = width
    drawPath(path, paint)
  }

  override fun setAlpha(alpha: Int) = Unit
  override fun setColorFilter(filter: ColorFilter?) = Unit
  @Deprecated("Deprecated in Java")
  override fun getOpacity() = PixelFormat.TRANSLUCENT
}
