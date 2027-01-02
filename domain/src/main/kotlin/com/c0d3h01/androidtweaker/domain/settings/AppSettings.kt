package com.c0d3h01.androidtweaker.domain.settings

import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The icons that the home screen can show for the app. */
enum class LauncherIcon { FLOWER, NEON, REACTOR, TARGET, PIXEL, INFERNO, STEALTH }

/** App-level presentation and notification preferences. */
@Serializable
data class AppSettings(
  val theme: ThemeMode = ThemeMode.SYSTEM,
  val pureBlack: Boolean = false,
  val icon: LauncherIcon = LauncherIcon.FLOWER,
  /** The number that the phone's own pattern grows from. */
  val patternSeed: Int = BloomTrait.DEFAULT_SEED,
  val activityNotifications: Boolean = true,
  val haptics: Boolean = true,
  /** Whether the app moves. Null until the user chooses: then only phones that are low on memory stay still. */
  val animations: Boolean? = null,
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
)
