package com.c0d3h01.androidtweaker.core.common

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Keeps the last uncaught crash on the device (never uploaded) so it can be
 * shared from Diagnostics, then lets the platform handler finish as usual.
 */
object CrashLog {
  private const val NAME = "last-crash.txt"

  fun install(context: Context) {
    val app = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
      runCatching {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
        file(app).writeText(
          "AndroidTweaker $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
            "${Build.MANUFACTURER} ${Build.MODEL}\nThread: ${thread.name}\n${TimeText.dateTime(app)}\n\n$trace",
        )
      }
      previous?.uncaughtException(thread, error)
    }
  }

  fun read(context: Context): String? = file(context).takeIf { it.isFile }?.readText()

  fun clear(context: Context) {
    file(context).delete()
  }

  private fun file(context: Context) = File(context.filesDir, NAME)
}
