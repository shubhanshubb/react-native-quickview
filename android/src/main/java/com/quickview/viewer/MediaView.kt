package com.quickview.viewer

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.text.format.DateUtils
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.isVisible
import com.quickview.R
import java.io.File
import java.io.IOException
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
  private val onTap: () -> Unit,
  private val onError: () -> Unit
) : FrameLayout(context), TextureView.SurfaceTextureListener {
  /** Shown by the viewer in its bottom bar. */
  val controls = LinearLayout(context)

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
    setOnClickListener { onTap() }
    createControls(ink)
    prepare()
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
      fitPicture()
      play()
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

  private fun play() {
    if (!takeAudioFocus()) return
    player.start()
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
    val density = resources.displayMetrics.density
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
          player.seekTo(position)
          showTime(position)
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
    controls.apply {
      gravity = Gravity.CENTER_VERTICAL
      val size = (48 * density).toInt()
      addView(playButton, LinearLayout.LayoutParams(size, size))
      addView(seekBar, LinearLayout.LayoutParams(0, size, 1f))
      addView(time)
    }
    showPlaying()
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
    post { if (!released) fitPicture() }
  }

  override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
    if (released) return
    surface = Surface(texture).also(player::setSurface)
  }

  override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

  override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
    if (!released) player.setSurface(null)
    surface?.release()
    surface = null
    return true
  }

  override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
