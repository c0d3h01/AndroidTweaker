package com.c0d3h01.androidtweaker.screenshots

import android.app.ActivityManager
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.LauncherIcon
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.feature.settings.SettingsActions
import com.c0d3h01.androidtweaker.feature.settings.SettingsContent
import com.c0d3h01.androidtweaker.feature.settings.SettingsUiState
import com.c0d3h01.androidtweaker.feature.settings.UpdateActions
import com.c0d3h01.androidtweaker.feature.settings.UpdateRow
import com.c0d3h01.androidtweaker.feature.settings.look.IconContent
import com.c0d3h01.androidtweaker.ui.theme.MotionSpeed
import com.c0d3h01.androidtweaker.ui.theme.animate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

class SettingsTest : UiTest() {
  private var checks = 0
  private var installs = 0
  private var guides = 0
  private var sponsors = 0
  private val opened = mutableListOf<Route>()
  private var app by mutableStateOf(AppSettings())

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
    SettingsContent(SettingsUiState(app = app), { UpdateRow("3.6.0", update, 0, updates) }, { opened += it }, {}, { guides++ }, {}, model)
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
    compose.onNodeWithText("View").performClick()
    compose.onNodeWithText("In-app updates", substring = true).assertExists()
    compose.onNodeWithText("Download", substring = true).assertExists()
    compose.onNodeWithText("Skip this version").assertExists()
  }

  @Test fun everyDestinationIsReachable() {
    settings()
    fun find(name: String): SemanticsNodeInteraction {
      compose.onNode(hasScrollAction()).performScrollToNode(hasText(name))
      return compose.onNodeWithText(name).assertIsDisplayed()
    }
    listOf("Source code", "Uninstall AndroidTweaker…").forEach(::find)
    listOf("Battery alerts", "Device details", "App icon", "Logs", "Diagnostics", "Quick guide", "Sponsor on GitHub").forEach { find(it).performClick() }
    assertEquals(listOf(Route.BatteryAlerts, Route.Device, Route.Icon, Route.Logs, Route.Diagnostics), opened)
    assertEquals(1 to 1, guides to sponsors)
  }

  @Test fun pickingAThemeSavesIt() {
    settings()
    compose.onNodeWithText("Theme").performClick()
    compose.onNodeWithText("Dark").performClick()
    assertEquals(ThemeMode.DARK, app.theme)
  }

  @Test fun animationsAreOnUntilTurnedOff() {
    settings()
    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Animations"))
    compose.onNodeWithText("Animations").assertIsOn().performClick().assertIsOff()
    assertEquals(false, app.animations)
  }

  @Test fun slowPhonesStartWithoutAnimations() {
    val context = ApplicationProvider.getApplicationContext<Application>()
    shadowOf(context.getSystemService(ActivityManager::class.java)).setIsLowRamDevice(true)
    assertFalse(AppSettings().animate(context))
    assertTrue(AppSettings(animations = true).animate(context))
  }

  @Test fun turningAnimationsOffStopsEveryOne() {
    val speed = MotionSpeed(1f)
    assertEquals(1f, speed.scaleFactor)
    speed.enabled = false
    assertEquals(0f, speed.scaleFactor)
  }

  @Test fun pickingAnIconSavesIt() {
    show { IconContent(app, model::update) {} }
    compose.onNodeWithText("Flower").assertIsSelected()
    compose.onNodeWithText("Pixel").performClick().assertIsSelected()
    assertEquals(LauncherIcon.PIXEL, app.icon)
  }
}
