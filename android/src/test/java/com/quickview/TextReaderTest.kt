package com.quickview

import com.quickview.viewer.TextReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TextReaderTest {
  @get:Rule val folder = TemporaryFolder()

  private fun read(bytes: ByteArray, limit: Int = 100) =
    TextReader.read(folder.newFile().apply { writeBytes(bytes) }, limit)

  @Test fun readsUtf8AndUtf16() {
    assertEquals("é日", read("é日".toByteArray()).content)
    assertEquals("é日", read("\uFEFFé日".toByteArray()).content)
    assertEquals("é日", read(byteArrayOf(-1, -2) + "é日".toByteArray(Charsets.UTF_16LE)).content)
    assertFalse(read("short".toByteArray()).truncated)
  }

  @Test fun cutsLongFilesBetweenCharacters() {
    val text = read("ab日日".toByteArray(), limit = 6)
    assertEquals("ab日", text.content)
    assertTrue(text.truncated)
  }
}
