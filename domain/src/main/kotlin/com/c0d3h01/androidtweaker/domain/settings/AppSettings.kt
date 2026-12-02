package com.c0d3h01.androidtweaker.domain.settings

import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
)
