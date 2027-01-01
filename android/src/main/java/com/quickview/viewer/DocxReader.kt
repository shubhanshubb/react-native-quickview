package com.quickview.viewer

import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2

/**
 * Turns a Word document into simple HTML: text styles, headings, lists, tables
 * and pictures. Page layout, headers, footers and notes are left out.
 */
class DocxReader(file: File) : Closeable {
  data class Html(val body: String, val truncated: Boolean)

  private class ListLevel(val format: String, val text: String, val start: Int)
  private class Style(val heading: Int?, val list: Pair<String, Int>?, val run: Run)
  private class Done : SAXException()

  private data class Run(
    val bold: Boolean? = null, val italic: Boolean? = null, val underline: Boolean? = null,
    val strike: Boolean? = null, val hidden: Boolean? = null, val color: String? = null,
    val background: String? = null, val halfPoints: Int? = null, val align: String? = null
  ) {
    /** Uses `base` for everything that isn't set. */
    fun over(base: Run) = Run(
      bold ?: base.bold, italic ?: base.italic, underline ?: base.underline, strike ?: base.strike,
      hidden ?: base.hidden, color ?: base.color, background ?: base.background,
      halfPoints ?: base.halfPoints, align ?: base.align
    )
  }

  private val zip = ZipFile(file)
  private val links = HashMap<String, String>()
  private val styles = HashMap<String, Style>()
  private val lists = HashMap<String, Map<Int, ListLevel>>()

  override fun close() = zip.close()

  /** A picture that the HTML refers to. Null if it isn't in the document. */
  fun open(path: String): InputStream? =
    path.takeIf { it.startsWith("word/media/") }?.let(zip::getEntry)?.let(zip::getInputStream)

  fun read(limit: Int = LIMIT): Html {
    parse("word/_rels/document.xml.rels", Links())
    parse("word/numbering.xml", Lists())
    parse("word/styles.xml", Styles())
    val body = Body(limit)
    val truncated = try {
      if (!parse("word/document.xml", body)) throw ZipException("Not a Word document")
      false
    } catch (error: Done) {
      true
    }
    return Html(body.html(), truncated)
  }

  private fun parse(path: String, handler: DefaultHandler2): Boolean {
    val entry = zip.getEntry(path) ?: return false
    val reader = SAXParserFactory.newInstance().apply { isNamespaceAware = true }.newSAXParser().xmlReader
    reader.contentHandler = handler
    reader.errorHandler = handler
    // Nothing outside the document is ever loaded.
    reader.setEntityResolver { _, _ -> InputSource(ByteArray(0).inputStream()) }
    // Word never writes one, and it can be used to fill the memory.
    reader.setProperty("http://xml.org/sax/properties/lexical-handler", object : DefaultHandler2() {
      override fun startDTD(name: String?, publicId: String?, systemId: String?) = throw SAXException("DTD")
    })
    zip.getInputStream(entry).use { reader.parse(InputSource(it)) }
    return true
  }

  private inner class Links : DefaultHandler2() {
    override fun startElement(uri: String, name: String, qName: String, attributes: Attributes) {
      if (name != "Relationship" || attributes["TargetMode"] == "External") return
      val target = attributes["Target"] ?: return
      links[attributes["Id"] ?: return] = if (target.startsWith("/")) target.drop(1) else "word/$target"
    }
  }

  private inner class Lists : DefaultHandler2() {
    private val shapes = HashMap<String, HashMap<Int, ListLevel>>()
    private var levels: HashMap<Int, ListLevel>? = null
    private var number: String? = null
    private var level = 0
    private var format = ""
    private var text = ""
    private var start = 1

    override fun startElement(uri: String, name: String, qName: String, attributes: Attributes) {
      when (name) {
        "abstractNum" -> levels = HashMap<Int, ListLevel>().also { shapes[attributes["abstractNumId"].orEmpty()] = it }
        "lvl" -> {
          level = attributes["ilvl"]?.toIntOrNull() ?: 0
          format = ""
          text = ""
          start = 1
        }
        "numFmt" -> format = attributes["val"].orEmpty()
        "lvlText" -> text = attributes["val"].orEmpty()
        "start" -> start = attributes["val"]?.toIntOrNull() ?: 1
        "num" -> {
          levels = null
          number = attributes["numId"]
        }
        "abstractNumId" -> number?.let { id -> shapes[attributes["val"]]?.let { lists[id] = it } }
      }
    }

    override fun endElement(uri: String, name: String, qName: String) {
      if (name == "lvl") levels?.put(level, ListLevel(format, text, start))
    }
  }

