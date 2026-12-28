package com.quickview

import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.uimanager.annotations.ReactProp
import com.facebook.react.viewmanagers.QuickviewEmbedViewManagerDelegate
import com.facebook.react.viewmanagers.QuickviewEmbedViewManagerInterface

@ReactModule(name = EmbedViewManager.NAME)
class EmbedViewManager : SimpleViewManager<EmbedView>(), QuickviewEmbedViewManagerInterface<EmbedView> {
  private val delegate = QuickviewEmbedViewManagerDelegate(this)

  override fun getDelegate(): ViewManagerDelegate<EmbedView> = delegate

  override fun getName() = NAME

  override fun createViewInstance(context: ThemedReactContext) = EmbedView(context)

  @ReactProp(name = "uri")
  override fun setUri(view: EmbedView, uri: String?) = view.show(uri.orEmpty())

  override fun onDropViewInstance(view: EmbedView) {
    super.onDropViewInstance(view)
    view.release()
  }

  companion object {
    const val NAME = "QuickviewEmbedView"
  }
}
