package com.c0d3h01.androidtweaker.ui.text

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode

/** Domain stays free of Android; presentation maps enums to localized resources in this package. */

@get:StringRes val AccessMode.label: Int
  get() = when (this) {
    AccessMode.ROOT -> R.string.access_root
    AccessMode.SHIZUKU_ROOT -> R.string.access_shizuku_root
    AccessMode.SHIZUKU -> R.string.access_shizuku
    AccessMode.NONE -> R.string.access_none
  }

@get:StringRes val LogSource.label: Int
  get() = when (this) {
    LogSource.TWEAKS -> R.string.log_tweaks
    LogSource.KERNEL -> R.string.log_kernel
    LogSource.SYSTEM -> R.string.log_system
  }

@get:StringRes val ThemeMode.label: Int
  get() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
  }

@get:StringRes val LauncherIcon.label: Int
  get() = when (this) {
    LauncherIcon.FLOWER -> R.string.icon_flower
    LauncherIcon.NEON -> R.string.icon_neon
    LauncherIcon.REACTOR -> R.string.icon_reactor
    LauncherIcon.TARGET -> R.string.icon_target
    LauncherIcon.PIXEL -> R.string.icon_pixel
    LauncherIcon.INFERNO -> R.string.icon_inferno
    LauncherIcon.STEALTH -> R.string.icon_stealth
  }
