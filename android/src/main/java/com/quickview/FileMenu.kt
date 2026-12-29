package com.quickview

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.PopupMenu
import com.facebook.react.bridge.ReadableArray

class FileMenuEntry(val id: String, val title: String, val isDestructive: Boolean, val group: Int)

/** The system's own menu, next to the file, which is lifted up meanwhile. */
object FileMenu {
  fun entries(value: ReadableArray?): List<FileMenuEntry> =
    if (value == null) emptyList() else List(value.size()) {
      val entry = value.getMap(it)!!
      FileMenuEntry(
        entry.getString("id").orEmpty(), entry.getString("title").orEmpty(),
        entry.getBoolean("destructive"), entry.getInt("group")
      )
    }

  /** `context` decides how the menu looks, so pass the activity. */
  fun show(context: Context, file: View, entries: List<FileMenuEntry>, lifts: Boolean = true, onSelect: (String) -> Unit) {
    val popup = PopupMenu(context, file)
    entries.forEachIndexed { index, entry ->
      val title = SpannableString(entry.title)
      if (entry.isDestructive) title.setSpan(ForegroundColorSpan(Color.parseColor("#D93A32")), 0, title.length, 0)
      popup.menu.add(entry.group, index, index, title)
    }
    if (Build.VERSION.SDK_INT >= 28) popup.menu.setGroupDividerEnabled(true)
    popup.setOnMenuItemClickListener {
      onSelect(entries[it.itemId].id)
      true
    }
    popup.setOnDismissListener {
      file.animate().scaleX(1f).scaleY(1f).translationZ(0f).setDuration(150)
    }
    popup.show()
    if (!lifts) return
    file.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    val lift = 12 * file.resources.displayMetrics.density
    file.animate().scaleX(1.05f).scaleY(1.05f).translationZ(lift).setDuration(150)
  }
}
