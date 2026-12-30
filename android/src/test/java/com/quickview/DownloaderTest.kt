package com.quickview

import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloaderTest {
  @get:Rule val folder = TemporaryFolder()

  private val executor = Executors.newCachedThreadPool()
  private val tokens = mutableListOf<Pair<String, String?>>()
  private val server = MockWebServer()
  private lateinit var cache: File
  private lateinit var temporary: File
  private lateinit var downloader: Downloader

  @Before fun start() {
    cache = folder.newFolder("cache")
    temporary = folder.newFolder("tmp")
    downloader = Downloader(cache, temporary, executor) { if (it == "application/pdf") "pdf" else null }
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.path!!
        synchronized(tokens) { tokens += path to request.getHeader("X-Token") }
        return when (path) {
          // Same server, but localhost and 127.0.0.1 are different hosts.
          "/redirect" -> MockResponse().setResponseCode(302)
            .setHeader("Location", "http://localhost:${server.port}/a.pdf")
          "/missing" -> MockResponse().setResponseCode(404)
          "/", "/missing.html" -> MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
            .setResponseCode(if (path == "/") 200 else 404).setBody("<p>hi</p>")
          "/blocked", "/blocked.pdf" -> MockResponse().setHeader("Content-Type", "text/html")
            .setResponseCode(403).setBody("<p>no</p>")
          "/export" -> MockResponse().setHeader("Content-Type", "text/html")
            .setHeader("Content-Disposition", "attachment; filename=\"a.html\"").setBody("<p>hi</p>")
          "/slow" -> MockResponse().setBody("x".repeat(1_000_000))
            .throttleBody(10_000, 50, TimeUnit.MILLISECONDS)
          else -> MockResponse().setHeader("Content-Type", "application/pdf").setBody("hello")
        }
      }
    }
    server.start()
  }

  @After fun stop() {
    server.shutdown()
    executor.shutdownNow()
  }

  private fun url(path: String) = "http://127.0.0.1:${server.port}$path"

  private fun get(request: DownloadRequest, onProgress: (Long, Long) -> Unit = { _, _ -> }): Result<File> {
    val done = CompletableFuture<Result<File>>()
    downloader.download(request, onProgress) { done.complete(it) }
    return done.get(10, TimeUnit.SECONDS)
  }

  private fun codeOf(result: Result<File>) = (result.exceptionOrNull() as? QuickviewException)?.code

  @Test fun tellsWebPagesApartFromFiles() {
    fun open(path: String, name: String? = null) =
      get(DownloadRequest("w", url(path), fileName = name, skipWebPages = true))

    // Saved by download() first, which must not hide the page from open().
    assertTrue(get(DownloadRequest("w", url("/"))).isSuccess)
    assertEquals(QuickviewException.WEB_PAGE, codeOf(open("/")))
    assertEquals(QuickviewException.WEB_PAGE, codeOf(open("/blocked")))
    assertEquals(QuickviewException.HTTP, codeOf(open("/blocked.pdf")))
    assertEquals(QuickviewException.HTTP, codeOf(open("/missing.html")))
    assertEquals("a.html", open("/export").getOrThrow().name)
    assertEquals("page.html", open("/", "page.html").getOrThrow().name)
    assertEquals("report.pdf", open("/report").getOrThrow().name)
  }

  @Test fun savesTheFileAndNamesItFromTheMimeType() {
    val progress = mutableListOf<Pair<Long, Long>>()
    val file = get(DownloadRequest("1", url("/report"))) { a, b -> progress += a to b }.getOrThrow()
    assertEquals("report.pdf", file.name)
    assertEquals("hello", file.readText())
    assertEquals(5L to 5L, progress.last())
    assertEquals(0, temporary.list()!!.size)
  }

  @Test fun reusesTheCacheOnlyWhenAsked() {
    get(DownloadRequest("1", url("/a.pdf")))
    get(DownloadRequest("2", url("/a.pdf")))
    assertEquals(1, tokens.size)
    get(DownloadRequest("3", url("/a.pdf"), useCache = false))
    assertEquals(2, tokens.size)
  }

  @Test fun neverSharesTheCacheBetweenCredentials() {
    get(DownloadRequest("1", url("/a.pdf"), headers = mapOf("X-Token" to "asha")))
    get(DownloadRequest("2", url("/a.pdf"), headers = mapOf("X-Token" to "ravi")))
    assertEquals(listOf("asha", "ravi"), tokens.map { it.second })
  }

  @Test fun keepsHeadersAwayFromOtherHosts() {
    get(DownloadRequest("1", url("/redirect"), headers = mapOf("X-Token" to "secret"))).getOrThrow()
    assertEquals("/redirect" to "secret", tokens[0])
    assertEquals("/a.pdf", tokens[1].first)
    assertNull(tokens[1].second)
  }

  @Test fun reportsErrors() {
    assertEquals("E_HTTP", codeOf(get(DownloadRequest("1", url("/missing")))))
    assertEquals("E_INVALID_URI", codeOf(get(DownloadRequest("2", "nonsense"))))
    assertEquals("E_TOO_LARGE", codeOf(get(DownloadRequest("3", url("/slow"), maxSize = 1000))))
    assertEquals("E_NETWORK", codeOf(get(DownloadRequest("4", "http://127.0.0.1:1/x"))))
    assertEquals(0, cache.list()!!.size)
  }

  @Test fun cancelsAndLeavesNothingBehind() {
    val started = CountDownLatch(1)
    val done = CompletableFuture<Result<File>>()
    downloader.download(DownloadRequest("1", url("/slow")), { _, _ -> started.countDown() }) {
      done.complete(it)
    }
    assertTrue(started.await(5, TimeUnit.SECONDS))
    downloader.cancel("1")
    assertEquals("E_CANCELLED", codeOf(done.get(5, TimeUnit.SECONDS)))
    assertEquals(0, temporary.list()!!.size)
    assertEquals(0, cache.list()!!.size)
  }

  @Test fun choosesSafeNames() {
    fun name(requested: String? = null, header: String? = null, url: String? = null) =
      DownloadNames.choose(requested, header, url, null)
    assertEquals("evil.txt", name(requested = "../../evil.txt"))
    assertEquals("a b.pdf", name(header = "attachment; filename=\"a b.pdf\""))
    assertEquals("é.pdf", name(header = "attachment; filename=\"x.pdf\"; filename*=UTF-8''%C3%A9.pdf"))
    assertEquals("Chat photo.jpg", name(requested = "Chat photo", url = "123.jpg"))
    assertEquals("file", name(requested = ".."))
  }

  @Test fun picksViewers() {
    assertEquals(ViewerKind.IMAGE, FileTypes.viewerFor("JPG", 24))
    assertNull(FileTypes.viewerFor("heic", 27))
    assertEquals(ViewerKind.IMAGE, FileTypes.viewerFor("heic", 28))
    assertEquals(ViewerKind.MEDIA, FileTypes.viewerFor("mp4", 24))
    assertEquals(ViewerKind.SVG, FileTypes.viewerFor("svg", 24))
    assertEquals(ViewerKind.DOC, FileTypes.viewerFor("docx", 36))
    assertNull(FileTypes.viewerFor("doc", 36))
    assertFalse(FileTypes.viewerFor("rtf", 36) == ViewerKind.TEXT)
  }
}
