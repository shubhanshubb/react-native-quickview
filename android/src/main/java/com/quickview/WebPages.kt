package com.quickview

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.ReactContext

/** Main thread only. */
object WebPages {
  /** Null if no installed browser can show pages inside the app. */
  fun inAppBrowser(activity: Activity): String? = CustomTabsClient.getPackageName(activity, null)

  fun openInApp(context: ReactContext, activity: Activity, page: Uri, browser: String, onClose: () -> Unit) {
    val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
    tab.intent.setPackage(browser)
    tab.launchUrl(activity, page)
    // The tab covers our activity, so it has closed once we're back in front.
    context.addLifecycleEventListener(object : LifecycleEventListener {
      private var covered = false

      override fun onHostPause() {
        covered = true
      }

      override fun onHostResume() {
        if (covered) {
          context.removeLifecycleEventListener(this)
          onClose()
        }
      }

      override fun onHostDestroy() = context.removeLifecycleEventListener(this)
    })
  }

  fun openInBrowser(activity: Activity, page: Uri) {
    try {
      activity.startActivity(Intent(Intent.ACTION_VIEW, page))
    } catch (error: ActivityNotFoundException) {
      throw QuickviewException(QuickviewException.UNSUPPORTED, "No installed app can open $page")
    }
  }
}
