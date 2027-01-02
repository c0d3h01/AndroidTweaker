package com.c0d3h01.androidtweaker

import org.junit.Assert.assertTrue
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import com.c0d3h01.androidtweaker.domain.engine.ArtMode
import android.app.Application
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.room.Room
import com.c0d3h01.androidtweaker.core.automation.AppMeter
import com.c0d3h01.androidtweaker.core.automation.ScreenOffAutomation
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryDatabase
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.data.store.DetectionStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.ScriptSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.core.notify.ActivityNotifier
import com.c0d3h01.androidtweaker.core.platform.UsageReader
import com.c0d3h01.androidtweaker.core.scripts.StartScripts
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.RootProcess
import com.c0d3h01.androidtweaker.core.shell.RootShell
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.core.shell.ShizukuShell
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.engine.DeviceChanges
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineScript
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.scripts.ScriptSettings
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Detection
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileOverrides
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** What is on the phone must be undone even when Android ended the process in between. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class StateRecoveryTest {
  private val context: Application = RuntimeEnvironment.getApplication()
  private val scope = CoroutineScope(Dispatchers.Unconfined)

  // Everything that survives the process.
  private val tuning = Saved(TuningSettings())
  private val selection = Saved(ProfileSelection(code = Profile.BALANCED.code, access = AccessMode.ROOT.name))
  private val auto = Saved(AutoProfileSettings(enabled = true, lowBattery = 0, chargingProfile = Profile.PERFORMANCE.code))
  private val changes = Saved(DeviceChanges())
  private val scripts = Saved(ScriptSettings())

  private val commands = mutableListOf<String>()
  private var exitCode = 0
  private var output = ""
  private var connected = true
  private val runner = CommandRunner { script ->
    commands += script.substringAfter("libtweaker.so' ").substringBefore(" 2>&1").replace("'", "")
    "$output${EngineScript.EXIT_MARKER}$exitCode"
  }

  /** The singletons of one process. */
  private inner class Process(scope: CoroutineScope = this@StateRecoveryTest.scope) {
    val access = ShellAccess(
      object : RootShell() {
        override fun current() = runner.takeIf { connected }
      },
      ShizukuShell(context), AppSettingsStore(Saved(AppSettings())), Dispatchers.Unconfined, scope,
    )
    val ledger = DeviceLedger(context, changes)
    val engine = TweakEngine(
      EngineFiles(context), TuningStore(tuning), ProfileOverridesStore(Saved(ProfileOverrides())),
      ProfileSelectionStore(selection), ledger, ScriptSettingsStore(scripts), Dispatchers.Unconfined,
    )
    val smart = SmartSwitching(AutoProfileStore(auto), ProfileSelectionStore(selection), engine, access, UsageReader(context), ledger, AppMeter(context, DetectionStore(Saved(Detection())), scope) { emptyFlow() }, BatteryHistoryRepository(context, Room.inMemoryDatabaseBuilder(context, BatteryHistoryDatabase::class.java).build().dao()))
    val controller = TuningController(
      context, scope, engine, access, TuningStore(tuning), ProfileOverridesStore(Saved(ProfileOverrides())), AutoProfileStore(auto),
      ActivityNotifier(context, AppSettingsStore(Saved(AppSettings()))),
      MonitorLauncher(context, BatterySettingsStore(Saved(BatterySettings())), scope), ledger,
    )
    val screenOff = ScreenOffAutomation(context, engine, access, ledger)
  }

  private val plugged = BatteryReading(
    at = 0, level = 60, status = BatteryStatus.CHARGING, plugged = Plugged.USB, currentMa = null, voltageMv = null,
    tempC = 30f, chargeCounterUah = null, designMah = null, fullMah = null, cycles = null, health = null, screenOn = true,
  )
  private val unplugged = plugged.copy(status = BatteryStatus.DISCHARGING, plugged = Plugged.NONE)
  private val dark = unplugged.copy(screenOn = false)

  private fun taken(): List<String> = commands.toList().also { commands.clear() }

  /** Ticks past the settle and dwell times. */
  private suspend fun Process.settle(reading: BatteryReading) = repeat(8) {
    smart.tick(reading)
    ShadowSystemClock.advanceBy(Duration.ofSeconds(15))
  }

  @After
  fun tearDown() = scope.cancel()

  @Test
  fun aTemporaryProfileIsUndoneByTheNextProcess() = runBlocking<Unit> {
    Process().settle(plugged)
    assertEquals(listOf("apply performance"), taken())
    Process().settle(unplugged)
    assertEquals(listOf("apply balanced"), taken())
    assertNull(changes.updateData { it }.profile)
  }

  @Test
  fun aRestartDoesNotRepeatAProfileThatStillFits() = runBlocking<Unit> {
    Process().settle(plugged)
    taken()
    Process().settle(plugged)
    assertEquals(emptyList<String>(), taken())
  }

  @Test
  fun turningSmartSwitchingOffWaitsForRoot() = runBlocking<Unit> {
    val process = Process()
    process.settle(plugged)
    taken()
    auto.updateData { it.copy(enabled = false) }
    connected = false
    process.settle(plugged)
    assertEquals(emptyList<String>(), taken())
    connected = true
    process.settle(plugged)
    assertEquals(listOf("apply balanced"), taken())
  }

  @Test
  fun applyingTheSameProfileByHandIsNoticed() = runBlocking<Unit> {
    val process = Process()
    process.settle(plugged)
    process.engine.run(Shell(AccessMode.ROOT, runner), EngineCommand.Apply(Profile.BALANCED))
    taken()
    process.settle(plugged)
    assertEquals(listOf("apply performance"), taken())
  }

  @Test
  fun anInterruptedApplyIsPutRight() = runBlocking<Unit> {
    exitCode = 1
    Process().settle(plugged)
    assertEquals("apply performance", taken().first())
    exitCode = 0
    Process().settle(unplugged)
    assertEquals(listOf("apply balanced"), taken())
  }

  @Test
  fun aRebootAlreadyUndidTheTemporaryProfile() = runBlocking<Unit> {
    Process().settle(plugged)
    taken()
    Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 9)
    Process().settle(unplugged)
    assertEquals(emptyList<String>(), taken())
  }

  @Test
  fun aRebootLeavesTheRefreshRateOfAnAppRuleToUndo() = runBlocking<Unit> {
    val shell = Shell(AccessMode.ROOT, runner)
    Process().engine.run(shell, EngineCommand.Apply(Profile.PERFORMANCE, refreshHz = 120), confirm = false)
    Settings.Global.putInt(context.contentResolver, Settings.Global.BOOT_COUNT, 9)
    taken()
    Process().settle(unplugged)
    assertEquals(listOf("app-fps-reset"), taken())
  }

  @Test
  fun aRuleReachesTheEngineAndTheNextApplyDropsIt() = runBlocking<Unit> {
    val engine = Process().engine
    val conf = java.io.File(context.filesDir, "tweaker/custom/balanced.conf")
    engine.run(Shell(AccessMode.ROOT, runner), EngineCommand.Apply(Profile.BALANCED, refreshHz = 120, cpuCeiling = 60), confirm = false)
    assertEquals(120, changes.updateData { it }.tune?.refreshHz)
    assertEquals(listOf("CPU_CEILING_PCT=60", "APP_FPS=120"), conf.readLines().takeLast(2))
    engine.run(Shell(AccessMode.ROOT, runner), EngineCommand.Apply(Profile.BALANCED), confirm = false)
    assertNull(changes.updateData { it }.tune)
    assertEquals(false, conf.readText().contains("APP_FPS"))
  }

  @Test
  fun onlyTheOwnProfileCountsAsApplied() = runBlocking<Unit> {
    val engine = Process().engine
    val shell = Shell(AccessMode.ROOT, runner)
    engine.run(shell, EngineCommand.Apply(Profile.PERFORMANCE), confirm = false)
    assertNull(selection.updateData { it }.appliedBoot)
    exitCode = 1
    engine.run(shell, EngineCommand.Apply(Profile.BALANCED))
    assertNull(selection.updateData { it }.appliedBoot)
    exitCode = 0
    engine.run(shell, EngineCommand.Apply(Profile.BALANCED))
    assertEquals(ProfileSettings(), selection.updateData { it }.applied)
    assertEquals(0, selection.updateData { it }.appliedBoot)
  }

  @Test
  fun aBootApplyWithARefusedNodeRunsAgainNextBoot() = runBlocking<Unit> {
    selection.updateData { it.copy(reapplyOnBoot = true) }
    output = "summary: written=9 unchanged=0 missing=0 failed=1\n"
    Process().engine.run(Shell(AccessMode.ROOT, runner), EngineCommand.Apply(Profile.BALANCED), fromBoot = true)
    assertEquals(listOf("apply balanced"), taken())
    assertTrue(selection.updateData { it }.canReapply(Profile.BALANCED.code))
  }

  @Test
  fun aBootApplyThatNeverFinishedWaitsForTheUser() = runBlocking<Unit> {
    selection.updateData { it.copy(reapplyOnBoot = true) }
    val shell = Shell(AccessMode.ROOT, runner)
    exitCode = 1
    Process().engine.run(shell, EngineCommand.Apply(Profile.BALANCED), fromBoot = true)
    assertEquals(false, selection.updateData { it }.canReapply(Profile.BALANCED.code))
    exitCode = 0
    output = "summary: written=9 unchanged=0 missing=0 failed=1\n"
    Process().engine.run(shell, EngineCommand.Apply(Profile.BALANCED))
    assertTrue(selection.updateData { it }.canReapply(Profile.BALANCED.code))
  }

  @Test
  fun aStartScriptThatRestartsThePhoneStaysOff() = runBlocking<Unit> {
    scripts.updateData { it.with("mine", ScriptMoment.START, true).with("mine", ScriptMoment.GAMING, true) }
    val shell = Shell(AccessMode.ROOT, runner)
    fun start() = StartScripts(Process().engine, ScriptSettingsStore(scripts))
    assertTrue(start().due())
    val crash = scope.launch { start().run(shell, Profile.GAMING) }
    assertEquals(listOf("boot-scripts gaming"), taken())
    crash.cancel()
    assertEquals(false, start().due())
    assertTrue("SCRIPTS_BOOT=\"mine\"" in java.io.File(context.filesDir, "tweaker/custom/features.conf").readLines())
    scripts.updateData { it.copy(startPending = false) }
    assertTrue(start().due())
  }

  @Test
  fun aScriptOfTheUserReachesAShellThatCannotReadTheApp() = runBlocking<Unit> {
    val file = EngineFiles(context).script("mine").apply { parentFile!!.mkdirs() }
    file.writeText("echo it's here\n")
    val sent = mutableListOf<String>()
    val shizuku = CommandRunner { sent += it; "hello\n${EngineScript.EXIT_MARKER}0" }
    val result = Process().engine.runScript(Shell(AccessMode.SHIZUKU, shizuku), EngineCommand.RunScript("mine", "t")) {}
    assertEquals("hello", result.output)
    assertTrue(EngineScript.writeStagedFile("custom/scripts/mine.sh", file.readText()) in sent.single())
  }

  @Test
  fun chargingRulesDoNotWaitForACompileInTheSameSession() = runBlocking<Unit> {
    val dir = java.nio.file.Files.createTempDirectory("stubs").toFile()
    fun stub(name: String, body: String) = java.io.File(dir, name).run {
      writeText("#!/bin/sh\n$body\n")
      setExecutable(true)
    }
    stub("id", "echo 0")
    stub("pm", "echo package:a.b")
    stub("cmd", "touch $dir/started; sleep 3; touch $dir/done; echo Success")
    try {
      RootProcess(listOf("env", "PATH=$dir:${System.getenv("PATH")}", "sh")).use { root ->
        val engine = Process().engine
        val shell = Shell(AccessMode.ROOT, root)
        val job = launch(Dispatchers.IO) { engine.run(shell, EngineCommand.CompileArt(ArtMode.VERIFY, false)) }
        withTimeout(10_000) { while (!java.io.File(dir, "started").exists()) delay(10) }
        engine.run(shell, EngineCommand.Charge)
        assertEquals(false, java.io.File(dir, "done").exists())
        job.join()
        assertTrue(root.isActive)
      }
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test
  fun cancellingACompileEndsItAfterTheCurrentApp() = runBlocking<Unit> {
    val compiling = CompletableDeferred<Unit>()
    val finish = CountDownLatch(1)
    val slow = CommandRunner { script ->
      if ("compile" in script) {
        compiling.complete(Unit)
        finish.await()
      }
      (if ("list packages" in script) "package:a.b\npackage:c.d\n" else "Success\n") + "${EngineScript.EXIT_MARKER}0"
    }
    val engine = Process().engine
    val job = launch(Dispatchers.IO) { engine.run(Shell(AccessMode.ROOT, slow), EngineCommand.CompileArt(ArtMode.VERIFY, false)) }
    compiling.await()
    job.cancel()
    finish.countDown()
    withTimeout(5_000) { job.join() }
  }

  @Test
  fun aLargeLogKeepsItsNewestLines() {
    val files = EngineFiles(context)
    files.ensure()
    files.log.writeText((1..60_000).joinToString("\n") { "line number $it" })
    files.ensure()
    val lines = files.log.readLines()
    assertTrue(files.log.length() <= 256 * 1024)
    assertEquals("line number 60000", lines.last())
    assertTrue(lines.first().startsWith("line number "))
  }

  @Test
  fun aRestoredAppLeavesTheRemovalList() = runBlocking<Unit> {
    tuning.updateData { TuningSettings(bloat = setOf("a.b", "c.d")) }
    shadowOf(context.getSystemService(Context.USER_SERVICE) as android.os.UserManager)
    Process().controller.run(EngineCommand.Restore("a.b"))
    assertEquals(setOf("c.d"), tuning.updateData { it }.bloat)
  }

  @Test
  fun saversEndWithTheNextScreenOnInANewProcess() = runBlocking<Unit> {
    tuning.updateData { TuningSettings(autoPowerSave = true) }
    Process().screenOff.tick(dark, unplugged, tuning.updateData { it })
    assertEquals(listOf("power-save on"), taken())
    Process().screenOff.tick(unplugged, null, tuning.updateData { it })
    assertEquals(listOf("power-save off"), taken())
    Process().screenOff.tick(unplugged, null, tuning.updateData { it })
    assertEquals(emptyList<String>(), taken())
  }

  @Test
  fun batterySaverThatWasOnIsLeftAlone() = runBlocking<Unit> {
    shadowOf(context.getSystemService(Context.POWER_SERVICE) as PowerManager).setIsPowerSaveMode(true)
    val features = TuningSettings(autoPowerSave = true)
    val process = Process()
    process.screenOff.tick(dark, unplugged, features)
    process.screenOff.tick(unplugged, dark, features)
    assertEquals(emptyList<String>(), taken())
  }

  @Test
  fun aFailedUndoComesUpAgainInTheNextProcess() = runBlocking<Unit> {
    tuning.updateData { TuningSettings(phantomLimit = 32) }
    // The change is saved, but the process ends before its undo reached the phone.
    val dying = CoroutineScope(Dispatchers.Default)
    Process(dying).controller.updateFeatures { it.copy(phantomLimit = 0) }
    while (tuning.updateData { it }.phantomLimit != 0) delay(5)
    dying.cancel()
    assertEquals(emptyList<String>(), taken())
    exitCode = 1
    Process().controller.resumeFeatures()
    assertEquals(listOf("feature", "phantom-reset"), taken())
    exitCode = 0
    Process().controller.resumeFeatures()
    assertEquals(listOf("feature", "phantom-reset"), taken())
    Process().controller.resumeFeatures()
    assertEquals(emptyList<String>(), taken())
  }

  @Test
  fun turningTheMonitorOnWhileItStopsStartsItAgain() = runBlocking<Unit> {
    val settings = BatterySettingsStore(Saved(BatterySettings(monitorEnabled = true)))
    val launcher = MonitorLauncher(context, settings, scope)
    launcher.report(MonitorStatus.RUNNING)
    launcher.disable()
    launcher.enable()
    assertNull(shadowOf(context).nextStartedService)
    launcher.stopped()
    assertNotNull(shadowOf(context).nextStartedService)
    assertEquals(MonitorStatus.STARTING, launcher.status.value)
    launcher.disable()
    launcher.stopped()
    assertNull(shadowOf(context).nextStartedService)
    assertEquals(MonitorStatus.STOPPED, launcher.status.value)
  }
}
