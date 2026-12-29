package com.quickview

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewGroupManager
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.uimanager.annotations.ReactProp
import com.facebook.react.uimanager.events.NativeGestureUtil
import com.facebook.react.viewmanagers.QuickviewMenuViewManagerDelegate
import com.facebook.react.viewmanagers.QuickviewMenuViewManagerInterface
import com.facebook.react.views.view.ReactViewGroup

/** Shows a menu when its content, made by React Native, is pressed for longer. */
@SuppressLint("ViewConstructor")
class MenuView(private val reactContext: ThemedReactContext) : ReactViewGroup(reactContext) {
  var entries = emptyList<FileMenuEntry>()
  private var opened = false

  private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
    override fun onLongPress(event: MotionEvent) {
      val activity = reactContext.currentActivity ?: return
      opened = true
      // Otherwise lifting the finger would also press the button inside.
      NativeGestureUtil.notifyNativeGestureStarted(this@MenuView, event)
      FileMenu.show(activity, this@MenuView, entries) { item ->
        emitEvent(reactContext, "topMenuSelect", Arguments.createMap().apply { putString("item", item) })
      }
    }
  })

  override fun dispatchTouchEvent(event: MotionEvent): Boolean {
    if (entries.isNotEmpty()) detector.onTouchEvent(event)
    val ended = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
    if (opened && ended) {
      opened = false
      NativeGestureUtil.notifyNativeGestureEnded(this, event)
    }
    return super.dispatchTouchEvent(event)
  }
}

@ReactModule(name = MenuViewManager.NAME)
class MenuViewManager : ViewGroupManager<MenuView>(), QuickviewMenuViewManagerInterface<MenuView> {
  private val delegate = QuickviewMenuViewManagerDelegate(this)

  override fun getDelegate(): ViewManagerDelegate<MenuView> = delegate

  override fun getName() = NAME

  override fun createViewInstance(context: ThemedReactContext) = MenuView(context)

  @ReactProp(name = "menu")
  override fun setMenu(view: MenuView, value: ReadableArray?) {
    view.entries = FileMenu.entries(value)
  }

  companion object {
    const val NAME = "QuickviewMenuView"
  }
}
