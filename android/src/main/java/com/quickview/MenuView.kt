package com.quickview

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.BackgroundStyleApplicator
import com.facebook.react.uimanager.LengthPercentage
import com.facebook.react.uimanager.LengthPercentageType
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewGroupManager
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.uimanager.annotations.ReactProp
import com.facebook.react.uimanager.events.NativeGestureUtil
import com.facebook.react.viewmanagers.QuickviewMenuViewManagerDelegate
import com.facebook.react.viewmanagers.QuickviewMenuViewManagerInterface
import com.facebook.react.uimanager.style.BorderRadiusProp
import com.facebook.react.views.view.ReactViewGroup

/** Shows a menu when its content, made by React Native, is pressed for longer. */
@SuppressLint("ViewConstructor")
class MenuView(private val reactContext: ThemedReactContext) : ReactViewGroup(reactContext) {
  var entries = emptyList<FileMenuEntry>()
  private var opened = false
  /** Instead of a long press. */
  var opensOnPress = false

  private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
    override fun onLongPress(event: MotionEvent) {
      val activity = reactContext.currentActivity ?: return
      opened = true
      // Otherwise lifting the finger would also press the button inside.
      NativeGestureUtil.notifyNativeGestureStarted(this@MenuView, event)
      FileMenu.show(activity, this@MenuView, entries, onSelect = ::select)
    }
  })

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    if (entries.isNotEmpty() && !opensOnPress) detector.onTouchEvent(event)
    val ended = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
    if (opened && ended) {
      opened = false
      NativeGestureUtil.notifyNativeGestureEnded(this, event)
    }
    return super.dispatchTouchEvent(event)
  }

  override fun onInterceptTouchEvent(event: MotionEvent) = opensOnPress || super.onInterceptTouchEvent(event)

  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (!opensOnPress) return super.onTouchEvent(event)
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> fade(0.55f)
      MotionEvent.ACTION_UP -> {
        fade(1f)
        if (event.x in 0f..width.toFloat() && event.y in 0f..height.toFloat()) performClick()
      }
      MotionEvent.ACTION_CANCEL -> fade(1f)
    }
    return true
  }

  /** Not of this view, whose opacity belongs to React Native. */
  private fun fade(alpha: Float) {
    for (index in 0 until childCount) getChildAt(index).animate().alpha(alpha).setDuration(150)
  }

  /** Also called by screen readers. */
  override fun performClick(): Boolean {
    if (!opensOnPress) return super.performClick()
    val activity = reactContext.currentActivity
    if (activity == null || entries.isEmpty()) return false
    FileMenu.show(activity, this, entries, lifts = false, onSelect = ::select)
    return true
  }

  private fun select(item: String) =
    emitEvent(reactContext, "topMenuSelect", Arguments.createMap().apply { putString("item", item) })
}

@ReactModule(name = MenuViewManager.NAME)
class MenuViewManager : ViewGroupManager<MenuView>(), QuickviewMenuViewManagerInterface<MenuView> {
  private val delegate = QuickviewMenuViewManagerDelegate(this)

  override fun getDelegate(): ViewManagerDelegate<MenuView> = delegate

  override fun getName() = NAME

  // React Native only does this for its own views.
  override fun setBorderRadius(view: MenuView, borderRadius: Float) =
    setCorner(view, BorderRadiusProp.BORDER_RADIUS, borderRadius)

  override fun setBorderTopLeftRadius(view: MenuView, borderRadius: Float) =
    setCorner(view, BorderRadiusProp.BORDER_TOP_LEFT_RADIUS, borderRadius)

  override fun setBorderTopRightRadius(view: MenuView, borderRadius: Float) =
    setCorner(view, BorderRadiusProp.BORDER_TOP_RIGHT_RADIUS, borderRadius)

  override fun setBorderBottomLeftRadius(view: MenuView, borderRadius: Float) =
    setCorner(view, BorderRadiusProp.BORDER_BOTTOM_LEFT_RADIUS, borderRadius)

  override fun setBorderBottomRightRadius(view: MenuView, borderRadius: Float) =
    setCorner(view, BorderRadiusProp.BORDER_BOTTOM_RIGHT_RADIUS, borderRadius)

  private fun setCorner(view: MenuView, corner: BorderRadiusProp, radius: Float) {
    val length = if (radius.isNaN()) null else LengthPercentage(radius, LengthPercentageType.POINT)
    BackgroundStyleApplicator.setBorderRadius(view, corner, length)
  }

  override fun createViewInstance(context: ThemedReactContext) = MenuView(context)

  @ReactProp(name = "menu")
  override fun setMenu(view: MenuView, value: ReadableArray?) {
    view.entries = FileMenu.entries(value)
  }

  @ReactProp(name = "opensOnPress")
  override fun setOpensOnPress(view: MenuView, value: Boolean) {
    view.opensOnPress = value
    view.isClickable = value
  }

  companion object {
    const val NAME = "QuickviewMenuView"
  }
}
