package com.c0d3h01.androidtweaker.app

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import kotlinx.serialization.Serializable

/** Type-safe navigation destinations. */
sealed interface Route {
  @Serializable data object Home : Route
  @Serializable data class Battery(val showUsage: Boolean = false) : Route
  /** -1: the tab the user left. */
  @Serializable data class Tune(val tab: Int = -1) : Route
  /** One page of features, by the name of its FeatureCategory. */
  @Serializable data class Feature(val category: String) : Route
  /** What a profile changes, by its code. */
  @Serializable data class Groups(val code: Int) : Route
  @Serializable data object AppRules : Route
  @Serializable data object Device : Route
  @Serializable data object Settings : Route
  @Serializable data object Monitor : Route
  @Serializable data object Logs : Route
  @Serializable data object Diagnostics : Route
  @Serializable data object BatteryAlerts : Route
}

enum class TopLevel(
  val route: Route,
  @param:StringRes val label: Int,
  val icon: ImageVector,
  val selectedIcon: ImageVector,
) {
  HOME(Route.Home, R.string.nav_home, Icons.Outlined.SpaceDashboard, Icons.Rounded.SpaceDashboard),
  TUNE(Route.Tune(), R.string.nav_tune, Icons.Outlined.Tune, Icons.Rounded.Tune),
  BATTERY(Route.Battery(), R.string.nav_battery, Icons.Outlined.BatteryChargingFull, Icons.Rounded.BatteryChargingFull),
  SETTINGS(Route.Settings, R.string.nav_settings, Icons.Outlined.Settings, Icons.Rounded.Settings),
}

/** 2.x launch destinations mapped onto the new graph. */
fun DeepLink.route(): Route = when (this) {
  DeepLink.HOME -> Route.Home
  DeepLink.BATTERY -> Route.Battery()
  DeepLink.DEVICE -> Route.Device
  DeepLink.SETTINGS -> Route.Settings
  DeepLink.PERFORMANCE, DeepLink.HARDWARE -> Route.Monitor
  DeepLink.TWEAKS -> Route.Tune()
  DeepLink.LOGS -> Route.Logs
  DeepLink.TOOLS -> Route.Diagnostics
}
