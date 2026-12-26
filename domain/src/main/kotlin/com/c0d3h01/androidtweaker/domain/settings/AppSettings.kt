package com.c0d3h01.androidtweaker.domain.settings

import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
enum class ThemePalette { LIME, GLACIER, EMBER }

@Serializable
enum class BarEffect { SOLID, FROSTED, CLEAR }

/** App-level presentation and notification preferences. */
@Serializable
data class AppSettings(
  val theme: ThemeMode = ThemeMode.SYSTEM,
  val dynamicColor: Boolean = true,
  val pureBlack: Boolean = false,
  val activityNotifications: Boolean = true,
  val haptics: Boolean = true,
  val onboarded: Boolean = false,
  /** The user granted root once; later sessions reconnect without asking again. */
  val rootGranted: Boolean = false,
  /** Check GitHub once a day for a newer stable release. */
  val autoUpdateCheck: Boolean = true,
  val lastUpdateCheck: Long = 0,
  /** A version the user chose not to install; not offered again. */
  val skippedVersion: String? = null,
  /** Last version announced by notification, so each release notifies once. */
  val notifiedVersion: String? = null,
  /** The newest version found so far, so that a restart of the app still offers it. */
  val availableVersion: String? = null,
  val palette: ThemePalette = ThemePalette.LIME,
  val barEffect: BarEffect = BarEffect.CLEAR,
)
