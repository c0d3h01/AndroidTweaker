package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.Tune
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceChangesTest {
  private val savers = TuningSettings(autoPowerSave = true, autoDataSaver = true, forceDoze = true)

  @Test fun screenOffRecordsEverythingItUndoesLater() {
    val plan = ScreenOffPolicy.screenOff(savers, DeviceChanges(), powerSaverOn = false, dataSaverOn = false)
    assertEquals(listOf(EngineCommand.DozeForce, EngineCommand.PowerSave(true), EngineCommand.DataSaver(true)), plan.commands)
    val undo = ScreenOffPolicy.undo(plan.changes)
    assertEquals(listOf(EngineCommand.DozeUnforce, EngineCommand.PowerSave(false), EngineCommand.DataSaver(false)), undo)
    assertFalse(undo.fold(plan.changes, DeviceChanges::undone).screenOff)
  }

  @Test fun saversThatWereAlreadyOnStayOn() {
    val plan = ScreenOffPolicy.screenOff(savers.copy(forceDoze = false), DeviceChanges(), powerSaverOn = true, dataSaverOn = true)
    assertTrue(plan.commands.isEmpty())
    assertTrue(ScreenOffPolicy.undo(plan.changes).isEmpty())
  }

  @Test fun aSecondScreenOffKeepsWhatIsStillToUndo() {
    val left = DeviceChanges(powerSaver = true)
    assertTrue(ScreenOffPolicy.screenOff(savers, left, powerSaverOn = true, dataSaverOn = true).changes.powerSaver)
  }

  @Test fun aProfileThatSetsBatterySaverTakesItOver() {
    val left = DeviceChanges(powerSaver = true, dataSaver = true)
    assertEquals(listOf(EngineCommand.DataSaver(false)), ScreenOffPolicy.undo(left.applied(Tune(Profile.BATTERY), own = false, setsSaver = true)))
    assertTrue(left.applied(Tune(Profile.BATTERY), own = false, setsSaver = false).powerSaver)
  }

  @Test fun aTemporaryProfileIsRememberedUntilTheOwnOneIsBack() {
    val started = DeviceChanges().applying(Tune(Profile.PERFORMANCE))
    assertEquals(Profile.PERFORMANCE, started.profile)
    assertTrue(started.profileUnfinished)
    val done = started.applied(Tune(Profile.PERFORMANCE), own = false, setsSaver = true)
    assertEquals(Profile.PERFORMANCE, done.profile)
    assertFalse(done.profileUnfinished)
    assertNull(done.applied(Tune(Profile.BALANCED), own = true, setsSaver = true).profile)
  }

  @Test fun aRebootDropsOnlyWhatItReset() {
    val left = DeviceChanges(
      boot = 4, profileCode = Profile.BATTERY.code, profileUnfinished = true,
      dozeForced = true, powerSaver = true, dataSaver = true, featuresBefore = savers,
    )
    assertEquals(left, left.inBoot(4))
    assertEquals(DeviceChanges(boot = 5, powerSaver = true, dataSaver = true, featuresBefore = savers), left.inBoot(5))
  }

  @Test fun aRebootKeepsTheRefreshRateOfAnAppRule() {
    val playing = DeviceChanges(boot = 4).applying(Tune(Profile.PERFORMANCE, 120, 90))
    assertEquals(Tune(Profile.PERFORMANCE, 120, 90), playing.tune)
    assertFalse(playing.refreshLeft)
    val restarted = playing.inBoot(5)
    assertTrue(restarted.refreshLeft)
    assertTrue(restarted.pending)
    assertEquals(DeviceChanges(boot = 5), restarted.undone(EngineCommand.AppRefreshReset))
    assertEquals(DeviceChanges(boot = 5), restarted.applied(Tune(Profile.BALANCED), own = true, setsSaver = true))
  }
}
