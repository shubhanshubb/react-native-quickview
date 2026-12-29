package com.quickview

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipFolderTest {
  @get:Rule val folder = TemporaryFolder()

  private val cache get() = File(folder.root, "cache")

  private fun zip(vararg files: Pair<String, String>) = folder.newFile().apply {
    ZipOutputStream(outputStream()).use { zip ->
      files.forEach { (name, text) ->
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray())
      }
    }
  }

  @Test fun unpacksFilesAndFolders() {
    val result = ZipFolder(cache).unpack(zip("b/c.txt" to "c", "a.txt" to "a", "__MACOSX/a.txt" to "x"))
    val files = ZipFolder.list(result)
    assertEquals(listOf("a.txt", "b/c.txt"), files.map { it.first })
    assertEquals("c", files[1].second.readText())
  }

  @Test fun staysInsideItsFolder() {
    assertNull(ZipFolder.safePath("../../a.txt"))
    assertNull(ZipFolder.safePath("a\\..\\..\\b.txt"))
    assertEquals("etc/a.txt", ZipFolder.safePath("/etc/./a.txt"))
  }

  @Test fun rejectsDamagedFilesAndLeavesNothingBehind() {
    val good = zip("a.txt" to "hello ".repeat(5000)).readBytes()
    val broken = listOf(
      ByteArray(0), "not a zip".toByteArray(), good.copyOf(good.size / 2),
      good.copyOf().also { it.fill(0x55, 40, 70) }
    )
    broken.forEach { bytes ->
      val error = assertThrows(QuickviewException::class.java) {
        ZipFolder(cache).unpack(folder.newFile().apply { writeBytes(bytes) })
      }
      assertEquals(QuickviewException.IO, error.code)
    }
    assertTrue(cache.list().isNullOrEmpty())
  }

  @Test fun limitsWhatItUnpacks() {
    val file = zip("a.txt" to "0".repeat(100_000))
    val error = assertThrows(QuickviewException::class.java) { ZipFolder(cache, maxBytes = 1000).unpack(file) }
    assertEquals(QuickviewException.TOO_LARGE, error.code)
  }
}
