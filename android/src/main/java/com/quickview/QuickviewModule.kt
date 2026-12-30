package com.quickview

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.UiThreadUtil
import com.quickview.viewer.QuickviewActivity
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class QuickviewModule(private val context: ReactApplicationContext) : NativeQuickviewSpec(context),
  ActivityEventListener {
  private val downloads = Executors.newCachedThreadPool()
  // One at a time: decoding many large photos at once can exhaust memory.
  private val background = Executors.newSingleThreadExecutor()
  private val contentFiles = ContentFiles(context)
  private val clipboard = Clipboard(context, contentFiles)
  private val downloader = Downloader(
    LocalFiles.cacheRoot(context), context.cacheDir, downloads, LocalFiles::extensionForMime
  )
  private val filePicker = FilePicker(context, contentFiles)
  /** Set while a picker is open. Main thread only. */
  private var picking: Promise? = null
  /** Set while the user chooses where to save a file. Main thread only. */
  private var saving: Pair<File, Promise>? = null
  @Volatile private var invalidated = false

  init {
    context.addActivityEventListener(this)
  }

  override fun invalidate() {
    invalidated = true
    context.removeActivityEventListener(this)
    downloader.cancelAll()
    downloads.shutdown()
    background.shutdown()
    super.invalidate()
  }

  override fun preview(options: ReadableMap, promise: Promise) =
    withFile(options.getString("uri")!!, promise) { file -> preview(file, options, promise) }

  private fun preview(file: File, options: ReadableMap, promise: Promise) {
    val id = options.getString("id")!!
    if (PreviewSession.current != null) {
      throw QuickviewException(QuickviewException.BUSY, "A preview is already open.")
    }
    val activity = context.currentActivity ?: throw noActivity()

    if (FileTypes.viewerFor(file.extension, Build.VERSION.SDK_INT) != null) {
      val session = PreviewSession(
        id, listOf(previewItem(options, file)), index = 0,
        onShown = { promise.resolve(null) },
        onClosed = { emitClose(id) },
        menu = ViewerMenu(options.getMap("viewerMenu")!!),
        onMenuSelect = { index, item, file -> emitMenuSelect(id, index, item, file) }
      )
      start(session, activity, options.optionalMap("sourceRect"))
      return
    }

    when (options.getString("externalApp")) {
      "never" -> throw QuickviewException(
        QuickviewException.UNSUPPORTED, "${file.name} can't be previewed in the app"
      )
      "open" -> {
        ExternalApps.open(activity, file)
        promise.resolve(null)
      }
      else -> ExternalApps.confirmAndOpen(
        activity, file.name,
        open = { ExternalApps.open(activity, file) },
        onOpened = { promise.resolve(null) },
        onError = { promise.reject(it.code, it.message) }
      )
    }
  }

  override fun openGallery(
    id: String, files: ReadableArray, index: Double, sourceRect: ReadableMap?, thumbnails: Boolean,
    viewerMenu: ReadableMap, promise: Promise
  ) {
    val first = index.toInt()
    val options = List(files.size()) { files.getMap(it)!! }
    withFile(options[first].getString("uri")!!, promise) { file ->
      if (PreviewSession.current != null) {
        throw QuickviewException(QuickviewException.BUSY, "A preview is already open.")
      }
      val activity = context.currentActivity ?: throw noActivity()
      val session = PreviewSession(
        id, options.mapIndexed { position, item -> previewItem(item, file.takeIf { position == first }) }, first,
        onShown = { promise.resolve(null) },
        onClosed = { emitClose(id) },
        menu = ViewerMenu(viewerMenu),
        onMenuSelect = { position, item, chosen -> emitMenuSelect(id, position, item, chosen) },
        showThumbnails = thumbnails,
        onIndexChange = {
          if (!invalidated) {
            emitOnIndexChange(Arguments.createMap().apply {
              putString("id", id)
              putInt("index", it)
            })
          }
        }
      )
      session.grid = GridView.takeOrigin(first, sourceRect)
      options.forEachIndexed { position, item ->
        if (position != first) loadLocal(session, position, item.getString("uri")!!)
      }
      start(session, activity, sourceRect)
    }
  }

  override fun addGalleryFiles(id: String, files: ReadableArray) {
    val options = List(files.size()) { files.getMap(it)!! }
    UiThreadUtil.runOnUiThread {
      val session = PreviewSession.current?.takeIf { it.id == id } ?: return@runOnUiThread
      val first = session.add(options.map { previewItem(it, null) })
      options.forEachIndexed { position, item -> loadLocal(session, first + position, item.getString("uri")!!) }
    }
  }

  /** JavaScript downloads remote files, and passes them to setGalleryFile. */
  private fun loadLocal(session: PreviewSession, position: Int, uri: String) {
    if (uri.startsWith("http", ignoreCase = true)) return
    if (ContentFiles.isContent(uri)) {
      background.execute { setFile(session, position, uri) }
    } else {
      session.setFile(position, runCatching { localFile(uri) }.getOrNull())
    }
  }

  private fun setFile(session: PreviewSession, position: Int, uri: String) {
    // Copying many large files is pointless once the gallery is closed.
    if (session.closed) return
    val file = runCatching { localFile(uri) }.getOrNull()
    UiThreadUtil.runOnUiThread { session.setFile(position, file) }
  }

  override fun setGalleryFile(id: String, index: Double, uri: String?) {
    UiThreadUtil.runOnUiThread {
      PreviewSession.current?.takeIf { it.id == id }
        ?.setFile(index.toInt(), uri?.let { runCatching { LocalFiles.existing(it) }.getOrNull() })
    }
  }

  private fun previewItem(options: ReadableMap, file: File?) = PreviewItem(
    title = options.optionalString("title")?.ifEmpty { null },
    subtitle = options.optionalString("subtitle")?.ifEmpty { null },
    caption = options.optionalString("caption")?.ifEmpty { null },
    file = file,
    image = options.optionalString("image").orEmpty(),
    label = options.optionalString("label").orEmpty()
  )

  private fun start(session: PreviewSession, activity: Activity, sourceRect: ReadableMap?) {
    PreviewSession.current = session
    session.onVisibleChange = AppTimers(context)::keepRunning
    try {
      activity.startActivity(QuickviewActivity.intent(activity, sourceRect))
    } catch (error: RuntimeException) {
      PreviewSession.current = null
      throw error
    }
  }

  private fun emitMenuSelect(id: String, index: Int, item: String, file: File?) {
    if (invalidated) return
    emitOnViewerMenuSelect(Arguments.createMap().apply {
      putString("id", id)
      putInt("index", index)
      putString("item", item)
      putString("uri", file?.let { Uri.fromFile(it).toString() }.orEmpty())
    })
  }

  private fun emitClose(id: String) {
    if (!invalidated) emitOnClose(Arguments.createMap().apply { putString("id", id) })
  }

  override fun openWebPage(options: ReadableMap, promise: Promise) = onMain(promise) {
    val id = options.getString("id")!!
    val page = Uri.parse(options.getString("url")!!)
    val activity = context.currentActivity ?: throw noActivity()
    val browser = WebPages.inAppBrowser(activity)
    val externalApp = options.getString("externalApp")
    when {
      browser != null -> {
        WebPages.openInApp(context, activity, page, browser) { emitClose(id) }
        promise.resolve(null)
      }
      externalApp == "never" -> throw QuickviewException(
        QuickviewException.UNSUPPORTED, "No installed browser can show $page inside the app"
      )
      externalApp == "open" -> {
        WebPages.openInBrowser(activity, page)
        promise.resolve(null)
      }
      else -> ExternalApps.confirmAndOpen(
        activity, page.host ?: page.toString(),
        open = { WebPages.openInBrowser(activity, page) },
        onOpened = { promise.resolve(null) },
        onError = { promise.reject(it.code, it.message) }
      )
    }
  }

  override fun canPreview(uri: String, mimeType: String?, promise: Promise) = inBackground(promise) {
    val extension = mimeType?.let(LocalFiles::extensionForMime) ?: DownloadNames.extensionOf(
      if (ContentFiles.isContent(uri)) contentFiles.nameOf(uri) else Uri.parse(uri).lastPathSegment ?: ""
    )
    promise.resolve(FileTypes.viewerFor(extension, Build.VERSION.SDK_INT) != null)
  }

  override fun download(options: ReadableMap, promise: Promise) {
    val id = options.getString("id")!!
    val headers = options.optionalMap("headers")?.toHashMap().orEmpty()
      .mapNotNull { (name, value) -> (value as? String)?.let { name to it } }.toMap()
    val request = DownloadRequest(
      id = id,
      url = options.getString("url")!!,
      fileName = options.optionalString("fileName")?.ifEmpty { null },
      headers = headers,
      timeout = options.optionalDouble("timeout")?.takeIf { it > 0 },
      maxSize = options.optionalDouble("maxSize")?.takeIf { it > 0 }?.toLong(),
      useCache = options.getBoolean("useCache"),
      skipWebPages = options.getBoolean("skipWebPages")
    )
    downloader.download(
      request,
      onProgress = { bytesWritten, totalBytes ->
        if (!invalidated) {
          emitOnDownloadProgress(Arguments.createMap().apply {
            putString("id", id)
            putDouble("bytesWritten", bytesWritten.toDouble())
            putDouble("totalBytes", totalBytes.toDouble())
          })
        }
      },
      onDone = { result ->
        result.fold({ promise.resolve(Uri.fromFile(it).toString()) }, {
          if ((it as? QuickviewException)?.code == QuickviewException.WEB_PAGE) {
            promise.resolve(null)
          } else {
            reject(promise, it)
          }
        })
      }
    )
  }

  override fun cancelDownload(id: String) = downloader.cancel(id)

  /** Android doesn't say whether the user picked an app, so this is always true. */
  override fun share(uri: String, promise: Promise) = withFile(uri, promise) { file ->
    ExternalApps.share(context.currentActivity ?: throw noActivity(), file)
    promise.resolve(true)
  }

  override fun save(uri: String, promise: Promise) = withFile(uri, promise) { file ->
    if (Build.VERSION.SDK_INT >= 29) {
      inBackground(promise) {
        SaveToDevice.save(context, file)
        promise.resolve(true)
      }
      return@withFile
    }
    if (saving != null) throw QuickviewException(QuickviewException.BUSY, "Another file is being saved.")
    val activity = context.currentActivity ?: throw noActivity()
    try {
      activity.startActivityForResult(SaveToDevice.chooseDestination(file), SaveToDevice.REQUEST_CODE)
    } catch (error: ActivityNotFoundException) {
      throw FilePicker.noPicker(error)
    }
    saving = file to promise
  }

  private fun finishSaving(resultCode: Int, data: Intent?) {
    val (file, promise) = saving ?: return
    saving = null
    val destination = data?.data?.takeIf { resultCode == Activity.RESULT_OK && it.scheme == "content" }
    if (destination == null) return promise.resolve(false)
    inBackground(promise) {
      SaveToDevice.copy(context, file, destination)
      promise.resolve(true)
    }
  }

  override fun copy(uri: String, promise: Promise) = withFile(uri, promise) { file ->
    clipboard.write(file)
    promise.resolve(null)
  }

  override fun askPassword(title: String, message: String, confirm: String, cancel: String, promise: Promise) =
    onMain(promise) {
      val activity = context.currentActivity ?: throw noActivity()
      PasswordPrompt.show(activity, title, message, confirm, cancel) { promise.resolve(it) }
    }

  override fun unzip(uri: String, password: String?, promise: Promise) = downloads.execute {
    runCatching {
      val files = Arguments.createArray()
      ZipFolder.list(ZipFolder(LocalFiles.cacheRoot(context)).unpack(localFile(uri), password)).forEach { (path, file) ->
        files.pushMap(Arguments.createMap().apply {
          putString("uri", Uri.fromFile(file).toString())
          putString("path", path)
          putDouble("size", file.length().toDouble())
        })
      }
      promise.resolve(files)
    }.onFailure { reject(promise, it) }
  }

  override fun showToast(message: String) {
    UiThreadUtil.runOnUiThread {
      if (!invalidated && message.isNotEmpty()) Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
  }

  override fun clearCache(promise: Promise) = inBackground(promise) {
    val root = LocalFiles.cacheRoot(context)
    if (root.exists() && !root.deleteRecursively()) {
      throw QuickviewException(QuickviewException.IO, "Some files could not be deleted.")
    }
    promise.resolve(null)
  }

  override fun getCacheSize(promise: Promise) = inBackground(promise) {
    val files = LocalFiles.cacheRoot(context).walk().filter { it.isFile }
    promise.resolve(files.sumOf { it.length() }.toDouble())
  }

  override fun hasClipboardContent(onlyNew: Boolean, promise: Promise) = onMain(promise) {
    promise.resolve(if (onlyNew) clipboard.hasNewContent() else clipboard.hasContent())
  }

  override fun readClipboard(promise: Promise) = inBackground(promise) {
    promise.resolve(clipboard.read())
  }

  override fun pick(media: Boolean, multiple: Boolean, mimeTypes: ReadableArray, promise: Promise) =
    onMain(promise) {
      if (picking != null) throw QuickviewException(QuickviewException.BUSY, "A picker is already open.")
      val activity = context.currentActivity ?: throw noActivity()
      val types = List(mimeTypes.size()) { mimeTypes.getString(it)!! }
      try {
        activity.startActivityForResult(filePicker.intent(media, multiple, types), FilePicker.REQUEST_CODE)
      } catch (error: ActivityNotFoundException) {
        throw FilePicker.noPicker(error)
      }
      picking = promise
    }

  override fun onActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?) {
    if (requestCode == SaveToDevice.REQUEST_CODE) return finishSaving(resultCode, data)
    if (requestCode != FilePicker.REQUEST_CODE) return
    val promise = picking ?: return
    picking = null
    val uris = filePicker.uris(resultCode, data)
    downloads.execute {
      runCatching { filePicker.keep(uris) }.fold({ files ->
        val result = Arguments.createArray()
        files.forEach { picked ->
          result.pushMap(Arguments.createMap().apply {
            putString("uri", Uri.fromFile(picked.file).toString())
            putString("name", picked.file.name)
            putDouble("size", picked.file.length().toDouble())
            putString("mimeType", picked.mimeType)
          })
        }
        promise.resolve(result)
      }, { reject(promise, it) })
    }
  }

  override fun onNewIntent(intent: Intent) = Unit

  override fun getThumbnail(uri: String, width: Double, height: Double, promise: Promise) =
    inBackground(promise) {
      val density = context.resources.displayMetrics.density
      val cache = LocalFiles.cacheRoot(context)
      val maxWidth = (width * density).roundToInt().coerceIn(1, 2048)
      val maxHeight = (height * density).roundToInt().coerceIn(1, 2048)
      val isRemote = Uri.parse(uri).scheme?.lowercase() in setOf("http", "https")
      val thumbnail: File =
        if (isRemote) Thumbnails.createForRemoteVideo(uri, cache, maxWidth, maxHeight)
        else Thumbnails.create(localFile(uri), cache, maxWidth, maxHeight)
      promise.resolve(Uri.fromFile(thumbnail).toString())
    }

  /** May copy the file, so call off the main thread for content:// URIs. */
  private fun localFile(uri: String): File =
    if (ContentFiles.isContent(uri)) contentFiles.localCopy(uri) else LocalFiles.existing(uri)

  /** Runs `work` on the main thread, once there is a file on disk. */
  private fun withFile(uri: String, promise: Promise, work: (File) -> Unit) {
    if (!ContentFiles.isContent(uri)) return onMain(promise) { work(localFile(uri)) }
    downloads.execute {
      runCatching { localFile(uri) }
        .onSuccess { file -> onMain(promise) { work(file) } }
        .onFailure { reject(promise, it) }
    }
  }

  private fun onMain(promise: Promise, work: () -> Unit) {
    UiThreadUtil.runOnUiThread { runCatching(work).onFailure { reject(promise, it) } }
  }

  private fun inBackground(promise: Promise, work: () -> Unit) = background.execute {
    runCatching(work).onFailure { reject(promise, it) }
  }

  private fun reject(promise: Promise, error: Throwable) {
    val code = (error as? QuickviewException)?.code ?: QuickviewException.IO
    promise.reject(code, error.message ?: error.javaClass.simpleName, error)
  }

  private fun noActivity() = QuickviewException(
    QuickviewException.NO_ACTIVITY, "There is no screen to present from right now."
  )

  private fun ReadableMap.optionalString(key: String) =
    if (hasKey(key) && !isNull(key)) getString(key) else null

  private fun ReadableMap.optionalDouble(key: String) =
    if (hasKey(key) && !isNull(key)) getDouble(key) else null

  private fun ReadableMap.optionalMap(key: String) =
    if (hasKey(key) && !isNull(key)) getMap(key) else null

  companion object {
    const val NAME = NativeQuickviewSpec.NAME
  }
}