  private inner class Styles : DefaultHandler2() {
    private val based = HashMap<String, String>()
    private val own = HashMap<String, Style>()
    private var id: String? = null
    private var heading: Int? = null
    private var listId: String? = null
    private var listLevel = 0
    private var run = Run()

    override fun startElement(uri: String, name: String, qName: String, attributes: Attributes) {
      when (name) {
        "style" -> {
          id = attributes["styleId"]
          heading = null
          listId = null
          listLevel = 0
          run = Run()
        }
        // The id is translated in some versions of Word. The name isn't.
        "name" -> heading = headingOf(attributes["val"].orEmpty())
        "basedOn" -> id?.let { based[it] = attributes["val"].orEmpty() }
        "numId" -> listId = attributes["val"]
        "ilvl" -> listLevel = attributes["val"]?.toIntOrNull() ?: 0
        else -> run = change(run, name, attributes)
      }
    }

    override fun endElement(uri: String, name: String, qName: String) {
      if (name == "style") id?.let { own[it] = Style(heading, listId?.let { list -> list to listLevel }, run) }
      id = if (name == "style") null else id
    }

    override fun endDocument() = own.keys.forEach { key ->
      // A style can be based on another one. A damaged file may go in circles.
      val chain = generateSequence(key) { based[it] }.take(12).mapNotNull(own::get).toList()
      styles[key] = Style(
        chain.firstNotNullOfOrNull { it.heading }, chain.firstNotNullOfOrNull { it.list },
        chain.fold(Run()) { result, style -> result.over(style.run) }
      )
    }

    private fun headingOf(name: String): Int? {
      val lower = name.lowercase()
      return if (lower == "title") 1 else lower.removePrefix("heading ").takeIf { it != lower }?.toIntOrNull()?.takeIf { it in 1..9 }
    }
  }

  private class Paragraph {
    val html = StringBuilder()
    var style: Style? = null
    var listId: String? = null
    var listLevel = 0
    var direct = Run()
    var run = Run()
  }

