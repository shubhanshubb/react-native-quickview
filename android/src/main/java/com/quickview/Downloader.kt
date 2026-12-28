package com.quickview

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class DownloadRequest(
  val id: String,
  val url: String,
  val fileName: String? = null,
  val headers: Map<String, String> = emptyMap(),
  /** Seconds without receiving data. */
  val timeout: Double? = null,
  /** Bytes. */
  val maxSize: Long? = null,
  val useCache: Boolean = true,
  /** Fail with WEB_PAGE instead of saving a web page. */
  val skipWebPages: Boolean = false
)

/**
 * Free of Android classes so it can be tested on the JVM.
 *
 * @param cacheDir each download gets its own folder here, named after a hash of the request
 */
class Downloader(
  private val cacheDir: File,
  private val temporaryDir: File,
  private val executor: ExecutorService,
  private val extensionForMime: (String) -> String?
) {
  private class Job {
    @Volatile var cancelled = false
    @Volatile var call: Call? = null
  }

  private val client = OkHttpClient()
  private val jobs = ConcurrentHashMap<String, Job>()

  /** The total is -1 when the server does not report a size. */
  fun download(
    request: DownloadRequest,
    onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit,
    onDone: (Result<File>) -> Unit
  ) {
    val job = Job()
    // Registered before returning, so a cancel right after always finds it.
    jobs[request.id] = job
    executor.execute {
      val result = runCatching { run(request, job, onProgress) }
      jobs.remove(request.id)
      onDone(result)
    }
  }

  fun cancel(id: String) {
    jobs[id]?.let {
      it.cancelled = true
      it.call?.cancel()
    }
  }

  fun cancelAll() = jobs.keys.toList().forEach(::cancel)

  private fun run(request: DownloadRequest, job: Job, onProgress: (Long, Long) -> Unit): File {
    val url = request.url.toHttpUrlOrNull()
      ?: throw QuickviewException(QuickviewException.INVALID_URI, "Not a valid URL: ${request.url}")
    val directory = File(cacheDir, cacheKey(request))
    if (request.useCache) {
      directory.listFiles()?.firstOrNull()?.let { return it }
      if (!request.skipWebPages) pageDirectory(directory).listFiles()?.firstOrNull()?.let { return it }
    }

    val call = clientFor(request, url).newCall(buildRequest(request, url))
    job.call = call
    if (job.cancelled) throw cancelled()

    try {
      call.execute().use { response -> return save(request, response, directory, job, onProgress) }
    } catch (error: IOException) {
      if (job.cancelled) throw cancelled()
      throw QuickviewException(
        QuickviewException.NETWORK, error.message ?: "The download failed."
      )
    }
  }

  private fun buildRequest(request: DownloadRequest, url: HttpUrl): Request =
    try {
      Request.Builder().url(url).apply {
        request.headers.forEach { (name, value) -> header(name, value) }
      }.build()
    } catch (error: IllegalArgumentException) {
      throw QuickviewException(QuickviewException.INVALID_URI, "Invalid header: ${error.message}")
    }

  private fun clientFor(request: DownloadRequest, origin: HttpUrl): OkHttpClient =
    client.newBuilder()
      .readTimeout(((request.timeout ?: 60.0) * 1000).toLong(), TimeUnit.MILLISECONDS)
      // Runs for every hop. OkHttp only drops Authorization when a redirect
      // leaves the host, so drop all of the caller's headers ourselves.
      .addNetworkInterceptor { chain ->
        val hop = chain.request()
        val sameOrigin = hop.url.scheme == origin.scheme &&
          hop.url.host == origin.host && hop.url.port == origin.port
        if (sameOrigin) {
          chain.proceed(hop)
        } else {
          val builder = hop.newBuilder()
          request.headers.keys.forEach(builder::removeHeader)
          chain.proceed(builder.build())
        }
      }
      .build()

  private fun save(
    request: DownloadRequest,
    response: Response,
    directory: File,
    job: Job,
    onProgress: (Long, Long) -> Unit
  ): File {
    val type = response.body?.contentType()?.let { "${it.type}/${it.subtype}" }
    val urlSegment = request.url.toHttpUrlOrNull()?.pathSegments?.lastOrNull()
    val disposition = response.header("Content-Disposition")
    val isPage = WebPage.isPage(request.fileName, urlSegment ?: "", response.code, type, disposition)
    if (request.skipWebPages && isPage) {
      throw QuickviewException(QuickviewException.WEB_PAGE, "The link is a web page.")
    }
    if (!response.isSuccessful) {
      throw QuickviewException(
        QuickviewException.HTTP, "The server responded with status ${response.code}."
      )
    }
    val body = response.body
      ?: throw QuickviewException(QuickviewException.NETWORK, "The server sent no data.")
    val total = body.contentLength()
    checkSize(request, total)

    val temporary = File(temporaryDir, "quickview-${UUID.randomUUID()}.tmp")
    try {
      val output = onDisk { temporary.outputStream() }
      output.use {
        val input = body.byteStream()
        val buffer = ByteArray(64 * 1024)
        var written = 0L
        var lastProgress = 0L
        while (true) {
          val count = input.read(buffer)
          if (count < 0) break
          onDisk { output.write(buffer, 0, count) }
          written += count
          checkSize(request, written)
          // Limit how often we cross into JS, but always report the last chunk.
          val now = System.nanoTime()
          if (now - lastProgress >= 100_000_000 || written == total) {
            lastProgress = now
            onProgress(written, total)
          }
        }
      }
      if (job.cancelled) throw cancelled()

      val name = DownloadNames.choose(
        request.fileName,
        disposition,
        urlSegment,
        type?.let(extensionForMime)
      )
      val folder = if (isPage) pageDirectory(directory) else directory
      folder.deleteRecursively()
      val destination = File(folder, name)
      if (!folder.mkdirs() || !temporary.renameTo(destination)) {
        throw QuickviewException(QuickviewException.IO, "Could not save the file.")
      }
      return destination
    } finally {
      temporary.delete()
    }
  }

  /** Kept apart, so open() never mistakes a page saved by download() for a file. */
  private fun pageDirectory(directory: File) = File("${directory.path}-page")

  private fun checkSize(request: DownloadRequest, size: Long) {
    if (request.maxSize != null && size > request.maxSize) {
      throw QuickviewException(
        QuickviewException.TOO_LARGE, "The file is larger than the ${request.maxSize} byte limit."
      )
    }
  }

  /** Tells a full disk apart from a lost connection. Both are IOExceptions. */
  private inline fun <T> onDisk(block: () -> T): T =
    try {
      block()
    } catch (error: IOException) {
      throw QuickviewException(QuickviewException.IO, error.message ?: "Could not save the file.")
    }

  private fun cancelled() =
    QuickviewException(QuickviewException.CANCELLED, "The download was cancelled.")

  companion object {
    fun cacheKey(request: DownloadRequest): String {
      // Headers are part of the key so that a file fetched with one user's
      // credentials is never served to a request made with another's.
      val parts = mutableListOf(request.url, request.fileName ?: "")
      request.headers.toSortedMap().forEach { (name, value) -> parts += listOf(name, value) }
      // The lengths keep different requests from joining into the same string.
      return sha256(parts.joinToString("") { "${it.length}:$it" })
    }

    fun sha256(text: String): String =
      MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
  }
}
