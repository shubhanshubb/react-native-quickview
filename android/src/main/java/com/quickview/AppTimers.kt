package com.quickview

import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.jstasks.HeadlessJsTaskConfig
import com.facebook.react.jstasks.HeadlessJsTaskContext

/**
 * React Native pauses the timers of the app while another screen, like the
 * viewer, covers it. Its fetch needs them too, so nothing could be loaded.
 * They keep running during a task. Main thread only.
 */
class AppTimers(private val context: ReactApplicationContext) {
  private var task: Int? = null

  fun keepRunning(keep: Boolean) {
    val tasks = HeadlessJsTaskContext.getInstance(context)
    if (keep && task == null && context.hasActiveReactInstance()) {
      // The name is registered in api.ts.
      task = tasks.startTask(HeadlessJsTaskConfig("QuickviewTimers", Arguments.createMap(), 0, true))
    } else if (!keep) {
      task?.let { if (tasks.isTaskRunning(it)) tasks.finishTask(it) }
      task = null
    }
  }
}
