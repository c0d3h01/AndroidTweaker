package com.c0d3h01.androidtweaker.core.automation

import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import com.c0d3h01.androidtweaker.Saved
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.ScriptSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.SleepStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.platform.AppHabits
import com.c0d3h01.androidtweaker.core.platform.UsageReader
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.RootShell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.core.shell.ShizukuShell
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.engine.DeviceChanges
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineScript
import com.c0d3h01.androidtweaker.domain.scripts.ScriptSettings
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileOverrides
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.Sleeping
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class SleepAutomationTest {
  private val context: Context = RuntimeEnvironment.getApplication()
  private val scope = CoroutineScope(Dispatchers.Unconfined)
  private val state = Saved(Sleeping(enabled = true))
  private val tuning = Saved(TuningSettings())
  private val commands = mutableListOf<String>()
  private var connected = true
  private var mah = 10
  private val runner = CommandRunner { script ->
    val command = script.substringAfter("libtweaker.so' ").substringBefore(" 2>&1").replace("'", "")
    commands += command
    (if (command == "drain") "capacity 5000\ndrain com.browser $mah 0 0\n" else "") + "${EngineScript.EXIT_MARKER}0"
  }
  private val sleep = ShellAccess(
    object : RootShell() {
      override fun current() = runner.takeIf { connected }
    },
    ShizukuShell(context), AppSettingsStore(Saved(AppSettings())), Dispatchers.Unconfined, scope,
  ).let { access ->
    val engine = TweakEngine(
      EngineFiles(context), TuningStore(tuning), ProfileOverridesStore(Saved(ProfileOverrides())), ProfileSelectionStore(Saved(ProfileSelection())),
      DeviceLedger(context, Saved(DeviceChanges())), ScriptSettingsStore(Saved(ScriptSettings())), Dispatchers.Unconfined,
    )
    SleepAutomation(SleepStore(state), TuningStore(tuning), engine, access, AppHabits(context, UsageReader(context), Dispatchers.Unconfined))
  }

  private val on = BatteryReading(
    at = 0, level = 60, status = BatteryStatus.DISCHARGING, plugged = Plugged.NONE, currentMa = null, voltageMv = null,
    tempC = 30f, chargeCounterUah = null, designMah = null, fullMah = null, cycles = null, health = null, screenOn = true,
  )
  private val off = on.copy(screenOn = false)

  private fun taken() = commands.toList().also { commands.clear() }

  init {
    shadowOf(context.packageManager).installPackage(
      PackageInfo().apply {
        packageName = "com.browser"
        applicationInfo = ApplicationInfo().apply { packageName = "com.browser" }
      },
    )
  }

  /** The screen is off for this long, and the app uses this much. */
  private suspend fun night(minutes: Long, used: Int) {
    sleep.tick(off, on)
    ShadowSystemClock.advanceBy(Duration.ofMinutes(minutes))
    mah += used
    sleep.tick(on, off)
    ShadowSystemClock.advanceBy(Duration.ofMinutes(45))
  }

  @After fun tearDown() = scope.cancel()

  @Test fun anAppThatDrainsTheBatteryIsPutToSleepAndKeptThere() = runBlocking<Unit> {
    night(60, used = 20)
    assertEquals(listOf("drain", "drain"), taken())
    night(60, used = 500)
    assertEquals(listOf("drain", "drain", "sleep com.browser"), taken())
    assertTrue(state.updateData { it }.asleep.getValue("com.browser").auto)
    // A notification can end the sleep, so it is repeated.
    night(60, used = 0)
    assertEquals(listOf("sleep com.browser", "drain", "drain"), taken())
  }

  @Test fun aShortLookAwayCostsNothing() = runBlocking<Unit> {
    night(2, used = 500)
    assertEquals(listOf("drain"), taken())
    sleep.tick(on, on)
    assertEquals(emptyList<String>(), taken())
  }

  @Test fun turningItOffWakesWhatTheUserDidNotChoose() = runBlocking<Unit> {
    night(60, used = 600)
    taken()
    sleep.enable(false)
    assertEquals(listOf("wake com.browser"), taken())
    sleep.set("com.browser") { EngineCommand.Sleep(it) }
    taken()
    sleep.enable(false)
    assertEquals(emptyList<String>(), taken())
    assertEquals(setOf("com.browser"), state.updateData { it }.asleep.keys)
  }

  @Test fun turningItOffWithoutAShellIsMadeUpFor() = runBlocking<Unit> {
    night(60, used = 600)
    taken()
    connected = false
    sleep.enable(false)
    connected = true
    night(60, used = 0)
    assertEquals(listOf("wake com.browser"), taken())
    assertEquals(emptySet<String>(), state.updateData { it }.asleep.keys)
  }

  @Test fun anAppThatTheUserWokeOrKeepsAwakeIsLeftAlone() = runBlocking<Unit> {
    sleep.set("com.browser") { EngineCommand.Wake(it) }
    night(60, used = 900)
    assertEquals(listOf("wake com.browser", "drain", "drain"), taken())
    sleep.set("com.browser") { EngineCommand.Sleep(it) }
    taken()
    tuning.updateData { it.copy(dozeWhitelist = setOf("com.browser")) }
    night(60, used = 900)
    assertEquals(listOf("wake com.browser", "drain", "drain"), taken())
  }

  @Test fun withoutAShellNothingIsSaid() = runBlocking<Unit> {
    connected = false
    night(60, used = 900)
    assertNull(state.updateData { it }.asleep["com.browser"])
    assertEquals(emptyList<String>(), taken())
  }
}
