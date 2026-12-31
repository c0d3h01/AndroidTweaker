package com.c0d3h01.androidtweaker.core.common

import android.content.Context
import android.content.Intent
import com.c0d3h01.androidtweaker.MainActivity

/**
 * Stable launch destinations used by notifications, the tile and the widget.
 * Values are a 2.x compatibility contract: home, battery, device, settings,
 * performance, tweaks, hardware, logs, tools.
 */
enum class DeepLink(val key: String) {
  HOME("home"), BATTERY("battery"), DEVICE("device"), SETTINGS("settings"), PERFORMANCE("performance"),
  TWEAKS("tweaks"), HARDWARE("hardware"), LOGS("logs"), TOOLS("tools"), LIVE("live"), WIDGET("widget");

  fun intent(context: Context): Intent =
    Intent(context, MainActivity::class.java).putExtra(EXTRA_SCREEN, key).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)

  companion object {
    const val EXTRA_SCREEN = "com.c0d3h01.androidtweaker.extra.SCREEN"

    fun from(intent: Intent?): DeepLink? = intent?.getStringExtra(EXTRA_SCREEN)?.let { key -> entries.firstOrNull { it.key == key } }
  }
}
