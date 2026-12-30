package com.quickview

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import androidx.core.widget.doAfterTextChanged

/** The system's own dialog for a password. Main thread only. */
object PasswordPrompt {
  fun forPdf(activity: Activity, name: String, wrong: Boolean, done: (String?) -> Unit) = show(
    activity,
    title = activity.getString(R.string.quickview_password_title),
    message = if (wrong) activity.getString(R.string.quickview_password_wrong)
    else activity.getString(R.string.quickview_password_message, name),
    confirm = activity.getString(R.string.quickview_open),
    cancel = activity.getString(R.string.quickview_cancel),
    done = done
  )

  /** `done` gets null if the user cancels. */
  fun show(activity: Activity, title: String, message: String, confirm: String, cancel: String, done: (String?) -> Unit): AlertDialog {
    val side = (22 * activity.resources.displayMetrics.density).toInt()
    val field = EditText(activity).apply {
      inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
      imeOptions = EditorInfo.IME_ACTION_DONE
      hint = title
    }
    val dialog = AlertDialog.Builder(activity)
      .setTitle(title)
      .setMessage(message)
      .setView(FrameLayout(activity).apply {
        setPadding(side, 0, side, 0)
        addView(field)
      })
      .setNegativeButton(cancel) { _, _ -> done(null) }
      .setPositiveButton(confirm) { _, _ -> done(field.text.toString()) }
      .setOnCancelListener { done(null) }
      .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    dialog.show()
    val open = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    open.isEnabled = false
    field.doAfterTextChanged { open.isEnabled = !it.isNullOrEmpty() }
    field.setOnEditorActionListener { _, _, _ -> open.performClick() }
    field.requestFocus()
    return dialog
  }
}
