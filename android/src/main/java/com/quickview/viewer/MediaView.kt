package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.isVisible
import com.quickview.R
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Video and audio. The picture is a TextureView, because a SurfaceView can't
 * be scaled and clipped by the opening animation.
 */
@SuppressLint("ViewConstructor")
class MediaView(
  context: Context,
  private val file: File,
  ink: Int,
  private val autoPlay: Boolean,
  private val onTap: () -> Unit,
  /** Null hides the button. */
  private val onRotate: (() -> Unit)?,
  private val onReady: () -> Unit,
  private val onError: () -> Unit
) : FrameLayout(context), TextureView.SurfaceTextureListener {
  /** Shown by the viewer in its bottom bar. */
  val controls = LinearLayout(context)

  val isZoomed get() = zoom > 1.01f

  private val player = MediaPlayer()
  private val texture = TextureView(context)
  private val picture = ImageView(context).apply {
    setImageResource(R.drawable.quickview_ic_audio)
    imageTintList = ColorStateList.valueOf(ink)
    alpha = 0.6f
    isVisible = false
  }
  private val playButton = ImageButton(context)
  private val seekBar = SeekBar(context)
  private val time = TextView(context)
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private var focusRequest: AudioFocusRequest? = null
  private var surface: Surface? = null
  private var ready = false
  private var released = false
  private var seeking = false
  private var speed = 1f
  private var muted = false
  private var looping = false
  private val density = resources.displayMetrics.density
  private val options = LinearLayout(context)
  private var rotateButton: View? = null

  /** Relative to the size that fits the screen. */
  private var zoom = 1f
  private var offsetX = 0f
  private var offsetY = 0f

  private val pinch = ScaleGestureDetector(
    context,
    object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
      override fun onScale(detector: ScaleGestureDetector): Boolean {
        zoomTo(zoom * detector.scaleFactor, detector.focusX, detector.focusY)
        return true
      }
    }
  )

  private val gestures = GestureDetector(
    context,
    object : GestureDetector.SimpleOnGestureListener() {
      override fun onDown(event: MotionEvent) = true

      override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
        onTap()
        return true
      }

      /** The sides skip, and the middle zooms. */
      override fun onDoubleTap(event: MotionEvent): Boolean {
        when {
          event.x < width * 0.3f -> skip(-SKIP)
          event.x > width * 0.7f -> skip(SKIP)
          isZoomed -> zoomTo(1f, event.x, event.y)
          else -> zoomTo(DOUBLE_TAP_ZOOM, event.x, event.y)
        }
        return true
      }

      override fun onScroll(first: MotionEvent?, event: MotionEvent, dx: Float, dy: Float): Boolean {
        if (isZoomed) {
          offsetX -= dx
          offsetY -= dy
          applyZoom()
        }
        return true
      }
    }
  )

  private val attributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
    .build()

  private val tick = object : Runnable {
    override fun run() {
      if (released || !ready) return
      if (!seeking) showPosition(player.currentPosition)
      if (player.isPlaying) postDelayed(this, 200)
    }
  }

  init {
    addView(texture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
    addView(picture, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    texture.surfaceTextureListener = this
    createControls(ink)
    prepare()
  }

  // Taps are reported through GestureDetector, and every action has a button.
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    pinch.onTouchEvent(event)
    if (!pinch.isInProgress) gestures.onTouchEvent(event)
    return true
  }

  /** Keeps the point under the fingers where it is. */
  private fun zoomTo(target: Float, focusX: Float, focusY: Float) {
    if (player.videoWidth == 0) return
    val next = target.coerceIn(1f, MAX_ZOOM)
    val ratio = next / zoom
    val fromCenterX = focusX - width / 2f
    val fromCenterY = focusY - height / 2f
    offsetX = fromCenterX - (fromCenterX - offsetX) * ratio
    offsetY = fromCenterY - (fromCenterY - offsetY) * ratio
    zoom = next
    applyZoom()
  }

  private fun applyZoom() {
    val limitX = max(0f, (texture.width * zoom - width) / 2)
    val limitY = max(0f, (texture.height * zoom - height) / 2)
    offsetX = offsetX.coerceIn(-limitX, limitX)
    offsetY = offsetY.coerceIn(-limitY, limitY)
    texture.scaleX = zoom
    texture.scaleY = zoom
    texture.translationX = offsetX
    texture.translationY = offsetY
  }

  private fun skip(milliseconds: Int) {
    if (ready) seekTo((player.currentPosition + milliseconds).coerceIn(0, player.duration))
  }

  private fun seekTo(position: Int) {
    if (Build.VERSION.SDK_INT >= 26) {
      // The other version jumps to the nearest key frame, which can be seconds off.
      player.seekTo(position.toLong(), MediaPlayer.SEEK_CLOSEST)
    } else {
      player.seekTo(position)
    }
    showPosition(position)
  }

  /** Setting a speed also starts a paused player, so only do it while playing. */
  private fun applySpeed() {
    if (!ready || !player.isPlaying || player.playbackParams.speed == speed) return
    try {
      player.playbackParams = player.playbackParams.setSpeed(speed)
    } catch (error: RuntimeException) {
      // Some devices can't change the speed of some files.
      speed = 1f
    }
  }

  fun pause() {
    if (ready && !released && player.isPlaying) player.pause()
    showPlaying()
  }

  fun release() {
    released = true
    removeCallbacks(tick)
    player.release()
    surface?.release()
    abandonFocus()
  }

  private fun prepare() {
    player.setAudioAttributes(attributes)
    player.setOnPreparedListener {
      ready = true
      seekBar.max = player.duration
      seekBar.isEnabled = true
      playButton.isEnabled = true
      picture.isVisible = player.videoWidth == 0
      rotateButton?.isVisible = player.videoWidth > 0
      options.isVisible = true
      fitPicture()
      if (autoPlay) play() else showFrame()
      onReady()
    }
    player.setOnVideoSizeChangedListener { _, _, _ -> fitPicture() }
    player.setOnCompletionListener {
      showPlaying()
      showPosition(player.duration)
    }
    player.setOnErrorListener { _, _, _ ->
      ready = false
      controls.isVisible = false
      onError()
      true
    }
    try {
      player.setDataSource(file.path)
      player.prepareAsync()
    } catch (error: IOException) {
      // Posted, because the viewer is still being built.
      post { if (!released) { controls.isVisible = false; onError() } }
    }
  }

  /** A paused player draws nothing until it is told to seek. */
  private fun showFrame() {
    if (!player.isPlaying) seekTo(player.currentPosition)
  }

  private fun play() {
    if (!takeAudioFocus()) return
    player.start()
    applySpeed()
    showPlaying()
    post(tick)
  }

  /** Stops other apps' music while this plays, and pauses this for a call. */
  private fun takeAudioFocus(): Boolean {
    val listener = AudioManager.OnAudioFocusChangeListener { change -> if (change < 0) pause() }
    val result = if (Build.VERSION.SDK_INT >= 26) {
      val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener(listener)
        .build()
        .also { focusRequest = it }
      audioManager.requestAudioFocus(request)
    } else {
      @Suppress("DEPRECATION")
      audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
    }
    return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
  }

  private fun abandonFocus() {
    if (Build.VERSION.SDK_INT >= 26) {
      focusRequest?.let(audioManager::abandonAudioFocusRequest)
    } else {
      @Suppress("DEPRECATION")
      audioManager.abandonAudioFocus(null)
    }
  }

  private fun createControls(ink: Int) {
    val tint = ColorStateList.valueOf(ink)
    playButton.apply {
      background = null
      imageTintList = tint
      isEnabled = false
      setOnClickListener { if (player.isPlaying) pause() else play() }
    }
    seekBar.apply {
      isEnabled = false
      progressTintList = tint
      thumbTintList = tint
      progressBackgroundTintList = tint
      setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, position: Int, fromUser: Boolean) {
          if (!fromUser || !ready) return
          seekTo(position)
        }

        override fun onStartTrackingTouch(bar: SeekBar) {
          seeking = true
        }

        override fun onStopTrackingTouch(bar: SeekBar) {
          seeking = false
        }
      })
    }
    time.apply {
      setTextColor(ink)
      textSize = 13f
      fontFeatureSettings = "tnum"
    }
    val size = (48 * density).toInt()
    val main = LinearLayout(context).apply {
      gravity = Gravity.CENTER_VERTICAL
      addView(playButton, LinearLayout.LayoutParams(size, size))
      addView(seekBar, LinearLayout.LayoutParams(0, size, 1f))
      addView(time)
    }
    createOptions(ink, size)
    controls.apply {
      orientation = LinearLayout.VERTICAL
      addView(main, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
      addView(options, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }
    showPlaying()
  }

  private fun createOptions(ink: Int, size: Int) {
    fun <T : View> T.add(): T {
      setBackgroundResource(rippleResource())
      // Spreads the buttons evenly over the row.
      options.addView(this, LinearLayout.LayoutParams(0, size, 1f))
      return this
    }
    fun text(value: String, description: String) = TextView(context).apply {
      text = value
      contentDescription = description
      gravity = Gravity.CENTER
      textSize = 14f
      typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
      setTextColor(ink)
    }
    fun icon(image: Int, description: Int) = ImageButton(context).apply {
      setImageResource(image)
      imageTintList = ColorStateList.valueOf(ink)
      contentDescription = context.getString(description)
    }

    options.isVisible = false
    text("\u221210s", context.getString(R.string.quickview_back_10)).add().setOnClickListener { skip(-SKIP) }
    text("+10s", context.getString(R.string.quickview_forward_10)).add().setOnClickListener { skip(SKIP) }
    text("1\u00d7", context.getString(R.string.quickview_speed, "1\u00d7")).add().setOnClickListener { view ->
      // The viewer is always black here, even when the phone uses light mode.
      PopupMenu(ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault), view).apply {
        SPEEDS.forEachIndexed { index, value -> menu.add(0, index, index, speedLabel(value)) }
        setOnMenuItemClickListener {
          speed = SPEEDS[it.itemId]
          applySpeed()
          (view as TextView).text = speedLabel(speed)
          view.contentDescription = context.getString(R.string.quickview_speed, speedLabel(speed))
          true
        }
        show()
      }
    }
    icon(R.drawable.quickview_ic_sound, R.string.quickview_mute).add().setOnClickListener { view ->
      muted = !muted
      val volume = if (muted) 0f else 1f
      player.setVolume(volume, volume)
      (view as ImageButton).setImageResource(
        if (muted) R.drawable.quickview_ic_muted else R.drawable.quickview_ic_sound
      )
      view.contentDescription =
        context.getString(if (muted) R.string.quickview_unmute else R.string.quickview_mute)
    }
    icon(R.drawable.quickview_ic_loop, R.string.quickview_loop).add().apply {
      alpha = OFF_ALPHA
      setOnClickListener {
        looping = !looping
        player.isLooping = looping
        isSelected = looping
        alpha = if (looping) 1f else OFF_ALPHA
      }
    }
    onRotate?.let { rotate ->
      rotateButton = icon(R.drawable.quickview_ic_rotate, R.string.quickview_rotate).add().apply {
        setOnClickListener { rotate() }
      }
    }
  }

  private fun speedLabel(value: Float) =
    (if (value % 1f == 0f) value.toInt().toString() else value.toString()) + "\u00d7"

  private fun rippleResource(): Int {
    val value = TypedValue()
    context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true)
    return value.resourceId
  }

  private fun showPlaying() {
    val playing = ready && !released && player.isPlaying
    playButton.setImageResource(if (playing) R.drawable.quickview_ic_pause else R.drawable.quickview_ic_play)
    playButton.contentDescription =
      context.getString(if (playing) R.string.quickview_pause else R.string.quickview_play)
  }

  private fun showPosition(position: Int) {
    seekBar.progress = position
    showTime(position)
  }

  private fun showTime(position: Int) {
    val now = DateUtils.formatElapsedTime(position / 1000L)
    time.text = "$now / ${DateUtils.formatElapsedTime(player.duration / 1000L)}"
  }

  private fun fitPicture() {
    val videoWidth = player.videoWidth
    val videoHeight = player.videoHeight
    if (videoWidth == 0 || videoHeight == 0 || width == 0) return
    val scale = min(width / videoWidth.toFloat(), height / videoHeight.toFloat())
    texture.layoutParams = LayoutParams(
      (videoWidth * scale).roundToInt(), (videoHeight * scale).roundToInt(), Gravity.CENTER
    )
  }

  override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
    super.onSizeChanged(width, height, oldWidth, oldHeight)
    // Changing a child's size is ignored in the middle of a layout pass.
    post {
      if (released) return@post
      zoom = 1f
      fitPicture()
      applyZoom()
    }
  }

  override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
    if (released) return
    surface = Surface(texture).also(player::setSurface)
    if (ready) showFrame()
  }

  override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

  override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
    if (!released) player.setSurface(null)
    surface?.release()
    surface = null
    return true
  }

  override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

  private companion object {
    const val SKIP = 10_000
    const val MAX_ZOOM = 6f
    const val DOUBLE_TAP_ZOOM = 2.5f
    const val OFF_ALPHA = 0.45f
    val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
  }
}
