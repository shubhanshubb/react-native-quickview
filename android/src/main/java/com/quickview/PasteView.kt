package com.quickview

import android.annotation.SuppressLint
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.EditText
import androidx.core.view.ContentInfoCompat
import androidx.core.view.ViewCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewGroupManager
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.viewmanagers.QuickviewPasteViewManagerDelegate
import com.facebook.react.viewmanagers.QuickviewPasteViewManagerInterface
import com.facebook.react.views.view.ReactViewGroup
import java.util.concurrent.Executors

/** Takes the files that are pasted into the text box inside it, or sent by the keyboard. */
@SuppressLint("ViewConstructor")
class PasteView(private val reactContext: ThemedReactContext) : ReactViewGroup(reactContext),
  ViewTreeObserver.OnGlobalFocusChangeListener {

  // The keyboard asks what a text box takes when it opens, so this can't wait for the focus.
  override fun onViewAdded(child: View) {
    super.onViewAdded(child)
    listen(child)
  }

  override fun onAttachedToWindow() {
    super.onAttachedToWindow()
    viewTreeObserver.addOnGlobalFocusChangeListener(this)
  }

  override fun onDetachedFromWindow() {
    viewTreeObserver.removeOnGlobalFocusChangeListener(this)
    super.onDetachedFromWindow()
  }

  /** For a text box that was added later, deeper inside. */
  override fun onGlobalFocusChanged(oldFocus: View?, newFocus: View?) {
    if (newFocus is EditText && generateSequence(newFocus.parent) { it.parent }.any { it === this }) listen(newFocus)
  }

  private fun listen(view: View) {
    when (view) {
      is EditText -> ViewCompat.setOnReceiveContentListener(view, TYPES) { _, content -> receive(view, content) }
      is ViewGroup -> for (index in 0 until view.childCount) listen(view.getChildAt(index))
    }
  }

  /** Returns what the text box should handle itself. */
  private fun receive(input: EditText, content: ContentInfoCompat): ContentInfoCompat? {
    val parts = content.partition { it.uri?.scheme == "content" }
    val files: ContentInfoCompat? = parts.first
    // The access to a keyboard's file lasts as long as something holds `files`.
    if (files != null) {
      if (parts.second == null) closeMenu(input)
      worker.execute {
        for (index in 0 until files.clip.itemCount) keep(files.clip.getItemAt(index).uri)
      }
    }
    return parts.second
  }

  /** Android only closes it when the text changes. Setting this again does too. */
  private fun closeMenu(input: EditText) {
    val movement = input.movementMethod
    input.movementMethod = null
    input.movementMethod = movement
  }

  private fun keep(uri: Uri) {
    val result = runCatching {
      ContentFiles(context).copyInto(LocalFiles.newDirectory(context, "clipboard"), uri) to
        context.contentResolver.getType(uri)
    }
    post {
      result.fold({ (file, mimeType) ->
        emitEvent(reactContext, "topFilePaste", Arguments.createMap().apply {
          putString("uri", Uri.fromFile(file).toString())
          putString("name", file.name)
          putDouble("size", file.length().toDouble())
          putString("mimeType", mimeType.orEmpty())
        })
      }, { error ->
        emitEvent(reactContext, "topPasteError", Arguments.createMap().apply {
          putString("code", (error as? QuickviewException)?.code ?: QuickviewException.IO)
          putString("message", error.message ?: error.javaClass.simpleName)
        })
      })
    }
  }

  private companion object {
    /** Keyboards offer GIFs and stickers for these. Pasting takes any file. */
    val TYPES = arrayOf("image/*", "video/*", "audio/*", "application/*")
    val worker = Executors.newSingleThreadExecutor()
  }
}

@ReactModule(name = PasteViewManager.NAME)
class PasteViewManager : ViewGroupManager<PasteView>(), QuickviewPasteViewManagerInterface<PasteView> {
  private val delegate = QuickviewPasteViewManagerDelegate(this)

  override fun getDelegate(): ViewManagerDelegate<PasteView> = delegate

  override fun getName() = NAME

  override fun createViewInstance(context: ThemedReactContext) = PasteView(context)

  companion object {
    const val NAME = "QuickviewPasteView"
  }
}
