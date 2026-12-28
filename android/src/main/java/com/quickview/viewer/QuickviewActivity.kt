package com.quickview.viewer

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Animatable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.text.format.Formatter
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.facebook.react.bridge.ReadableMap
import com.quickview.ExternalApps
import com.quickview.FileTypes
import com.quickview.Images
import com.quickview.LocalFiles
import com.quickview.PreviewSession
import com.quickview.QuickviewException
import com.quickview.R
import com.quickview.SaveToDevice
import com.quickview.ViewerKind
import java.io.File
import java.util.concurrent.Executors

class QuickviewActivity : AppCompatActivity() {
  private val worker = Executors.newSingleThreadExecutor()
  private lateinit var file: File
  private lateinit var frame: TransitionFrame
  private lateinit var topBar: LinearLayout
  private lateinit var bottomBar: LinearLayout
  private lateinit var pageLabel: TextView
  private var pdf: PdfView? = null
  private var media: MediaView? = null
  private var svg: SvgView? = null

  // Only used before Android 10, where saving directly would need a permission.
  private val pickDestination = registerForActivityResult(
    object : ActivityResultContracts.CreateDocument("*/*") {
      override fun createIntent(context: Context, input: String) =
        super.createIntent(context, input).setType(LocalFiles.mimeType(file))
    }
  ) { destination ->
    if (destination != null) {
      save { SaveToDevice.copy(this, file, destination); destination.lastPathSegment ?: file.name }
    }
  }
  private var padContent: (top: Int, bottom: Int) -> Unit = { _, _ -> }
  private var chromeVisible = true

  private var background = 0
  private var ink = 0
  private var muted = 0

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    file = File(intent.getStringExtra(PATH)!!)
    // The system may bring this screen back after the file was cleared.
    val kind = FileTypes.viewerFor(file.extension, Build.VERSION.SDK_INT)
    if (kind == null || !file.isFile) {
      finish()
      return
    }
    chooseColors(kind)

    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    val darkContent = ColorUtils.calculateLuminance(background) > 0.5
    WindowCompat.getInsetsController(window, window.decorView).apply {
      isAppearanceLightStatusBars = darkContent
      isAppearanceLightNavigationBars = darkContent
    }

    frame = TransitionFrame(this)
    frame.card.setBackgroundColor(background)
    frame.onClosing = {
      // Don't let the sound run on during the closing animation.
      media?.pause()
      PreviewSession.current?.onClosed?.invoke()
      PreviewSession.current = null
    }
    frame.onClosed = {
      finish()
      @Suppress("DEPRECATION")
      overridePendingTransition(0, 0)
    }
    intent.getFloatArrayExtra(SOURCE)?.let {
      frame.source = RectF(it[0], it[1], it[0] + it[2], it[1] + it[3])
      frame.sourceRadius = it[4]
    }

    frame.card.addView(createContent(kind), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    createTopBar()
    createBottomBar()
    setContentView(frame)
    applyInsets()
    handleBack()

    frame.open(animated = savedInstanceState == null)
    PreviewSession.current?.onShown?.invoke()
  }

  override fun onPause() {
    super.onPause()
    media?.pause()
  }

  override fun onDestroy() {
    super.onDestroy()
    worker.shutdownNow()
    pdf?.release()
    media?.release()
    svg?.destroy()
    // Covers closing in ways that skip the animation, like swiping the app away.
    if (isFinishing) {
      PreviewSession.current?.onClosed?.invoke()
      PreviewSession.current = null
    }
  }

  private fun chooseColors(kind: ViewerKind) {
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
      Configuration.UI_MODE_NIGHT_YES
    val onBlack = kind == ViewerKind.IMAGE || kind == ViewerKind.MEDIA
    // Many SVGs are black drawings without a background.
    val onWhite = kind == ViewerKind.SVG
    val dark = (night || onBlack) && !onWhite
    background = when {
      onBlack -> Color.BLACK
      onWhite -> Color.WHITE
      night -> Color.parseColor("#11161B")
      kind == ViewerKind.PDF -> Color.parseColor("#E4E8EC")
      else -> Color.WHITE
    }
    ink = Color.parseColor(if (dark) "#F1F5F8" else "#14202B")
    muted = Color.parseColor(if (dark) "#A9B5C0" else "#5A6875")
  }

  // region Content

  private fun createContent(kind: ViewerKind): View = when (kind) {
    ViewerKind.IMAGE -> createImage()
    ViewerKind.PDF -> createPdf()
    ViewerKind.TEXT -> createText()
    ViewerKind.MEDIA -> createMedia()
    ViewerKind.SVG -> createSvg()
  }