  private inner class Body(private val limit: Int) : DefaultHandler2() {
    private val out = StringBuilder()
    /** Text boxes put paragraphs inside paragraphs. */
    private val open = ArrayList<Paragraph>()
    private val counters = HashMap<String, IntArray>()
    private val paragraph get() = open.lastOrNull()
    private var inParagraphStyle = false
    private var inText = false
    private var skipping = 0
    private var tables = 0
    private var cell = ""
    private var imageWidth = 0

    fun html(): String {
      while (open.isNotEmpty()) close()
      repeat(tables) { out.append("</td></tr></table>") }
      return out.toString()
    }

    override fun startElement(uri: String, name: String, qName: String, attributes: Attributes) {
      // The older copy of something that is also there in a newer form.
      if (skipping > 0 || name == "Fallback") {
        skipping++
        return
      }
      if (out.length > limit) throw Done()
      if ("wordprocessingml" !in uri) return startDrawing(name, attributes)
      val current = paragraph
      when (name) {
        "p" -> open.add(Paragraph())
        "pPr" -> inParagraphStyle = true
        "pStyle" -> current?.style = styles[attributes["val"]]
        "numId" -> current?.listId = attributes["val"]
        "ilvl" -> current?.listLevel = attributes["val"]?.toIntOrNull() ?: 0
        "r" -> current?.run = Run()
        "t" -> inText = true
        "tab" -> if (!inParagraphStyle) current?.html?.append("&emsp;")
        "br", "cr" -> current?.html?.append("<br>")
        "noBreakHyphen" -> current?.html?.append("&#8209;")
        "tbl" -> {
          tables++
          out.append("<table>")
        }
        "tr" -> out.append("<tr>")
        "tc" -> cell = ""
        "gridSpan" -> attributes["val"]?.toIntOrNull()?.takeIf { it in 2..63 }?.let { cell += " colspan=$it" }
        "vMerge" -> if (attributes["val"] != "restart") cell += " class=more"
        "shd" -> {
          val color = colorOf(attributes["fill"])
          if (current == null) color?.let { cell += " style=\"background:#$it\"" }
          else if (!inParagraphStyle && color != null) current.run = current.run.copy(background = "#$color")
        }
        "tcPr" -> cell = ""
        else -> if (current != null) {
          // The style of the paragraph's own end mark says nothing about its text.
          if (!inParagraphStyle) current.run = change(current.run, name, attributes)
          else if (name == "jc") current.direct = change(current.direct, name, attributes)
        }
      }
      if (name == "tc") pendingCell = true
      if (pendingCell && (name == "p" || name == "tbl")) startCell(before = if (name == "tbl") "<table>" else "")
    }

    /** The cell is only written once all of its properties are known. */
    private var pendingCell = false

    private fun startCell(before: String) {
      pendingCell = false
      out.setLength(out.length - before.length)
      out.append("<td$cell>").append(before)
    }

    private fun startDrawing(name: String, attributes: Attributes) {
      when (name) {
        "extent" -> imageWidth = ((attributes["cx"]?.toLongOrNull() ?: 0) / 9525).toInt().coerceIn(0, 5000)
        "blip" -> image(attributes["embed"])
        "imagedata" -> image(attributes["id"])
      }
    }

    private fun image(id: String?) {
      val path = links[id]?.takeIf { it.startsWith("word/media/") && zip.getEntry(it) != null } ?: return
      val width = if (imageWidth > 0) " style=\"width:${imageWidth}px\"" else ""
      (paragraph?.html ?: out).append("<img src=\"").append(escape(path)).append("\"$width>")
      imageWidth = 0
    }

    override fun characters(text: CharArray, start: Int, length: Int) {
      val current = paragraph
      if (!inText || skipping > 0 || current == null) return
      val run = current.run.over(current.style?.run ?: Run())
      if (run.hidden == true) return
      val css = css(run)
      if (css.isNotEmpty()) current.html.append("<span style=\"").append(css).append("\">")
      current.html.append(escape(String(text, start, length)))
      if (css.isNotEmpty()) current.html.append("</span>")
    }

    override fun endElement(uri: String, name: String, qName: String) {
      if (skipping > 0) {
        skipping--
        return
      }
      if ("wordprocessingml" !in uri) return
      when (name) {
        "p" -> close()
        "pPr" -> inParagraphStyle = false
        "t" -> inText = false
        "tc" -> {
          if (pendingCell) startCell("")
          out.append("</td>")
        }
        "tr" -> out.append("</tr>")
        "tbl" -> {
          tables--
          out.append("</table>")
        }
      }
    }

    private fun close() {
      val done = open.removeAt(open.lastIndex)
      val target = paragraph?.html ?: out
      val heading = done.style?.heading?.coerceAtMost(6)
      // Paragraphs of a text box end up inside another one, which only a div allows.
      val tag = if (heading != null && paragraph == null) "h$heading" else "div"
      val align = done.direct.align ?: done.style?.run?.align
      val list = done.listId?.let { it to done.listLevel } ?: done.style?.list
      val marker = list?.takeIf { it.first != "0" && done.html.isNotEmpty() }?.let { marker(it.first, it.second.coerceIn(0, 8)) }
      val css = listOfNotNull(
        align?.let { "text-align:$it" },
        // The text brings its own size, which would be multiplied with that of the heading.
        "font-size:1em".takeIf { tag != "div" && done.style?.run?.halfPoints != null },
        marker?.let { "margin-left:${(list.second.coerceIn(0, 8) + 1) * 24}px" }
      ).joinToString(";")
      target.append("<$tag dir=auto").append(if (tag == "div") " class=p" else "")
      if (css.isNotEmpty()) target.append(" style=\"$css\"")
      target.append('>')
      if (marker != null) target.append("<span class=mark>").append(escape(marker)).append("</span>")
      target.append(done.html.ifEmpty { "<br>" }).append("</$tag>")
    }

    private fun marker(id: String, level: Int): String {
      val levels = lists[id] ?: return "\u2022"
      val shape = levels[level] ?: return "\u2022"
      if (shape.format == "bullet") return if (level % 2 == 0) "\u2022" else "\u25E6"
      if (shape.format == "none") return ""
      val counts = counters.getOrPut(id) { IntArray(9) { (levels[it]?.start ?: 1) - 1 } }
      counts[level]++
      for (deeper in level + 1..8) counts[deeper] = (levels[deeper]?.start ?: 1) - 1
      return Regex("%([1-9])").replace(shape.text) { match ->
        val at = match.groupValues[1].toInt() - 1
        // A deeper item may come before the first one above it.
        numeral(maxOf(counts[at], if (at < level) 1 else counts[at]), levels[at]?.format.orEmpty())
      }
    }
  }

