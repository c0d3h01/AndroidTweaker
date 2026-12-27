package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemePalette
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.feature.settings.SettingsActions
import com.c0d3h01.androidtweaker.feature.settings.SettingsContent
import com.c0d3h01.androidtweaker.feature.settings.SettingsUiState
import com.c0d3h01.androidtweaker.feature.settings.UpdateActions
import com.c0d3h01.androidtweaker.feature.settings.UpdateCard
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTest : UiTest() {
  private var checks = 0
  private var installs = 0
  private var guides = 0
  private var sponsors = 0
  private val opened = mutableListOf<Route>()
  private var app by mutableStateOf(AppSettings(dynamicColor = true))

  private val updates = object : UpdateActions {
    override fun check() { checks++ }
    override fun download(info: UpdateInfo) = Unit
    override fun cancel() = Unit
    override fun install() { installs++ }
    override fun skip(info: UpdateInfo) = Unit
    override fun openPage(url: String) = Unit
    override fun setAutoCheck(enabled: Boolean) = Unit
  }
  private val model = object : SettingsActions {
    override fun update(change: (AppSettings) -> AppSettings) { app = change(app) }
    override fun openNotificationSettings() = Unit
    override fun openUrl(url: String) = Unit
    override fun openSponsors() { sponsors++ }
  }

  private fun settings(update: UpdateState = UpdateState.UpToDate(0)) = show {
    SettingsContent(SettingsUiState(app = app), { UpdateCard("3.6.0", update, true, 0, updates) }, { opened += it }, { guides++ }, {}, model)
  }

  @Test fun upToDateIsOneRow() {
    settings()
    compose.onNodeWithText("Version 3.6.0").assertExists()
    compose.onNodeWithText("Check").performClick()
    assertEquals(1, checks)
  }

  @Test fun aReadyUpdateStillOffersEveryStep() {
    settings(UpdateState.Available(Fixtures.update))
    compose.onNodeWithText("Version 3.1.0 is available").assertExists()
    compose.onNodeWithText("Download", substring = true).assertExists()
    compose.onNodeWithText("What's new").performClick()
    compose.onNodeWithText("Skip this version").assertExists()
  }

  @Test fun everyDestinationIsReachable() {
    settings()
    listOf("Battery alerts", "Quick guide", "Device details", "Logs", "Diagnostics", "Source code", "Sponsor on GitHub", "Uninstall AndroidTweaker")
      .forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    listOf("Battery alerts", "Device details", "Logs", "Diagnostics", "Quick guide", "Sponsor on GitHub").forEach { compose.onNodeWithText(it).performClick() }
    assertEquals(listOf(Route.BatteryAlerts, Route.Device, Route.Logs, Route.Diagnostics), opened)
    assertEquals(1 to 1, guides to sponsors)
  }

  @Test fun pickingAPaletteTurnsWallpaperColorsOff() {
    settings()
    compose.onNodeWithText("Palette").performClick()
    compose.onNodeWithText("Ember").performClick()
    assertEquals(ThemePalette.EMBER to false, app.palette to app.dynamicColor)
    compose.waitForIdle()
    compose.onNodeWithText("Palette").performClick()
    compose.onNodeWithText("Wallpaper").performClick()
    assertEquals(true, app.dynamicColor)
  }
}
