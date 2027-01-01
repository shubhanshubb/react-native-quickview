package com.quickview

import com.quickview.viewer.DocxReader
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DocxReaderTest {
  @get:Rule val folder = TemporaryFolder()

  private fun document(body: String, before: String = "") = folder.newFile().apply {
    ZipOutputStream(outputStream()).use { zip ->
      zip.putNextEntry(ZipEntry("word/document.xml"))
      zip.write(
        ("$before<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
          "<w:body>$body</w:body></w:document>").toByteArray()
      )
    }
  }

  private fun html(file: File, limit: Int = DocxReader.LIMIT) = DocxReader(file).use { it.read(limit) }

  @Test fun readsTheSample() {
    DocxReader(File("../example/samples/guide.docx")).use { reader ->
      val html = reader.read().body
      val text = html.replace(Regex("<[^>]*>"), "|").replace(Regex("\\|+"), "|")
      assertTrue(html, "<h1 dir=auto style=\"font-size:1em\">" in html && "<h2 dir=auto" in html)
      assertTrue(html, "<span style=\"font-weight:bold\">bold</span>" in html)
      assertTrue(text, "|\u2022|Clothes|\u25E6|A warm jacket|1.|Book the train|a)|Compare prices|b)|Pay|2.|Pack|" in text)
      assertTrue(html, "<td colspan=2>" in html && "<td style=\"background:#DCE8F5\">" in html)
      assertEquals(html.split("<td").size, html.split("</td>").size)
      assertTrue(html, "<img src=\"word/media/image1.png\" style=\"width:400px\">" in html)
      assertNotNull(reader.open("word/media/image1.png"))
      assertNull(reader.open("word/document.xml"))
    }
  }

  @Test fun showsTextAsText() {
    val html = html(document("<w:p><w:r><w:t>&lt;script&gt; &amp; \"x\"</w:t></w:r></w:p>")).body
    assertEquals("<div dir=auto class=p>&lt;script&gt; &amp; &quot;x&quot;</div>", html)
  }

  @Test fun closesNestedTablesAndTextBoxes() {
    val inner = "<w:tbl><w:tr><w:tc><w:p/></w:tc></w:tr></w:tbl>"
    val html = html(document("<w:tbl><w:tr><w:tc><w:tcPr/>$inner<w:p/></w:tc><w:tc/></w:tr></w:tbl>")).body
    assertTrue(html, html.startsWith("<table><tr><td><table><tr><td><div"))
    assertTrue(html, html.endsWith("<td></td></tr></table>"))
    val box = "<w:p><w:r><w:txbxContent><w:p><w:r><w:t>in</w:t></w:r></w:p></w:txbxContent></w:r><w:r><w:t>out</w:t></w:r></w:p>"
    assertEquals("<div dir=auto class=p><div dir=auto class=p>in</div>out</div>", html(document(box)).body)
  }

  @Test fun stopsInLongDocuments() {
    val result = html(document("<w:p><w:r><w:t>hello</w:t></w:r></w:p>".repeat(500)), limit = 1000)
    assertTrue(result.truncated)
    assertTrue(result.body.length < 1200)
    assertFalse(html(document("<w:p/>")).truncated)
  }

  @Test fun rejectsDamagedAndHarmfulFiles() {
    val dtd = "<!DOCTYPE a [<!ENTITY a \"aaaa\">]>"
    val files = listOf(
      document("<w:p>"), document("<w:p/>", before = dtd),
      folder.newFile().apply { writeText("no zip") },
      folder.newFile().apply { ZipOutputStream(outputStream()).use { it.putNextEntry(ZipEntry("a.txt")) } }
    )
    files.forEach { assertThrows(Exception::class.java) { html(it) } }
  }
}
