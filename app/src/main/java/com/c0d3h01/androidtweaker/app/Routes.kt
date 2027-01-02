package com.c0d3h01.androidtweaker.app

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.ui.components.flower.Seed
import com.c0d3h01.androidtweaker.ui.components.flower.SeedIcons
import kotlinx.serialization.Serializable

/** Type-safe navigation destinations. */
sealed interface Route {
  @Serializable data object Home : Route
  @Serializable data class Battery(val showHealth: Boolean = false) : Route
  @Serializable data object Tune : Route
  @Serializable data object Smart : Route
  @Serializable data object Advanced : Route
  /** One page of features, by the name of its FeatureCategory. */
  @Serializable data class Feature(val category: String) : Route
  /** What a profile changes, by its code. */
  @Serializable data class Groups(val code: Int) : Route
  @Serializable data object AppRules : Route
  @Serializable data object SleepingApps : Route
  @Serializable data class AppRule(val packageName: String) : Route
  @Serializable data object Scripts : Route
  /** One script by its id. [edit]: with its text open. */
  @Serializable data class Script(val id: String, val edit: Boolean = false) : Route
  /** The overlay and the widgets. [widgets]: with those open. */
  @Serializable data class Live(val widgets: Boolean = false) : Route
  /** The design of one widget. */
  @Serializable data object Widget : Route
  @Serializable data object Device : Route
  @Serializable data object Settings : Route
  @Serializable data object Pattern : Route
  @Serializable data object Icon : Route
  @Serializable data object Monitor : Route
  @Serializable data object Logs : Route
  @Serializable data object Diagnostics : Route
  @Serializable data object BatteryAlerts : Route
}

enum class TopLevel(val route: Route, @param:StringRes val label: Int, val seeds: List<Seed>) {
  HOME(Route.Home, R.string.nav_home, SeedIcons.flower),
  TUNE(Route.Tune, R.string.nav_tune, SeedIcons.sliders),
  BATTERY(Route.Battery(), R.string.nav_battery, SeedIcons.level),
  SETTINGS(Route.Settings, R.string.nav_settings, SeedIcons.ring),
}

/** 2.x launch destinations mapped onto the new graph. */
fun DeepLink.route(): Route = when (this) {
  DeepLink.HOME -> Route.Home
  DeepLink.BATTERY -> Route.Battery()
  DeepLink.DEVICE -> Route.Device
  DeepLink.SETTINGS -> Route.Settings
  DeepLink.PERFORMANCE, DeepLink.HARDWARE -> Route.Monitor
  DeepLink.TWEAKS -> Route.Tune
  DeepLink.LOGS -> Route.Logs
  DeepLink.TOOLS -> Route.Diagnostics
  DeepLink.LIVE -> Route.Live()
  DeepLink.WIDGET -> Route.Widget
}
