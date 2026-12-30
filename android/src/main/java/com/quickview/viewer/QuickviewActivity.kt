package com.quickview.viewer

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.text.format.Formatter
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.facebook.react.bridge.ReadableMap
import com.quickview.ExternalApps
import com.quickview.FileMenu
import com.quickview.FileMenuEntry
import com.quickview.FileTypes
import com.quickview.LocalFiles
import com.quickview.PasswordPrompt
import com.quickview.PreviewSession
import com.quickview.QuickviewException
import com.quickview.R
import com.quickview.SaveToDevice
import com.quickview.ViewerKind
import java.io.File
import java.util.concurrent.Executors

class QuickviewActivity : AppCompatActivity() {
  private val worker = Executors.newSingleThreadExecutor()
  private lateinit var session: PreviewSession
  private lateinit var frame: TransitionFrame
  private lateinit var pager: GalleryPager
  private lateinit var topBar: LinearLayout
  private lateinit var bottomBar: LinearLayout
  private lateinit var pageLabel: TextView
  private var strip: ThumbnailStrip? = null
  private var palette = ViewerColors(0, 0, 0)
  private var safeArea = Insets.NONE
  private var chromeVisible = true
  /** The file that the user chose to open may play by itself. */
  private var autoPlay = true

  // Only used before Android 10, where saving directly would need a permission.
  private var fileToSave: File? = null
  private val pickDestination = registerForActivityResult(
    object : ActivityResultContracts.CreateDocument("*/*") {
      override fun createIntent(context: Context, input: String) =
        super.createIntent(context, input).setType(LocalFiles.mimeType(File(input)))
    }
  ) { destination ->
    val file = fileToSave
    if (destination != null && file != null) {
      save { SaveToDevice.copy(this, file, destination); destination.lastPathSegment ?: file.name }
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Gone if the system ended the app and is bringing back only this screen.
    session = PreviewSession.current ?: return finish()
    autoPlay = savedInstanceState == null

    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false

    if (session.showThumbnails) {
      strip = ThumbnailStrip(this, session.items, session.index) { pager.show(it) }
    }
    pager = GalleryPager(this, session.items, session.index, ::createPage) {
      session.index = it
      showBars()
      locked.remove(it)?.invoke()
      strip?.select(it)
      session.grid?.get()?.reveal(it)
      session.onIndexChange(it)
    }
    frame = TransitionFrame(this)
    frame.canDrag = { pager.current?.canDragDown ?: true }
    frame.onClosing = {
      // Don't let the sound run on during the closing animation.
      pager.current?.pause()
      // Shrink into the tile of the file that is showing now.
      session.grid?.let { grid -> frame.source = grid.get()?.galleryRect(pager.index) }
      session.close()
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

    frame.card.addView(pager, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    // Not part of the bottom bar, because rebuilding that would stop a slide.
    strip?.let {
      frame.card.addView(it, FrameLayout.LayoutParams(MATCH_PARENT, dp(ThumbnailStrip.HEIGHT), Gravity.BOTTOM))
    }
    setContentView(frame)
    showBars()
    applyInsets()
    handleBack()
    session.onItemChanged = {
      pager.update(it)
      strip?.update(it)
      if (it == pager.index) showBars()
    }

    session.onItemsAdded = { first, count ->
      pager.adapter?.notifyItemRangeInserted(first, count)
      strip?.adapter?.notifyItemRangeInserted(first, count)
      // The number of files is in the title.
      if (chromeVisible) showBars()
    }

    frame.open(animated = savedInstanceState == null)
    session.onShown()
  }

  override fun onStart() {
    super.onStart()
    if (::session.isInitialized) session.onVisibleChange?.invoke(true)
  }

  override fun onStop() {
    super.onStop()
    if (::session.isInitialized) session.onVisibleChange?.invoke(false)
  }

  override fun onPause() {
    super.onPause()
    if (::pager.isInitialized) pager.current?.pause()
  }

  override fun onDestroy() {
    super.onDestroy()
    passwordPrompt?.dismiss()
    worker.shutdown()
    if (!::pager.isInitialized) return
    pager.release()
    strip?.release()
    // Covers closing in ways that skip the animation, like swiping the app away.
    if (isFinishing) session.close()
  }

  private val item get() = session.items[pager.index]
  private val hasFooter get() = session.menu.isFooter && !session.menu.isEmpty

  private fun kindOf(file: File?) = file?.let { FileTypes.viewerFor(it.extension, Build.VERSION.SDK_INT) }

  /** Documents that the user was told about. */
  private val noticed = HashSet<Any>()
  /** Asks for the password of a file that isn't showing yet. */
  private val locked = HashMap<Int, () -> Unit>()
  private var passwordPrompt: AlertDialog? = null

  private fun createPage(position: Int): FileView? {
    val item = session.items[position]
    // It may have been cleared while the gallery was open.
    val file = item.file?.takeIf { it.isFile } ?: return null
    val kind = kindOf(file) ?: return null
    val play = autoPlay && position == session.index
    autoPlay = false
    val isCurrent = { pager.index == position }
    return FileView(
      this, file, kind, ViewerColors.of(this, kind),
      listener = object : FileView.Listener {
        override fun onTap() = toggleChrome()

        override fun onPassword(wrong: Boolean, answer: (String?) -> Unit) {
          val ask = { askPassword(item.title ?: file.name, wrong, answer) }
          // Files beside the current one are loaded too. Those wait for their turn.
          if (isCurrent()) ask() else locked[position] = ask
        }

        override fun onPage(page: Int, count: Int) {
          if (isCurrent()) showPageText()
        }
      },
      title = item.title ?: file.name,
      autoPlay = play,
      // Android 8.0 crashes when a see-through screen asks to be rotated.
      onRotate = if (Build.VERSION.SDK_INT == 26) null else ::rotate
    )
  }

  private fun askPassword(name: String, wrong: Boolean, answer: (String?) -> Unit) {
    if (isFinishing || isDestroyed) return
    passwordPrompt = PasswordPrompt.forPdf(this, name, wrong, answer)
  }

  private fun rotate() {
    val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    requestedOrientation = if (landscape) {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    } else {
      ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
  }

  // region Bars

  /** Rebuilt for every file, because the colors and controls depend on it. */
  private fun showBars() {
    if (::topBar.isInitialized) {
      frame.card.removeView(topBar)
      frame.card.removeView(bottomBar)
    }
    chromeVisible = true
    strip?.apply {
      animate().cancel()
      isVisible = true
      alpha = 1f
      translationY = 0f
    }
    palette = ViewerColors.of(this, kindOf(item.file))
    frame.card.setBackgroundColor(palette.background)
    val darkContent = ColorUtils.calculateLuminance(palette.background) > 0.5
    WindowCompat.getInsetsController(window, window.decorView).apply {
      isAppearanceLightStatusBars = darkContent
      isAppearanceLightNavigationBars = darkContent
    }
    createTopBar(item.file)
    createBottomBar()
    padBars()
    if (kindOf(item.file) == ViewerKind.DOC && noticed.add(item)) {
      Toast.makeText(this, R.string.quickview_basic, Toast.LENGTH_SHORT).show()
    }
    // The page is only created during the next layout.
    frame.post { showControls() }
  }

  private fun createTopBar(file: File?) {
    val title = label(item.title ?: file?.name ?: "", 16f, palette.ink).apply {
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      ViewCompat.setAccessibilityHeading(this, true)
    }
    val position = if (session.items.size > 1) {
      getString(R.string.quickview_page, pager.index + 1, session.items.size)
    } else {
      null
    }
    val detail = item.subtitle ?: file?.let { Formatter.formatShortFileSize(this, it.length()) }
    val subtitle = label(listOfNotNull(position, detail).joinToString(" \u00b7 "), 13f, palette.muted)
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
      if (file == null) return@apply
      // The basic view leaves things out, and other files have no view at all.
      if (kindOf(file).let { it == null || it == ViewerKind.DOC }) {
        addView(button(R.drawable.quickview_ic_open, R.string.quickview_open_external) {
          orToast { ExternalApps.open(this@QuickviewActivity, file) }
        }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8) })
      }
      addView(button(R.drawable.quickview_ic_save, R.string.quickview_save) {
        if (Build.VERSION.SDK_INT >= 29) {
          save { SaveToDevice.save(this@QuickviewActivity, file) }
        } else {
          fileToSave = file
          pickDestination.launch(file.name)
        }
      }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(8) })
      if (!hasFooter) {
        addView(button(R.drawable.quickview_ic_share, R.string.quickview_share) {
          orToast { ExternalApps.share(this@QuickviewActivity, file) }
        })
      }
      addMenu(file)
    }
    frame.card.addView(topBar, 1, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.TOP))
  }

  private fun LinearLayout.addMenu(file: File) {
    val entries = session.menu.entries(file)
    if (session.menu.isFooter || entries.isEmpty()) return
    lateinit var more: ImageButton
    more = button(R.drawable.quickview_ic_more, R.string.quickview_more) {
      FileMenu.show(this@QuickviewActivity, more, entries, lifts = false) { id ->
        select(entries.first { it.id == id })
      }
    }
    addView(more.apply { (layoutParams as LinearLayout.LayoutParams).marginStart = dp(8) })
  }

  private fun select(entry: FileMenuEntry) {
    session.onMenuSelect(pager.index, entry.id, item.file)
    if (entry.closes) frame.close()
  }

  /** Share, the options in one group, and Delete, which nobody should hit by accident. */
  private fun createFooter(): View? {
    if (!hasFooter) return null
    val file = item.file
    // The options of the app come first.
    val entries = session.menu.entries(file).sortedByDescending { it.group }
    val separate = entries.takeIf { it.size > 1 }?.lastOrNull { it.isDestructive }
    val group = LinearLayout(this).apply { background = round(palette.ink, 26) }
    for (entry in entries) if (entry !== separate) group.addView(option(entry))
    val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
    if (file != null) {
      row.addView(button(R.drawable.quickview_ic_share, R.string.quickview_share) {
        orToast { ExternalApps.share(this@QuickviewActivity, file) }
      })
    }
    val middle = HorizontalScrollView(this).apply {
      isHorizontalScrollBarEnabled = false
      isFillViewport = true
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER
        if (group.childCount > 0) addView(group)
      })
    }
    row.addView(middle, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
      marginStart = dp(10)
      marginEnd = dp(10)
    })
    separate?.let { row.addView(option(it).apply { background = pressable(round(palette.ink, 26)) }) }
    return row
  }

  /** Shows its icon, or its title if there is none for it. */
  private fun option(entry: FileMenuEntry): View {
    val color = if (entry.isDestructive) DESTRUCTIVE else palette.ink
    val icon = entry.drawable
    val view = if (icon != null) {
      ImageButton(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(color)
        contentDescription = entry.title
        layoutParams = LinearLayout.LayoutParams(dp(56), dp(48))
      }
    } else {
      Button(this, null, 0).apply {
        text = entry.title
        isAllCaps = false
        gravity = Gravity.CENTER
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(dp(18), 0, dp(18), 0)
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, dp(48))
      }
    }
    view.background = pressable(null)
    view.setOnClickListener { select(entry) }
    return view
  }

  private fun round(color: Int, alpha: Int) = GradientDrawable().apply {
    cornerRadius = dp(24).toFloat()
    setColor(ColorUtils.setAlphaComponent(color, alpha))
  }

  private fun pressable(content: GradientDrawable?) = RippleDrawable(
    ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.ink, 50)), content, round(palette.ink, 255)
  )

  private fun orToast(work: () -> Unit) = try {
    work()
  } catch (error: QuickviewException) {
    Toast.makeText(this, error.message, Toast.LENGTH_LONG).show()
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
    pageLabel = label("", 13f, palette.ink).apply {
      isVisible = false
      setPadding(dp(14), dp(7), dp(14), dp(7))
      background = GradientDrawable().apply {
        cornerRadius = dp(16).toFloat()
        setColor(ColorUtils.setAlphaComponent(palette.background, 235))
      }
      elevation = dp(2).toFloat()
    }
    val caption = label(item.caption ?: "", 15f, palette.ink).apply {
      isVisible = text.isNotEmpty()
      maxLines = 5
      gravity = Gravity.CENTER
    }
    val footer = createFooter()
    bottomBar = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER_HORIZONTAL
      clipToPadding = false
      if (strip != null || footer != null || caption.isVisible || kindOf(item.file) == ViewerKind.MEDIA) {
        setBackground(fade(GradientDrawable.Orientation.BOTTOM_TOP))
      }
      addView(pageLabel, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
      addView(caption, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
      // The row of small images is above the buttons, but not a part of this bar.
      footer?.let {
        val above = if (strip != null) dp(ThumbnailStrip.HEIGHT + 12) else 0
        addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) + above })
      }
    }
    frame.card.addView(bottomBar, 1, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
  }

  /** Adds what comes from the page itself. */
  private fun showControls() {
    if (isDestroyed) return
    showPageText()
    val controls = pager.current?.controls ?: return
    if (controls.parent === bottomBar) return
    (controls.parent as? ViewGroup)?.removeView(controls)
    bottomBar.addView(controls, 1, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
  }

  private fun showPageText() {
    val page = pager.current?.pageText.orEmpty()
    pageLabel.text = page
    pageLabel.isVisible = page.isNotEmpty()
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
    imageTintList = ColorStateList.valueOf(palette.ink)
    contentDescription = getString(description)
    val circle = GradientDrawable().apply {
      shape = GradientDrawable.OVAL
      setColor(ColorUtils.setAlphaComponent(palette.ink, 26))
    }
    background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.ink, 50)), circle, null)
    layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
    setOnClickListener { onClick() }
  }

  private fun fade(direction: GradientDrawable.Orientation) = GradientDrawable(
    direction,
    intArrayOf(
      ColorUtils.setAlphaComponent(palette.background, 245),
      ColorUtils.setAlphaComponent(palette.background, 215),
      ColorUtils.setAlphaComponent(palette.background, 0)
    )
  )

  private fun toggleChrome() {
    chromeVisible = !chromeVisible
    for ((bar, direction) in listOf(topBar to -1, bottomBar to 1, strip to 1)) {
      if (bar == null) continue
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
      safeArea = insets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      padBars()
      pager.setInsets(safeArea.top + dp(76), safeArea.bottom + (if (strip != null) dp(ThumbnailStrip.HEIGHT + 28) else 0) +
        (if (hasFooter) dp(FOOTER_HEIGHT + if (strip != null) 0 else 16) else 0))
      insets
    }
  }

  private fun padBars() {
    val safe = safeArea
    topBar.setPadding(dp(16) + safe.left, safe.top + dp(8), dp(16) + safe.right, dp(20))
    val stripHeight = if (strip != null && !hasFooter) dp(ThumbnailStrip.HEIGHT + 12) else 0
    val stripMargin = safe.bottom + dp(16) + if (hasFooter) dp(FOOTER_HEIGHT) else 0
    bottomBar.setPadding(dp(20) + safe.left, dp(28), dp(20) + safe.right, safe.bottom + dp(16) + stripHeight)
    strip?.let {
      val params = it.layoutParams as FrameLayout.LayoutParams
      if (params.bottomMargin != stripMargin) {
        params.bottomMargin = stripMargin
        it.layoutParams = params
      }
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
    private const val SOURCE = "source"
    /** With the space above it. */
    private const val FOOTER_HEIGHT = 60
    private const val DESTRUCTIVE = 0xFFD93A32.toInt()

    /** Shows PreviewSession.current. */
    fun intent(context: Context, sourceRect: ReadableMap?): Intent {
      val density = context.resources.displayMetrics.density
      return Intent(context, QuickviewActivity::class.java).apply {
        if (sourceRect != null && sourceRect.getDouble("width") > 0 && sourceRect.getDouble("height") > 0) {
          val radius = if (sourceRect.hasKey("borderRadius")) sourceRect.getDouble("borderRadius") else 0.0
          val values = listOf("x", "y", "width", "height").map(sourceRect::getDouble) + radius
          putExtra(SOURCE, FloatArray(5) { (values[it] * density).toFloat() })
        }
      }
    }
  }
}
