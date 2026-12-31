package com.c0d3h01.androidtweaker.core.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon

/** Every icon has its own entry in the manifest, because Android has no other way to change it. */
object LauncherIcons {
  /** These names must stay: home screens remember them. */
  private fun entry(context: Context, icon: LauncherIcon): ComponentName {
    val name = if (icon == LauncherIcon.FLOWER) "MainActivity" else "icon." + icon.name.lowercase().replaceFirstChar(Char::uppercase)
    return ComponentName(context.packageName, "com.c0d3h01.androidtweaker.$name")
  }

  /** Turns the entry of [chosen] on before the others go off, so that the app is never without one. */
  fun show(context: Context, chosen: LauncherIcon) {
    val packages = context.packageManager
    for (icon in LauncherIcon.entries.sortedByDescending { it == chosen }) {
      // Only the flower is on in the manifest.
      val state = when {
        (icon == LauncherIcon.FLOWER) == (icon == chosen) -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        icon == chosen -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
      }
      val entry = entry(context, icon)
      if (packages.getComponentEnabledSetting(entry) != state) packages.setComponentEnabledSetting(entry, state, PackageManager.DONT_KILL_APP)
    }
  }
}
