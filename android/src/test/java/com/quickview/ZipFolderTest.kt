package com.quickview

import java.io.File
import java.util.Base64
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

  @Test fun opensLockedFilesWithTheRightPassword() {
    listOf(ZIP_CRYPTO, AES).forEach { data ->
      val file = folder.newFile().apply { writeBytes(Base64.getDecoder().decode(data)) }
      listOf(null, "", "wrong").forEach { password ->
        val error = assertThrows(QuickviewException::class.java) { ZipFolder(cache).unpack(file, password) }
        assertEquals(QuickviewException.PASSWORD, error.code)
      }
      val files = ZipFolder.list(ZipFolder(cache).unpack(file, "quickview"))
      assertEquals(listOf("notes/hello.txt"), files.map { it.first })
      assertEquals("Secret note\n", files[0].second.readText())
    }
  }

  @Test fun noticesChangesInLockedFiles() {
    val bytes = Base64.getDecoder().decode(AES)
    // Inside the encrypted text.
    bytes[110] = (bytes[110] + 1).toByte()
    val error = assertThrows(QuickviewException::class.java) {
      ZipFolder(cache).unpack(folder.newFile().apply { writeBytes(bytes) }, "quickview")
    }
    assertEquals(QuickviewException.IO, error.code)
  }

  private companion object {
    // Both hold notes/hello.txt. The password is "quickview".
    const val ZIP_CRYPTO = "UEsDBAoACQAAAEg8nl0R51acGAAAAAwAAAAPABwAbm90ZXMvaGVsbG8udHh0VVQJAAOfZjRrn2Y0a3V4CwABBPUBAAAEAAAAAB7l1W/lY9N0jRdAf48UBjJavYnLhYCgxFBLBwgR51acGAAAAAwAAABQSwECHgMKAAkAAABIPJ5dEedWnBgAAAAMAAAADwAYAAAAAAABAAAApIEAAAAAbm90ZXMvaGVsbG8udHh0VVQFAAOfZjRrdXgLAAEE9QEAAAQAAAAAUEsFBgAAAAABAAEAVQAAAHEAAAAAAA=="
    const val AES = "UEsDBBQACQBjAEc8nl0AAAAAAAAAAAAAAAAPACsAbm90ZXMvaGVsbG8udHh0dXgLAAEE9QEAAAQAAAAAAZkHAAIAQUUDCABVVA0AB59mNGufZjRrn2Y0a6lFWXhip5KrPQJW1Ht/XM6JIya+u+Wb0enoojmbgXuas5V4a552LgOagFBLBwgAAAAAKgAAAAwAAABQSwECFAMUAAkAYwBHPJ5dAAAAACoAAAAMAAAADwAjAAAAAAAAAAAApIEAAAAAbm90ZXMvaGVsbG8udHh0dXgLAAEE9QEAAAQAAAAAAZkHAAIAQUUDCABVVAUAAZ9mNGtQSwUGAAAAAAEAAQBgAAAAkgAAAAAA"
  }
}
