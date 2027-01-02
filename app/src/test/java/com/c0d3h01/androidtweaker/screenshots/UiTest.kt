package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.battery.BatteryActions
import com.c0d3h01.androidtweaker.feature.home.HomeActions
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepActions
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What tests of screens and components share. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h1600dp-xxhdpi")
abstract class UiTest {
  @get:Rule val compose = createComposeRule()

  protected fun show(content: @Composable () -> Unit) = compose.setContent {
    AppTheme(AppSettings(theme = ThemeMode.DARK), content = content)
  }

  protected fun text(value: String) = compose.onNodeWithText(value, useUnmergedTree = true)
  protected fun bounds(node: SemanticsNodeInteraction) = node.getUnclippedBoundsInRoot()
  protected fun top(value: String) = bounds(text(value)).top

  protected fun layoutOf(value: String): TextLayoutResult = mutableListOf<TextLayoutResult>().also {
    text(value).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it)
  }.single()
}

/** Remembers what a screen asked for. */
class RecordingTune(var alerts: BatterySettings = BatterySettings(), var profile: ProfileSettings = ProfileSettings(), var features: TuningSettings = TuningSettings(), var smart: AutoProfileSettings = AutoProfileSettings()) : TuneActions {
  val applied = mutableListOf<Profile>()
  val commands = mutableListOf<EngineCommand>()
  var modesAsked = 0
  var appSleep: Boolean? = null
  override fun apply(profile: Profile) { applied += profile }
  override fun run(command: EngineCommand) { commands += command }
  override fun cancelCompile() = Unit
  override fun updateProfile(profile: Profile, change: (ProfileSettings) -> ProfileSettings) { this.profile = change(this.profile) }
  override fun updateFeatures(change: (TuningSettings) -> TuningSettings) { features = change(features) }
  override fun setBootReapply(enabled: Boolean) = Unit
  override fun updateSmart(change: (AutoProfileSettings) -> AutoProfileSettings) { smart = change(smart) }
  override fun updateAlerts(on: Boolean, change: (BatterySettings) -> BatterySettings) { alerts = change(alerts).let { if (on) it.copy(monitorEnabled = true) else it } }
  override fun openUsageAccess() = Unit
  override fun setAppSleep(on: Boolean) { appSleep = on }
  override fun loadApps() = Unit
  override fun loadAppModes() { modesAsked++ }
  override fun icon(packageName: String): android.graphics.drawable.Drawable? = null
}

/** Remembers what was asked for on Sleeping apps. */
class RecordingSleep : SleepActions {
  val asked = mutableListOf<String>()
  override fun sleep(packageName: String) { asked += "sleep $packageName" }
  override fun deepSleep(packageName: String) { asked += "deep $packageName" }
  override fun wake(packageName: String) { asked += "wake $packageName" }
  override fun icon(packageName: String): android.graphics.drawable.Drawable? = null
}

/** A phone whose battery page changes nothing. */
open class QuietBattery : BatteryActions {
  override fun refreshUsage() = Unit
  override fun openUsageAccess() = Unit
  override fun openAppInfo() = Unit
  override fun setMonitoring(on: Boolean) = Unit
  override fun update(change: (BatterySettings) -> BatterySettings) = Unit
  override fun deleteHistory() = Unit
  override fun exportCsv(title: String) = Unit
  override fun exportBackup(title: String) = Unit
  override fun icon(packageName: String): android.graphics.drawable.Drawable? = null
}

/** Remembers what Home asked for. */
class RecordingHome : HomeActions {
  val applied = mutableListOf<Profile>()
  val commands = mutableListOf<EngineCommand>()
  val limits = mutableListOf<Int>()
  override fun apply(profile: Profile) { applied += profile }
  override fun run(command: EngineCommand) { commands += command }
  override fun setChargeLimit(limit: Int) { limits += limit }
}