  private fun createImage(): View {
    val image = ZoomImageView(this, onTap = ::toggleChrome)
    image.contentDescription = displayTitle()
    frame.canDrag = { !image.isZoomed }
    val maxSide = resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) } * 2
    load({ Images.drawable(resources, file, minOf(maxSide, 4096)) }) {
      image.setImageDrawable(it)
      (it as? Animatable)?.start()
    }
    return image
  }

  private fun createPdf(): View {
    val view = PdfView(
      this,
      onPage = { page, count ->
        pageLabel.text = getString(R.string.quickview_page, page, count)
        pageLabel.isVisible = count > 1
      },
      onError = {
        showError(if (it is SecurityException) R.string.quickview_password else R.string.quickview_failed)
      }
    )
    pdf = view
    frame.canDrag = { !view.isZoomed && !view.canScrollVertically(-1) }
    padContent = { top, bottom -> view.setPadding(0, top, 0, bottom) }
    view.load(file)
    return view
  }

  private fun createMedia(): View {
    val view = MediaView(
      this, file, ink, onTap = ::toggleChrome,
      // Android 8.0 crashes when a see-through screen asks to be rotated.
      onRotate = if (Build.VERSION.SDK_INT == 26) null else ::rotate,
      onError = { showError(R.string.quickview_failed) }
    )
    media = view
    frame.canDrag = { !view.isZoomed }
    return view
  }

  private fun rotate() {
    val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    requestedOrientation = if (landscape) {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    } else {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
  }

  private fun createSvg(): View {
    val view = try {
      SvgView(this, onTap = ::toggleChrome)
    } catch (error: RuntimeException) {
      // The web engine can be missing, or in the middle of an update.
      return FrameLayout(this).also { it.post { showError(R.string.quickview_failed) } }
    }
    svg = view
    view.contentDescription = displayTitle()
    frame.canDrag = { !view.isZoomed }
    load({ Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }, view::show)
    return view
  }

  private fun createText(): View {
    val text = TextView(this).apply {
      setTextColor(ink)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
      typeface = Typeface.MONOSPACE
      setLineSpacing(0f, 1.25f)
      setTextIsSelectable(true)
    }
    val scroll = NestedScrollView(this).apply {
      clipToPadding = false
      addView(text, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
    frame.canDrag = { !scroll.canScrollVertically(-1) && !text.hasSelection() }
    padContent = { top, bottom -> scroll.setPadding(dp(20), top + dp(8), dp(20), bottom + dp(16)) }
    load({ TextReader.read(file) }) {
      text.text = it.content
      if (it.truncated) {
        val limit = Formatter.formatShortFileSize(this, TextReader.LIMIT.toLong())
        text.append("\n\n" + getString(R.string.quickview_truncated, limit))
      }
    }
    return scroll
  }

  private fun <T> load(work: () -> T, show: (T) -> Unit) = worker.execute {
    // OutOfMemoryError is an Error, and can happen with a huge image.
    val result = try {
      Result.success(work())
    } catch (error: Exception) {
      Result.failure(error)
    } catch (error: OutOfMemoryError) {
      Result.failure(error)
    }
    runOnUiThread {
      if (!isDestroyed) result.fold(show) { showError(R.string.quickview_failed) }
    }
  }

  private fun showError(message: Int) {
    val label = TextView(this).apply {
      setText(message)
      setTextColor(ink)
      setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
      gravity = Gravity.CENTER
      setPadding(dp(40), 0, dp(40), 0)
    }
    frame.card.addView(label, 1, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
  }

  // endregion

  // region Bars

  private fun displayTitle() = intent.getStringExtra(TITLE) ?: file.name

  private fun createTopBar() {
    val title = label(displayTitle(), 16f, ink).apply {
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      ViewCompat.setAccessibilityHeading(this, true)
    }
    val subtitle = label(
      intent.getStringExtra(SUBTITLE) ?: Formatter.formatShortFileSize(this, file.length()), 13f, muted
    )
    val titles = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER_VERTICAL
      addView(title)
      addView(subtitle)
    }
    topBar = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      setBackground(fade(GradientDrawable.Orientation.TOP_BOTTOM))
      addView(button(R.drawable.quickview_ic_close, R.string.quickview_close) { frame.close() })
      addView(titles, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
        marginStart = dp(12)
        marginEnd = dp(12)
      })
      addView(button(R.drawable.quickview_ic_save, R.string.quickview_save) {
        if (Build.VERSION.SDK_INT >= 29) {
          save { SaveToDevice.save(this@QuickviewActivity, file) }
        } else {
          pickDestination.launch(file.name)
        }
      }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8) })
      addView(button(R.drawable.quickview_ic_share, R.string.quickview_share) {
        try {
          ExternalApps.share(this@QuickviewActivity, file)
        } catch (error: QuickviewException) {
          Toast.makeText(this@QuickviewActivity, error.message, Toast.LENGTH_LONG).show()
        }
      })
    }
    frame.card.addView(topBar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
  }

  /** `work` returns where the file went. */
  private fun save(work: () -> String) = worker.execute {
    val result = runCatching(work)
    runOnUiThread {
      val message = result.fold(
        { getString(R.string.quickview_saved, it) }, { getString(R.string.quickview_save_failed) }
      )
      Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
    }
  }

  private fun createBottomBar() {
    pageLabel = label("", 13f, ink).apply {
      isVisible = false
      setPadding(dp(14), dp(7), dp(14), dp(7))
      background = GradientDrawable().apply {
        cornerRadius = dp(16).toFloat()
        setColor(ColorUtils.setAlphaComponent(this@QuickviewActivity.background, 235))
      }
      elevation = dp(2).toFloat()
    }
    val caption = label(intent.getStringExtra(CAPTION) ?: "", 15f, ink).apply {
      isVisible = text.isNotEmpty()
      maxLines = 5
      gravity = Gravity.CENTER
    }
    bottomBar = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER_HORIZONTAL
      clipToPadding = false
      if (caption.isVisible || media != null) setBackground(fade(GradientDrawable.Orientation.BOTTOM_TOP))
      addView(pageLabel, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
      media?.let { addView(it.controls, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
      addView(caption, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
    }
    frame.card.addView(bottomBar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
  }

  private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
    text = value
    setTextColor(color)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
    maxLines = 1
    ellipsize = TextUtils.TruncateAt.END
  }

  private fun button(icon: Int, description: Int, onClick: () -> Unit) = ImageButton(this).apply {
    setImageResource(icon)
    imageTintList = ColorStateList.valueOf(ink)
    contentDescription = getString(description)
    val circle = GradientDrawable().apply {
      shape = GradientDrawable.OVAL
      setColor(ColorUtils.setAlphaComponent(ink, 26))
    }
    background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 50)), circle, null)
    layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    setOnClickListener { onClick() }
  }

  private fun fade(direction: GradientDrawable.Orientation) = GradientDrawable(
    direction,
    intArrayOf(
      ColorUtils.setAlphaComponent(background, 245),
      ColorUtils.setAlphaComponent(background, 215),
      ColorUtils.setAlphaComponent(background, 0)
    )
  )

  private fun toggleChrome() {
    chromeVisible = !chromeVisible
    for ((bar, direction) in listOf(topBar to -1, bottomBar to 1)) {
      if (chromeVisible) bar.isVisible = true
      bar.animate()
        .alpha(if (chromeVisible) 1f else 0f)
        .translationY(if (chromeVisible) 0f else direction * dp(16).toFloat())
        .setDuration(220)
        .withEndAction { bar.isVisible = chromeVisible }
        .start()
    }
  }

  // endregion

  private fun applyInsets() {
    ViewCompat.setOnApplyWindowInsetsListener(frame) { _, insets ->
      val safe = insets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      topBar.setPadding(dp(16) + safe.left, safe.top + dp(8), dp(16) + safe.right, dp(20))
      bottomBar.setPadding(dp(20) + safe.left, dp(28), dp(20) + safe.right, safe.bottom + dp(16))
      padContent(safe.top + dp(76), safe.bottom)
      insets
    }
  }

  private fun handleBack() {
    onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
      override fun handleOnBackProgressed(backEvent: BackEventCompat) = frame.backProgress(
        backEvent.progress, fromLeft = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT
      )

      override fun handleOnBackCancelled() = frame.cancelDrag()

      override fun handleOnBackPressed() = frame.close()
    })
  }

  private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

  companion object {
    private const val PATH = "path"
    private const val TITLE = "title"
    private const val SUBTITLE = "subtitle"
    private const val CAPTION = "caption"
    private const val SOURCE = "source"

    fun intent(context: Context, file: File, options: ReadableMap): Intent {
      val density = context.resources.displayMetrics.density
      return Intent(context, QuickviewActivity::class.java).apply {
        putExtra(PATH, file.path)
        for (key in listOf(TITLE, SUBTITLE, CAPTION)) {
          if (options.hasKey(key)) options.getString(key)?.ifEmpty { null }?.let { putExtra(key, it) }
        }
        val rect = if (options.hasKey("sourceRect")) options.getMap("sourceRect") else null
        if (rect != null && rect.getDouble("width") > 0 && rect.getDouble("height") > 0) {
          val radius = if (rect.hasKey("borderRadius")) rect.getDouble("borderRadius") else 0.0
          val values = listOf(
            rect.getDouble("x"), rect.getDouble("y"), rect.getDouble("width"), rect.getDouble("height"), radius
          )
          putExtra(SOURCE, FloatArray(5) { (values[it] * density).toFloat() })
        }
      }
    }
  }
}
