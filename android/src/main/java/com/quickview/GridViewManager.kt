package com.quickview

import com.facebook.react.bridge.ReadableArray
import com.facebook.react.module.annotations.ReactModule
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.ViewManagerDelegate
import com.facebook.react.uimanager.annotations.ReactProp
import com.facebook.react.viewmanagers.QuickviewGridViewManagerDelegate
import com.facebook.react.viewmanagers.QuickviewGridViewManagerInterface

@ReactModule(name = GridViewManager.NAME)
class GridViewManager : SimpleViewManager<GridView>(), QuickviewGridViewManagerInterface<GridView> {
  private val delegate = QuickviewGridViewManagerDelegate(this)

  override fun getDelegate(): ViewManagerDelegate<GridView> = delegate

  override fun getName() = NAME

  override fun createViewInstance(context: ThemedReactContext) = GridView(context)

  @ReactProp(name = "files")
  override fun setFiles(view: GridView, value: ReadableArray?) {
    val copies = HashMap<String, Int>()
    view.files = value.maps { file ->
      val uri = file.getString("uri").orEmpty()
      val copy = (copies[uri] ?: 0) + 1
      copies[uri] = copy
      GridItem(
        uri = uri,
        fileName = file.getString("fileName")?.ifEmpty { null },
        image = file.getString("image").orEmpty(),
        name = file.getString("name").orEmpty(),
        detail = file.getString("detail").orEmpty(),
        label = file.getString("label").orEmpty(),
        isVideo = file.getBoolean("video"),
        copy = copy
      )
    }
  }

  @ReactProp(name = "dates")
  override fun setDates(view: GridView, value: ReadableArray?) {
    view.dates = value.maps { GridDate(it.getInt("index"), it.getString("title").orEmpty()) }
  }

  @ReactProp(name = "fileCount")
  override fun setFileCount(view: GridView, value: Int) {
    view.fileCount = value
  }

  @ReactProp(name = "showScrollBar", defaultBoolean = true)
  override fun setShowScrollBar(view: GridView, value: Boolean) {
    view.showsScrollBar = value
  }

  @ReactProp(name = "menu")
  override fun setMenu(view: GridView, value: ReadableArray?) {
    view.menu = FileMenu.entries(value)
  }

  @ReactProp(name = "headers")
  override fun setHeaders(view: GridView, value: ReadableArray?) {
    view.headers = value.maps { it.getString("name").orEmpty() to it.getString("value").orEmpty() }.toMap()
  }

  @ReactProp(name = "arrangement")
  override fun setArrangement(view: GridView, value: String?) {
    view.layout = when (value) {
      "mosaic" -> GridArrangement.MOSAIC
      "list" -> GridArrangement.LIST
      else -> GridArrangement.GRID
    }
  }

  @ReactProp(name = "columns", defaultInt = 3)
  override fun setColumns(view: GridView, value: Int) {
    view.requestedColumns = value.coerceIn(1, GridView.MAX_COLUMNS)
  }

  @ReactProp(name = "spacing", defaultFloat = 2f)
  override fun setSpacing(view: GridView, value: Float) {
    view.spacing = value
  }

  @ReactProp(name = "cornerRadius")
  override fun setCornerRadius(view: GridView, value: Float) {
    view.cornerRadius = value
  }

  @ReactProp(name = "tileColor", customType = "Color")
  override fun setTileColor(view: GridView, value: Int?) {
    view.tileColor = value
  }

  @ReactProp(name = "filters")
  override fun setFilters(view: GridView, value: ReadableArray?) {
    view.filters = if (value == null) emptyList() else List(value.size()) { value.getString(it).orEmpty() }
  }

  @ReactProp(name = "selectedFilter")
  override fun setSelectedFilter(view: GridView, value: Int) {
    view.selectedFilter = value
  }

  override fun onAfterUpdateTransaction(view: GridView) {
    super.onAfterUpdateTransaction(view)
    view.commit()
  }

  override fun onDropViewInstance(view: GridView) {
    super.onDropViewInstance(view)
    view.release()
  }

  private fun <T> ReadableArray?.maps(read: (com.facebook.react.bridge.ReadableMap) -> T): List<T> =
    if (this == null) emptyList() else List(size()) { read(getMap(it)!!) }

  companion object {
    const val NAME = "QuickviewGridView"
  }
}
