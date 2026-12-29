package com.quickview

import android.view.View
import android.widget.FrameLayout
import com.facebook.react.bridge.WritableMap
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.UIManagerHelper
import com.facebook.react.uimanager.events.Event

/** A view that React Native places on the screen, with Android views inside. */
abstract class HostView(protected val reactContext: ThemedReactContext) : FrameLayout(reactContext) {
  private var layoutPosted = false

  protected fun emit(name: String, data: WritableMap) = emitEvent(reactContext, name, data)

  /** React Native lays out its own views only, and ignores requests from inside this one. */
  override fun requestLayout() {
    super.requestLayout()
    // Also called by the superclass's constructor.
    if (width == 0 || height == 0 || layoutPosted) return
    layoutPosted = true
    post {
      layoutPosted = false
      measure(
        MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
      )
      layout(left, top, right, bottom)
    }
  }

  protected fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

/** Sends an event of a native component to JavaScript. */
// The replacement doesn't exist in React Native 0.80.
@Suppress("DEPRECATION")
internal fun View.emitEvent(context: ThemedReactContext, name: String, data: WritableMap) {
  val surface = UIManagerHelper.getSurfaceId(this)
  UIManagerHelper.getEventDispatcherForReactTag(context, id)?.dispatchEvent(ViewEvent(surface, id, name, data))
}

private class ViewEvent(surface: Int, view: Int, private val name: String, private val data: WritableMap) :
  Event<ViewEvent>(surface, view) {
  override fun getEventName() = name
  override fun getEventData() = data
}