  companion object {
    /** Characters of HTML. The web engine gets slow with much more. */
    const val LIMIT = 3_000_000

    private operator fun Attributes.get(name: String): String? =
      (0 until length).firstOrNull { getLocalName(it) == name }?.let(::getValue)

    private fun isOn(attributes: Attributes) = attributes["val"] !in setOf("0", "false", "off", "none")

    private fun colorOf(value: String?) = value?.takeIf { it.length == 6 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }

    private fun change(run: Run, name: String, attributes: Attributes) = when (name) {
      "b" -> run.copy(bold = isOn(attributes))
      "i" -> run.copy(italic = isOn(attributes))
      "u" -> run.copy(underline = isOn(attributes))
      "strike", "dstrike" -> run.copy(strike = isOn(attributes))
      "vanish" -> run.copy(hidden = isOn(attributes))
      "color" -> run.copy(color = colorOf(attributes["val"]) ?: run.color)
      "highlight" -> run.copy(background = attributes["val"]?.lowercase()?.takeIf { it.all(Char::isLetter) && it != "none" })
      "sz" -> run.copy(halfPoints = attributes["val"]?.toIntOrNull()?.coerceIn(8, 200))
      "jc" -> run.copy(
        align = when (attributes["val"]) {
          "center" -> "center"
          "right", "end" -> "end"
          "both", "distribute" -> "justify"
          else -> "start"
        }
      )
      else -> run
    }

    private fun css(run: Run) = buildList {
      run.bold?.let { add("font-weight:" + if (it) "bold" else "normal") }
      if (run.italic == true) add("font-style:italic")
      val lines = listOfNotNull("underline".takeIf { run.underline == true }, "line-through".takeIf { run.strike == true })
      if (lines.isNotEmpty()) add("text-decoration:" + lines.joinToString(" "))
      run.color?.let { add("color:#$it") }
      run.background?.let { add("background:$it") }
      // Word's 11 points are the 16 pixels of the page.
      run.halfPoints?.let { add("font-size:${it * 100 / 22 / 100.0}em") }
    }.joinToString(";")

    private fun escape(text: String) =
      text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun numeral(number: Int, format: String): String {
      if (number < 1) return number.toString()
      val text = when (format) {
        "lowerLetter", "upperLetter" -> ('A' + (number - 1) % 26).toString().repeat(((number - 1) / 26 + 1).coerceAtMost(5))
        "lowerRoman", "upperRoman" -> roman(number)
        else -> return number.toString()
      }
      return if (format.startsWith("lower")) text.lowercase() else text
    }

    private fun roman(number: Int): String {
      if (number > 3999) return number.toString()
      var rest = number
      return ROMAN.joinToString("") { (value, letters) ->
        letters.repeat(rest / value).also { rest %= value }
      }
    }

    private val ROMAN = listOf(
      1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
      10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I"
    )
  }
}
